package com.offpolice.webradiobot.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.offpolice.webradiobot.player.PlaybackState
import com.offpolice.webradiobot.ui.theme.LightPink
import com.offpolice.webradiobot.ui.theme.PrimaryPink
import com.offpolice.webradiobot.ui.theme.SecondaryPink
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()
private const val WAVE_SEGMENTS = 48
private const val FULL_BAR_COUNT = 28
private const val MINI_BAR_COUNT = 22

private class VisualizerDrawBuffers {
    val wavePath1 = Path()
    val wavePath2 = Path()
    val wavePath3 = Path()
    val waveStrokePath = Path()
    val ringStroke = Stroke(width = 2.2f)
    val crestStroke = Stroke(width = 3f, cap = StrokeCap.Round)
    val miniCrestStroke = Stroke(width = 2f, cap = StrokeCap.Round)
}

/**
 * Ambient full-screen background music visualizer for the player.
 * Uses pure Compose Canvas and frame-synced phase updates read strictly in the draw phase
 * (zero per-frame recomposition and zero runtime permissions required).
 */
@Composable
fun PlayerBackgroundVisualizer(
    playbackState: PlaybackState,
    stationSeed: Int = 0,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val alphaScale = if (isDark) 1.0f else 0.72f

    val seedOffset = remember(stationSeed) {
        ((stationSeed and 0x7FFF) / 32767f) * TWO_PI
    }

    var phase by remember { mutableFloatStateOf(0f) }
    var intensity by remember {
        mutableFloatStateOf(
            when (playbackState) {
                PlaybackState.PLAYING -> 1f
                PlaybackState.BUFFERING -> 0.42f
                else -> 0.14f
            }
        )
    }

    val targetIntensity = when (playbackState) {
        PlaybackState.PLAYING -> 1f
        PlaybackState.BUFFERING -> 0.42f
        PlaybackState.PAUSED -> 0.12f
        PlaybackState.ERROR -> 0.08f
        PlaybackState.IDLE -> 0.10f
    }
    val targetSpeed = when (playbackState) {
        PlaybackState.PLAYING -> 1.85f
        PlaybackState.BUFFERING -> 0.85f
        else -> 0.0f
    }

    LaunchedEffect(playbackState) {
        var lastFrameNanos = 0L
        while (true) {
            val shouldContinue = playbackState == PlaybackState.PLAYING ||
                playbackState == PlaybackState.BUFFERING ||
                abs(intensity - targetIntensity) > 0.005f
            if (!shouldContinue) {
                intensity = targetIntensity
                break
            }

            withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos

                val blend = (dt * 3.8f).coerceIn(0f, 1f)
                intensity += (targetIntensity - intensity) * blend

                val effectiveSpeed = targetSpeed * (0.35f + 0.65f * intensity)
                phase += dt * effectiveSpeed
                if (phase > TWO_PI * 128f) {
                    phase -= TWO_PI * 128f
                }
            }
        }
    }

    val buffers = remember { VisualizerDrawBuffers() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val t = phase
        val energy = intensity
        val s = seedOffset

        // Simulated multi-harmonic rhythmic beat envelope for organic breathing motion
        val beatRaw = 0.5f +
            0.28f * sin(t * 2.15f + s) +
            0.16f * sin(t * 4.30f + s * 1.7f) +
            0.12f * cos(t * 1.35f - s * 0.6f)
        val beat = (beatRaw.coerceIn(0f, 1f)) * energy

        val auraCenter = Offset(w * 0.5f, h * 0.36f)
        val maxDim = max(w, h)

        // 1. Breathing ambient radial aura behind artwork
        val baseGlowRadius = maxDim * (0.48f + 0.09f * beat)
        val coreGlowAlpha = (0.09f + 0.21f * energy + 0.07f * beat) * alphaScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    PrimaryPink.copy(alpha = coreGlowAlpha),
                    SecondaryPink.copy(alpha = coreGlowAlpha * 0.45f),
                    Color.Transparent
                ),
                center = auraCenter,
                radius = baseGlowRadius
            ),
            radius = baseGlowRadius,
            center = auraCenter
        )

        // Secondary subtle drifting ambient orb near bottom-right for depth
        val orbCenter = Offset(
            x = w * (0.68f + 0.14f * sin(t * 0.48f + s)),
            y = h * (0.76f + 0.06f * cos(t * 0.62f + s))
        )
        val orbRadius = maxDim * 0.42f
        val orbAlpha = (0.05f + 0.12f * energy) * alphaScale
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LightPink.copy(alpha = orbAlpha),
                    SecondaryPink.copy(alpha = orbAlpha * 0.35f),
                    Color.Transparent
                ),
                center = orbCenter,
                radius = orbRadius
            ),
            radius = orbRadius,
            center = orbCenter
        )

        // 2. Expanding concentric acoustic rings around the artwork
        val minDim = min(w, h)
        val minRingRadius = minDim * 0.20f
        val ringSpan = minDim * 0.46f
        for (i in 0 until 3) {
            val cycle = ((t * 0.28f + i / 3f) % 1f + 1f) % 1f
            val ringRadius = minRingRadius + cycle * ringSpan
            val fade = (1f - cycle) * (1f - cycle)
            val ringAlpha = fade * (0.04f + 0.18f * energy) * alphaScale
            if (ringAlpha > 0.004f) {
                drawCircle(
                    color = (if (i % 2 == 0) PrimaryPink else LightPink).copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = auraCenter,
                    style = buffers.ringStroke
                )
            }
        }

        // 3. Layered flowing sound-wave ribbons across the lower backdrop
        val stepX = w / WAVE_SEGMENTS

        // Back wave
        buffers.wavePath1.reset()
        buffers.wavePath1.moveTo(0f, h)
        val backBaseY = h * 0.72f
        val backAmp = h * (0.014f + 0.042f * energy)
        for (i in 0..WAVE_SEGMENTS) {
            val x = i * stepX
            val u = i.toFloat() / WAVE_SEGMENTS
            val env = 0.65f + 0.35f * sin(u * PI.toFloat())
            val y = backBaseY + env * backAmp * (
                sin(u * TWO_PI * 1.6f + t * 1.1f + s) * 0.65f +
                    cos(u * TWO_PI * 2.7f - t * 0.75f + s * 0.5f) * 0.35f
                )
            buffers.wavePath1.lineTo(x, y)
        }
        buffers.wavePath1.lineTo(w, h)
        buffers.wavePath1.close()

        drawPath(
            path = buffers.wavePath1,
            brush = Brush.verticalGradient(
                colors = listOf(
                    SecondaryPink.copy(alpha = (0.05f + 0.14f * energy) * alphaScale),
                    SecondaryPink.copy(alpha = (0.01f + 0.03f * energy) * alphaScale)
                ),
                startY = backBaseY - backAmp,
                endY = h
            )
        )

        // Middle wave
        buffers.wavePath2.reset()
        buffers.wavePath2.moveTo(0f, h)
        val midBaseY = h * 0.79f
        val midAmp = h * (0.012f + 0.036f * energy)
        for (i in 0..WAVE_SEGMENTS) {
            val x = i * stepX
            val u = i.toFloat() / WAVE_SEGMENTS
            val env = 0.55f + 0.45f * sin(u * PI.toFloat())
            val y = midBaseY + env * midAmp * (
                sin(u * TWO_PI * 2.1f - t * 1.55f + s * 1.3f) * 0.6f +
                    sin(u * TWO_PI * 3.4f + t * 1.15f) * 0.4f
                )
            buffers.wavePath2.lineTo(x, y)
        }
        buffers.wavePath2.lineTo(w, h)
        buffers.wavePath2.close()

        drawPath(
            path = buffers.wavePath2,
            brush = Brush.verticalGradient(
                colors = listOf(
                    PrimaryPink.copy(alpha = (0.06f + 0.16f * energy) * alphaScale),
                    PrimaryPink.copy(alpha = (0.02f + 0.05f * energy) * alphaScale)
                ),
                startY = midBaseY - midAmp,
                endY = h
            )
        )

        // Front wave + glowing crest line
        buffers.wavePath3.reset()
        buffers.waveStrokePath.reset()
        buffers.wavePath3.moveTo(0f, h)
        val frontBaseY = h * 0.86f
        val frontAmp = h * (0.008f + 0.028f * energy)
        for (i in 0..WAVE_SEGMENTS) {
            val x = i * stepX
            val u = i.toFloat() / WAVE_SEGMENTS
            val env = 0.45f + 0.55f * sin(u * PI.toFloat())
            val y = frontBaseY + env * frontAmp * (
                cos(u * TWO_PI * 2.5f + t * 2.05f - s * 0.8f) * 0.55f +
                    sin(u * TWO_PI * 4.1f - t * 1.4f + s) * 0.45f
                )
            buffers.wavePath3.lineTo(x, y)
            if (i == 0) {
                buffers.waveStrokePath.moveTo(x, y)
            } else {
                buffers.waveStrokePath.lineTo(x, y)
            }
        }
        buffers.wavePath3.lineTo(w, h)
        buffers.wavePath3.close()

        drawPath(
            path = buffers.wavePath3,
            brush = Brush.verticalGradient(
                colors = listOf(
                    LightPink.copy(alpha = (0.05f + 0.14f * energy) * alphaScale),
                    PrimaryPink.copy(alpha = (0.02f + 0.06f * energy) * alphaScale)
                ),
                startY = frontBaseY - frontAmp,
                endY = h
            )
        )

        drawPath(
            path = buffers.waveStrokePath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    LightPink.copy(alpha = (0.10f + 0.34f * energy) * alphaScale),
                    PrimaryPink.copy(alpha = (0.12f + 0.42f * energy) * alphaScale),
                    LightPink.copy(alpha = (0.10f + 0.34f * energy) * alphaScale),
                    Color.Transparent
                )
            ),
            style = buffers.crestStroke
        )

        // 4. Symmetrical soft spectrum bars anchored along the bottom edge
        val horizontalMargin = w * 0.06f
        val usableWidth = w - horizontalMargin * 2f
        val slotWidth = usableWidth / FULL_BAR_COUNT
        val barWidth = (slotWidth * 0.50f).coerceIn(3f, 14f)
        val maxBarHeight = h * 0.16f
        val minBarHeight = 6f
        val cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        val barAlpha = (0.06f + 0.22f * energy) * alphaScale

        val centerIndex = (FULL_BAR_COUNT - 1) * 0.5f
        for (i in 0 until FULL_BAR_COUNT) {
            val distNorm = abs(i - centerIndex) / centerIndex
            val bell = (1f - distNorm * distNorm * 0.72f).coerceIn(0.25f, 1f)
            val freqA = 2.6f + (i % 5) * 0.65f
            val freqB = 4.1f + ((i * 3) % 7) * 0.45f
            val rawWave = 0.5f +
                0.30f * sin(t * freqA + i * 0.55f + s) +
                0.20f * cos(t * freqB - i * 0.85f + s * 1.2f)
            val barFraction = rawWave.coerceIn(0.08f, 1f)
            val barHeight = minBarHeight + (maxBarHeight - minBarHeight) * barFraction * bell * energy
            val left = horizontalMargin + i * slotWidth + (slotWidth - barWidth) * 0.5f
            val top = h - barHeight

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        LightPink.copy(alpha = barAlpha),
                        PrimaryPink.copy(alpha = barAlpha * 0.65f),
                        Color.Transparent
                    ),
                    startY = top,
                    endY = h
                ),
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight + barWidth * 0.5f),
                cornerRadius = cornerRadius
            )
        }
    }
}

/**
 * Lightweight ambient background visualizer for the compact bottom mini-player bar.
 * Stops all frame callbacks completely when paused/idle.
 */
@Composable
fun MiniPlayerBackgroundVisualizer(
    playbackState: PlaybackState,
    stationSeed: Int = 0,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val alphaScale = if (isDark) 1.0f else 0.70f

    val seedOffset = remember(stationSeed) {
        ((stationSeed and 0x7FFF) / 32767f) * TWO_PI
    }

    var phase by remember { mutableFloatStateOf(0f) }
    var intensity by remember {
        mutableFloatStateOf(
            when (playbackState) {
                PlaybackState.PLAYING -> 1f
                PlaybackState.BUFFERING -> 0.45f
                else -> 0f
            }
        )
    }

    val targetIntensity = when (playbackState) {
        PlaybackState.PLAYING -> 1f
        PlaybackState.BUFFERING -> 0.45f
        else -> 0f
    }
    val targetSpeed = when (playbackState) {
        PlaybackState.PLAYING -> 2.1f
        PlaybackState.BUFFERING -> 0.9f
        else -> 0f
    }

    LaunchedEffect(playbackState) {
        var lastFrameNanos = 0L
        while (true) {
            val shouldContinue = playbackState == PlaybackState.PLAYING ||
                playbackState == PlaybackState.BUFFERING ||
                abs(intensity - targetIntensity) > 0.008f
            if (!shouldContinue) {
                intensity = targetIntensity
                break
            }

            withFrameNanos { frameNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = frameNanos

                val blend = (dt * 4.5f).coerceIn(0f, 1f)
                intensity += (targetIntensity - intensity) * blend
                phase += dt * targetSpeed * (0.35f + 0.65f * intensity)
                if (phase > TWO_PI * 128f) {
                    phase -= TWO_PI * 128f
                }
            }
        }
    }

    val buffers = remember { VisualizerDrawBuffers() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val energy = intensity
        if (w <= 0f || h <= 0f || energy <= 0.01f) return@Canvas

        val t = phase
        val s = seedOffset

        // Subtle sweeping pink ambient glow
        val sweepX = w * (0.5f + 0.34f * sin(t * 0.55f + s))
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    PrimaryPink.copy(alpha = 0.14f * energy * alphaScale),
                    LightPink.copy(alpha = 0.09f * energy * alphaScale),
                    Color.Transparent
                ),
                startX = sweepX - w * 0.45f,
                endX = sweepX + w * 0.45f
            )
        )

        // Subtle bottom wave ribbon
        val segments = 32
        val stepX = w / segments
        val baseY = h * 0.72f
        val amp = h * 0.18f * energy
        buffers.wavePath1.reset()
        buffers.waveStrokePath.reset()
        buffers.wavePath1.moveTo(0f, h)
        for (i in 0..segments) {
            val x = i * stepX
            val u = i.toFloat() / segments
            val y = baseY + amp * (
                sin(u * TWO_PI * 2.2f + t * 1.4f + s) * 0.6f +
                    cos(u * TWO_PI * 3.8f - t * 1.0f) * 0.4f
                )
            buffers.wavePath1.lineTo(x, y)
            if (i == 0) buffers.waveStrokePath.moveTo(x, y) else buffers.waveStrokePath.lineTo(x, y)
        }
        buffers.wavePath1.lineTo(w, h)
        buffers.wavePath1.close()

        drawPath(
            path = buffers.wavePath1,
            color = PrimaryPink.copy(alpha = 0.11f * energy * alphaScale)
        )
        drawPath(
            path = buffers.waveStrokePath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    LightPink.copy(alpha = 0.30f * energy * alphaScale),
                    PrimaryPink.copy(alpha = 0.34f * energy * alphaScale),
                    Color.Transparent
                )
            ),
            style = buffers.miniCrestStroke
        )

        // Compact soft spectrum bars along the bottom edge
        val slotWidth = w / MINI_BAR_COUNT
        val barWidth = (slotWidth * 0.42f).coerceIn(2f, 8f)
        val cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
        val barAlpha = 0.16f * energy * alphaScale
        for (i in 0 until MINI_BAR_COUNT) {
            val raw = 0.5f +
                0.32f * sin(t * (2.5f + (i % 4) * 0.7f) + i * 0.7f + s) +
                0.18f * cos(t * (3.9f + (i % 5) * 0.5f) - i * 0.9f)
            val barH = (h * 0.08f + h * 0.40f * raw.coerceIn(0.05f, 1f)) * energy
            val left = i * slotWidth + (slotWidth - barWidth) * 0.5f
            val top = h - barH
            drawRoundRect(
                color = (if (i % 2 == 0) PrimaryPink else LightPink).copy(alpha = barAlpha),
                topLeft = Offset(left, top),
                size = Size(barWidth, barH + barWidth * 0.5f),
                cornerRadius = cornerRadius
            )
        }
    }
}
