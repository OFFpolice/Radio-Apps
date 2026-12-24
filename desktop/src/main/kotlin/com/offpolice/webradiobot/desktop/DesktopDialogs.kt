package com.offpolice.webradiobot.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.offpolice.webradiobot.shared.SharedLanguageSetting
import com.offpolice.webradiobot.shared.SharedLegalDocType
import com.offpolice.webradiobot.shared.SharedLoc
import com.offpolice.webradiobot.shared.WebRadioLinks
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

fun openSystemBrowser(url: String) {
    try {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
        }
    } catch (_: Exception) {
    }
}

fun copyToClipboard(text: String) {
    try {
        val sel = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, sel)
    } catch (_: Exception) {
    }
}

@Composable
fun DesktopTrackActionsDialog(
    query: String,
    lang: SharedLanguageSetting,
    onDismiss: () -> Unit
) {
    var copied by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = SharedLoc.get(lang, "track_actions_title"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = query,
                        fontSize = 12.sp,
                        color = PrimaryPink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = TextSecondary)
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(8.dp))

            ActionRow(
                icon = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                iconTint = if (copied) Color(0xFF4CAF50) else PrimaryPink,
                label = SharedLoc.get(lang, if (copied) "action_copied" else "action_copy")
            ) {
                copyToClipboard(query)
                copied = true
            }
            ActionRow(
                icon = Icons.Default.Search,
                iconTint = Color(0xFF4285F4),
                label = SharedLoc.get(lang, "action_search_google")
            ) {
                openSystemBrowser(WebRadioLinks.googleSearch(query))
                onDismiss()
            }
            ActionRow(
                icon = Icons.Default.PlayArrow,
                iconTint = Color(0xFFFF0000),
                label = SharedLoc.get(lang, "action_search_youtube")
            ) {
                openSystemBrowser(WebRadioLinks.youtubeSearch(query))
                onDismiss()
            }
            ActionRow(
                icon = Icons.Default.LibraryMusic,
                iconTint = Color(0xFFFF2D55),
                label = SharedLoc.get(lang, "action_search_yt_music")
            ) {
                openSystemBrowser(WebRadioLinks.youtubeMusicSearch(query))
                onDismiss()
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(SearchBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
    }
}

@Composable
fun DesktopLegalDocumentDialog(
    type: SharedLegalDocType,
    lang: SharedLanguageSetting,
    onDismiss: () -> Unit
) {
    val doc = remember(type, lang) { SharedLoc.legalDocument(type, lang) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (type == SharedLegalDocType.PRIVACY_POLICY) {
                        Icons.Outlined.PrivacyTip
                    } else {
                        Icons.Outlined.Description
                    },
                    contentDescription = null,
                    tint = PrimaryPink,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(doc.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(doc.updatedLabel, fontSize = 11.sp, color = TextMuted)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = TextSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                doc.sections.forEach { sec ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(sec.heading, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text(sec.body, fontSize = 13.sp, lineHeight = 19.sp, color = TextSecondary)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SecondaryPink, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Text(SharedLoc.get(lang, "legal_close"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun DesktopLegalConsentDialog(
    lang: SharedLanguageSetting,
    onAccept: () -> Unit
) {
    var checked by remember { mutableStateOf(false) }
    var previewType by remember { mutableStateOf<SharedLegalDocType?>(null) }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(PrimaryPink.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(
                SharedLoc.get(lang, "legal_consent_title"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                SharedLoc.get(lang, "legal_consent_body"),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SearchBg.copy(alpha = 0.55f))
            ) {
                LegalLinkRow(Icons.Outlined.PrivacyTip, SharedLoc.get(lang, "privacy_policy")) {
                    previewType = SharedLegalDocType.PRIVACY_POLICY
                }
                HorizontalDivider(color = DividerColor, modifier = Modifier.padding(horizontal = 14.dp))
                LegalLinkRow(Icons.Outlined.Description, SharedLoc.get(lang, "terms_of_use")) {
                    previewType = SharedLegalDocType.TERMS_OF_USE
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { checked = !checked }
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = PrimaryPink,
                        uncheckedColor = TextMuted,
                        checkmarkColor = Color.White
                    )
                )
                Text(
                    SharedLoc.get(lang, "legal_consent_checkbox"),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = TextPrimary
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAccept,
                enabled = checked,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryPink,
                    contentColor = Color.White,
                    disabledContainerColor = SearchBg,
                    disabledContentColor = TextMuted
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Text(SharedLoc.get(lang, "legal_consent_accept"), fontWeight = FontWeight.Bold)
            }
        }
    }

    previewType?.let {
        DesktopLegalDocumentDialog(type = it, lang = lang, onDismiss = { previewType = null })
    }
}

@Composable
private fun LegalLinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = PrimaryPink, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
    }
}

data class DesktopLanguageOption(
    val setting: SharedLanguageSetting,
    val labelKey: String,
    val nativeSubtitle: String? = null,
    val hintKey: String? = null
)

val desktopLanguageOptions: List<DesktopLanguageOption> = listOf(
    DesktopLanguageOption(SharedLanguageSetting.AUTO, "language_auto", hintKey = "language_default_hint"),
    DesktopLanguageOption(SharedLanguageSetting.EN, "language_en", nativeSubtitle = "English"),
    DesktopLanguageOption(SharedLanguageSetting.RU, "language_ru", nativeSubtitle = "Русский"),
    DesktopLanguageOption(SharedLanguageSetting.UK, "language_uk", nativeSubtitle = "Українська"),
    DesktopLanguageOption(SharedLanguageSetting.JA, "language_ja", nativeSubtitle = "日本語"),
    DesktopLanguageOption(SharedLanguageSetting.KO, "language_ko", nativeSubtitle = "한국어"),
    DesktopLanguageOption(SharedLanguageSetting.ZH_CN, "language_zh_cn", nativeSubtitle = "简体中文"),
    DesktopLanguageOption(SharedLanguageSetting.ZH_TW, "language_zh_tw", nativeSubtitle = "繁體中文")
)

@Composable
fun DesktopLanguageDialog(
    selected: SharedLanguageSetting,
    onSelect: (SharedLanguageSetting) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .heightIn(max = 580.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(PrimaryPink.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = PrimaryPink,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = SharedLoc.get(selected, "setting_language"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = SharedLoc.get(selected, "legal_close"),
                        tint = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                desktopLanguageOptions.forEach { option ->
                    val isSelected = option.setting == selected
                    val interactionSource = remember { MutableInteractionSource() }
                    val isHovered by interactionSource.collectIsHoveredAsState()
                    val rowBg = when {
                        isSelected -> PrimaryPink.copy(alpha = 0.13f)
                        isHovered -> TextPrimary.copy(alpha = 0.06f)
                        else -> Color.Transparent
                    }
                    val subtitle = option.hintKey?.let { SharedLoc.get(selected, it) }
                        ?: option.nativeSubtitle?.takeIf { !it.equals(SharedLoc.get(selected, option.labelKey), ignoreCase = true) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(rowBg)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) PrimaryPink.copy(alpha = 0.35f) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .hoverable(interactionSource)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                onSelect(option.setting)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelect(option.setting) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = PrimaryPink,
                                unselectedColor = TextSecondary
                            )
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = SharedLoc.get(selected, option.labelKey),
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) PrimaryPink else TextPrimary
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    fontSize = 11.sp,
                                    color = TextMuted
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = PrimaryPink,
                                modifier = Modifier.padding(end = 6.dp).size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SecondaryPink, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Text(SharedLoc.get(selected, "legal_close"), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
