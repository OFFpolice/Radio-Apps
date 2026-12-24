package com.offpolice.webradiobot.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.offpolice.webradiobot.player.AudioFftCore
import kotlin.math.PI
import kotlin.math.sin

private const val DESKTOP_BARS = 28

@Composable
fun DesktopSpectrumVisualizer(
    isPlaying: Boolean,
    fftCore: AudioFftCore,
    artworkBeatPulse: MutableFloatState? = null,
    mini: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bands = remember { FloatArray(AudioFftCore.BAND_COUNT) }
    val smooth = remember { FloatArray(DESKTOP_BARS) }
    val peaks = remember { FloatArray(DESKTOP_BARS) }
    val snap = remember { AudioFftCore.RhythmSnapshot() }
    val drawTick = remember { mutableLongStateOf(0L) }
    val ringProgress = remember { FloatArray(3) { -1f } }
    val ringStrength = remember { FloatArray(3) }
    var lastBeatSeq = remember { -1L }
    var ringCursor = remember { 0 }

    LaunchedEffect(isPlaying, fftCore) {
        var lastNanos = 0L
        var elapsed = 0f
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
                lastNanos = nanos
                elapsed += dt

                fftCore.readSnapshot(bands, snap, nanos)
                val live = isPlaying && snap.hasLiveAudio

                if (live && snap.beatSeq != lastBeatSeq) {
                    if (lastBeatSeq != -1L) {
                        ringProgress[ringCursor] = 0f
                        ringStrength[ringCursor] = snap.beatStrength
                        ringCursor = (ringCursor + 1) % ringProgress.size
                        artworkBeatPulse?.floatValue = snap.beatStrength
                    }
                    lastBeatSeq = snap.beatSeq
                }

                for (i in 0 until DESKTOP_BARS) {
                    val target = when {
                        live -> bands[i].coerceIn(0f, 1f)
                        isPlaying -> {
                            val wave = 0.24f + 0.18f * sin(elapsed * 3.1f + i * 0.45f).toFloat()
                            val shimmer = 0.1f * sin(elapsed * 5.7f - i * 0.22f).toFloat()
                            (wave + shimmer).coerceIn(0.05f, 0.65f)
                        }
                        else -> 0.04f
                    }
                    val cur = smooth[i]
                    smooth[i] = if (target > cur) cur + (target - cur) * 0.45f else cur + (target - cur) * 0.16f
                    peaks[i] = if (smooth[i] > peaks[i]) smooth[i] else (peaks[i] - dt * 0.35f).coerceAtLeast(0f)
                }

                for (r in ringProgress.indices) {
                    if (ringProgress[r] >= 0f) {
                        ringProgress[r] += dt * 1.15f
                        if (ringProgress[r] > 1f) ringProgress[r] = -1f
                    }
                }

                if (artworkBeatPulse != null) {
                    artworkBeatPulse.floatValue = (artworkBeatPulse.floatValue - dt * 3.2f).coerceAtLeast(0f)
                }
                drawTick.longValue++
            }
        }
    }

    val primary = PrimaryPink
    val secondary = LightPink
    val accent = SecondaryPink

    Canvas(modifier = modifier) {
        // Subscribe purely inside draw phase so Compose skips recomposition
        @Suppress("UNUSED_VARIABLE")
        val tick = drawTick.longValue

        val w = size.width
        val h = size.height
        val center = Offset(w * 0.5f, h * (if (mini) 0.5f else 0.44f))

        if (!mini) {
            val auraRadius = (minOf(w, h) * 0.56f) * (0.9f + snap.bass * 0.24f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = (0.09f + snap.bass * 0.14f).coerceAtMost(0.28f)),
                        Color.Transparent
                    ),
                    center = center,
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = center
            )

            for (r in ringProgress.indices) {
                val p = ringProgress[r]
                if (p >= 0f) {
                    val radius = minOf(w, h) * (0.14f + p * 0.58f)
                    val alpha = (1f - p) * (0.28f + ringStrength[r] * 0.22f)
                    drawCircle(
                        color = secondary.copy(alpha = alpha.coerceIn(0f, 0.5f)),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.5f * (1f - p * 0.5f))
                    )
                }
            }
        }

        val count = if (mini) 22 else DESKTOP_BARS
        val gap = if (mini) 4f else 6f
        val barWidth = ((w - gap * (count + 1)) / count).coerceAtLeast(2f)
        val maxBarH = if (mini) h * 0.72f else h * 0.34f
        val baseY = if (mini) h * 0.92f else h * 0.96f

        for (i in 0 until count) {
            val srcIdx = (i * DESKTOP_BARS) / count
            val v = smooth[srcIdx].coerceIn(0.03f, 1f)
            val bh = maxBarH * v
            val x = gap + i * (barWidth + gap)
            val topY = baseY - bh

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        secondary.copy(alpha = if (mini) 0.22f else 0.42f),
                        primary.copy(alpha = if (mini) 0.14f else 0.28f),
                        accent.copy(alpha = if (mini) 0.06f else 0.12f)
                    ),
                    startY = topY,
                    endY = baseY
                ),
                topLeft = Offset(x, topY),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)
            )

            if (!mini) {
                val peakY = baseY - maxBarH * peaks[srcIdx].coerceIn(0.03f, 1f) - 4f
                drawRoundRect(
                    color = secondary.copy(alpha = 0.55f),
                    topLeft = Offset(x, peakY),
                    size = Size(barWidth, 3f),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
        }

        // Subtle animated baseline glow
        if (!mini && isPlaying) {
            val phase = (drawTick.longValue * 0.04f) % (2f * PI.toFloat())
            val alpha = 0.18f + 0.08f * sin(phase)
            drawLine(
                color = primary.copy(alpha = alpha),
                start = Offset(0f, baseY),
                end = Offset(w, baseY),
                strokeWidth = 2f
            )
        }
    }
}
