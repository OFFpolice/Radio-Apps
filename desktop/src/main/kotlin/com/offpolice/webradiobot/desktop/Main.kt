package com.offpolice.webradiobot.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import javax.imageio.ImageIO

fun main() = application {
    val repository = remember { DesktopRepository() }
    val player = remember { DesktopAudioPlayer() }
    val updateManager = remember { DesktopUpdateManager() }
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

    val handleClose: () -> Unit = {
        updateManager.close()
        player.release()
        repository.close()
        exitApplication()
    }

    Window(
        onCloseRequest = handleClose,
        title = "WebRadioBot",
        icon = iconPainter,
        state = windowState,
        undecorated = true,
        transparent = true
    ) {
        window.minimumSize = Dimension(860, 580)
        LaunchedEffect(window) {
            DesktopWindowEffects.enableNativeAnimations(window)
        }
        DesktopApp(
            windowScope = this,
            appIcon = appIconBitmap,
            isMaximized = windowState.placement == WindowPlacement.Maximized,
            onMinimize = { windowState.isMinimized = true },
            onToggleMaximize = {
                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                    WindowPlacement.Floating
                } else {
                    WindowPlacement.Maximized
                }
            },
            onClose = handleClose,
            repository = repository,
            player = player,
            updateManager = updateManager
        )
    }
}
