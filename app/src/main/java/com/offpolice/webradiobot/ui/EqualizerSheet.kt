package com.offpolice.webradiobot.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offpolice.webradiobot.R
import com.offpolice.webradiobot.player.EQUALIZER_BAND_COUNT
import com.offpolice.webradiobot.player.EQUALIZER_BAND_LABELS
import com.offpolice.webradiobot.player.EQUALIZER_MAX_DB
import com.offpolice.webradiobot.player.EQUALIZER_MIN_DB
import com.offpolice.webradiobot.player.EqualizerPreset
import com.offpolice.webradiobot.ui.theme.CardBg
import com.offpolice.webradiobot.ui.theme.LightPink
import com.offpolice.webradiobot.ui.theme.PrimaryPink
import com.offpolice.webradiobot.ui.theme.SearchBg
import com.offpolice.webradiobot.ui.theme.SecondaryPink
import com.offpolice.webradiobot.ui.theme.TextMuted
import com.offpolice.webradiobot.ui.theme.TextPrimary
import com.offpolice.webradiobot.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.roundToInt

private val EqSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val EqPresetChipShape = RoundedCornerShape(50)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    state: EqualizerUiState,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onReset: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = EqSheetShape,
        containerColor = CardBg,
        contentColor = TextPrimary,
        modifier = Modifier.testTag("equalizer_sheet")
    ) {
        val contentAlpha by animateFloatAsState(
            targetValue = if (state.enabled) 1f else 0.48f,
            animationSpec = tween(durationMillis = 220),
            label = "eq_content_alpha"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            // Header row: icon, title/status, reset button, power toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SearchBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (state.enabled) R.drawable.ic_equalizer_filled else R.drawable.ic_equalizer_outlined
                        ),
                        contentDescription = stringLoc("eq_title"),
                        tint = if (state.enabled) PrimaryPink else TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringLoc("eq_title"),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = if (state.enabled) stringLoc("eq_enabled") else stringLoc("eq_disabled"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.enabled) PrimaryPink else TextMuted
                    )
                }

                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("eq_reset_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = stringLoc("eq_reset"),
                        tint = TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Switch(
                    checked = state.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PrimaryPink,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = SearchBg,
                        uncheckedBorderColor = TextMuted.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.testTag("eq_enabled_switch")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Presets row
            val presets = remember { EqualizerPreset.entries.toList() }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(
                    items = presets,
                    key = { it.name }
                ) { preset ->
                    val isSelected = state.preset == preset && (state.enabled || preset == EqualizerPreset.FLAT)
                    val isCustom = preset == EqualizerPreset.CUSTOM
                    val chipBg by animateColorAsState(
                        targetValue = when {
                            isSelected && state.enabled -> PrimaryPink
                            isSelected -> SecondaryPink.copy(alpha = 0.35f)
                            else -> SearchBg.copy(alpha = 0.7f)
                        },
                        label = "eq_preset_bg"
                    )
                    val chipText = when {
                        isSelected && state.enabled -> Color.White
                        isCustom && !isSelected -> TextMuted
                        else -> TextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(EqPresetChipShape)
                            .background(chipBg)
                            .border(
                                width = 1.dp,
                                color = if (isSelected && state.enabled) PrimaryPink else Color.Transparent,
                                shape = EqPresetChipShape
                            )
                            .clickable(enabled = !isCustom) { onSelectPreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("eq_preset_${preset.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringLoc(preset.labelKey),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = chipText,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 12 vertical fader sliders (scrollable on phones, full width on tablets/landscape)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(contentAlpha)
            ) {
                val minBandWidth = 48.dp
                val horizontalPadding = 12.dp
                val availableForBands = maxWidth - horizontalPadding * 2
                val fitsAll = availableForBands >= minBandWidth * EQUALIZER_BAND_COUNT
                val bandWidth: Dp = if (fitsAll) {
                    availableForBands / EQUALIZER_BAND_COUNT
                } else {
                    minBandWidth
                }

                val rowModifier = if (fitsAll) {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPadding)
                }

                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (index in 0 until EQUALIZER_BAND_COUNT) {
                        val gain = state.bandGains.getOrElse(index) { 0f }
                        EqualizerBandFader(
                            bandIndex = index,
                            label = EQUALIZER_BAND_LABELS[index],
                            gainDb = gain,
                            enabled = state.enabled,
                            width = bandWidth,
                            sliderHeight = 168.dp,
                            onGainChange = { newGain -> onBandGainChange(index, newGain) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Scale range hint
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "-12 dB",
                    fontSize = 10.sp,
                    color = TextMuted
                )
                Text(
                    text = "0 dB",
                    fontSize = 10.sp,
                    color = TextMuted
                )
                Text(
                    text = "+12 dB",
                    fontSize = 10.sp,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun EqualizerBandFader(
    bandIndex: Int,
    label: String,
    gainDb: Float,
    enabled: Boolean,
    width: Dp,
    sliderHeight: Dp,
    onGainChange: (Float) -> Unit
) {
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val roundedDb = gainDb.roundToInt()
    val dbText = when {
        roundedDb > 0 -> "+$roundedDb"
        roundedDb < 0 -> "$roundedDb"
        else -> "0"
    }

    val trackBg = SearchBg
    val activeFillColor = if (enabled) PrimaryPink else TextMuted
    val thumbColor = if (enabled) PrimaryPink else TextMuted
    val tickColor = TextMuted.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .width(width)
            .testTag("eq_band_$bandIndex"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = dbText,
            fontSize = 11.sp,
            fontWeight = if (roundedDb != 0) FontWeight.Bold else FontWeight.Medium,
            color = if (roundedDb != 0 && enabled) PrimaryPink else TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .width(width)
                .height(sliderHeight)
                .pointerInput(bandIndex) {
                    detectTapGestures(
                        onDoubleTap = {
                            currentOnGainChange(0f)
                        },
                        onTap = { offset ->
                            val padPx = 12.dp.toPx()
                            val usable = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val frac = 1f - ((offset.y - padPx) / usable).coerceIn(0f, 1f)
                            val db = EQUALIZER_MIN_DB + frac * (EQUALIZER_MAX_DB - EQUALIZER_MIN_DB)
                            currentOnGainChange(db)
                        }
                    )
                }
                .pointerInput(bandIndex) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            val padPx = 12.dp.toPx()
                            val usable = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val frac = 1f - ((startOffset.y - padPx) / usable).coerceIn(0f, 1f)
                            val db = EQUALIZER_MIN_DB + frac * (EQUALIZER_MAX_DB - EQUALIZER_MIN_DB)
                            currentOnGainChange(db)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val padPx = 12.dp.toPx()
                            val usable = (size.height - padPx * 2f).coerceAtLeast(1f)
                            val frac = 1f - ((change.position.y - padPx) / usable).coerceIn(0f, 1f)
                            val db = EQUALIZER_MIN_DB + frac * (EQUALIZER_MAX_DB - EQUALIZER_MIN_DB)
                            currentOnGainChange(db)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .width(width)
                    .height(sliderHeight)
            ) {
                val centerX = size.width * 0.5f
                val padY = 12.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val centerY = padY + usableH * 0.5f
                val trackW = 5.dp.toPx()
                val trackRadius = CornerRadius(trackW * 0.5f, trackW * 0.5f)

                // Background rail
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(centerX - trackW * 0.5f, padY),
                    size = Size(trackW, usableH),
                    cornerRadius = trackRadius
                )

                // Subtle center 0 dB tick
                drawLine(
                    color = tickColor,
                    start = Offset(centerX - 10.dp.toPx(), centerY),
                    end = Offset(centerX + 10.dp.toPx(), centerY),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Thumb position mapped from -12..+12 dB
                val norm = ((gainDb - EQUALIZER_MIN_DB) / (EQUALIZER_MAX_DB - EQUALIZER_MIN_DB)).coerceIn(0f, 1f)
                val thumbY = padY + (1f - norm) * usableH

                // Active fill growing from center 0 dB line to thumb
                val fillTop = minOf(thumbY, centerY)
                val fillHeight = abs(thumbY - centerY)
                if (fillHeight > 1f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(LightPink.copy(alpha = if (enabled) 1f else 0.5f), activeFillColor)
                        ),
                        topLeft = Offset(centerX - trackW * 0.5f, fillTop),
                        size = Size(trackW, fillHeight),
                        cornerRadius = trackRadius
                    )
                }

                // Soft glow halo around thumb
                drawCircle(
                    color = thumbColor.copy(alpha = if (enabled) 0.22f else 0.08f),
                    radius = 12.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )

                // Thumb outer circle
                drawCircle(
                    color = thumbColor,
                    radius = 8.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )

                // Thumb inner dot
                drawCircle(
                    color = Color.White,
                    radius = 3.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
