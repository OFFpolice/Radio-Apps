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
    val usesNativeChrome = DesktopWindowEffects.usesNativeWindowChrome
    val isMaximized = windowState.placement == WindowPlacement.Maximized

    val handleClose: () -> Unit = {
        updateManager.close()
        player.release()
        repository.close()
        exitApplication()
    }

    // On Windows, native WS_OVERLAPPEDWINDOW gives genuine DWM open/close/minimize/maximize/
    // restore animations and natively forbids mouse resizing when maximized while keeping
    // the restore button & Snap Layouts active. On non-Windows undecorated builds, toggle
    // resizable = !isMaximized directly.
    Window(
        onCloseRequest = handleClose,
        title = "WebRadioBot",
        icon = iconPainter,
        state = windowState,
        undecorated = !usesNativeChrome,
        transparent = !usesNativeChrome,
        resizable = if (usesNativeChrome) true else !isMaximized
    ) {
        window.minimumSize = Dimension(860, 580)

        LaunchedEffect(window, useDarkChrome) {
            if (usesNativeChrome) {
                DesktopWindowEffects.applyNativeWindowAppearance(window, useDarkChrome)
            }
        }

        DesktopApp(
            windowScope = this,
            appIcon = appIconBitmap,
            isMaximized = isMaximized,
            showCustomTitleBar = !usesNativeChrome,
            onDarkThemeChange = { useDarkChrome = it },
            onMinimize = { windowState.isMinimized = true },
            onToggleMaximize = {
                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
            },
            onClose = handleClose,
            onImmediateClose = handleClose,
            repository = repository,
            player = player,
            updateManager = updateManager
        )
    }
}
