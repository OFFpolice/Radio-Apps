package com.offpolice.webradiobot.player

import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.metadata.icy.IcyInfo
import java.util.ArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PlaybackState {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    ERROR
}

@OptIn(UnstableApi::class)
class RadioPlayerManager private constructor(private val context: Context) {

    private val appContext = context.applicationContext
    private var exoPlayer: ExoPlayer? = null
    val equalizerProcessor = TwelveBandEqualizerProcessor()
    val audioAnalyzer = AudioRhythmAnalyzer()

    companion object {
        @Volatile
        private var instance: RadioPlayerManager? = null

        fun getInstance(context: Context): RadioPlayerManager {
            return instance ?: synchronized(this) {
                instance ?: RadioPlayerManager(context.applicationContext).also {
                    instance = it
                }
            }
        }

        @JvmStatic
        var sharedPlayer: ExoPlayer? = null
    }

    private val _playbackState = MutableStateFlow(PlaybackState.IDLE)
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _currentUrl = MutableStateFlow<String?>(null)
    val currentUrl: StateFlow<String?> = _currentUrl.asStateFlow()

    private val _currentName = MutableStateFlow<String?>(null)
    val currentName: StateFlow<String?> = _currentName.asStateFlow()

    private val _currentFavicon = MutableStateFlow<String?>(null)
    val currentFavicon: StateFlow<String?> = _currentFavicon.asStateFlow()

    private val _currentArtist = MutableStateFlow<String?>(null)
    val currentArtist: StateFlow<String?> = _currentArtist.asStateFlow()

    private val _currentTrackTitle = MutableStateFlow<String?>(null)
    val currentTrackTitle: StateFlow<String?> = _currentTrackTitle.asStateFlow()

    // Navigation callbacks for next/previous station
    var onNextStation: (() -> Unit)? = null
    var onPreviousStation: (() -> Unit)? = null

    fun playNextStation() {
        onNextStation?.invoke()
    }

    fun playPreviousStation() {
        onPreviousStation?.invoke()
    }

    // Flag to track explicit manual pause from user
    private var isManuallyPaused = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var codecRecoveryAttempts = 0
    private var pendingRecoveryRunnable: Runnable? = null

    private fun cancelPendingRecovery() {
        pendingRecoveryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRecoveryRunnable = null
    }

    fun initStationWithoutPlayback(url: String, name: String, favicon: String?) {
        if (_currentUrl.value == null) {
            _currentUrl.value = url
            _currentName.value = name
            _currentFavicon.value = favicon
            _currentArtist.value = null
            _currentTrackTitle.value = null
            _playbackState.value = PlaybackState.PAUSED
            isManuallyPaused = true
        }
    }

    fun getOrInitPlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        // Mobile network friendly buffering limits
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                5_000,  // minBufferMs
                20_000, // maxBufferMs
                1_000,  // bufferForPlaybackMs
                2_500   // bufferForPlaybackAfterRebufferMs
            )
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("WebRadioBot/1.0 (Android)")
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))

        val mediaSourceFactory = DefaultMediaSourceFactory(appContext)
            .setDataSourceFactory(httpDataSourceFactory)

        // Prefer modern Codec2 (c2.android.*) software decoders over deprecated OMX.google.* codecs
        // to avoid resource manager reclamation and CCodec instability on newer Android versions.
        val safeCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val decoders = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            decoders.sortedWith(
                compareByDescending<androidx.media3.exoplayer.mediacodec.MediaCodecInfo> { it.name.startsWith("c2.android.") }
                    .thenByDescending { it.softwareOnly }
                    .thenByDescending { it.name.startsWith("OMX.google.") }
            )
        }

        // Audio-only renderer factory skips video renderers to avoid emulator Codec2 errors
        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                // Audio-only radio streaming: skip video renderers
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(equalizerProcessor, TeeAudioProcessor(audioAnalyzer)))
                    .build()
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            setEnableDecoderFallback(true)
            setMediaCodecSelector(safeCodecSelector)
            forceDisableMediaCodecAsynchronousQueueing()
        }

        val player = ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                playWhenReady = true
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        when (state) {
                            Player.STATE_BUFFERING -> {
                                if (!isManuallyPaused) {
                                    _playbackState.value = PlaybackState.BUFFERING
                                }
                            }
                            Player.STATE_READY -> {
                                codecRecoveryAttempts = 0
                                if (playWhenReady) {
                                    _playbackState.value = PlaybackState.PLAYING
                                } else {
                                    _playbackState.value = PlaybackState.PAUSED
                                }
                            }
                            Player.STATE_ENDED -> {
                                _playbackState.value = PlaybackState.IDLE
                            }
                            Player.STATE_IDLE -> {
                                if (!isManuallyPaused) {
                                    _playbackState.value = PlaybackState.IDLE
                                }
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val isCodecReclaimed = error.errorCode == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED ||
                            error.cause?.let { cause ->
                                cause is MediaCodec.CodecException &&
                                    (cause.message?.contains("resource manager", ignoreCase = true) == true ||
                                        cause.isRecoverable)
                            } == true ||
                            error.message?.contains("resource manager", ignoreCase = true) == true

                        val activeUrl = _currentUrl.value
                        if (isCodecReclaimed && !isManuallyPaused && activeUrl != null && codecRecoveryAttempts < 1) {
                            codecRecoveryAttempts++
                            Log.w("RadioPlayerManager", "MediaCodec released by resource manager; recovering stream")
                            _playbackState.value = PlaybackState.BUFFERING
                            cancelPendingRecovery()
                            val recovery = Runnable {
                                pendingRecoveryRunnable = null
                                if (!isManuallyPaused && _currentUrl.value == activeUrl) {
                                    try {
                                        exoPlayer?.apply {
                                            stop()
                                            prepare()
                                            playWhenReady = true
                                        }
                                    } catch (e: Exception) {
                                        Log.e("RadioPlayerManager", "Codec recovery failed", e)
                                        _playbackState.value = PlaybackState.ERROR
                                    }
                                }
                            }
                            pendingRecoveryRunnable = recovery
                            mainHandler.postDelayed(recovery, 350L)
                            return
                        }

                        Log.e("RadioPlayerManager", "Playback error: ${error.errorCodeName}", error)
                        _playbackState.value = PlaybackState.ERROR
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (!playWhenReady) {
                            isManuallyPaused = true
                            _playbackState.value = PlaybackState.PAUSED
                        } else {
                            isManuallyPaused = false
                            if (exoPlayer?.playbackState == Player.STATE_READY) {
                                _playbackState.value = PlaybackState.PLAYING
                            } else {
                                _playbackState.value = PlaybackState.BUFFERING
                            }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) {
                            codecRecoveryAttempts = 0
                            isManuallyPaused = false
                            _playbackState.value = PlaybackState.PLAYING
                        } else if (_playbackState.value == PlaybackState.PLAYING) {
                            _playbackState.value = PlaybackState.PAUSED
                        }
                    }

                    override fun onMetadata(metadata: Metadata) {
                        for (i in 0 until metadata.length()) {
                            val entry = metadata.get(i)
                            if (entry is IcyInfo) {
                                entry.title?.let { parseAndSetTrackInfo(it) }
                            }
                        }
                    }

                    override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                        updateMetadataFromExo(mediaMetadata)
                    }
                })
            }

        exoPlayer = player
        sharedPlayer = player
        return player
    }

    private fun parseAndSetTrackInfo(rawTitle: String, explicitArtist: String? = null) {
        val stationName = _currentName.value
        val cleaned = TrackMetadataCleaner.clean(
            rawTitle = rawTitle,
            explicitArtist = explicitArtist,
            stationName = stationName
        ) ?: return

        if (_currentArtist.value == cleaned.artist && _currentTrackTitle.value == cleaned.title) {
            return
        }

        _currentArtist.value = cleaned.artist
        _currentTrackTitle.value = cleaned.title

        updateSessionMetadata(cleaned.artist, cleaned.title)
    }

    private fun updateMetadataFromExo(mediaMetadata: MediaMetadata) {
        val title = mediaMetadata.title?.toString()
            ?: mediaMetadata.displayTitle?.toString()
        val artist = mediaMetadata.artist?.toString()
            ?: mediaMetadata.albumArtist?.toString()
        val validArtist = artist?.takeIf { it.isNotBlank() && it != "Web Radio" }

        if (!title.isNullOrBlank()) {
            parseAndSetTrackInfo(title, validArtist)
        } else if (validArtist != null) {
            val cleaned = TrackMetadataCleaner.clean(
                rawTitle = validArtist,
                stationName = _currentName.value
            )
            if (cleaned != null && _currentArtist.value != cleaned.title) {
                _currentArtist.value = cleaned.artist ?: cleaned.title
            }
        }
    }

    private fun updateSessionMetadata(artist: String?, trackTitle: String?) {
        val stationName = _currentName.value ?: "Web Radio"
        val favicon = _currentFavicon.value
        val displayTitle = if (!trackTitle.isNullOrBlank()) trackTitle else stationName
        val displayArtist = if (!trackTitle.isNullOrBlank()) {
            if (!artist.isNullOrBlank()) artist else stationName
        } else {
            artist ?: "Web Radio"
        }

        val updatedMetadata = MediaMetadata.Builder()
            .setTitle(displayTitle)
            .setDisplayTitle(displayTitle)
            .setArtist(displayArtist)
            .apply {
                if (!favicon.isNullOrBlank()) {
                    setArtworkUri(Uri.parse(favicon))
                }
            }
            .build()

        exoPlayer?.playlistMetadata = updatedMetadata
    }

    fun startPlaybackService() {
        try {
            val serviceIntent = Intent(context, RadioPlaybackService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun play(url: String, name: String, favicon: String?) {
        _currentUrl.value = url
        _currentName.value = name
        _currentFavicon.value = favicon
        _currentArtist.value = null
        _currentTrackTitle.value = null
        _playbackState.value = PlaybackState.BUFFERING
        isManuallyPaused = false
        codecRecoveryAttempts = 0
        cancelPendingRecovery()
        audioAnalyzer.reset()

        try {
            val player = getOrInitPlayer()
            startPlaybackService()

            val metadata = MediaMetadata.Builder()
                .setTitle(name)
                .setDisplayTitle(name)
                .setArtist("Web Radio")
                .apply {
                    if (!favicon.isNullOrBlank()) {
                        setArtworkUri(Uri.parse(favicon))
                    }
                }
                .build()

            val mediaItem = MediaItem.Builder()
                .setUri(url)
                .setMediaMetadata(metadata)
                .build()

            player.apply {
                stop()
                setMediaItem(mediaItem)
                playlistMetadata = metadata
                prepare()
                playWhenReady = true
            }
        } catch (e: Exception) {
            Log.e("RadioPlayerManager", "Failed to start playback", e)
            _playbackState.value = PlaybackState.ERROR
        }
    }

    fun pause() {
        isManuallyPaused = true
        cancelPendingRecovery()
        _playbackState.value = PlaybackState.PAUSED
        try {
            exoPlayer?.apply {
                playWhenReady = false
                // Release live stream MediaCodec & socket while paused so the OS resource manager
                // does not forcibly reclaim an idle decoder.
                stop()
            }
        } catch (e: Exception) {
            Log.e("RadioPlayerManager", "Failed to pause playback", e)
        }
    }

    fun resume() {
        val url = _currentUrl.value
        if (url == null) {
            _playbackState.value = PlaybackState.IDLE
            return
        }
        isManuallyPaused = false
        try {
            val player = getOrInitPlayer()
            startPlaybackService()

            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED || player.mediaItemCount == 0) {
                play(url, _currentName.value ?: "Station", _currentFavicon.value)
            } else {
                player.playWhenReady = true
                player.prepare()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            _playbackState.value = PlaybackState.ERROR
        }
    }

    fun togglePlay() {
        val current = _playbackState.value
        if (current == PlaybackState.PLAYING || current == PlaybackState.BUFFERING) {
            pause()
        } else {
            resume()
        }
    }

    fun onServiceDestroyed() {
        release()
    }

    fun release() {
        cancelPendingRecovery()
        try {
            exoPlayer?.release()
        } catch (e: Exception) {
            Log.e("RadioPlayerManager", "Failed to release player", e)
        } finally {
            audioAnalyzer.reset()
            exoPlayer = null
            sharedPlayer = null
            _playbackState.value = PlaybackState.IDLE
        }
    }
}
