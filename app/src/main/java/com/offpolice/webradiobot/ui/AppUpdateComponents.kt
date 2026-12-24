package com.offpolice.webradiobot.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.offpolice.webradiobot.shared.UpdateDownloadPhase
import com.offpolice.webradiobot.shared.UpdateKind
import com.offpolice.webradiobot.shared.UpdateUtils
import com.offpolice.webradiobot.ui.theme.ActiveCardBg
import com.offpolice.webradiobot.ui.theme.CardBg
import com.offpolice.webradiobot.ui.theme.PrimaryPink
import com.offpolice.webradiobot.ui.theme.SearchBg
import com.offpolice.webradiobot.ui.theme.TextMuted
import com.offpolice.webradiobot.ui.theme.TextPrimary
import com.offpolice.webradiobot.ui.theme.TextSecondary
import com.offpolice.webradiobot.updater.UpdateState

private val DialogShape = RoundedCornerShape(24.dp)
private val ChipShape = RoundedCornerShape(12.dp)

@Composable
private fun UpdateKindBadge(kind: UpdateKind) {
    val (bgColor, textColor) = when (kind) {
        UpdateKind.MAJOR -> Color(0x33E91E63) to PrimaryPink
        UpdateKind.MINOR -> Color(0x26F06292) to Color(0xFFF48FB1)
        UpdateKind.PATCH -> Color(0x2629B6F6) to Color(0xFF4FC3F7)
        UpdateKind.MICRO_PATCH -> Color(0x26FFA726) to Color(0xFFFFB74D)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, textColor.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = stringLoc(UpdateUtils.kindLabelKey(kind)),
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
fun AppUpdateDialog(
    updateState: UpdateState,
    onDismiss: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    when (updateState) {
        is UpdateState.UpdateAvailable -> {
            Dialog(
                onDismissRequest = onDismiss,
                properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
            ) {
                Surface(
                    shape = DialogShape,
                    color = CardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .border(1.dp, TextPrimary.copy(alpha = 0.12f), DialogShape)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(ActiveCardBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = PrimaryPink,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        UpdateKindBadge(updateState.updateKind)
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringLoc("new_version_available"),
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .clip(ChipShape)
                                .background(SearchBg.copy(alpha = 0.65f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "v${updateState.currentVersion.trim().trimStart('v', 'V')}",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = PrimaryPink,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "v${updateState.newVersion.trim().trimStart('v', 'V')}",
                                color = PrimaryPink,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (updateState.apkAsset != null && updateState.apkAsset.size > 0L) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${stringLoc("update_size")}: ${UpdateUtils.formatBytes(updateState.apkAsset.size)}",
                                    color = TextMuted,
                                    fontSize = 12.sp
                                )
                                if (!updateState.expectedSha256.isNullOrBlank()) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = stringLoc("update_verified_sha"),
                                        tint = Color(0xFF4CAF50),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val changelog = UpdateUtils.stripLinksFromText(updateState.release.body.orEmpty())
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SearchBg.copy(alpha = 0.55f))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = stringLoc("changelog_title"),
                                color = PrimaryPink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = changelog.ifEmpty { stringLoc("no_changelog") },
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier
                                    .heightIn(max = 140.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        if (updateState.apkAsset != null) {
                            Button(
                                onClick = onStartDownload,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PrimaryPink,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("update_now_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringLoc("update_now"),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        } else {
                            Text(
                                text = stringLoc("no_apk_found"),
                                color = TextMuted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = stringLoc("update_later"),
                                color = TextMuted,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        is UpdateState.Downloading -> {
            val animatedProgress by animateFloatAsState(
                targetValue = updateState.percentage.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 180),
                label = "update_progress"
            )
            val phaseLabel = when (updateState.phase) {
                UpdateDownloadPhase.CONNECTING -> stringLoc("update_phase_connecting")
                UpdateDownloadPhase.DOWNLOADING -> stringLoc("update_phase_downloading")
                UpdateDownloadPhase.VERIFYING -> stringLoc("update_phase_verifying")
                UpdateDownloadPhase.READY -> stringLoc("update_phase_ready")
            }

            Dialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
            ) {
                Surface(
                    shape = DialogShape,
                    color = CardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .border(1.dp, TextPrimary.copy(alpha = 0.12f), DialogShape)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            color = PrimaryPink,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(44.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        UpdateKindBadge(updateState.updateKind)
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = phaseLabel,
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "v${updateState.version.trim().trimStart('v', 'V')}",
                            color = PrimaryPink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        if (updateState.phase == UpdateDownloadPhase.CONNECTING || updateState.phase == UpdateDownloadPhase.VERIFYING) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = PrimaryPink,
                                trackColor = SearchBg
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = PrimaryPink,
                                trackColor = SearchBg
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val percentText = "${(animatedProgress * 100f).toInt().coerceIn(0, 100)}%"
                            Text(
                                text = percentText,
                                color = PrimaryPink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )

                            val metaParts = buildList {
                                if (updateState.totalBytes > 0L) {
                                    add("${UpdateUtils.formatBytes(updateState.downloadedBytes)} / ${UpdateUtils.formatBytes(updateState.totalBytes)}")
                                } else if (updateState.downloadedBytes > 0L) {
                                    add(UpdateUtils.formatBytes(updateState.downloadedBytes))
                                }
                                val speed = UpdateUtils.formatSpeed(updateState.speedBytesPerSec)
                                if (speed.isNotEmpty()) add(speed)
                                val eta = UpdateUtils.formatEta(updateState.etaSeconds)
                                if (eta.isNotEmpty()) add(eta)
                            }
                            if (metaParts.isNotEmpty()) {
                                Text(
                                    text = metaParts.joinToString(" • "),
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        OutlinedButton(
                            onClick = onCancelDownload,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = stringLoc("btn_cancel"),
                                color = TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        is UpdateState.ReadyToInstall -> {
            Dialog(
                onDismissRequest = onDismiss,
                properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
            ) {
                Surface(
                    shape = DialogShape,
                    color = CardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .border(1.dp, TextPrimary.copy(alpha = 0.12f), DialogShape)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0x224CAF50)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        UpdateKindBadge(updateState.updateKind)
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringLoc("update_downloaded"),
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "v${updateState.version.trim().trimStart('v', 'V')}",
                            color = PrimaryPink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0x1E4CAF50))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringLoc(if (updateState.sha256Verified) "update_verified_sha" else "update_verified_package"),
                                color = Color(0xFF66BB6A),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = onInstall,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryPink,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("install_btn")
                        ) {
                            Text(
                                text = stringLoc("install_update"),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = stringLoc("btn_cancel"),
                                color = TextMuted,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        is UpdateState.UpToDate -> {
            if (updateState.isManualCheck) {
                Dialog(onDismissRequest = onDismiss) {
                    Surface(
                        shape = DialogShape,
                        color = CardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .border(1.dp, TextPrimary.copy(alpha = 0.12f), DialogShape)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringLoc("latest_version_installed"),
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "v${updateState.currentVersion.trim().trimStart('v', 'V')}",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(containerColor = SearchBg),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("OK", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        is UpdateState.Error -> {
            if (updateState.isManualCheck) {
                Dialog(onDismissRequest = onDismiss) {
                    Surface(
                        shape = DialogShape,
                        color = CardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .border(1.dp, TextPrimary.copy(alpha = 0.12f), DialogShape)
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFE57373),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringLoc("update_error"),
                                color = TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val sanitizedError = UpdateUtils.stripLinksFromText(updateState.message)
                            if (sanitizedError.isNotEmpty()) {
                                Text(
                                    text = sanitizedError,
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            if (onRetry != null && updateState.retryRelease != null && updateState.retryAsset != null) {
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryPink,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(stringLoc("retry_download"), fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("OK", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        else -> {}
    }
}

@Composable
fun SettingsUpdateSection(
    updateState: UpdateState,
    onCheckForUpdates: () -> Unit,
    modifier: Modifier = Modifier,
    currentVersion: String = ""
) {
    val isChecking = updateState is UpdateState.Checking

    Button(
        onClick = onCheckForUpdates,
        enabled = !isChecking,
        colors = ButtonDefaults.buttonColors(
            containerColor = CardBg,
            contentColor = TextPrimary,
            disabledContainerColor = CardBg,
            disabledContentColor = TextMuted
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .border(1.dp, TextPrimary.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .testTag("check_updates_button")
    ) {
        if (isChecking) {
            CircularProgressIndicator(
                color = PrimaryPink,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringLoc("checking_updates"),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondary
            )
        } else {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = PrimaryPink,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringLoc("check_updates"),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
        }
    }
}
