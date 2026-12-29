package com.offpolice.webradiobot.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.offpolice.webradiobot.shared.SharedLanguageSetting
import com.offpolice.webradiobot.shared.SharedLoc
import kotlin.math.roundToInt

@Composable
fun DesktopUpdateDialog(
    updateState: DesktopUpdateState,
    lang: SharedLanguageSetting,
    onDismiss: () -> Unit,
    onStartDownload: (DesktopGithubRelease, DesktopGithubAsset) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (DesktopUpdateState.ReadyToInstall) -> Unit
) {
    val shouldShow = when (updateState) {
        is DesktopUpdateState.UpdateAvailable -> true
        is DesktopUpdateState.Downloading -> true
        is DesktopUpdateState.ReadyToInstall -> true
        is DesktopUpdateState.UpToDate -> updateState.isManualCheck
        is DesktopUpdateState.Error -> updateState.isManualCheck
        else -> false
    }
    if (!shouldShow) return

    Dialog(
        onDismissRequest = {
            if (updateState !is DesktopUpdateState.Downloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = updateState !is DesktopUpdateState.Downloading,
            dismissOnClickOutside = updateState !is DesktopUpdateState.Downloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .width(500.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.1f), RoundedCornerShape(22.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (updateState) {
                is DesktopUpdateState.UpdateAvailable -> {
                    val changelog = remember(updateState.release.body) {
                        DesktopUpdateManager.stripLinksFromText(updateState.release.body.orEmpty())
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(PrimaryPink.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdateAlt,
                                contentDescription = null,
                                tint = PrimaryPink,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = SharedLoc.get(lang, "new_version_available"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SearchBg.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "v${updateState.currentVersion.trim().trimStart('v', 'V')}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = PrimaryPink,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "v${updateState.newVersion.trim().trimStart('v', 'V')}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryPink
                        )
                        updateState.installerAsset?.takeIf { it.size > 0L }?.let { asset ->
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = DesktopUpdateManager.formatBytes(asset.size),
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                    }

                    HorizontalDivider(color = DividerColor)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SearchBg.copy(alpha = 0.55f))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = SharedLoc.get(lang, "changelog_title"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryPink
                        )
                        Text(
                            text = changelog.ifBlank { SharedLoc.get(lang, "no_changelog") },
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = TextSecondary
                        )
                    }

                    if (updateState.installerAsset == null) {
                        Text(
                            text = SharedLoc.get(lang, "no_exe_found"),
                            fontSize = 12.sp,
                            color = Color(0xFFFF8A65)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.75f).heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = SharedLoc.get(lang, "update_later"),
                                color = TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (updateState.installerAsset != null) {
                            Button(
                                onClick = {
                                    onStartDownload(updateState.release, updateState.installerAsset)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryPink,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1.25f).heightIn(min = 44.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = SharedLoc.get(lang, "update_now"),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                is DesktopUpdateState.Downloading -> {
                    val animatedProgress by animateFloatAsState(
                        targetValue = updateState.percentage.coerceIn(0f, 1f),
                        animationSpec = tween(durationMillis = 160)
                    )
                    val pct = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(PrimaryPink.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = PrimaryPink,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = SharedLoc.get(lang, "downloading_update"),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "v${updateState.version.trim().trimStart('v', 'V')}",
                                fontSize = 12.sp,
                                color = PrimaryPink
                            )
                        }
                        if (updateState.totalBytes > 0L) {
                            Text(
                                text = "$pct%",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPink
                            )
                        }
                    }

                    if (updateState.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            color = PrimaryPink,
                            trackColor = SearchBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = PrimaryPink,
                            trackColor = SearchBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }

                    val sizeLabel = when {
                        updateState.totalBytes > 0L ->
                            "${DesktopUpdateManager.formatBytes(updateState.downloadedBytes)} / ${DesktopUpdateManager.formatBytes(updateState.totalBytes)}"
                        updateState.downloadedBytes > 0L ->
                            DesktopUpdateManager.formatBytes(updateState.downloadedBytes)
                        else -> ""
                    }
                    if (sizeLabel.isNotEmpty()) {
                        Text(
                            text = sizeLabel,
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }

                    OutlinedButton(
                        onClick = onCancelDownload,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text(SharedLoc.get(lang, "btn_cancel"), color = TextSecondary)
                    }
                }

                is DesktopUpdateState.ReadyToInstall -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color(0x224CAF50)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = SharedLoc.get(lang, "update_downloaded"),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "v${updateState.version.trim().trimStart('v', 'V')}",
                                fontSize = 12.sp,
                                color = PrimaryPink
                            )
                        }
                    }

                    if (updateState.isSelfUpdate) {
                        Text(
                            text = SharedLoc.get(lang, "instant_update_hint"),
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.weight(0.68f).heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = SharedLoc.get(lang, "update_later"),
                                color = TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        Button(
                            onClick = { onInstall(updateState) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryPink,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1.32f).heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = SharedLoc.get(
                                    lang,
                                    if (updateState.isSelfUpdate) "restart_and_update" else "install_update"
                                ),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                is DesktopUpdateState.UpToDate -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0x224CAF50)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = SharedLoc.get(lang, "latest_version_installed"),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "${SharedLoc.get(lang, "current_version")}: v${updateState.currentVersion}",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SecondaryPink,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text(SharedLoc.get(lang, "ok"), fontWeight = FontWeight.SemiBold)
                    }
                }

                is DesktopUpdateState.Error -> {
                    val cleanMsg = remember(updateState.message) {
                        DesktopUpdateManager.stripLinksFromText(updateState.message)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color(0x22FF5252)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = SharedLoc.get(lang, "update_error"),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            if (cleanMsg.isNotBlank()) {
                                Text(cleanMsg, fontSize = 12.sp, color = TextSecondary)
                            }
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SecondaryPink,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text(SharedLoc.get(lang, "ok"), fontWeight = FontWeight.SemiBold)
                    }
                }

                else -> {}
            }
        }
    }
}
