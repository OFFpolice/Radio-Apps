package com.offpolice.webradiobot.desktop.installer

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.offpolice.webradiobot.desktop.DesktopAudioPlayer
import com.offpolice.webradiobot.desktop.DesktopRepository
import java.awt.Dimension
import javax.imageio.ImageIO

fun main() = application {
    val repository = remember { DesktopRepository() }
    val player = remember { DesktopAudioPlayer() }
    val appIconBitmap = remember {
        try {
            val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")
            stream?.use { ImageIO.read(it)?.toComposeImageBitmap() }
        } catch (_: Exception) {
            null
        }
    }
    val iconPainter = remember(appIconBitmap) { appIconBitmap?.let(::BitmapPainter) }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
            repository.close()
            DesktopInstallerLogic.close()
        }
    }

    val handleClose: () -> Unit = {
        player.release()
        repository.close()
        DesktopInstallerLogic.close()
        exitApplication()
    }

    val windowState = rememberWindowState(width = 760.dp, height = 520.dp)

    Window(
        onCloseRequest = handleClose,
        title = "WebRadioBot Setup",
        icon = iconPainter,
        state = windowState,
        resizable = false,
        undecorated = true,
        transparent = true
    ) {
        window.minimumSize = Dimension(700, 480)
        DesktopInstallerApp(
            windowScope = this,
            appIcon = appIconBitmap,
            repository = repository,
            player = player,
            onMinimize = { windowState.isMinimized = true },
            onClose = handleClose
        )
    }
}
