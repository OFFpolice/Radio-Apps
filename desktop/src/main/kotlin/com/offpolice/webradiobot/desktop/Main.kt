package com.offpolice.webradiobot.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.awt.Dimension
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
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
    val animScope = rememberCoroutineScope()
    val systemAnimationsEnabled = remember { DesktopWindowEffects.areSystemAnimationsEnabled() }

    val windowAlpha = remember { Animatable(if (systemAnimationsEnabled) 0f else 1f) }
    val windowScale = remember { Animatable(if (systemAnimationsEnabled) 0.95f else 1f) }
    val windowOffsetY = remember { Animatable(if (systemAnimationsEnabled) 18f else 0f) }

    var isClosing by remember { mutableStateOf(false) }
    var isMinimizing by remember { mutableStateOf(false) }
    var isTogglingMaximize by remember { mutableStateOf(false) }

    suspend fun animateShow(fromOffsetY: Float, fromScale: Float) {
        if (!systemAnimationsEnabled) {
            windowAlpha.snapTo(1f)
            windowScale.snapTo(1f)
            windowOffsetY.snapTo(0f)
            return
        }
        windowAlpha.snapTo(0f)
        windowScale.snapTo(fromScale)
        windowOffsetY.snapTo(fromOffsetY)
        coroutineScope {
            launch { windowAlpha.animateTo(1f, tween(210, easing = FastOutSlowInEasing)) }
            launch { windowScale.animateTo(1f, tween(230, easing = FastOutSlowInEasing)) }
            launch { windowOffsetY.animateTo(0f, tween(230, easing = FastOutSlowInEasing)) }
        }
    }

    val handleCloseImmediate: () -> Unit = {
        updateManager.close()
        player.release()
        repository.close()
        exitApplication()
    }

    val handleAnimatedClose: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            if (!systemAnimationsEnabled) {
                handleCloseImmediate()
            } else {
                animScope.launch {
                    coroutineScope {
                        launch { windowAlpha.animateTo(0f, tween(140, easing = FastOutLinearInEasing)) }
                        launch { windowScale.animateTo(0.94f, tween(140, easing = FastOutLinearInEasing)) }
                        launch { windowOffsetY.animateTo(14f, tween(140, easing = FastOutLinearInEasing)) }
                    }
                    handleCloseImmediate()
                }
            }
        }
    }

    val handleMinimize: () -> Unit = {
        if (!isMinimizing && !isClosing) {
            if (!systemAnimationsEnabled) {
                windowState.isMinimized = true
            } else {
                isMinimizing = true
                animScope.launch {
                    coroutineScope {
                        launch { windowAlpha.animateTo(0f, tween(160, easing = FastOutLinearInEasing)) }
                        launch { windowScale.animateTo(0.90f, tween(160, easing = FastOutLinearInEasing)) }
                        launch { windowOffsetY.animateTo(48f, tween(160, easing = FastOutLinearInEasing)) }
                    }
                    windowState.isMinimized = true
                    isMinimizing = false
                }
            }
        }
    }

    val handleToggleMaximize: () -> Unit = {
        if (!isTogglingMaximize && !isClosing) {
            val targetPlacement = if (windowState.placement == WindowPlacement.Maximized) {
                WindowPlacement.Floating
            } else {
                WindowPlacement.Maximized
            }
            if (!systemAnimationsEnabled) {
                windowState.placement = targetPlacement
            } else {
                isTogglingMaximize = true
                animScope.launch {
                    coroutineScope {
                        launch { windowAlpha.animateTo(0.86f, tween(70, easing = FastOutLinearInEasing)) }
                        launch { windowScale.animateTo(0.972f, tween(70, easing = FastOutLinearInEasing)) }
                    }
                    windowState.placement = targetPlacement
                    coroutineScope {
                        launch { windowAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
                        launch { windowScale.animateTo(1f, tween(190, easing = FastOutSlowInEasing)) }
                    }
                    isTogglingMaximize = false
                }
            }
        }
    }

    Window(
        onCloseRequest = handleAnimatedClose,
        title = "WebRadioBot",
        icon = iconPainter,
        state = windowState,
        undecorated = true,
        transparent = true
    ) {
        window.minimumSize = Dimension(860, 580)

        LaunchedEffect(window) {
            DesktopWindowEffects.enableNativeAnimations(window)
            animateShow(fromOffsetY = 18f, fromScale = 0.95f)
        }

        DisposableEffect(window) {
            val listener = object : WindowAdapter() {
                override fun windowDeiconified(e: WindowEvent?) {
                    animScope.launch {
                        animateShow(fromOffsetY = 38f, fromScale = 0.92f)
                    }
                }
            }
            window.addWindowListener(listener)
            onDispose {
                window.removeWindowListener(listener)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = windowAlpha.value
                    scaleX = windowScale.value
                    scaleY = windowScale.value
                    translationY = windowOffsetY.value
                    transformOrigin = TransformOrigin.Center
                }
        ) {
            DesktopApp(
                windowScope = this@Window,
                appIcon = appIconBitmap,
                isMaximized = windowState.placement == WindowPlacement.Maximized,
                onMinimize = handleMinimize,
                onToggleMaximize = handleToggleMaximize,
                onClose = handleAnimatedClose,
                onImmediateClose = handleCloseImmediate,
                repository = repository,
                player = player,
                updateManager = updateManager
            )
        }
    }
}
