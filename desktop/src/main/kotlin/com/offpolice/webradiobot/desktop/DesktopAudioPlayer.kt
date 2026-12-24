package com.offpolice.webradiobot.desktop

import com.offpolice.webradiobot.player.AudioFftCore
import com.offpolice.webradiobot.player.EQUALIZER_BAND_COUNT
import com.offpolice.webradiobot.player.TrackMetadataCleaner
import com.offpolice.webradiobot.player.TwelveBandBiquadFilter
import com.offpolice.webradiobot.shared.SharedPlaybackState
import com.offpolice.webradiobot.shared.SharedStation
import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.SampleBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.media.Meta
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * Cross-platform Desktop streaming audio player:
 * - MP3 streams play out of the box with zero external dependencies using JLayer,
 *   feeding decoded PCM straight through the shared 12-band biquad EQ and FFT analyzer.
 * - Live ICY StreamTitle metadata is demuxed and cleaned via shared TrackMetadataCleaner.
 * - Non-MP3 streams (AAC/AAC+/OGG/HLS) automatically use libVLC (vlcj) when VLC is installed.
 */
class DesktopAudioPlayer {

    val fftCore = AudioFftCore()
    val eqFilter = TwelveBandBiquadFilter()

    private val _currentStation = MutableStateFlow<SharedStation?>(null)
    val currentStation: StateFlow<SharedStation?> = _currentStation.asStateFlow()

    private val _playbackState = MutableStateFlow(SharedPlaybackState.IDLE)
    val playbackState: StateFlow<SharedPlaybackState> = _playbackState.asStateFlow()

    private val _currentArtist = MutableStateFlow<String?>(null)
    val currentArtist: StateFlow<String?> = _currentArtist.asStateFlow()

    private val _currentTrackTitle = MutableStateFlow<String?>(null)
    val currentTrackTitle: StateFlow<String?> = _currentTrackTitle.asStateFlow()

    private val _errorKey = MutableStateFlow<String?>(null)
    val errorKey: StateFlow<String?> = _errorKey.asStateFlow()

    private val _volume = MutableStateFlow(0.85f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val streamClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val sessionSeq = AtomicLong(0L)
    private val stopRequested = AtomicBoolean(false)

    @Volatile
    private var activeThread: Thread? = null

    @Volatile
    private var activeCall: okhttp3.Call? = null

    @Volatile
    private var activeLine: SourceDataLine? = null

    private var vlcChecked = false
    private var vlcAvailable = false
    private var vlcFactory: MediaPlayerFactory? = null
    private var vlcPlayer: MediaPlayer? = null

    fun setVolume(newVolume: Float) {
        val clamped = newVolume.coerceIn(0f, 1f)
        _volume.value = clamped
        if (clamped > 0f && _isMuted.value) {
            _isMuted.value = false
        }
        applyVlcVolume()
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        applyVlcVolume()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        eqFilter.setEnabled(enabled)
    }

    fun setEqualizerGains(gains: FloatArray) {
        eqFilter.setGains(gains)
    }

    fun setEqualizerBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex in 0 until EQUALIZER_BAND_COUNT) {
            eqFilter.setBandGain(bandIndex, gainDb)
        }
    }

    fun play(station: SharedStation) {
        stopInternal()
        _currentStation.value = station
        _currentArtist.value = null
        _currentTrackTitle.value = null
        _errorKey.value = null
        _playbackState.value = SharedPlaybackState.BUFFERING
        fftCore.reset()
        eqFilter.resetState()

        val seq = sessionSeq.incrementAndGet()
        stopRequested.set(false)

        val worker = Thread({
            streamLoop(seq, station)
        }, "WebRadio-Audio-$seq").apply {
            isDaemon = true
        }
        activeThread = worker
        worker.start()
    }

    fun togglePlayPause() {
        val station = _currentStation.value ?: return
        when (_playbackState.value) {
            SharedPlaybackState.PLAYING, SharedPlaybackState.BUFFERING -> pause()
            SharedPlaybackState.PAUSED, SharedPlaybackState.IDLE, SharedPlaybackState.ERROR -> play(station)
        }
    }

    fun pause() {
        stopInternal()
        _playbackState.value = SharedPlaybackState.PAUSED
    }

    fun stop() {
        stopInternal()
        _playbackState.value = SharedPlaybackState.IDLE
        _currentArtist.value = null
        _currentTrackTitle.value = null
    }

    fun release() {
        stopInternal()
        try {
            vlcPlayer?.release()
            vlcFactory?.release()
        } catch (_: Exception) {
        }
        vlcPlayer = null
        vlcFactory = null
        streamClient.dispatcher.executorService.shutdown()
        streamClient.connectionPool.evictAll()
    }

    private fun stopInternal() {
        sessionSeq.incrementAndGet()
        stopRequested.set(true)
        try {
            activeCall?.cancel()
        } catch (_: Exception) {
        }
        activeCall = null
        try {
            activeLine?.stop()
            activeLine?.close()
        } catch (_: Exception) {
        }
        activeLine = null
        try {
            vlcPlayer?.controls()?.stop()
        } catch (_: Exception) {
        }
        fftCore.reset()
    }

    private fun streamLoop(seq: Long, station: SharedStation) {
        try {
            val request = Request.Builder()
                .url(station.urlResolved)
                .header("Icy-MetaData", "1")
                .header("User-Agent", "WebRadioBot-Desktop/1.0")
                .build()

            val call = streamClient.newCall(request)
            activeCall = call

            call.execute().use { response ->
                if (stopRequested.get() || sessionSeq.get() != seq) return
                if (!response.isSuccessful) {
                    fail(seq, "stream_error")
                    return
                }

                val body = response.body ?: run {
                    fail(seq, "stream_error")
                    return
                }

                val contentType = (response.header("Content-Type") ?: "").lowercase()
                val codecHint = (station.codec ?: "").lowercase()
                val urlLower = station.urlResolved.lowercase()
                val isHls = urlLower.contains(".m3u8") || contentType.contains("mpegurl")
                val isMp3 = !isHls && (
                    contentType.contains("mpeg") ||
                        contentType.contains("mp3") ||
                        codecHint.contains("mp3") ||
                        (contentType.isEmpty() && !codecHint.contains("aac") && !codecHint.contains("ogg"))
                    )

                if (!isMp3) {
                    // Use VLC backend for AAC/AAC+/OGG/Opus/HLS when available
                    val startedVlc = startVlcPlayback(seq, station)
                    if (!startedVlc) {
                        fail(seq, "vlc_required")
                    }
                    return
                }

                val metaInt = response.header("icy-metaint")?.toIntOrNull() ?: 0
                val rawStream = BufferedInputStream(body.byteStream(), 32 * 1024)
                val audioStream: InputStream = if (metaInt > 0) {
                    IcyMetadataInputStream(rawStream, metaInt) { rawMeta ->
                        if (sessionSeq.get() == seq) {
                            updateTrackTitle(rawMeta, station.name)
                        }
                    }
                } else {
                    rawStream
                }

                playMp3Stream(seq, audioStream)
            }
        } catch (_: Exception) {
            if (!stopRequested.get() && sessionSeq.get() == seq) {
                fail(seq, "stream_error")
            }
        }
    }

    private fun playMp3Stream(seq: Long, inputStream: InputStream) {
        val bitstream = Bitstream(inputStream)
        val decoder = Decoder()
        var line: SourceDataLine? = null
        var pcmBytes = ByteArray(4608)
        var configuredSr = -1
        var configuredCh = -1

        try {
            while (!stopRequested.get() && sessionSeq.get() == seq) {
                val header = bitstream.readFrame() ?: break
                val sampleBuffer = decoder.decodeFrame(header, bitstream) as SampleBuffer
                val samples = sampleBuffer.buffer
                val sampleLen = sampleBuffer.bufferLength
                val sr = decoder.outputFrequency
                val ch = decoder.outputChannels.coerceIn(1, 2)

                if (line == null || sr != configuredSr || ch != configuredCh) {
                    try {
                        line?.drain()
                        line?.close()
                    } catch (_: Exception) {
                    }
                    val format = AudioFormat(
                        sr.toFloat(),
                        16,
                        ch,
                        true,
                        false
                    )
                    val newLine = AudioSystem.getSourceDataLine(format)
                    newLine.open(format, 32 * 1024)
                    newLine.start()
                    line = newLine
                    activeLine = newLine
                    configuredSr = sr
                    configuredCh = ch
                    eqFilter.configure(sr, ch)
                    fftCore.configure(sr, ch)
                    _playbackState.value = SharedPlaybackState.PLAYING
                }

                val neededBytes = sampleLen * 2
                if (pcmBytes.size < neededBytes) {
                    pcmBytes = ByteArray(neededBytes)
                }
                var byteIdx = 0
                for (i in 0 until sampleLen) {
                    val s = samples[i].toInt()
                    pcmBytes[byteIdx++] = (s and 0xFF).toByte()
                    pcmBytes[byteIdx++] = ((s ushr 8) and 0xFF).toByte()
                }

                val effectiveVol = if (_isMuted.value) 0f else _volume.value
                eqFilter.processPcm16Le(pcmBytes, neededBytes, effectiveVol)
                fftCore.consumePcm16Le(pcmBytes, neededBytes)
                line.write(pcmBytes, 0, neededBytes)
                bitstream.closeFrame()
            }
        } finally {
            try {
                bitstream.close()
            } catch (_: Exception) {
            }
            try {
                line?.stop()
                line?.close()
            } catch (_: Exception) {
            }
            if (activeLine === line) activeLine = null
        }
    }

    private fun startVlcPlayback(seq: Long, station: SharedStation): Boolean {
        return try {
            if (!vlcChecked) {
                vlcChecked = true
                vlcAvailable = try {
                    NativeDiscovery().discover()
                } catch (_: Throwable) {
                    false
                }
            }
            if (!vlcAvailable) return false

            if (vlcFactory == null) {
                vlcFactory = MediaPlayerFactory()
            }
            if (vlcPlayer == null) {
                val mp = vlcFactory!!.mediaPlayers().newMediaPlayer()
                mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                    override fun playing(mediaPlayer: MediaPlayer) {
                        if (!stopRequested.get()) {
                            _playbackState.value = SharedPlaybackState.PLAYING
                        }
                    }

                    override fun error(mediaPlayer: MediaPlayer) {
                        if (!stopRequested.get()) {
                            _errorKey.value = "stream_error"
                            _playbackState.value = SharedPlaybackState.ERROR
                        }
                    }

                    override fun mediaChanged(mediaPlayer: MediaPlayer, media: uk.co.caprica.vlcj.media.MediaRef) {
                        readVlcMeta(mediaPlayer)
                    }

                    override fun titleChanged(mediaPlayer: MediaPlayer, newTitle: Int) {
                        readVlcMeta(mediaPlayer)
                    }
                })
                vlcPlayer = mp
            }
            if (sessionSeq.get() != seq || stopRequested.get()) return true
            applyVlcVolume()
            vlcPlayer?.media()?.play(station.urlResolved)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun readVlcMeta(mp: MediaPlayer) {
        try {
            val nowPlaying = mp.media().meta()?.get(Meta.NOW_PLAYING)
                ?: mp.media().meta()?.get(Meta.TITLE)
            if (!nowPlaying.isNullOrBlank()) {
                updateTrackTitle(nowPlaying, _currentStation.value?.name)
            }
        } catch (_: Exception) {
        }
    }

    private fun applyVlcVolume() {
        try {
            val volPct = if (_isMuted.value) 0 else (_volume.value * 100f).toInt().coerceIn(0, 100)
            vlcPlayer?.audio()?.setVolume(volPct)
        } catch (_: Exception) {
        }
    }

    private fun updateTrackTitle(raw: String, stationName: String?) {
        val cleaned = TrackMetadataCleaner.clean(
            rawTitle = raw,
            stationName = stationName
        ) ?: return
        if (_currentArtist.value != cleaned.artist || _currentTrackTitle.value != cleaned.title) {
            _currentArtist.value = cleaned.artist
            _currentTrackTitle.value = cleaned.title
        }
    }

    private fun fail(seq: Long, key: String) {
        if (sessionSeq.get() == seq) {
            _errorKey.value = key
            _playbackState.value = SharedPlaybackState.ERROR
        }
    }

    /**
     * Demuxes Shoutcast/Icecast inline metadata blocks interleaved every `metaInt` audio bytes.
     */
    private class IcyMetadataInputStream(
        input: InputStream,
        private val metaInterval: Int,
        private val onMetaTitle: (String) -> Unit
    ) : FilterInputStream(input) {

        private var bytesUntilMeta = metaInterval

        override fun read(): Int {
            if (bytesUntilMeta == 0) {
                readMetadataBlock()
                bytesUntilMeta = metaInterval
            }
            val b = `in`.read()
            if (b != -1) bytesUntilMeta--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (bytesUntilMeta == 0) {
                readMetadataBlock()
                bytesUntilMeta = metaInterval
            }
            val toRead = minOf(len, bytesUntilMeta)
            val count = `in`.read(b, off, toRead)
            if (count > 0) bytesUntilMeta -= count
            return count
        }

        private fun readMetadataBlock() {
            val lengthByte = `in`.read()
            if (lengthByte <= 0) return
            val metaLength = lengthByte * 16
            val metaBuf = ByteArray(metaLength)
            var totalRead = 0
            while (totalRead < metaLength) {
                val n = `in`.read(metaBuf, totalRead, metaLength - totalRead)
                if (n <= 0) break
                totalRead += n
            }
            val metaString = String(metaBuf, 0, totalRead, StandardCharsets.UTF_8).trimEnd('\u0000')
            if (metaString.contains("StreamTitle=", ignoreCase = true)) {
                onMetaTitle(metaString)
            }
        }
    }
}
