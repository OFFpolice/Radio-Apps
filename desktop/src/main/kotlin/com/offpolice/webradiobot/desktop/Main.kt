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
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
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
    val windowScale = remember { Animatable(if (systemAnimationsEnabled) 0.97f else 1f) }
    val windowOffsetY = remember { Animatable(if (systemAnimationsEnabled) 14f else 0f) }
    var transformOrigin by remember { mutableStateOf(TransformOrigin.Center) }

    var isClosing by remember { mutableStateOf(false) }
    var isMinimizing by remember { mutableStateOf(false) }
    var isTogglingMaximize by remember { mutableStateOf(false) }
    var windowRef by remember { mutableStateOf<ComposeWindow?>(null) }

    suspend fun animateOpen() {
        transformOrigin = TransformOrigin.Center
        if (!systemAnimationsEnabled) {
            windowAlpha.snapTo(1f)
            windowScale.snapTo(1f)
            windowOffsetY.snapTo(0f)
            return
        }
        windowAlpha.snapTo(0f)
        windowScale.snapTo(0.97f)
        windowOffsetY.snapTo(14f)
        coroutineScope {
            launch { windowAlpha.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
            launch { windowScale.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
            launch { windowOffsetY.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
        }
    }

    suspend fun animateRestoreFromTaskbar(offsetPx: Float) {
        transformOrigin = TransformOrigin(0.5f, 1f)
        if (!systemAnimationsEnabled) {
            windowAlpha.snapTo(1f)
            windowScale.snapTo(1f)
            windowOffsetY.snapTo(0f)
            return
        }
        windowAlpha.snapTo(0f)
        windowScale.snapTo(0.96f)
        windowOffsetY.snapTo(offsetPx)
        coroutineScope {
            launch { windowAlpha.animateTo(1f, tween(190, easing = FastOutSlowInEasing)) }
            launch { windowScale.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
            launch { windowOffsetY.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }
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
                    try {
                        transformOrigin = TransformOrigin.Center
                        coroutineScope {
                            launch { windowAlpha.animateTo(0f, tween(130, easing = FastOutLinearInEasing)) }
                            launch { windowScale.animateTo(0.96f, tween(130, easing = FastOutLinearInEasing)) }
                        }
                    } finally {
                        handleCloseImmediate()
                    }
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
            windowRef?.let { w ->
                if (targetPlacement == WindowPlacement.Maximized) {
                    DesktopWindowEffects.applyMaximizedWorkArea(w)
                }
            }
            if (!systemAnimationsEnabled) {
                windowState.placement = targetPlacement
            } else {
                isTogglingMaximize = true
                animScope.launch {
                    try {
                        // Subtle opacity dip avoids shrunken gaps around maximized screen edges.
                        windowScale.snapTo(1f)
                        windowOffsetY.snapTo(0f)
                        windowAlpha.animateTo(0.88f, tween(65, easing = FastOutLinearInEasing))
                        windowRef?.let { w ->
                            if (targetPlacement == WindowPlacement.Maximized) {
                                DesktopWindowEffects.applyMaximizedWorkArea(w)
                            }
                        }
                        windowState.placement = targetPlacement
                        windowAlpha.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
                    } finally {
                        windowAlpha.snapTo(1f)
                        windowScale.snapTo(1f)
                        windowOffsetY.snapTo(0f)
                        isTogglingMaximize = false
                    }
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
        val density = LocalDensity.current
        val taskbarOffsetPx = remember(density) { with(density) { 32.dp.toPx() } }

        val handleMinimize: () -> Unit = {
            if (!isMinimizing && !isClosing) {
                if (!systemAnimationsEnabled) {
                    windowState.isMinimized = true
                } else {
                    isMinimizing = true
                    animScope.launch {
                        try {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            coroutineScope {
                                launch { windowAlpha.animateTo(0f, tween(145, easing = FastOutLinearInEasing)) }
                                launch { windowScale.animateTo(0.955f, tween(155, easing = FastOutLinearInEasing)) }
                                launch { windowOffsetY.animateTo(taskbarOffsetPx, tween(155, easing = FastOutLinearInEasing)) }
                            }
                            windowState.isMinimized = true
                        } finally {
                            isMinimizing = false
                        }
                    }
                }
            }
        }

        LaunchedEffect(window) {
            windowRef = window
            DesktopWindowEffects.enableNativeAnimations(window)
            animateOpen()
        }

        // Guarantee window never stays stuck invisible after restore via taskbar / Alt+Tab / Win+D
        LaunchedEffect(windowState.isMinimized) {
            if (!windowState.isMinimized && !isClosing && !isMinimizing && !isTogglingMaximize) {
                if (windowAlpha.value < 0.99f) {
                    animateRestoreFromTaskbar(taskbarOffsetPx)
                }
            }
        }

        DisposableEffect(window) {
            val listener = object : WindowAdapter() {
                override fun windowDeiconified(e: WindowEvent?) {
                    if (!isClosing) {
                        animScope.launch {
                            try {
                                animateRestoreFromTaskbar(taskbarOffsetPx)
                            } finally {
                                windowAlpha.snapTo(1f)
                                windowScale.snapTo(1f)
                                windowOffsetY.snapTo(0f)
                            }
                        }
                    }
                }

                override fun windowActivated(e: WindowEvent?) {
                    if (!isClosing && !isMinimizing && !isTogglingMaximize && windowAlpha.value < 0.99f) {
                        animScope.launch {
                            windowAlpha.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
                            windowScale.snapTo(1f)
                            windowOffsetY.snapTo(0f)
                        }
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
                    this.transformOrigin = transformOrigin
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
