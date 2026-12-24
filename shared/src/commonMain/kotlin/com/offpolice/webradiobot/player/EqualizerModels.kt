package com.offpolice.webradiobot.player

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
 * Pure-Kotlin 12-band peaking biquad equalizer operating on interleaved normalized
 * floating-point PCM samples (range -1..1). Shared between Desktop and future KMP targets.
 */
class TwelveBandBiquadFilter {

    private val paramLock = Any()

    @Volatile
    private var eqEnabled = false

    @Volatile
    private var coeffDirty = true

    private val targetGainsDb = FloatArray(EQUALIZER_BAND_COUNT)
    private val currentGainsDb = FloatArray(EQUALIZER_BAND_COUNT)

    private var sampleRateHz = 44_100
    private var channelCount = 2

    private val b0 = FloatArray(EQUALIZER_BAND_COUNT) { 1f }
    private val b1 = FloatArray(EQUALIZER_BAND_COUNT)
    private val b2 = FloatArray(EQUALIZER_BAND_COUNT)
    private val a1 = FloatArray(EQUALIZER_BAND_COUNT)
    private val a2 = FloatArray(EQUALIZER_BAND_COUNT)
    private val bandActive = BooleanArray(EQUALIZER_BAND_COUNT)

    private var preampLinear = 1f
    private var targetPreampLinear = 1f

    private var x1 = FloatArray(EQUALIZER_BAND_COUNT * 2)
    private var x2 = FloatArray(EQUALIZER_BAND_COUNT * 2)
    private var y1 = FloatArray(EQUALIZER_BAND_COUNT * 2)
    private var y2 = FloatArray(EQUALIZER_BAND_COUNT * 2)

    fun configure(sampleRate: Int, channels: Int) {
        sampleRateHz = sampleRate.coerceAtLeast(8_000)
        channelCount = channels.coerceIn(1, 8)
        val stateSize = EQUALIZER_BAND_COUNT * channelCount
        if (x1.size != stateSize) {
            x1 = FloatArray(stateSize)
            x2 = FloatArray(stateSize)
            y1 = FloatArray(stateSize)
            y2 = FloatArray(stateSize)
        } else {
            resetState()
        }
        coeffDirty = true
    }

    fun setEnabled(enabled: Boolean) {
        eqEnabled = enabled
        coeffDirty = true
    }

    fun setGains(gainsDb: FloatArray) {
        synchronized(paramLock) {
            for (i in 0 until EQUALIZER_BAND_COUNT) {
                val g = if (i < gainsDb.size) gainsDb[i] else 0f
                targetGainsDb[i] = g.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB)
            }
            coeffDirty = true
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EQUALIZER_BAND_COUNT) return
        synchronized(paramLock) {
            targetGainsDb[bandIndex] = gainDb.coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB)
            coeffDirty = true
        }
    }

    fun resetState() {
        x1.fill(0f)
        x2.fill(0f)
        y1.fill(0f)
        y2.fill(0f)
    }

    /**
     * Processes interleaved 16-bit signed little-endian PCM in place with software volume.
     */
    fun processPcm16Le(buffer: ByteArray, byteCount: Int, volume: Float) {
        val sampleCount = byteCount / 2
        if (sampleCount <= 0) return

        val enabled = eqEnabled
        val clampedVol = volume.coerceIn(0f, 1f)
        if (!enabled && abs(clampedVol - 1f) < 0.001f) return

        if (coeffDirty || enabled) {
            refreshCoefficients(enabled)
        }

        val chCount = channelCount
        val anyActive = hasActiveBand()
        var idx = 0
        var ch = 0
        while (idx + 1 < byteCount) {
            val lo = buffer[idx].toInt() and 0xFF
            val hi = buffer[idx + 1].toInt()
            val rawSample = ((hi shl 8) or lo).toShort()
            var sample = rawSample / 32768f

            if (anyActive) {
                sample *= preampLinear
                for (band in 0 until EQUALIZER_BAND_COUNT) {
                    if (!bandActive[band]) continue
                    val stateIdx = band * chCount + ch
                    val out = b0[band] * sample + b1[band] * x1[stateIdx] + b2[band] * x2[stateIdx] -
                        a1[band] * y1[stateIdx] - a2[band] * y2[stateIdx]
                    x2[stateIdx] = x1[stateIdx]
                    x1[stateIdx] = sample
                    y2[stateIdx] = y1[stateIdx]
                    y1[stateIdx] = out
                    sample = out
                }
            }

            sample *= clampedVol
            // Soft-knee limiter to prevent digital clipping on strong bass boosts
            val limited = when {
                sample > 0.92f -> 0.92f + (sample - 0.92f) / (1f + abs(sample - 0.92f) * 8f) * 0.08f
                sample < -0.92f -> -0.92f + (sample + 0.92f) / (1f + abs(sample + 0.92f) * 8f) * 0.08f
                else -> sample
            }.coerceIn(-1f, 1f)

            val pcm = (limited * 32767f).toInt().toShort().toInt()
            buffer[idx] = (pcm and 0xFF).toByte()
            buffer[idx + 1] = ((pcm ushr 8) and 0xFF).toByte()

            idx += 2
            ch++
            if (ch >= chCount) ch = 0
        }
    }

    private fun hasActiveBand(): Boolean {
        for (i in 0 until EQUALIZER_BAND_COUNT) {
            if (bandActive[i]) return true
        }
        return false
    }

    private fun refreshCoefficients(enabled: Boolean) {
        val sr = sampleRateHz.toDouble()
        val q = 1.41
        var maxBoostDb = 0f
        var stillSmoothing = false

        synchronized(paramLock) {
            for (i in 0 until EQUALIZER_BAND_COUNT) {
                val target = if (enabled) targetGainsDb[i] else 0f
                val current = currentGainsDb[i]
                val next = if (abs(target - current) < 0.08f) {
                    target
                } else {
                    stillSmoothing = true
                    current + (target - current) * 0.35f
                }
                currentGainsDb[i] = next
                if (next > maxBoostDb) maxBoostDb = next

                if (abs(next) < 0.05f) {
                    bandActive[i] = false
                    b0[i] = 1f
                    b1[i] = 0f
                    b2[i] = 0f
                    a1[i] = 0f
                    a2[i] = 0f
                } else {
                    val freq = EQUALIZER_BAND_FREQUENCIES_HZ[i].toDouble().coerceAtMost(sr * 0.45)
                    val a = 10.0.pow(next / 40.0)
                    val w0 = 2.0 * PI * freq / sr
                    val cosW0 = cos(w0)
                    val alpha = sin(w0) / (2.0 * q)

                    val norm = 1.0 + alpha / a
                    b0[i] = ((1.0 + alpha * a) / norm).toFloat()
                    b1[i] = ((-2.0 * cosW0) / norm).toFloat()
                    b2[i] = ((1.0 - alpha * a) / norm).toFloat()
                    a1[i] = ((-2.0 * cosW0) / norm).toFloat()
                    a2[i] = ((1.0 - alpha / a) / norm).toFloat()
                    bandActive[i] = true
                }
            }
            targetPreampLinear = if (maxBoostDb > 0.5f) {
                10.0.pow((-maxBoostDb * 0.55) / 20.0).toFloat()
            } else {
                1f
            }
            preampLinear += (targetPreampLinear - preampLinear) * 0.35f
            coeffDirty = stillSmoothing || abs(targetPreampLinear - preampLinear) > 0.005f
        }
    }
}
