package com.offpolice.webradiobot.desktop.installer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.offpolice.webradiobot.desktop.ActiveCardBg
import com.offpolice.webradiobot.desktop.CardBg
import com.offpolice.webradiobot.desktop.DarkBg
import com.offpolice.webradiobot.desktop.DesktopAudioPlayer
import com.offpolice.webradiobot.desktop.DesktopBuildInfo
import com.offpolice.webradiobot.desktop.DesktopRepository
import com.offpolice.webradiobot.desktop.DesktopSpectrumVisualizer
import com.offpolice.webradiobot.desktop.DividerColor
import com.offpolice.webradiobot.desktop.MobileAppIcon
import com.offpolice.webradiobot.desktop.PrimaryPink
import com.offpolice.webradiobot.desktop.SearchBg
import com.offpolice.webradiobot.desktop.TextMuted
import com.offpolice.webradiobot.desktop.TextPrimary
import com.offpolice.webradiobot.desktop.TextSecondary
import com.offpolice.webradiobot.desktop.WebRadioDesktopTheme
import com.offpolice.webradiobot.shared.InstallerStation
import com.offpolice.webradiobot.shared.SharedLanguageSetting
import com.offpolice.webradiobot.shared.SharedLoc
import com.offpolice.webradiobot.shared.SharedPlaybackState
import com.offpolice.webradiobot.shared.SharedStation
import com.offpolice.webradiobot.shared.SharedThemeSetting
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.JFileChooser
import kotlin.math.roundToInt

private enum class InstallerStep { WELCOME, OPTIONS, INSTALLING, DONE, ERROR }

/**
 * Branded Desktop Setup Wizard repeating WebRadioBot's exact dark/pink aesthetic,
 * rounded undecorated title bar, and app icon — featuring a built-in live mini-player
 * with ONLY ONE station: MANGORADIO.
 */
@Composable
fun DesktopInstallerApp(
    windowScope: WindowScope,
    appIcon: ImageBitmap?,
    repository: DesktopRepository,
    player: DesktopAudioPlayer,
    onMinimize: () -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val savedPrefs = remember { repository.loadPrefs() }
    val themeSetting = remember {
        runCatching { SharedThemeSetting.valueOf(savedPrefs.theme) }.getOrDefault(SharedThemeSetting.DARK)
    }
    val lang = remember {
        runCatching { SharedLanguageSetting.valueOf(savedPrefs.language) }.getOrDefault(SharedLanguageSetting.AUTO)
    }

    var step by remember { mutableStateOf(InstallerStep.WELCOME) }
    var installPath by remember { mutableStateOf(DesktopInstallerLogic.defaultInstallDir().absolutePath) }
    var createDesktopShortcut by remember { mutableStateOf(true) }
    var createStartMenuShortcut by remember { mutableStateOf(DesktopInstallerLogic.isWindows()) }
    var launchAfterInstall by remember { mutableStateOf(true) }
    val isBundled = remember { DesktopInstallerLogic.hasBundledPayload() }

    var progress by remember { mutableStateOf(InstallerProgress("installer_preparing", 0f)) }
    var installedExecutable by remember { mutableStateOf<File?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var cancelInstall by remember { mutableStateOf(false) }

    // Single station allowed in the installer: MANGORADIO
    var mangoStation by remember { mutableStateOf<SharedStation>(InstallerStation.defaultStation) }
    val playbackState by player.playbackState.collectAsState()
    val currentArtist by player.currentArtist.collectAsState()
    val currentTrackTitle by player.currentTrackTitle.collectAsState()
    val volume by player.volume.collectAsState()
    val isMuted by player.isMuted.collectAsState()

    LaunchedEffect(Unit) {
        player.setVolume(0.75f)
        mangoStation = DesktopInstallerLogic.resolveMangoRadio(repository)
    }

    val startInstall: () -> Unit = {
        step = InstallerStep.INSTALLING
        cancelInstall = false
        progress = InstallerProgress("installer_preparing", 0f)
        scope.launch {
            val result = DesktopInstallerLogic.performInstall(
                installDir = File(installPath.trim()),
                createDesktopShortcut = createDesktopShortcut,
                createStartMenuShortcut = createStartMenuShortcut,
                isCancelled = { cancelInstall },
                onProgress = { progress = it }
            )
            result.fold(
                onSuccess = { exe ->
                    installedExecutable = exe
                    step = InstallerStep.DONE
                },
                onFailure = { err ->
                    if (cancelInstall || err is InterruptedException) {
                        step = InstallerStep.OPTIONS
                    } else {
                        errorMessage = err.localizedMessage ?: "Unknown error"
                        step = InstallerStep.ERROR
                    }
                }
            )
        }
    }

    WebRadioDesktopTheme(themeSetting = themeSetting) {
        val windowShape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(windowShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(DarkBg, CardBg.copy(alpha = 0.96f), DarkBg)
                    )
                )
                .border(1.dp, DividerColor, windowShape)
        ) {
            // Custom rounded undecorated title bar
            with(windowScope) {
                InstallerTitleBar(
                    appIcon = appIcon,
                    title = SharedLoc.get(lang, "installer_title"),
                    onMinimize = onMinimize,
                    onClose = {
                        cancelInstall = true
                        onClose()
                    }
                )
            }

            // Step indicator bar
            InstallerStepHeader(step = step, lang = lang)
            HorizontalDivider(color = DividerColor)

            // Main wizard content area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 22.dp)
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) }
                ) { activeStep ->
                    when (activeStep) {
                        InstallerStep.WELCOME -> WelcomeStepView(
                            appIcon = appIcon,
                            lang = lang,
                            isBundled = isBundled,
                            onContinue = { step = InstallerStep.OPTIONS }
                        )

                        InstallerStep.OPTIONS -> OptionsStepView(
                            lang = lang,
                            installPath = installPath,
                            onInstallPathChange = { installPath = it },
                            onBrowse = {
                                val chooser = JFileChooser(File(installPath).takeIf { it.exists() }).apply {
                                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                                    dialogTitle = SharedLoc.get(lang, "installer_install_dir")
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    val chosen = chooser.selectedFile
                                    installPath = if (chosen.name.equals("WebRadioBot", ignoreCase = true)) {
                                        chosen.absolutePath
                                    } else {
                                        File(chosen, "WebRadioBot").absolutePath
                                    }
                                }
                            },
                            createDesktopShortcut = createDesktopShortcut,
                            onDesktopShortcutChange = { createDesktopShortcut = it },
                            createStartMenuShortcut = createStartMenuShortcut,
                            onStartMenuShortcutChange = { createStartMenuShortcut = it },
                            showStartMenuOption = DesktopInstallerLogic.isWindows(),
                            launchAfterInstall = launchAfterInstall,
                            onLaunchAfterInstallChange = { launchAfterInstall = it },
                            onBack = { step = InstallerStep.WELCOME },
                            onInstall = startInstall
                        )

                        InstallerStep.INSTALLING -> InstallingStepView(
                            lang = lang,
                            progress = progress,
                            onCancel = { cancelInstall = true }
                        )

                        InstallerStep.DONE -> DoneStepView(
                            lang = lang,
                            installPath = installPath,
                            onLaunchAndClose = {
                                installedExecutable?.let { DesktopInstallerLogic.launchApp(it) }
                                onClose()
                            },
                            onFinish = {
                                if (launchAfterInstall) {
                                    installedExecutable?.let { DesktopInstallerLogic.launchApp(it) }
                                }
                                onClose()
                            }
                        )

                        InstallerStep.ERROR -> ErrorStepView(
                            lang = lang,
                            message = errorMessage,
                            onBack = { step = InstallerStep.OPTIONS },
                            onRetry = startInstall
                        )
                    }
                }
            }

            // Docked Single-Station Live Mini-Player: MANGORADIO
            InstallerMangoPlayerBar(
                station = mangoStation,
                artist = currentArtist,
                trackTitle = currentTrackTitle,
                playbackState = playbackState,
                volume = volume,
                isMuted = isMuted,
                fftCore = player.fftCore,
                lang = lang,
                onTogglePlay = {
                    if (player.currentStation.value == null) {
                        player.play(mangoStation)
                    } else {
                        player.togglePlayPause()
                    }
                },
                onVolumeChange = { player.setVolume(it) },
                onToggleMute = { player.toggleMute() }
            )
        }
    }
}

@Composable
private fun WindowScope.InstallerTitleBar(
    appIcon: ImageBitmap?,
    title: String,
    onMinimize: () -> Unit,
    onClose: () -> Unit
) {
    val topShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(topShape)
            .background(CardBg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WindowDraggableArea(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MobileAppIcon(appIcon = appIcon, size = 18.dp, cornerRadius = 4.dp)
                Spacer(Modifier.width(9.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PrimaryPink.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "v${DesktopBuildInfo.VERSION_NAME}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPink
                    )
                }
            }
        }

        InstallerCaptionButton(Icons.Default.Remove, "Minimize", TextPrimary.copy(alpha = 0.08f), TextPrimary, onMinimize)
        InstallerCaptionButton(Icons.Default.Close, "Close", Color(0xFFE81123), Color.White, onClose)
    }
}

@Composable
private fun InstallerCaptionButton(
    icon: ImageVector,
    contentDescription: String,
    hoverBg: Color,
    hoverTint: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .width(46.dp)
            .fillMaxHeight()
            .hoverable(interactionSource)
            .background(if (hovered) hoverBg else Color.Transparent)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (hovered) hoverTint else TextSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun InstallerStepHeader(step: InstallerStep, lang: SharedLanguageSetting) {
    val currentIndex = when (step) {
        InstallerStep.WELCOME -> 0
        InstallerStep.OPTIONS -> 1
        InstallerStep.INSTALLING, InstallerStep.ERROR -> 2
        InstallerStep.DONE -> 3
    }
    val labels = listOf(
        SharedLoc.get(lang, "installer_step_welcome"),
        SharedLoc.get(lang, "installer_step_options"),
        SharedLoc.get(lang, "installer_step_install"),
        SharedLoc.get(lang, "installer_step_done")
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardBg.copy(alpha = 0.6f))
            .padding(horizontal = 32.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val done = idx < currentIndex
            val active = idx == currentIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                active -> PrimaryPink
                                done -> PrimaryPink.copy(alpha = 0.25f)
                                else -> SearchBg
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(13.dp))
                    } else {
                        Text(
                            text = "${idx + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) Color.White else TextMuted
                        )
                    }
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) TextPrimary else TextMuted
                )
            }
            if (idx < labels.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(if (idx < currentIndex) PrimaryPink.copy(alpha = 0.55f) else DividerColor)
                )
            }
        }
    }
}

@Composable
private fun WelcomeStepView(
    appIcon: ImageBitmap?,
    lang: SharedLanguageSetting,
    isBundled: Boolean,
    onContinue: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(ActiveCardBg)
                    .border(1.dp, PrimaryPink.copy(alpha = 0.35f), RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center
            ) {
                MobileAppIcon(appIcon = appIcon, size = 84.dp, cornerRadius = 20.dp)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "WebRadioBot",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = SharedLoc.get(lang, "installer_welcome_desc"),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = TextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(SearchBg.copy(alpha = 0.8f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color(0xFF4CAF50),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = SharedLoc.get(lang, if (isBundled) "installer_mode_bundled" else "installer_mode_online"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CardBg)
                .border(1.dp, DividerColor, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FeatureRow(Icons.Default.GraphicEq, SharedLoc.get(lang, "installer_feature_audio"))
            FeatureRow(Icons.Default.VerifiedUser, SharedLoc.get(lang, "installer_feature_updates"))
            FeatureRow(Icons.Default.Radio, SharedLoc.get(lang, "installer_feature_radio"))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = onContinue,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Text(SharedLoc.get(lang, "installer_btn_next"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier.size(30.dp).clip(CircleShape).background(PrimaryPink.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(16.dp))
        }
        Text(text, fontSize = 13.sp, color = TextPrimary)
    }
}

@Composable
private fun OptionsStepView(
    lang: SharedLanguageSetting,
    installPath: String,
    onInstallPathChange: (String) -> Unit,
    onBrowse: () -> Unit,
    createDesktopShortcut: Boolean,
    onDesktopShortcutChange: (Boolean) -> Unit,
    createStartMenuShortcut: Boolean,
    onStartMenuShortcutChange: (Boolean) -> Unit,
    showStartMenuOption: Boolean,
    launchAfterInstall: Boolean,
    onLaunchAfterInstallChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onInstall: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    SharedLoc.get(lang, "installer_install_dir").uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPink,
                    letterSpacing = 1.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SearchBg)
                            .border(1.dp, DividerColor, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = installPath,
                            onValueChange = onInstallPathChange,
                            singleLine = true,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(PrimaryPink),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedButton(
                        onClick = onBrowse,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(SharedLoc.get(lang, "installer_browse"), color = TextPrimary, fontSize = 13.sp)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBg)
                    .border(1.dp, DividerColor, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                OptionCheckboxRow(
                    label = SharedLoc.get(lang, "installer_desktop_shortcut"),
                    checked = createDesktopShortcut,
                    onCheckedChange = onDesktopShortcutChange
                )
                if (showStartMenuOption) {
                    HorizontalDivider(color = DividerColor, modifier = Modifier.padding(horizontal = 8.dp))
                    OptionCheckboxRow(
                        label = SharedLoc.get(lang, "installer_start_shortcut"),
                        checked = createStartMenuShortcut,
                        onCheckedChange = onStartMenuShortcutChange
                    )
                }
                HorizontalDivider(color = DividerColor, modifier = Modifier.padding(horizontal = 8.dp))
                OptionCheckboxRow(
                    label = SharedLoc.get(lang, "installer_launch_after"),
                    checked = launchAfterInstall,
                    onCheckedChange = onLaunchAfterInstallChange
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Text(SharedLoc.get(lang, "installer_btn_back"), color = TextSecondary)
            }
            Button(
                onClick = onInstall,
                enabled = installPath.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Text(SharedLoc.get(lang, "installer_btn_start"), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun OptionCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = PrimaryPink,
                uncheckedColor = TextMuted,
                checkmarkColor = Color.White
            )
        )
        Text(label, fontSize = 13.sp, color = TextPrimary)
    }
}

@Composable
private fun InstallingStepView(
    lang: SharedLanguageSetting,
    progress: InstallerProgress,
    onCancel: () -> Unit
) {
    val animatedPct by animateFloatAsState(
        targetValue = progress.percentage.coerceIn(0f, 1f),
        animationSpec = tween(220)
    )
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = PrimaryPink,
            strokeWidth = 3.5.dp,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = SharedLoc.get(lang, progress.phaseKey),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { animatedPct },
            color = PrimaryPink,
            trackColor = SearchBg,
            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = progress.detail.ifBlank { " " },
                fontSize = 12.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "${(animatedPct * 100f).roundToInt().coerceIn(0, 100)}%",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryPink
            )
        }
        Spacer(Modifier.height(22.dp))
        OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(40.dp)) {
            Text(SharedLoc.get(lang, "btn_cancel"), color = TextSecondary)
        }
    }
}

@Composable
private fun DoneStepView(
    lang: SharedLanguageSetting,
    installPath: String,
    onLaunchAndClose: () -> Unit,
    onFinish: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(68.dp).clip(CircleShape).background(Color(0x224CAF50)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            SharedLoc.get(lang, "installer_complete_title"),
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            SharedLoc.get(lang, "installer_complete_desc"),
            fontSize = 13.sp,
            color = TextSecondary
        )
        Spacer(Modifier.height(6.dp))
        Text(installPath, fontSize = 11.sp, color = TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onFinish, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(44.dp)) {
                Text(SharedLoc.get(lang, "installer_btn_close"), color = TextSecondary)
            }
            Button(
                onClick = onLaunchAndClose,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Text(SharedLoc.get(lang, "installer_btn_finish"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ErrorStepView(
    lang: SharedLanguageSetting,
    message: String,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(Color(0x22FF5252)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            SharedLoc.get(lang, "installer_error_title"),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(message, fontSize = 12.sp, color = TextSecondary)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(12.dp), modifier = Modifier.height(44.dp)) {
                Text(SharedLoc.get(lang, "installer_btn_back"), color = TextSecondary)
            }
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryPink, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Text(SharedLoc.get(lang, "retry_download"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Built-in mini-player inside the Desktop Installer featuring ONLY ONE station: MANGORADIO.
 */
@Composable
private fun InstallerMangoPlayerBar(
    station: SharedStation,
    artist: String?,
    trackTitle: String?,
    playbackState: SharedPlaybackState,
    volume: Float,
    isMuted: Boolean,
    fftCore: com.offpolice.webradiobot.player.AudioFftCore,
    lang: SharedLanguageSetting,
    onTogglePlay: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .background(CardBg)
            .border(1.dp, DividerColor)
    ) {
        if (playbackState == SharedPlaybackState.PLAYING) {
            DesktopSpectrumVisualizer(
                isPlaying = true,
                fftCore = fftCore,
                mini = true,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(PrimaryPink.copy(alpha = 0.16f))
                    .border(1.dp, PrimaryPink.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Radio, contentDescription = null, tint = PrimaryPink, modifier = Modifier.size(22.dp))
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = station.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (playbackState == SharedPlaybackState.PLAYING) PrimaryPink else SearchBg)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (playbackState == SharedPlaybackState.PLAYING) {
                                SharedLoc.get(lang, "live_radio")
                            } else {
                                SharedLoc.get(lang, "installer_radio_badge")
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (playbackState == SharedPlaybackState.PLAYING) Color.White else PrimaryPink
                        )
                    }
                }
                val subtitle = when {
                    !artist.isNullOrBlank() && !trackTitle.isNullOrBlank() -> "$artist — $trackTitle"
                    !trackTitle.isNullOrBlank() -> trackTitle
                    playbackState == SharedPlaybackState.BUFFERING -> SharedLoc.get(lang, "buffering")
                    playbackState == SharedPlaybackState.ERROR -> SharedLoc.get(lang, "stream_error")
                    else -> "MP3 • 128 kbps"
                }
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = if (playbackState == SharedPlaybackState.ERROR) Color(0xFFFF6B6B) else PrimaryPink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PrimaryPink)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center
            ) {
                if (playbackState == SharedPlaybackState.BUFFERING) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(
                        imageVector = if (playbackState == SharedPlaybackState.PLAYING) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (isMuted || volume <= 0.01f) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = SharedLoc.get(lang, "mute"),
                    tint = TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Slider(
                value = if (isMuted) 0f else volume,
                onValueChange = onVolumeChange,
                colors = SliderDefaults.colors(
                    thumbColor = PrimaryPink,
                    activeTrackColor = PrimaryPink,
                    inactiveTrackColor = SearchBg
                ),
                modifier = Modifier.width(105.dp)
            )
        }
    }
}
