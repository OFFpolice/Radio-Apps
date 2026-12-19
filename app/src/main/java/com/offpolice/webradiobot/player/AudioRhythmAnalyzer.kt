package com.offpolice.webradiobot.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time PCM audio analyzer attached directly to ExoPlayer's TeeAudioProcessor.
 * Computes a 28-band logarithmic FFT spectrum, bass/mid/treble energy, RMS loudness,
 * and onset-based kick/beat events straight from the decoded audio stream.
 *
 * Requires NO RECORD_AUDIO / microphone permission and performs zero allocations
 * inside the audio hot path or UI snapshot read path.
 */
@OptIn(UnstableApi::class)
class AudioRhythmAnalyzer : TeeAudioProcessor.AudioBufferSink {

    companion object {
        const val BAND_COUNT = 28
        private const val FFT_SIZE = 512
        private const val HALF_FFT = FFT_SIZE / 2
        private const val HOP_SIZE = 256
        private const val TWO_PI = 2.0 * PI
        private const val MIN_HZ = 42f
        private const val MAX_HZ = 14_500f
        private const val LOG_COMP_SCALE = 5.5f
        private const val LOG_COMP_DIV = 1.8718022f // ln(1 + 5.5)
        private const val MIN_AGC_PEAK = 0.045f
        private const val BEAT_COOLDOWN_NANOS = 185_000_000L // ~324 BPM cap
        private const val STALE_AUDIO_NANOS = 420_000_000L
    }

    /**
     * Reusable snapshot container owned by each UI consumer to avoid per-frame allocations.
     */
    class RhythmSnapshot {
        var bass: Float = 0f
        var mid: Float = 0f
        var treble: Float = 0f
        var rms: Float = 0f
        var beatSeq: Long = 0L
        var beatStrength: Float = 0f
        var hasLiveAudio: Boolean = false
    }

    // Audio-thread format state
    private var sampleRateHz: Int = 44_100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var configuredBandSampleRate: Int = -1

    // Audio-thread ring buffer and FFT scratch arrays (pre-allocated once)
    private val pcmRing = FloatArray(FFT_SIZE)
    private var ringWritePos = 0
    private var samplesSinceHop = 0

    private val hannWindow = FloatArray(FFT_SIZE)
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val magnitudes = FloatArray(HALF_FFT)
    private val bitRev = IntArray(FFT_SIZE)
    private val twiddleCos = FloatArray(HALF_FFT)
    private val twiddleSin = FloatArray(HALF_FFT)

    private val bandCenterBin = FloatArray(BAND_COUNT)
    private val bandStartBin = IntArray(BAND_COUNT)
    private val bandEndBin = IntArray(BAND_COUNT)
    private val bandTilt = FloatArray(BAND_COUNT)

    private val rawBands = FloatArray(BAND_COUNT)
    private val audioSmoothBands = FloatArray(BAND_COUNT)

    // Adaptive gain & beat tracking state (audio thread only)
    private var agcPeak = 0.25f
    private var prevBass = 0f
    private var bassAvg = 0.08f
    private var onsetAvg = 0.04f
    private var lastBeatNanos = 0L

    // Thread-safe published snapshot (copied under tiny critical section, zero allocations)
    private val snapshotLock = Any()
    private val publishedBands = FloatArray(BAND_COUNT)
    private var publishedBass = 0f
    private var publishedMid = 0f
    private var publishedTreble = 0f
    private var publishedRms = 0f
    private var publishedBeatSeq = 0L
    private var publishedBeatStrength = 0f
    private var lastUpdateNanos = 0L

    init {
        val logN = 9 // 2^9 = 512
        for (i in 0 until FFT_SIZE) {
            hannWindow[i] = (0.5 * (1.0 - cos(TWO_PI * i / (FFT_SIZE - 1)))).toFloat()
            var rev = 0
            var x = i
            for (b in 0 until logN) {
                rev = (rev shl 1) or (x and 1)
                x = x ushr 1
            }
            bitRev[i] = rev
        }
        for (i in 0 until HALF_FFT) {
            val angle = -TWO_PI * i / FFT_SIZE
            twiddleCos[i] = cos(angle).toFloat()
            twiddleSin[i] = sin(angle).toFloat()
        }
        for (i in 0 until BAND_COUNT) {
            val norm = i.toFloat() / (BAND_COUNT - 1)
            // Compensate natural spectral tilt of music so highs stay lively
            bandTilt[i] = 0.68f + 3.2f * norm
        }
        configureBands(44_100)
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.sampleRateHz = if (sampleRateHz > 0) sampleRateHz else 44_100
        this.channelCount = if (channelCount > 0) channelCount else 2
        this.encoding = encoding
        if (this.sampleRateHz != configuredBandSampleRate) {
            configureBands(this.sampleRateHz)
        }
        ringWritePos = 0
        samplesSinceHop = 0
        pcmRing.fill(0f)
        // Decay smoothly instead of snapping hard on tiny buffer flushes
        for (i in 0 until BAND_COUNT) {
            audioSmoothBands[i] *= 0.5f
        }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        try {
            val ch = channelCount
            if (ch <= 0 || !buffer.hasRemaining()) return

            val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val enc = encoding
            val bytesPerSample = when (enc) {
                C.ENCODING_PCM_16BIT -> 2
                C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
                C.ENCODING_PCM_24BIT -> 3
                else -> return
            }
            val frameBytes = bytesPerSample * ch
            val frameCount = dup.remaining() / frameBytes
            if (frameCount <= 0) return

            val invChannels = 1f / ch
            for (f in 0 until frameCount) {
                var mono = 0f
                for (c in 0 until ch) {
                    val sample = when (enc) {
                        C.ENCODING_PCM_16BIT -> dup.short / 32_768f
                        C.ENCODING_PCM_FLOAT -> dup.float
                        C.ENCODING_PCM_32BIT -> dup.int / 2_147_483_648f
                        C.ENCODING_PCM_24BIT -> {
                            val b0 = dup.get().toInt() and 0xFF
                            val b1 = dup.get().toInt() and 0xFF
                            val b2 = dup.get().toInt()
                            val v = (b2 shl 16) or (b1 shl 8) or b0
                            v / 8_388_608f
                        }
                        else -> 0f
                    }
                    mono += sample
                }
                val clamped = (mono * invChannels).coerceIn(-1f, 1f)
                pcmRing[ringWritePos] = clamped
                ringWritePos = (ringWritePos + 1) and (FFT_SIZE - 1)
                samplesSinceHop++
                if (samplesSinceHop >= HOP_SIZE) {
                    samplesSinceHop = 0
                    processFrame()
                }
            }
        } catch (_: Throwable) {
            // Never disrupt audio playback from visualizer analysis
        }
    }

    /**
     * Clears published rhythm state when switching stations or releasing the player.
     */
    fun reset() {
        synchronized(snapshotLock) {
            publishedBands.fill(0f)
            publishedBass = 0f
            publishedMid = 0f
            publishedTreble = 0f
            publishedRms = 0f
            publishedBeatStrength = 0f
            lastUpdateNanos = 0L
        }
        ringWritePos = 0
        samplesSinceHop = 0
        agcPeak = 0.25f
        prevBass = 0f
        bassAvg = 0.08f
        onsetAvg = 0.04f
        lastBeatNanos = 0L
    }

    /**
     * Copies the latest analyzed spectrum and beat info into caller-owned buffers.
     * Returns true when fresh live PCM audio is flowing.
     */
    fun readInto(outBands: FloatArray, outSnapshot: RhythmSnapshot): Boolean {
        val now = System.nanoTime()
        synchronized(snapshotLock) {
            val age = now - lastUpdateNanos
            val live = lastUpdateNanos > 0L && age <= STALE_AUDIO_NANOS
            val copyCount = min(outBands.size, BAND_COUNT)
            if (live) {
                for (i in 0 until copyCount) {
                    outBands[i] = publishedBands[i]
                }
                outSnapshot.bass = publishedBass
                outSnapshot.mid = publishedMid
                outSnapshot.treble = publishedTreble
                outSnapshot.rms = publishedRms
                outSnapshot.beatSeq = publishedBeatSeq
                outSnapshot.beatStrength = publishedBeatStrength
                outSnapshot.hasLiveAudio = true
            } else {
                for (i in 0 until copyCount) {
                    outBands[i] = 0f
                }
                outSnapshot.bass = 0f
                outSnapshot.mid = 0f
                outSnapshot.treble = 0f
                outSnapshot.rms = 0f
                outSnapshot.beatSeq = publishedBeatSeq
                outSnapshot.beatStrength = 0f
                outSnapshot.hasLiveAudio = false
            }
            return live
        }
    }

    private fun configureBands(sr: Int) {
        configuredBandSampleRate = sr
        val binHz = sr.toFloat() / FFT_SIZE
        val maxHz = min(MAX_HZ, sr * 0.46f)
        val ratio = (maxHz / MIN_HZ).toDouble()

        for (i in 0 until BAND_COUNT) {
            val f0 = MIN_HZ * ratio.pow(i.toDouble() / BAND_COUNT).toFloat()
            val f1 = MIN_HZ * ratio.pow((i + 1).toDouble() / BAND_COUNT).toFloat()
            val fCenter = sqrt(f0 * f1)

            val b0 = (f0 / binHz).coerceIn(0.6f, (HALF_FFT - 2).toFloat())
            val b1 = (f1 / binHz).coerceIn(b0 + 0.01f, (HALF_FFT - 1).toFloat())
            val bc = (fCenter / binHz).coerceIn(0.75f, (HALF_FFT - 2).toFloat())

            bandStartBin[i] = b0.toInt().coerceIn(1, HALF_FFT - 2)
            bandEndBin[i] = b1.toInt().coerceIn(bandStartBin[i], HALF_FFT - 1)
            bandCenterBin[i] = bc
        }
    }

    private fun processFrame() {
        var rmsSum = 0f
        var readIdx = ringWritePos
        for (i in 0 until FFT_SIZE) {
            val s = pcmRing[readIdx]
            rmsSum += s * s
            val dst = bitRev[i]
            fftReal[dst] = s * hannWindow[i]
            fftImag[dst] = 0f
            readIdx = (readIdx + 1) and (FFT_SIZE - 1)
        }
        val rmsRaw = sqrt(rmsSum / FFT_SIZE)

        // Iterative Cooley-Tukey radix-2 FFT
        var size = 2
        while (size <= FFT_SIZE) {
            val half = size ushr 1
            val tableStep = FFT_SIZE / size
            var start = 0
            while (start < FFT_SIZE) {
                var tableIdx = 0
                for (j in 0 until half) {
                    val idx1 = start + j
                    val idx2 = idx1 + half
                    val wr = twiddleCos[tableIdx]
                    val wi = twiddleSin[tableIdx]
                    val tr = wr * fftReal[idx2] - wi * fftImag[idx2]
                    val ti = wr * fftImag[idx2] + wi * fftReal[idx2]
                    fftReal[idx2] = fftReal[idx1] - tr
                    fftImag[idx2] = fftImag[idx1] - ti
                    fftReal[idx1] += tr
                    fftImag[idx1] += ti
                    tableIdx += tableStep
                }
                start += size
            }
            size = size shl 1
        }

        // Compute normalized magnitude spectrum
        val invNorm = 2.0f / (FFT_SIZE * 0.5f)
        for (k in 0 until HALF_FFT) {
            val re = fftReal[k]
            val im = fftImag[k]
            magnitudes[k] = sqrt(re * re + im * im) * invNorm
        }

        // Aggregate into 28 log-spaced perceptual bands
        var framePeak = 0f
        for (i in 0 until BAND_COUNT) {
            val sIdx = bandStartBin[i]
            val eIdx = bandEndBin[i]
            val rawMag: Float
            if (eIdx <= sIdx) {
                val fc = bandCenterBin[i]
                val k0 = fc.toInt().coerceIn(1, HALF_FFT - 2)
                val frac = (fc - k0).coerceIn(0f, 1f)
                rawMag = magnitudes[k0] * (1f - frac) + magnitudes[k0 + 1] * frac
            } else {
                var sum = 0f
                var peak = 0f
                val count = eIdx - sIdx + 1
                for (k in sIdx..eIdx) {
                    val m = magnitudes[k]
                    sum += m
                    if (m > peak) peak = m
                }
                val avg = sum / count
                rawMag = avg * 0.62f + peak * 0.38f
            }

            val tilted = rawMag * bandTilt[i]
            rawBands[i] = tilted
            if (tilted > framePeak) framePeak = tilted
        }

        // Slow adaptive peak AGC so quiet & loud stations both visualize crisply
        if (framePeak > agcPeak) {
            agcPeak += (framePeak - agcPeak) * 0.35f
        } else {
            agcPeak = max(MIN_AGC_PEAK, agcPeak * 0.992f)
        }
        val invPeak = 1f / max(MIN_AGC_PEAK, agcPeak)

        for (i in 0 until BAND_COUNT) {
            val scaled = (rawBands[i] * invPeak).coerceIn(0f, 1.35f)
            val compressed = (ln(1f + scaled * LOG_COMP_SCALE) / LOG_COMP_DIV).coerceIn(0f, 1f)
            val prev = audioSmoothBands[i]
            val coeff = if (compressed > prev) 0.72f else 0.30f
            audioSmoothBands[i] = prev + (compressed - prev) * coeff
        }

        // Sub-band energies for macro animations
        var bassSum = 0f
        for (i in 0..4) bassSum += audioSmoothBands[i]
        val bass = (bassSum / 5f).coerceIn(0f, 1f)

        var midSum = 0f
        for (i in 5..16) midSum += audioSmoothBands[i]
        val mid = (midSum / 12f).coerceIn(0f, 1f)

        var trebleSum = 0f
        for (i in 17 until BAND_COUNT) trebleSum += audioSmoothBands[i]
        val treble = (trebleSum / (BAND_COUNT - 17)).coerceIn(0f, 1f)

        val rmsNorm = (rmsRaw * 3.2f).coerceIn(0f, 1f)

        // Real onset / kick-drum beat detection
        val now = System.nanoTime()
        val bassRise = max(0f, bass - prevBass)
        val bassExcess = max(0f, bass - bassAvg * 1.15f)
        val onset = bassRise * 1.65f + bassExcess * 1.25f

        val threshold = max(0.11f, onsetAvg * 1.65f)
        val isBeat = onset > threshold &&
            bass > 0.16f &&
            rmsNorm > 0.08f &&
            (now - lastBeatNanos) >= BEAT_COOLDOWN_NANOS

        prevBass = bass
        bassAvg += (bass - bassAvg) * 0.045f
        onsetAvg += (onset - onsetAvg) * 0.06f

        var beatStrengthOut = 0f
        if (isBeat) {
            lastBeatNanos = now
            beatStrengthOut = (onset / (threshold * 1.75f)).coerceIn(0.45f, 1.0f)
        }

        synchronized(snapshotLock) {
            for (i in 0 until BAND_COUNT) {
                publishedBands[i] = audioSmoothBands[i]
            }
            publishedBass = bass
            publishedMid = mid
            publishedTreble = treble
            publishedRms = rmsNorm
            if (isBeat) {
                publishedBeatSeq++
                publishedBeatStrength = beatStrengthOut
            }
            lastUpdateNanos = now
        }
    }
}
