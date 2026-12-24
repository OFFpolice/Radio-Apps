package com.offpolice.webradiobot.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin 512-sample Hann-windowed radix-2 FFT analyzer producing a 28-band
 * logarithmic spectrum, bass/mid/treble energy, RMS level, and onset beat detection.
 */
class AudioFftCore {

    companion object {
        const val BAND_COUNT = 28
        private const val FFT_SIZE = 512
        private const val HALF_FFT = FFT_SIZE / 2
        private const val HOP_SIZE = 256
        private const val TWO_PI = 2.0 * PI
        private const val MIN_HZ = 42f
        private const val MAX_HZ = 14_500f
        private const val LOG_COMP_SCALE = 5.5f
        private const val LOG_COMP_DIV = 1.8718022f
        private const val MIN_AGC_PEAK = 0.045f
        private const val BEAT_COOLDOWN_NANOS = 185_000_000L
        private const val STALE_AUDIO_NANOS = 450_000_000L
    }

    class RhythmSnapshot {
        var bass = 0f
        var mid = 0f
        var treble = 0f
        var rms = 0f
        var beatSeq = 0L
        var beatStrength = 0f
        var hasLiveAudio = false
    }

    private var sampleRateHz = 44_100
    private var channelCount = 2
    private var configuredBandSampleRate = -1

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

    private val bandStartBin = IntArray(BAND_COUNT)
    private val bandEndBin = IntArray(BAND_COUNT)
    private val bandTilt = FloatArray(BAND_COUNT)
    private val rawBands = FloatArray(BAND_COUNT)
    private val smoothBands = FloatArray(BAND_COUNT)

    private var agcPeak = 0.25f
    private var prevBass = 0f
    private var bassAvg = 0.08f
    private var onsetAvg = 0.04f
    private var lastBeatNanos = 0L

    private val snapshotLock = Any()
    private val publishedBands = FloatArray(BAND_COUNT)
    private var publishedBass = 0f
    private var publishedMid = 0f
    private var publishedTreble = 0f
    private var publishedRms = 0f
    private var publishedBeatSeq = 0L
    private var publishedBeatStrength = 0f
    private var lastPublishNanos = 0L

    init {
        for (i in 0 until FFT_SIZE) {
            hannWindow[i] = (0.5 * (1.0 - cos(TWO_PI * i / (FFT_SIZE - 1)))).toFloat()
            var x = i
            var rev = 0
            repeat(9) {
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
        configureBands(sampleRateHz)
    }

    fun configure(sampleRate: Int, channels: Int) {
        sampleRateHz = sampleRate.coerceAtLeast(8_000)
        channelCount = channels.coerceIn(1, 8)
        if (sampleRateHz != configuredBandSampleRate) {
            configureBands(sampleRateHz)
        }
    }

    fun reset() {
        pcmRing.fill(0f)
        ringWritePos = 0
        samplesSinceHop = 0
        smoothBands.fill(0f)
        agcPeak = 0.25f
        prevBass = 0f
        bassAvg = 0.08f
        onsetAvg = 0.04f
        synchronized(snapshotLock) {
            publishedBands.fill(0f)
            publishedBass = 0f
            publishedMid = 0f
            publishedTreble = 0f
            publishedRms = 0f
            publishedBeatStrength = 0f
            lastPublishNanos = 0L
        }
    }

    fun consumePcm16Le(buffer: ByteArray, byteCount: Int, nowNanos: Long = System.nanoTime()) {
        val frameSize = channelCount * 2
        if (frameSize <= 0 || byteCount < frameSize) return

        var offset = 0
        while (offset + frameSize <= byteCount) {
            var mono = 0f
            for (ch in 0 until channelCount) {
                val p = offset + ch * 2
                val lo = buffer[p].toInt() and 0xFF
                val hi = buffer[p + 1].toInt()
                mono += ((hi shl 8) or lo).toShort() / 32768f
            }
            mono /= channelCount

            pcmRing[ringWritePos] = mono
            ringWritePos = (ringWritePos + 1) and (FFT_SIZE - 1)
            samplesSinceHop++
            if (samplesSinceHop >= HOP_SIZE) {
                samplesSinceHop = 0
                analyzeFrame(nowNanos)
            }
            offset += frameSize
        }
    }

    fun readSnapshot(outBands: FloatArray, outSnap: RhythmSnapshot, nowNanos: Long = System.nanoTime()) {
        synchronized(snapshotLock) {
            val fresh = lastPublishNanos != 0L && (nowNanos - lastPublishNanos) <= STALE_AUDIO_NANOS
            if (fresh) {
                val count = min(outBands.size, BAND_COUNT)
                for (i in 0 until count) {
                    outBands[i] = publishedBands[i]
                }
                outSnap.bass = publishedBass
                outSnap.mid = publishedMid
                outSnap.treble = publishedTreble
                outSnap.rms = publishedRms
                outSnap.beatSeq = publishedBeatSeq
                outSnap.beatStrength = publishedBeatStrength
                outSnap.hasLiveAudio = true
            } else {
                for (i in outBands.indices) outBands[i] = 0f
                outSnap.bass = 0f
                outSnap.mid = 0f
                outSnap.treble = 0f
                outSnap.rms = 0f
                outSnap.beatStrength = 0f
                outSnap.hasLiveAudio = false
            }
        }
    }

    private fun configureBands(sr: Int) {
        configuredBandSampleRate = sr
        val nyquist = (sr * 0.5f).coerceAtLeast(MIN_HZ * 2f)
        val effectiveMax = min(MAX_HZ, nyquist * 0.96f)
        val logRatio = ln(effectiveMax / MIN_HZ)
        val hzPerBin = sr.toFloat() / FFT_SIZE

        for (b in 0 until BAND_COUNT) {
            val fLow = MIN_HZ * (effectiveMax / MIN_HZ).pow(b.toFloat() / BAND_COUNT)
            val fHigh = MIN_HZ * (effectiveMax / MIN_HZ).pow((b + 1).toFloat() / BAND_COUNT)
            val start = (fLow / hzPerBin).toInt().coerceIn(1, HALF_FFT - 2)
            val end = max(start, (fHigh / hzPerBin).toInt().coerceIn(start, HALF_FFT - 1))
            bandStartBin[b] = start
            bandEndBin[b] = end
            val t = b.toFloat() / (BAND_COUNT - 1).coerceAtLeast(1)
            bandTilt[b] = 0.85f + t * 1.15f
        }
        // Touch logRatio to suppress unused warning if refactored later
        if (logRatio <= 0f) return
    }

    private fun analyzeFrame(nowNanos: Long) {
        var sumSq = 0f
        for (i in 0 until FFT_SIZE) {
            val s = pcmRing[(ringWritePos + i) and (FFT_SIZE - 1)]
            sumSq += s * s
            val dst = bitRev[i]
            fftReal[dst] = s * hannWindow[i]
            fftImag[dst] = 0f
        }
        val rms = sqrt(sumSq / FFT_SIZE).coerceIn(0f, 1f)

        var size = 2
        while (size <= FFT_SIZE) {
            val halfSize = size ushr 1
            val step = FFT_SIZE / size
            var start = 0
            while (start < FFT_SIZE) {
                var k = 0
                var twIdx = 0
                while (k < halfSize) {
                    val i1 = start + k
                    val i2 = i1 + halfSize
                    val wr = twiddleCos[twIdx]
                    val wi = twiddleSin[twIdx]
                    val tr = wr * fftReal[i2] - wi * fftImag[i2]
                    val ti = wr * fftImag[i2] + wi * fftReal[i2]
                    fftReal[i2] = fftReal[i1] - tr
                    fftImag[i2] = fftImag[i1] - ti
                    fftReal[i1] += tr
                    fftImag[i1] += ti
                    k++
                    twIdx += step
                }
                start += size
            }
            size = size shl 1
        }

        val norm = 2f / FFT_SIZE
        for (i in 1 until HALF_FFT) {
            val r = fftReal[i]
            val im = fftImag[i]
            magnitudes[i] = sqrt(r * r + im * im) * norm
        }

        var framePeak = 0f
        for (b in 0 until BAND_COUNT) {
            val s = bandStartBin[b]
            val e = bandEndBin[b]
            var acc = 0f
            var peak = 0f
            val count = (e - s + 1).coerceAtLeast(1)
            for (bin in s..e) {
                val m = magnitudes[bin]
                acc += m
                if (m > peak) peak = m
            }
            val energy = (acc / count * 0.6f + peak * 0.4f) * bandTilt[b]
            rawBands[b] = energy
            if (energy > framePeak) framePeak = energy
        }

        agcPeak = if (framePeak > agcPeak) {
            agcPeak + (framePeak - agcPeak) * 0.32f
        } else {
            max(MIN_AGC_PEAK, agcPeak * 0.992f)
        }
        val invPeak = 1f / agcPeak

        var bass = 0f
        var mid = 0f
        var treble = 0f
        for (b in 0 until BAND_COUNT) {
            val normVal = (rawBands[b] * invPeak).coerceIn(0f, 1.5f)
            val logVal = (ln(1f + normVal * LOG_COMP_SCALE) / LOG_COMP_DIV).coerceIn(0f, 1f)
            val prev = smoothBands[b]
            smoothBands[b] = if (logVal > prev) {
                prev + (logVal - prev) * 0.65f
            } else {
                prev + (logVal - prev) * 0.24f
            }
            when {
                b < 7 -> bass += smoothBands[b]
                b < 18 -> mid += smoothBands[b]
                else -> treble += smoothBands[b]
            }
        }
        bass /= 7f
        mid /= 11f
        treble /= 10f

        val onset = max(0f, bass - prevBass)
        prevBass = bass
        bassAvg = bassAvg * 0.92f + bass * 0.08f
        onsetAvg = onsetAvg * 0.88f + onset * 0.12f

        var beatFired = false
        var beatStrength = 0f
        if (onset > 0.08f &&
            onset > onsetAvg * 1.9f &&
            bass > bassAvg * 1.12f &&
            (nowNanos - lastBeatNanos) > BEAT_COOLDOWN_NANOS
        ) {
            lastBeatNanos = nowNanos
            beatFired = true
            beatStrength = ((onset * 3.5f) + (bass - bassAvg)).coerceIn(0.35f, 1f)
        }

        synchronized(snapshotLock) {
            for (b in 0 until BAND_COUNT) {
                publishedBands[b] = smoothBands[b]
            }
            publishedBass = bass
            publishedMid = mid
            publishedTreble = treble
            publishedRms = (rms * 3.2f).coerceIn(0f, 1f)
            if (beatFired) {
                publishedBeatSeq++
                publishedBeatStrength = beatStrength
            } else {
                publishedBeatStrength *= 0.88f
            }
            lastPublishNanos = nowNanos
        }
    }
}
