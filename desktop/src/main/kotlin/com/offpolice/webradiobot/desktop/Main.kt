package com.offpolice.webradiobot.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.offpolice.webradiobot.shared.SharedThemeSetting
import java.awt.Dimension
import java.awt.Frame
import java.awt.event.WindowStateListener
import javax.imageio.ImageIO

fun main() = application {
    val repository = remember { DesktopRepository() }
    val player = remember { DesktopAudioPlayer() }
    val updateManager = remember { DesktopUpdateManager() }
    val initialPrefs = remember { repository.loadPrefs() }
    var useDarkChrome by remember {
        val initialTheme = runCatching { SharedThemeSetting.valueOf(initialPrefs.theme) }
            .getOrDefault(SharedThemeSetting.DARK)
        mutableStateOf(resolveDesktopDarkTheme(initialTheme))
    }

    val appIconBitmap = remember {
        try {
            val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")
            stream?.use { ImageIO.read(it)?.toComposeImageBitmap() }
        } catch (_: Exception) {
            null
        }
    }
    val iconPainter = remember(appIconBitmap) {
        appIconBitmap?.let(::BitmapPainter)
    }

    DisposableEffect(Unit) {
        onDispose {
            updateManager.close()
            player.release()
            repository.close()
        }
    }

    val windowState = rememberWindowState(width = 1160.dp, height = 760.dp)
    val isWindows = DesktopWindowEffects.isWindows
    val isMaximized = windowState.placement == WindowPlacement.Maximized

    val handleClose: () -> Unit = {
        updateManager.close()
        player.release()
        repository.close()
        exitApplication()
    }

    // On Windows, keep a real WS_OVERLAPPEDWINDOW (undecorated = false, transparent = false,
    // resizable = true) so Windows DWM runs 100% genuine open/close/minimize/maximize/restore
    // and Snap animations, while DesktopWindowEffects uses WM_NCCALCSIZE to replace the native
    // caption bar with our fixed 38.dp Compose title bar and WM_NCHITTEST to block resizing
    // when maximized. On non-Windows, use an undecorated transparent window.
    Window(
        onCloseRequest = handleClose,
        title = "WebRadioBot",
        icon = iconPainter,
        state = windowState,
        undecorated = !isWindows,
        transparent = !isWindows,
        resizable = if (isWindows) true else !isMaximized
    ) {
        window.minimumSize = Dimension(860, 580)

        var framelessActive by remember { mutableStateOf(false) }

        LaunchedEffect(window, useDarkChrome, isMaximized) {
            if (isWindows) {
                framelessActive = DesktopWindowEffects.installAndApply(window, useDarkChrome, isMaximized)
            }
        }

        DisposableEffect(window) {
            val stateListener = WindowStateListener { event ->
                if (isWindows) {
                    val maximized = (event.newState and Frame.MAXIMIZED_BOTH) != 0
                    DesktopWindowEffects.setMaximizedCornerState(window, maximized)
                }
            }
            window.addWindowStateListener(stateListener)
            onDispose {
                window.removeWindowStateListener(stateListener)
                if (isWindows) {
                    DesktopWindowEffects.uninstall(window)
                }
            }
        }

        DesktopApp(
            windowScope = this,
            appIcon = appIconBitmap,
            isMaximized = isMaximized,
            showCustomTitleBar = !isWindows || framelessActive,
            useNativeRoundedCorners = isWindows,
            onDarkThemeChange = { useDarkChrome = it },
            onMinimize = { windowState.isMinimized = true },
            onToggleMaximize = {
                val targetPlacement = if (windowState.placement == WindowPlacement.Maximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
                if (isWindows) {
                    DesktopWindowEffects.setMaximizedCornerState(
                        window,
                        targetPlacement == WindowPlacement.Maximized
                    )
                }
                windowState.placement = targetPlacement
            },
            onClose = handleClose,
            onImmediateClose = handleClose,
            repository = repository,
            player = player,
            updateManager = updateManager
        )
    }
}
