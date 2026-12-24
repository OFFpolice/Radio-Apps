package com.offpolice.webradiobot.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
                .width(460.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(CardBg)
                .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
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
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(PrimaryPink.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                SharedLoc.get(lang, "new_version_available"),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                "v${updateState.currentVersion} → ${updateState.newVersion}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryPink
                            )
                        }
                    }

                    updateState.installerAsset?.let { asset ->
                        if (asset.size > 0L) {
                            Text(
                                "${SharedLoc.get(lang, "update_size")}: ${DesktopUpdateManager.formatBytes(asset.size)}",
                                fontSize = 12.sp,
                                color = TextSecondary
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
                            SharedLoc.get(lang, "changelog_title"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryPink
                        )
                        Text(
                            changelog.ifBlank { SharedLoc.get(lang, "no_changelog") },
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = TextSecondary
                        )
                    }

                    if (updateState.installerAsset == null) {
                        Text(
                            SharedLoc.get(lang, "no_exe_found"),
                            fontSize = 12.sp,
                            color = Color(0xFFFF8A65)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(SharedLoc.get(lang, "update_later"), color = TextSecondary)
                        }
                        if (updateState.installerAsset != null) {
                            Button(
                                onClick = { onStartDownload(updateState.release, updateState.installerAsset) },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) {
                                Text(SharedLoc.get(lang, "update_now"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                is DesktopUpdateState.Downloading -> {
                    val pct = (updateState.percentage * 100f).roundToInt().coerceIn(0, 100)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(PrimaryPink.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                SharedLoc.get(lang, "downloading_update"),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(updateState.version, fontSize = 12.sp, color = PrimaryPink)
                        }
                        Text("$pct%", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PrimaryPink)
                    }

                    LinearProgressIndicator(
                        progress = { updateState.percentage.coerceIn(0f, 1f) },
                        color = PrimaryPink,
                        trackColor = SearchBg,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )

                    val sizeLine = if (updateState.totalBytes > 0L) {
                        "${DesktopUpdateManager.formatBytes(updateState.downloadedBytes)} / ${DesktopUpdateManager.formatBytes(updateState.totalBytes)}"
                    } else {
                        DesktopUpdateManager.formatBytes(updateState.downloadedBytes)
                    }
                    Text(sizeLine, fontSize = 12.sp, color = TextSecondary)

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
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(Color(0x224CAF50)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                SharedLoc.get(lang, "update_downloaded"),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(updateState.version, fontSize = 12.sp, color = PrimaryPink)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(SharedLoc.get(lang, "update_later"), color = TextSecondary)
                        }
                        Button(
                            onClick = { onInstall(updateState) },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(SharedLoc.get(lang, "install_update"), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                is DesktopUpdateState.UpToDate -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(Color(0x224CAF50)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                SharedLoc.get(lang, "latest_version_installed"),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                "${SharedLoc.get(lang, "current_version")}: v${updateState.currentVersion}",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryPink, contentColor = Color.White),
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
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(Color(0x22FF5252)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                SharedLoc.get(lang, "update_error"),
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
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryPink, contentColor = Color.White),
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
