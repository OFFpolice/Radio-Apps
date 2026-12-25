package com.offpolice.webradiobot.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.offpolice.webradiobot.player.EQUALIZER_BAND_COUNT
import com.offpolice.webradiobot.player.EQUALIZER_BAND_LABELS
import com.offpolice.webradiobot.player.EQUALIZER_MAX_DB
import com.offpolice.webradiobot.player.EQUALIZER_MIN_DB
import com.offpolice.webradiobot.player.EqualizerPreset
import com.offpolice.webradiobot.shared.SharedLanguageSetting
import com.offpolice.webradiobot.shared.SharedLoc
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun DesktopEqualizerDialog(
    enabled: Boolean,
    selectedPreset: EqualizerPreset,
    gains: List<Float>,
    lang: SharedLanguageSetting,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(780.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = SharedLoc.get(lang, "eq_title"),
                    tint = if (enabled) PrimaryPink else TextSecondary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = SharedLoc.get(lang, "eq_title"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = SharedLoc.get(lang, if (enabled) "eq_enabled" else "eq_disabled"),
                        fontSize = 12.sp,
                        color = if (enabled) PrimaryPink else TextMuted
                    )
                }

                IconButton(onClick = onReset) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = SharedLoc.get(lang, "eq_reset"),
                        tint = TextSecondary
                    )
                }
                Spacer(Modifier.width(4.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PrimaryPink,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SearchBg
                    )
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = SharedLoc.get(lang, "legal_close"),
                        tint = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(14.dp))

            // Horizontal scrollable presets row (all 20 presets + Custom) with wheel, arrows & scrollbar
            @OptIn(ExperimentalComposeUiApi::class)
            run {
                val presetsScrollState = rememberScrollState()
                val scrollScope = rememberCoroutineScope()
                var isDraggingPresets by remember { mutableStateOf(false) }
                val canScrollLeft = presetsScrollState.value > 0
                val canScrollRight = presetsScrollState.value < presetsScrollState.maxValue

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                scrollScope.launch { presetsScrollState.animateScrollBy(-220f) }
                            },
                            enabled = canScrollLeft,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = if (canScrollLeft) TextPrimary else TextMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .pointerHoverIcon(
                                    if (isDraggingPresets) PointerIcon.Hand else PointerIcon.Default
                                )
                                .onPointerEvent(PointerEventType.Scroll) { event ->
                                    val change = event.changes.firstOrNull() ?: return@onPointerEvent
                                    val delta = change.scrollDelta
                                    val step = if (abs(delta.y) >= abs(delta.x)) delta.y else delta.x
                                    if (step != 0f) {
                                        presetsScrollState.dispatchRawDelta(step * 56f)
                                        change.consume()
                                    }
                                }
                                .pointerInput(presetsScrollState) {
                                    val touchSlop = viewConfiguration.touchSlop
                                    awaitEachGesture {
                                        val down = awaitFirstDown(
                                            requireUnconsumed = false,
                                            pass = PointerEventPass.Initial
                                        )
                                        if (!currentEvent.buttons.isPrimaryPressed) {
                                            return@awaitEachGesture
                                        }
                                        var dragging = false
                                        var lastX = down.position.x
                                        var accumulatedDx = 0f

                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: break
                                            if (!change.pressed) {
                                                if (dragging) {
                                                    change.consume()
                                                }
                                                break
                                            }
                                            val dx = change.position.x - lastX
                                            lastX = change.position.x
                                            if (!dragging) {
                                                accumulatedDx += dx
                                                if (abs(accumulatedDx) > touchSlop) {
                                                    dragging = true
                                                    isDraggingPresets = true
                                                    presetsScrollState.dispatchRawDelta(-accumulatedDx)
                                                    change.consume()
                                                }
                                            } else {
                                                if (dx != 0f) {
                                                    presetsScrollState.dispatchRawDelta(-dx)
                                                }
                                                change.consume()
                                            }
                                        }
                                        isDraggingPresets = false
                                    }
                                }
                                .horizontalScroll(presetsScrollState),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EqualizerPreset.entries.forEach { preset ->
                                val isSelected = selectedPreset == preset
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isSelected) PrimaryPink else SearchBg)
                                        .clickable { onSelectPreset(preset) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = SharedLoc.get(lang, preset.labelKey),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else TextSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                scrollScope.launch { presetsScrollState.animateScrollBy(220f) }
                            },
                            enabled = canScrollRight,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = if (canScrollRight) TextPrimary else TextMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (presetsScrollState.maxValue > 0) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalScrollbar(
                            adapter = rememberScrollbarAdapter(presetsScrollState),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 38.dp)
                                .height(6.dp),
                            style = ScrollbarStyle(
                                minimalHeight = 24.dp,
                                thickness = 4.dp,
                                shape = RoundedCornerShape(50),
                                hoverDurationMillis = 200,
                                unhoverColor = TextMuted.copy(alpha = 0.35f),
                                hoverColor = PrimaryPink.copy(alpha = 0.85f)
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 12 vertical faders
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (i in 0 until EQUALIZER_BAND_COUNT) {
                    val value = gains.getOrElse(i) { 0f }
                    DesktopEqFader(
                        label = EQUALIZER_BAND_LABELS[i],
                        valueDb = value,
                        enabled = enabled,
                        onChange = { onBandChange(i, it) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopEqFader(
    label: String,
    valueDb: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor = SearchBg
    val activeColor = if (enabled) PrimaryPink else TextMuted
    val thumbColor = if (enabled) LightPink else TextSecondary
    val zeroColor = TextMuted.copy(alpha = 0.5f)
    val range = EQUALIZER_MAX_DB - EQUALIZER_MIN_DB

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val rounded = valueDb.roundToInt()
        Text(
            text = if (rounded > 0) "+$rounded" else "$rounded",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled && rounded != 0) PrimaryPink else TextMuted
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(enabled) {
                    detectTapGestures(
                        onDoubleTap = { onChange(0f) },
                        onTap = { offset ->
                            val frac = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onChange((EQUALIZER_MIN_DB + frac * range).coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB))
                        }
                    )
                }
                .pointerInput(enabled) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val frac = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onChange((EQUALIZER_MIN_DB + frac * range).coerceIn(EQUALIZER_MIN_DB, EQUALIZER_MAX_DB))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                val cx = size.width * 0.5f
                val trackW = 6.dp.toPx()
                val h = size.height
                val zeroY = h * 0.5f
                val norm = ((valueDb - EQUALIZER_MIN_DB) / range).coerceIn(0f, 1f)
                val thumbY = h * (1f - norm)

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(cx - trackW / 2f, 0f),
                    size = Size(trackW, h),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                drawLine(
                    color = zeroColor,
                    start = Offset(cx - 10.dp.toPx(), zeroY),
                    end = Offset(cx + 10.dp.toPx(), zeroY),
                    strokeWidth = 1.dp.toPx()
                )

                val fillTop = minOf(thumbY, zeroY)
                val fillH = kotlin.math.abs(thumbY - zeroY)
                if (fillH > 1f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(cx - trackW / 2f, fillTop),
                        size = Size(trackW, fillH),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                    )
                }

                drawCircle(
                    color = thumbColor,
                    radius = 7.dp.toPx(),
                    center = Offset(cx, thumbY)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextSecondary,
            fontWeight = FontWeight.Medium
        )
    }
}
