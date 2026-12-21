package com.offpolice.webradiobot.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

const val EQUALIZER_BAND_COUNT = 12
const val EQUALIZER_MIN_DB = -12f
const val EQUALIZER_MAX_DB = 12f

val EQUALIZER_BAND_FREQUENCIES_HZ = floatArrayOf(
    32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 6000f, 8000f, 12000f, 16000f
)

val EQUALIZER_BAND_LABELS = listOf(
    "32", "64", "125", "250", "500", "1k", "2k", "4k", "6k", "8k", "12k", "16k"
)

enum class EqualizerPreset(
    val labelKey: String,
    val gainsDb: FloatArray
) {
    FLAT(
        "eq_preset_flat",
        floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    ),
    BASS_BOOST(
        "eq_preset_bass",
        floatArrayOf(8f, 7f, 5f, 3f, 1f, 0f, 0f, 0f, 0f, 1f, 2f, 2f)
    ),
    VOCAL(
        "eq_preset_vocal",
        floatArrayOf(-2f, -2f, -1f, 1f, 4f, 5f, 5f, 4f, 2f, 0f, -1f, -2f)
    ),
    ROCK(
        "eq_preset_rock",
        floatArrayOf(5f, 4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 5f, 5f, 4f)
    ),
    POP(
        "eq_preset_pop",
        floatArrayOf(-1f, 2f, 4f, 5f, 4f, 1f, 0f, 1f, 2f, 3f, 4f, 3f)
    ),
    ELECTRONIC(
        "eq_preset_electronic",
        floatArrayOf(7f, 6f, 4f, 1f, -1f, 0f, 2f, 3f, 5f, 6f, 6f, 5f)
    ),
    JAZZ(
        "eq_preset_jazz",
        floatArrayOf(4f, 3f, 2f, 2f, -1f, -1f, 0f, 2f, 3f, 4f, 4f, 3f)
    ),
    CLASSICAL(
        "eq_preset_classical",
        floatArrayOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 1f, 2f, 3f, 4f, 5f)
    ),
    DEEP_BASS(
        "eq_preset_deep_bass",
        floatArrayOf(10f, 8f, 5f, 2f, 0f, -1f, -1f, 0f, 1f, 2f, 2f, 1f)
    ),
    TREBLE_BOOST(
        "eq_preset_treble",
        floatArrayOf(-1f, -1f, 0f, 0f, 0f, 1f, 2f, 4f, 6f, 7f, 8f, 7f)
    ),
    HIP_HOP(
        "eq_preset_hip_hop",
        floatArrayOf(7f, 6f, 4f, 2f, -1f, -1f, 0f, 2f, 3f, 4f, 4f, 3f)
    ),
    DANCE(
        "eq_preset_dance",
        floatArrayOf(6f, 7f, 5f, 2f, -1f, 0f, 2f, 4f, 5f, 5f, 4f, 3f)
    ),
    LOUNGE(
        "eq_preset_lounge",
        floatArrayOf(3f, 2f, 1f, 0f, -1f, -1f, 0f, 1f, 2f, 3f, 2f, 1f)
    ),
    ACOUSTIC(
        "eq_preset_acoustic",
        floatArrayOf(2f, 2f, 2f, 1f, 2f, 3f, 2f, 3f, 3f, 2f, 1f, 0f)
    ),
    METAL(
        "eq_preset_metal",
        floatArrayOf(6f, 5f, 3f, 0f, -2f, -2f, 1f, 3f, 5f, 6f, 5f, 4f)
    ),
    RNB(
        "eq_preset_rnb",
        floatArrayOf(6f, 5f, 3f, 1f, -1f, 1f, 2f, 2f, 3f, 4f, 3f, 2f)
    ),
    PODCAST(
        "eq_preset_podcast",
        floatArrayOf(-6f, -5f, -3f, 0f, 3f, 5f, 5f, 4f, 2f, 0f, -2f, -4f)
    ),
    CAR(
        "eq_preset_car",
        floatArrayOf(5f, 4f, 2f, 0f, -2f, -1f, 1f, 2f, 4f, 5f, 4f, 3f)
    ),
    HEADPHONES(
        "eq_preset_headphones",
        floatArrayOf(3f, 3f, 2f, 0f, 0f, 1f, 2f, 3f, 3f, 4f, 3f, 2f)
    ),
    NIGHT(
        "eq_preset_night",
        floatArrayOf(-4f, -3f, -1f, 1f, 2f, 3f, 3f, 2f, 1f, 0f, -2f, -3f)
    ),
    CUSTOM(
        "eq_preset_custom",
        floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    )
}

/**
 * True real-time 12-band peaking biquad equalizer operating directly on ExoPlayer's
 * decoded PCM audio stream. Works identically across all Android devices and emulators
 * without hardware 5-band limitations or microphone permissions.
 */
@OptIn(UnstableApi::class)
class TwelveBandEqualizerProcessor : BaseAudioProcessor() {

    private val paramLock = Any()

    @Volatile
    private var eqEnabled: Boolean = false

    @Volatile
    private var coeffDirty: Boolean = true

    private val targetGainsDb = FloatArray(EQUALIZER_BAND_COUNT)

    // Audio-thread smoothed parameters & coefficients (zero allocations in queueInput)
    private var sampleRateHz: Int = 44_100
    private var channelCount: Int = 2
    private var encoding: Int = C.ENCODING_PCM_16BIT

    private val currentGainsDb = FloatArray(EQUALIZER_BAND_COUNT)
    private val b0 = FloatArray(EQUALIZER_BAND_COUNT)
    private val b1 = FloatArray(EQUALIZER_BAND_COUNT)
    private val b2 = FloatArray(EQUALIZER_BAND_COUNT)
    private val a1 = FloatArray(EQUALIZER_BAND_COUNT)
    private val a2 = FloatArray(EQUALIZER_BAND_COUNT)
    private val bandActive = BooleanArray(EQUALIZER_BAND_COUNT)
    private var preampLinear = 1f
    private var targetPreampLinear = 1f

    // Biquad delay lines indexed by [band * channelCount + channel]
    private var x1 = FloatArray(EQUALIZER_BAND_COUNT * 2)
    private var x2 = FloatArray(EQUALIZER_BAND_COUNT * 2)
    private var y1 = FloatArray(EQUALIZER_BAND_COUNT * 2)
    private var y2 = FloatArray(EQUALIZER_BAND_COUNT * 2)

    init {
        for (i in 0 until EQUALIZER_BAND_COUNT) {
            b0[i] = 1f
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(paramLock) {
            eqEnabled = enabled
            coeffDirty = true
        }
    }

    fun setBandGainDb(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EQUALIZER_BAND_COUNT) return
        val clamped = gainDb.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB)
        synchronized(paramLock) {
            targetGainsDb[bandIndex] = clamped
            coeffDirty = true
        }
    }

    fun setAllGainsDb(gains: FloatArray) {
        synchronized(paramLock) {
            val count = minOf(gains.size, EQUALIZER_BAND_COUNT)
            for (i in 0 until count) {
                targetGainsDb[i] = gains[i].coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB)
            }
            coeffDirty = true
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        sampleRateHz = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        val stateSize = EQUALIZER_BAND_COUNT * channelCount
        if (x1.size != stateSize) {
            x1 = FloatArray(stateSize)
            x2 = FloatArray(stateSize)
            y1 = FloatArray(stateSize)
            y2 = FloatArray(stateSize)
        } else {
            clearDelayLines()
        }

        coeffDirty = true
        recomputeCoefficientsIfNeeded()
        return inputAudioFormat
    }

    override fun onFlush() {
        clearDelayLines()
        coeffDirty = true
    }

    override fun onReset() {
        clearDelayLines()
        currentGainsDb.fill(0f)
        preampLinear = 1f
        coeffDirty = true
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        recomputeCoefficientsIfNeeded()

        val active = eqEnabled
        var anyBandActive = false
        if (active) {
            for (b in 0 until EQUALIZER_BAND_COUNT) {
                if (bandActive[b]) {
                    anyBandActive = true
                    break
                }
            }
        }

        // Fast bypass copy when EQ is disabled or completely flat
        if (!active && abs(preampLinear - 1f) < 0.002f) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }
        if (active && !anyBandActive && abs(preampLinear - 1f) < 0.002f) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val dup = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val chCount = channelCount
        val smoothGain = preampLinear + (targetPreampLinear - preampLinear) * 0.15f
        preampLinear = smoothGain

        try {
            if (encoding == C.ENCODING_PCM_16BIT) {
                val sampleCount = remaining / 2
                val frameCount = sampleCount / chCount
                var pos = 0
                for (f in 0 until frameCount) {
                    for (ch in 0 until chCount) {
                        var s = (dup.getShort(pos) / 32_768f) * smoothGain
                        s = processSample(s, ch, chCount)
                        val outShort = (softLimit(s) * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort()
                        outputBuffer.putShort(outShort)
                        pos += 2
                    }
                }
                // Copy any trailing leftover byte if present
                while (pos < remaining) {
                    outputBuffer.put(dup.get(pos))
                    pos++
                }
            } else if (encoding == C.ENCODING_PCM_FLOAT) {
                val sampleCount = remaining / 4
                val frameCount = sampleCount / chCount
                var pos = 0
                for (f in 0 until frameCount) {
                    for (ch in 0 until chCount) {
                        var s = dup.getFloat(pos) * smoothGain
                        s = processSample(s, ch, chCount)
                        outputBuffer.putFloat(softLimit(s))
                        pos += 4
                    }
                }
                while (pos < remaining) {
                    outputBuffer.put(dup.get(pos))
                    pos++
                }
            } else {
                outputBuffer.put(inputBuffer)
                outputBuffer.flip()
                return
            }
            inputBuffer.position(inputBuffer.limit())
        } catch (_: Throwable) {
            outputBuffer.clear()
            outputBuffer.put(inputBuffer)
        }

        outputBuffer.flip()
    }

    private fun processSample(input: Float, ch: Int, chCount: Int): Float {
        var s = input
        for (band in 0 until EQUALIZER_BAND_COUNT) {
            if (!bandActive[band]) continue
            val stateIdx = band * chCount + ch
            val curX1 = x1[stateIdx]
            val curX2 = x2[stateIdx]
            val curY1 = y1[stateIdx]
            val curY2 = y2[stateIdx]

            val y = b0[band] * s + b1[band] * curX1 + b2[band] * curX2 -
                a1[band] * curY1 - a2[band] * curY2

            x2[stateIdx] = curX1
            x1[stateIdx] = s
            y2[stateIdx] = curY1
            y1[stateIdx] = y
            s = y
        }
        return s
    }

    /**
     * Gentle soft-knee saturation prevents harsh digital clipping when multiple bands are boosted.
     */
    private fun softLimit(x: Float): Float {
        val threshold = 0.86f
        val ax = abs(x)
        if (ax <= threshold) return x
        val excess = ax - threshold
        val range = 1f - threshold
        val compressed = threshold + range * (excess / (excess + range))
        return if (x >= 0f) compressed else -compressed
    }

    private fun recomputeCoefficientsIfNeeded() {
        val enabledSnap: Boolean
        val needsWork: Boolean
        synchronized(paramLock) {
            enabledSnap = eqEnabled
            needsWork = coeffDirty
        }
        if (!needsWork) return

        val sr = sampleRateHz.toDouble()
        val nyquistLimit = sr * 0.44
        var stillTransitioning = false
        var maxPositiveGain = 0f

        for (i in 0 until EQUALIZER_BAND_COUNT) {
            val targetDb = if (enabledSnap) {
                synchronized(paramLock) { targetGainsDb[i] }
            } else {
                0f
            }
            val diff = targetDb - currentGainsDb[i]
            val nextDb = if (abs(diff) < 0.08f) {
                targetDb
            } else {
                stillTransitioning = true
                currentGainsDb[i] + diff * 0.42f
            }
            currentGainsDb[i] = nextDb

            if (nextDb > maxPositiveGain) {
                maxPositiveGain = nextDb
            }

            val freq = EQUALIZER_BAND_FREQUENCIES_HZ[i].toDouble()
            if (abs(nextDb) < 0.05f || freq >= nyquistLimit) {
                bandActive[i] = false
                b0[i] = 1f
                b1[i] = 0f
                b2[i] = 0f
                a1[i] = 0f
                a2[i] = 0f
            } else {
                bandActive[i] = true
                // RBJ Audio EQ Cookbook peaking EQ filter
                val q = if (i == 0 || i == EQUALIZER_BAND_COUNT - 1) 1.05 else 1.414
                val a = 10.0.pow(nextDb / 40.0)
                val omega = 2.0 * PI * freq / sr
                val sinW = sin(omega)
                val cosW = cos(omega)
                val alpha = sinW / (2.0 * q)

                val rawB0 = 1.0 + alpha * a
                val rawB1 = -2.0 * cosW
                val rawB2 = 1.0 - alpha * a
                val rawA0 = 1.0 + alpha / a
                val rawA1 = -2.0 * cosW
                val rawA2 = 1.0 - alpha / a

                val invA0 = 1.0 / rawA0
                b0[i] = (rawB0 * invA0).toFloat()
                b1[i] = (rawB1 * invA0).toFloat()
                b2[i] = (rawB2 * invA0).toFloat()
                a1[i] = (rawA1 * invA0).toFloat()
                a2[i] = (rawA2 * invA0).toFloat()
            }
        }

        // Gentle automatic headroom attenuation proportional to max boost to avoid clipping
        val attenuationDb = -maxPositiveGain * 0.42f
        targetPreampLinear = 10.0.pow(attenuationDb / 20.0).toFloat()
        if (!stillTransitioning) {
            synchronized(paramLock) {
                coeffDirty = false
            }
        }
    }

    private fun clearDelayLines() {
        x1.fill(0f)
        x2.fill(0f)
        y1.fill(0f)
        y2.fill(0f)
    }
}
