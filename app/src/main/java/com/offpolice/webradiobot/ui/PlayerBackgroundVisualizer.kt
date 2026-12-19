package com.offpolice.webradiobot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import com.offpolice.webradiobot.player.AudioRhythmAnalyzer
import com.offpolice.webradiobot.player.PlaybackState
import com.offpolice.webradiobot.ui.theme.LightPink
import com.offpolice.webradiobot.ui.theme.PrimaryPink
import com.offpolice.webradiobot.ui.theme.SecondaryPink
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val BAND_COUNT = AudioRhythmAnalyzer.BAND_COUNT
private const val FULL_BAR_COUNT = 28
private const val MINI_BAR_COUNT = 22
private const val MAX_RINGS = 4

private class FullVisualizerState {
    val rawBands = FloatArray(BAND_COUNT)
    val smoothBands = FloatArray(BAND_COUNT)
    val symBands = FloatArray(FULL_BAR_COUNT)
    val peakBands = FloatArray(FULL_BAR_COUNT)
    val peakHold = FloatArray(FULL_BAR_COUNT)
    val snapshot = AudioRhythmAnalyzer.RhythmSnapshot()

    var bass = 0f
    var mid = 0f
    var treble = 0f
    var rms = 0f
    var energy = 0f
    var beatImpulse = 0f
    var breathPhase = 0f
    var lastSeenBeatSeq = -1L

    // Real beat-triggered shockwave ring pool (zero allocations)
    val ringActive = BooleanArray(MAX_RINGS)
    val ringProgress = FloatArray(MAX_RINGS)
    val ringStrength = FloatArray(MAX_RINGS)
    private var nextRingIdx = 0

    // Pre-allocated drawing paths and strokes
    val wavePath1 = Path()
    val wavePath2 = Path()
    val wavePath3 = Path()
    val waveStrokePath = Path()
    val ringStroke = Stroke(width = 2.8f)
    val crestStroke = Stroke(width = 3.2f, cap = StrokeCap.Round)

    fun spawnRing(strength: Float) {
        val idx = nextRingIdx
        ringActive[idx] = true
        ringProgress[idx] = 0f
        ringStrength[idx] = strength.coerceIn(0.45f, 1.0f)
        nextRingIdx = (idx + 1) % MAX_RINGS
    }

    fun hasActiveRings(): Boolean {
        for (i in 0 until MAX_RINGS) {
            if (ringActive[i]) return true
        }
        return false
    }

    fun hasResidualEnergy(): Boolean {
        if (energy > 0.01f || beatImpulse > 0.01f || hasActiveRings()) return true
        for (i in 0 until FULL_BAR_COUNT) {
            if (symBands[i] > 0.01f || peakBands[i] > 0.01f) return true
        }
        return false
    }
}

private class MiniVisualizerState {
    val rawBands = FloatArray(BAND_COUNT)
    val smoothBands = FloatArray(BAND_COUNT)
    val symBands = FloatArray(MINI_BAR_COUNT)
    val peakBands = FloatArray(MINI_BAR_COUNT)
    val peakHold = FloatArray(MINI_BAR_COUNT)
    val snapshot = AudioRhythmAnalyzer.RhythmSnapshot()

    var bass = 0f
    var treble = 0f
    var energy = 0f
    var beatImpulse = 0f
    var breathPhase = 0f
    var lastSeenBeatSeq = -1L

    val wavePath = Path()
    val waveStrokePath = Path()
    val crestStroke = Stroke(width = 2.2f, cap = StrokeCap.Round)

    fun hasResidualEnergy(): Boolean {
        if (energy > 0.01f || beatImpulse > 0.01f) return true
        for (i in 0 until MINI_BAR_COUNT) {
            if (symBands[i] > 0.01f || peakBands[i] > 0.01f) return true
        }
        return false
    }
}

private fun mapSymmetricalBands(src: FloatArray, dst: FloatArray) {
    val dstSize = dst.size
    val half = (dstSize - 1) * 0.5f
    val maxSrcIdx = src.size - 1
    for (i in 0 until dstSize) {
        val centerDist = abs(i - half) / half
        // Slight curve so bass spans nicely in the center while treble dances on outer bars
        val bandF = (centerDist * 0.92f + centerDist * centerDist * 0.08f) * maxSrcIdx
        val b0 = bandF.toInt().coerceIn(0, maxSrcIdx - 1)
        val frac = (bandF - b0).coerceIn(0f, 1f)
        dst[i] = src[b0] * (1f - frac) + src[b0 + 1] * frac
    }
}

/**
 * Full-screen real-time audio rhythm visualizer powered directly by ExoPlayer PCM FFT
 * and onset beat detection (zero microphone permission, zero per-frame allocations).
 */
@Composable
fun PlayerBackgroundVisualizer(
    playbackState: PlaybackState,
    audioAnalyzer: AudioRhythmAnalyzer? = null,
    beatPulseState: MutableFloatState? = null,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val alphaScale = if (isDark) 1.0f else 0.76f
    val state = remember { FullVisualizerState() }

    // Frame tick read strictly inside Canvas draw block -> zero recomposition!
    var drawTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(playbackState, audioAnalyzer) {
        var lastFrameNanos = 0L
        while (true) {
            val isActiveState = playbackState == PlaybackState.PLAYING ||
                playbackState == PlaybackState.BUFFERING
            if (!isActiveState && !state.hasResidualEnergy()) {
                beatPulseState?.floatValue = 0f
                drawTick++
                break
            }

            withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos

                val liveAudio = if (playbackState == PlaybackState.PLAYING && audioAnalyzer != null) {
                    audioAnalyzer.readInto(state.rawBands, state.snapshot)
                } else {
                    false
                }

                if (liveAudio) {
                    // Sync beat sequence on first live frame to avoid spurious startup ring
                    if (state.lastSeenBeatSeq < 0L) {
                        state.lastSeenBeatSeq = state.snapshot.beatSeq
                    } else if (state.snapshot.beatSeq != state.lastSeenBeatSeq) {
                        state.lastSeenBeatSeq = state.snapshot.beatSeq
                        val str = state.snapshot.beatStrength.coerceIn(0.45f, 1.0f)
                        state.beatImpulse = max(state.beatImpulse, str)
                        state.spawnRing(str)
                    }

                    val bassBlend = (dt * (if (state.snapshot.bass > state.bass) 22f else 8.5f)).coerceIn(0f, 1f)
                    val midBlend = (dt * (if (state.snapshot.mid > state.mid) 18f else 7.5f)).coerceIn(0f, 1f)
                    val trebleBlend = (dt * (if (state.snapshot.treble > state.treble) 24f else 9.5f)).coerceIn(0f, 1f)
                    val rmsBlend = (dt * 12f).coerceIn(0f, 1f)

                    state.bass += (state.snapshot.bass - state.bass) * bassBlend
                    state.mid += (state.snapshot.mid - state.mid) * midBlend
                    state.treble += (state.snapshot.treble - state.treble) * trebleBlend
                    state.rms += (state.snapshot.rms - state.rms) * rmsBlend
                    state.energy += (1f - state.energy) * (dt * 6f).coerceIn(0f, 1f)

                    for (i in 0 until BAND_COUNT) {
                        val target = state.rawBands[i]
                        val cur = state.smoothBands[i]
                        val rate = if (target > cur) 22f else 7.5f
                        state.smoothBands[i] = cur + (target - cur) * (dt * rate).coerceIn(0f, 1f)
                    }
                } else {
                    val targetEnergy = if (playbackState == PlaybackState.BUFFERING) 0.30f else 0f
                    state.energy += (targetEnergy - state.energy) * (dt * 4.2f).coerceIn(0f, 1f)

                    val decay = (dt * 5.5f).coerceIn(0f, 1f)
                    state.bass *= (1f - decay)
                    state.mid *= (1f - decay)
                    state.treble *= (1f - decay)
                    state.rms *= (1f - decay)
                    for (i in 0 until BAND_COUNT) {
                        state.smoothBands[i] *= (1f - decay)
                    }
                    if (playbackState != PlaybackState.PLAYING) {
                        state.lastSeenBeatSeq = -1L
                    }
                }

                // Gentle breathing motion phase (used mainly while buffering / soft ambient drift)
                state.breathPhase += dt * (if (liveAudio) 0.9f + state.mid * 0.8f else 1.2f)
                if (state.breathPhase > TWO_PI * 64f) {
                    state.breathPhase -= TWO_PI * 64f
                }

                // Smooth decay of real kick impulse
                state.beatImpulse *= (1f - (dt * 5.8f).coerceIn(0f, 1f))
                if (state.beatImpulse < 0.002f) state.beatImpulse = 0f

                // Push subtle real kick-drum scale pulse to artwork card (zero recomposition!)
                val artPulse = (state.beatImpulse * 0.042f + state.bass * 0.018f) * state.energy
                beatPulseState?.floatValue = artPulse.coerceIn(0f, 0.055f)

                // Map real bands symmetrically & update studio peak-hold caps
                mapSymmetricalBands(state.smoothBands, state.symBands)
                for (i in 0 until FULL_BAR_COUNT) {
                    val level = state.symBands[i]
                    if (level >= state.peakBands[i]) {
                        state.peakBands[i] = level
                        state.peakHold[i] = 0.14f
                    } else if (state.peakHold[i] > 0f) {
                        state.peakHold[i] -= dt
                    } else {
                        state.peakBands[i] = max(0f, state.peakBands[i] - dt * 0.65f)
                    }
                }

                // Advance beat-triggered shockwave rings
                val ringSpeed = 0.85f + state.bass * 0.35f
                for (i in 0 until MAX_RINGS) {
                    if (state.ringActive[i]) {
                        state.ringProgress[i] += dt * ringSpeed
                        if (state.ringProgress[i] >= 1f) {
                            state.ringActive[i] = false
                            state.ringProgress[i] = 0f
                        }
                    }
                }

                drawTick++
            }
        }
    }

    Canvas(modifier = modifier) {
        // Read drawTick strictly in draw scope so Compose redraws without recomposing
        @Suppress("UNUSED_EXPRESSION")
        drawTick

        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val bass = state.bass
        val mid = state.mid
        val treble = state.treble
        val beat = state.beatImpulse
        val energy = state.energy
        val breath = 0.5f + 0.5f * sin(state.breathPhase)

        val auraCenter = Offset(w * 0.5f, h * 0.36f)
        val maxDim = max(w, h)
        val minDim = min(w, h)

        // 1. Bass- and kick-reactive radial ambient aura behind artwork
        val glowScale = 0.44f + 0.11f * bass + 0.08f * beat + 0.03f * breath * energy
        val glowRadius = maxDim * glowScale
        val coreGlowAlpha = (0.07f + 0.10f * energy + 0.22f * bass + 0.14f * beat) * alphaScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    PrimaryPink.copy(alpha = coreGlowAlpha.coerceIn(0f, 0.48f)),
                    SecondaryPink.copy(alpha = (coreGlowAlpha * 0.45f).coerceIn(0f, 0.26f)),
                    Color.Transparent
                ),
                center = auraCenter,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = auraCenter
        )

        // Secondary ambient glow orb responding to mids & treble
        val orbCenter = Offset(
            x = w * (0.5f + 0.24f * sin(state.breathPhase * 0.55f)),
            y = h * (0.78f - 0.05f * mid)
        )
        val orbRadius = maxDim * (0.32f + 0.10f * mid + 0.06f * treble)
        val orbAlpha = (0.03f + 0.11f * mid + 0.07f * treble) * alphaScale
        if (orbAlpha > 0.004f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LightPink.copy(alpha = orbAlpha),
                        SecondaryPink.copy(alpha = orbAlpha * 0.3f),
                        Color.Transparent
                    ),
                    center = orbCenter,
                    radius = orbRadius
                ),
                radius = orbRadius,
                center = orbCenter
            )
        }

        // 2. Real beat-triggered expanding acoustic shockwave rings
        val minRingRadius = minDim * 0.22f
        val ringSpan = minDim * 0.46f
        for (i in 0 until MAX_RINGS) {
            if (!state.ringActive[i]) continue
            val p = state.ringProgress[i].coerceIn(0f, 1f)
            val eased = 1f - (1f - p) * (1f - p)
            val radius = minRingRadius + eased * ringSpan
            val fade = (1f - p) * (1f - p)
            val ringAlpha = fade * (0.14f + 0.28f * state.ringStrength[i]) * alphaScale
            if (ringAlpha > 0.004f) {
                drawCircle(
                    color = (if (i % 2 == 0) PrimaryPink else LightPink).copy(alpha = ringAlpha),
                    radius = radius,
                    center = auraCenter,
                    style = state.ringStroke
                )
            }
        }

        // Subtle buffering breathing ring when waiting for stream PCM
        if (playbackState == PlaybackState.BUFFERING && bass < 0.05f) {
            val buffRadius = minRingRadius + breath * minDim * 0.16f
            drawCircle(
                color = LightPink.copy(alpha = (0.06f + 0.10f * (1f - breath)) * alphaScale),
                radius = buffRadius,
                center = auraCenter,
                style = state.ringStroke
            )
        }

        // 3. Real spectrum-shaped flowing ribbons across the lower backdrop
        val stepX = w / (FULL_BAR_COUNT - 1)

        // Back wave (bass + low-mid envelope)
        state.wavePath1.reset()
        state.wavePath1.moveTo(0f, h)
        val backBaseY = h * 0.74f
        val backSpan = h * 0.16f
        for (i in 0 until FULL_BAR_COUNT) {
            val x = i * stepX
            val amp = state.symBands[i] * 0.65f + bass * 0.35f + beat * 0.12f
            val y = backBaseY - amp * backSpan
            state.wavePath1.lineTo(x, y)
        }
        state.wavePath1.lineTo(w, h)
        state.wavePath1.close()

        drawPath(
            path = state.wavePath1,
            brush = Brush.verticalGradient(
                colors = listOf(
                    SecondaryPink.copy(alpha = (0.03f + 0.16f * bass + 0.08f * beat) * alphaScale),
                    SecondaryPink.copy(alpha = (0.01f + 0.03f * energy) * alphaScale)
                ),
                startY = backBaseY - backSpan,
                endY = h
            )
        )

        // Middle wave (direct 28-band real FFT silhouette)
        state.wavePath2.reset()
        state.wavePath2.moveTo(0f, h)
        val midBaseY = h * 0.81f
        val midSpan = h * 0.13f
        for (i in 0 until FULL_BAR_COUNT) {
            val x = i * stepX
            val v = state.symBands[i]
            val y = midBaseY - v * midSpan
            if (i == 0) {
                state.wavePath2.lineTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevY = midBaseY - state.symBands[i - 1] * midSpan
                val cx = (prevX + x) * 0.5f
                state.wavePath2.quadraticTo(prevX, prevY, cx, (prevY + y) * 0.5f)
            }
        }
        state.wavePath2.lineTo(w, midBaseY - state.symBands[FULL_BAR_COUNT - 1] * midSpan)
        state.wavePath2.lineTo(w, h)
        state.wavePath2.close()

        drawPath(
            path = state.wavePath2,
            brush = Brush.verticalGradient(
                colors = listOf(
                    PrimaryPink.copy(alpha = (0.04f + 0.18f * (mid * 0.5f + bass * 0.5f)) * alphaScale),
                    PrimaryPink.copy(alpha = (0.01f + 0.04f * energy) * alphaScale)
                ),
                startY = midBaseY - midSpan,
                endY = h
            )
        )

        // Front wave crest line shaped by real high-energy transients + beat lift
        state.wavePath3.reset()
        state.waveStrokePath.reset()
        state.wavePath3.moveTo(0f, h)
        val frontBaseY = h * 0.88f
        val frontSpan = h * 0.085f
        for (i in 0 until FULL_BAR_COUNT) {
            val x = i * stepX
            val v = (state.symBands[i] * 0.72f + treble * 0.28f + beat * 0.14f).coerceIn(0f, 1.15f)
            val y = frontBaseY - v * frontSpan
            if (i == 0) {
                state.wavePath3.lineTo(x, y)
                state.waveStrokePath.moveTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevV = (state.symBands[i - 1] * 0.72f + treble * 0.28f + beat * 0.14f).coerceIn(0f, 1.15f)
                val prevY = frontBaseY - prevV * frontSpan
                val cx = (prevX + x) * 0.5f
                val cy = (prevY + y) * 0.5f
                state.wavePath3.quadraticTo(prevX, prevY, cx, cy)
                state.waveStrokePath.quadraticTo(prevX, prevY, cx, cy)
            }
        }
        val lastY = frontBaseY - (state.symBands[FULL_BAR_COUNT - 1] * 0.72f + treble * 0.28f + beat * 0.14f).coerceIn(0f, 1.15f) * frontSpan
        state.wavePath3.lineTo(w, lastY)
        state.waveStrokePath.lineTo(w, lastY)
        state.wavePath3.lineTo(w, h)
        state.wavePath3.close()

        drawPath(
            path = state.wavePath3,
            brush = Brush.verticalGradient(
                colors = listOf(
                    LightPink.copy(alpha = (0.03f + 0.14f * energy) * alphaScale),
                    PrimaryPink.copy(alpha = (0.01f + 0.05f * energy) * alphaScale)
                ),
                startY = frontBaseY - frontSpan,
                endY = h
            )
        )
        drawPath(
            path = state.waveStrokePath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    LightPink.copy(alpha = (0.08f + 0.34f * energy + 0.16f * beat).coerceIn(0f, 0.72f) * alphaScale),
                    PrimaryPink.copy(alpha = (0.10f + 0.40f * energy + 0.20f * beat).coerceIn(0f, 0.85f) * alphaScale),
                    LightPink.copy(alpha = (0.08f + 0.34f * energy + 0.16f * beat).coerceIn(0f, 0.72f) * alphaScale),
                    Color.Transparent
                )
            ),
            style = state.crestStroke
        )

        // 4. Real 28-band symmetrical FFT spectrum bars + studio peak-hold caps
        val horizontalMargin = w * 0.05f
        val usableWidth = w - horizontalMargin * 2f
        val slotWidth = usableWidth / FULL_BAR_COUNT
        val barWidth = (slotWidth * 0.54f).coerceIn(3.5f, 14f)
        val maxBarHeight = h * 0.22f
        val minBarHeight = 4f
        val cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        val peakHeight = (barWidth * 0.48f).coerceIn(2.5f, 6f)

        for (i in 0 until FULL_BAR_COUNT) {
            val level = state.symBands[i]
            val peak = state.peakBands[i]
            val barH = minBarHeight + (maxBarHeight - minBarHeight) * level
            val left = horizontalMargin + i * slotWidth + (slotWidth - barWidth) * 0.5f
            val top = h - barH

            val barAlpha = (0.08f + 0.28f * level + 0.12f * beat).coerceIn(0f, 0.62f) * alphaScale
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        LightPink.copy(alpha = barAlpha),
                        PrimaryPink.copy(alpha = barAlpha * 0.72f),
                        SecondaryPink.copy(alpha = barAlpha * 0.25f)
                    ),
                    startY = top,
                    endY = h
                ),
                topLeft = Offset(left, top),
                size = Size(barWidth, barH + barWidth * 0.5f),
                cornerRadius = cornerRadius
            )

            if (peak > 0.05f) {
                val peakTop = h - (minBarHeight + (maxBarHeight - minBarHeight) * peak) - peakHeight - 4f
                val peakAlpha = (0.14f + 0.36f * peak) * alphaScale
                drawRoundRect(
                    color = LightPink.copy(alpha = peakAlpha.coerceIn(0f, 0.65f)),
                    topLeft = Offset(left, peakTop),
                    size = Size(barWidth, peakHeight),
                    cornerRadius = cornerRadius
                )
            }
        }
    }
}

/**
 * Compact real-time audio rhythm visualizer for the bottom mini-player bar.
 * Shares the exact same AudioRhythmAnalyzer stream (zero extra DSP cost) and stops
 * all frame callbacks cleanly when paused or idle.
 */
@Composable
fun MiniPlayerBackgroundVisualizer(
    playbackState: PlaybackState,
    audioAnalyzer: AudioRhythmAnalyzer? = null,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val alphaScale = if (isDark) 1.0f else 0.74f
    val state = remember { MiniVisualizerState() }
    var drawTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(playbackState, audioAnalyzer) {
        var lastFrameNanos = 0L
        while (true) {
            val isActiveState = playbackState == PlaybackState.PLAYING ||
                playbackState == PlaybackState.BUFFERING
            if (!isActiveState && !state.hasResidualEnergy()) {
                drawTick++
                break
            }

            withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos

                val liveAudio = if (playbackState == PlaybackState.PLAYING && audioAnalyzer != null) {
                    audioAnalyzer.readInto(state.rawBands, state.snapshot)
                } else {
                    false
                }

                if (liveAudio) {
                    if (state.lastSeenBeatSeq < 0L) {
                        state.lastSeenBeatSeq = state.snapshot.beatSeq
                    } else if (state.snapshot.beatSeq != state.lastSeenBeatSeq) {
                        state.lastSeenBeatSeq = state.snapshot.beatSeq
                        state.beatImpulse = max(state.beatImpulse, state.snapshot.beatStrength)
                    }

                    state.bass += (state.snapshot.bass - state.bass) * (dt * 18f).coerceIn(0f, 1f)
                    state.treble += (state.snapshot.treble - state.treble) * (dt * 20f).coerceIn(0f, 1f)
                    state.energy += (1f - state.energy) * (dt * 7f).coerceIn(0f, 1f)
                    for (i in 0 until BAND_COUNT) {
                        val target = state.rawBands[i]
                        val cur = state.smoothBands[i]
                        val rate = if (target > cur) 24f else 8.5f
                        state.smoothBands[i] = cur + (target - cur) * (dt * rate).coerceIn(0f, 1f)
                    }
                } else {
                    val targetEnergy = if (playbackState == PlaybackState.BUFFERING) 0.35f else 0f
                    state.energy += (targetEnergy - state.energy) * (dt * 4.5f).coerceIn(0f, 1f)
                    val decay = (dt * 6f).coerceIn(0f, 1f)
                    state.bass *= (1f - decay)
                    state.treble *= (1f - decay)
                    for (i in 0 until BAND_COUNT) {
                        state.smoothBands[i] *= (1f - decay)
                    }
                    if (playbackState != PlaybackState.PLAYING) {
                        state.lastSeenBeatSeq = -1L
                    }
                }

                state.breathPhase += dt * 1.4f
                if (state.breathPhase > TWO_PI * 64f) state.breathPhase -= TWO_PI * 64f
                state.beatImpulse *= (1f - (dt * 6.5f).coerceIn(0f, 1f))
                if (state.beatImpulse < 0.002f) state.beatImpulse = 0f

                mapSymmetricalBands(state.smoothBands, state.symBands)
                for (i in 0 until MINI_BAR_COUNT) {
                    val level = state.symBands[i]
                    if (level >= state.peakBands[i]) {
                        state.peakBands[i] = level
                        state.peakHold[i] = 0.12f
                    } else if (state.peakHold[i] > 0f) {
                        state.peakHold[i] -= dt
                    } else {
                        state.peakBands[i] = max(0f, state.peakBands[i] - dt * 0.72f)
                    }
                }

                drawTick++
            }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        drawTick

        val w = size.width
        val h = size.height
        val energy = state.energy
        if (w <= 0f || h <= 0f || (energy <= 0.01f && !state.hasResidualEnergy())) return@Canvas

        val bass = state.bass
        val beat = state.beatImpulse

        // 1. Beat- & bass-reactive horizontal ambient pulse
        val sweepAlpha = (0.04f + 0.14f * bass + 0.12f * beat).coerceIn(0f, 0.34f) * alphaScale
        val centerGlowSpan = w * (0.34f + 0.28f * bass + 0.18f * beat)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    PrimaryPink.copy(alpha = sweepAlpha),
                    LightPink.copy(alpha = sweepAlpha * 0.75f),
                    PrimaryPink.copy(alpha = sweepAlpha),
                    Color.Transparent
                ),
                startX = w * 0.5f - centerGlowSpan,
                endX = w * 0.5f + centerGlowSpan
            )
        )

        // Subtle buffering wave shimmer before PCM audio starts flowing
        if (playbackState == PlaybackState.BUFFERING && bass < 0.05f) {
            val breath = 0.5f + 0.5f * sin(state.breathPhase)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        LightPink.copy(alpha = (0.05f + 0.09f * breath) * alphaScale),
                        Color.Transparent
                    )
                )
            )
        }

        // 2. Real FFT wave ribbon + glowing crest line
        val stepX = w / (MINI_BAR_COUNT - 1)
        val baseY = h * 0.90f
        val waveSpan = h * 0.56f
        state.wavePath.reset()
        state.waveStrokePath.reset()
        state.wavePath.moveTo(0f, h)
        for (i in 0 until MINI_BAR_COUNT) {
            val x = i * stepX
            val y = baseY - state.symBands[i] * waveSpan
            if (i == 0) {
                state.wavePath.lineTo(x, y)
                state.waveStrokePath.moveTo(x, y)
            } else {
                val prevX = (i - 1) * stepX
                val prevY = baseY - state.symBands[i - 1] * waveSpan
                val cx = (prevX + x) * 0.5f
                val cy = (prevY + y) * 0.5f
                state.wavePath.quadraticTo(prevX, prevY, cx, cy)
                state.waveStrokePath.quadraticTo(prevX, prevY, cx, cy)
            }
        }
        val lastY = baseY - state.symBands[MINI_BAR_COUNT - 1] * waveSpan
        state.wavePath.lineTo(w, lastY)
        state.waveStrokePath.lineTo(w, lastY)
        state.wavePath.lineTo(w, h)
        state.wavePath.close()

        drawPath(
            path = state.wavePath,
            color = PrimaryPink.copy(alpha = (0.05f + 0.14f * bass + 0.08f * beat).coerceIn(0f, 0.28f) * alphaScale)
        )
        drawPath(
            path = state.waveStrokePath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    LightPink.copy(alpha = (0.16f + 0.24f * energy + 0.18f * beat).coerceIn(0f, 0.62f) * alphaScale),
                    PrimaryPink.copy(alpha = (0.20f + 0.28f * energy + 0.22f * beat).coerceIn(0f, 0.72f) * alphaScale),
                    LightPink.copy(alpha = (0.16f + 0.24f * energy + 0.18f * beat).coerceIn(0f, 0.62f) * alphaScale),
                    Color.Transparent
                )
            ),
            style = state.crestStroke
        )

        // 3. 22 live symmetrical FFT spectrum bars + peak-hold micro caps
        val slotWidth = w / MINI_BAR_COUNT
        val barWidth = (slotWidth * 0.44f).coerceIn(2.2f, 8f)
        val cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        val maxBarH = h * 0.72f
        val capH = (barWidth * 0.45f).coerceIn(1.8f, 3.5f)

        for (i in 0 until MINI_BAR_COUNT) {
            val level = state.symBands[i]
            val peak = state.peakBands[i]
            if (level <= 0.01f && peak <= 0.02f) continue

            val barH = max(2f, maxBarH * level)
            val left = i * slotWidth + (slotWidth - barWidth) * 0.5f
            val top = h - barH
            val barAlpha = (0.10f + 0.26f * level + 0.10f * beat).coerceIn(0f, 0.52f) * alphaScale
            drawRoundRect(
                color = (if (i % 2 == 0) PrimaryPink else LightPink).copy(alpha = barAlpha),
                topLeft = Offset(left, top),
                size = Size(barWidth, barH + barWidth * 0.5f),
                cornerRadius = cornerRadius
            )

            if (peak > 0.06f) {
                val capTop = h - max(2f, maxBarH * peak) - capH - 2f
                drawRoundRect(
                    color = LightPink.copy(alpha = (0.20f + 0.30f * peak) * alphaScale),
                    topLeft = Offset(left, capTop),
                    size = Size(barWidth, capH),
                    cornerRadius = cornerRadius
                )
            }
        }
    }
}
