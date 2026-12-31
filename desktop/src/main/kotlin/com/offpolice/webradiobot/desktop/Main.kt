package com.offpolice.webradiobot.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.offpolice.webradiobot.shared.SharedThemeSetting
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Dimension
import java.awt.Frame
import java.awt.Window as AwtWindow
import java.awt.event.WindowStateListener
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

fun main() {
    // Prevent AWT/Swing on Windows from erasing exposed regions to white during open/resize/close.
    if (DesktopWindowEffects.isWindows) {
        System.setProperty("sun.awt.noerasebackground", "true")
    }

    application {
        val repository = remember { DesktopRepository() }
        val player = remember { DesktopAudioPlayer() }
        val updateManager = remember { DesktopUpdateManager() }
        val appScope = rememberCoroutineScope()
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
        var isWindowVisible by remember { mutableStateOf(!isWindows) }
        var isClosing by remember { mutableStateOf(false) }
        var windowRef by remember { mutableStateOf<AwtWindow?>(null) }

        val performCleanupAndExit: () -> Unit = {
            updateManager.close()
            player.release()
            repository.close()
            exitApplication()
        }

        val handleClose: () -> Unit = {
            if (!isClosing) {
                isClosing = true
                val win = windowRef
                if (isWindows && win != null && DesktopWindowEffects.areSystemAnimationsEnabled()) {
                    // Hide first so DWM animates the last rendered dark frame out smoothly
                    // before libVLC/Skia teardown begins (prevents white flash on close).
                    DesktopWindowEffects.prepareForClose(win, useDarkChrome)
                    isWindowVisible = false
                    appScope.launch {
                        delay(220L)
                        performCleanupAndExit()
                    }
                } else {
                    isWindowVisible = false
                    performCleanupAndExit()
                }
            }
        }

        // On Windows, keep a real WS_OVERLAPPEDWINDOW (undecorated = false, transparent = false,
        // resizable = true) so Windows DWM runs 100% genuine open/close/minimize/maximize/restore
        // and Snap animations, while DesktopWindowEffects uses WM_NCCALCSIZE to replace the native
        // caption bar with our fixed 38.dp Compose title bar, child-window HTTRANSPARENT pass-through
        // for windowed edge resizing, WM_NCHITTEST to block resizing when maximized, and dark GDI
        // brushes + WM_ERASEBKGND to prevent white flashes.
        Window(
            onCloseRequest = handleClose,
            title = "WebRadioBot",
            icon = iconPainter,
            state = windowState,
            visible = isWindowVisible,
            undecorated = !isWindows,
            transparent = !isWindows,
            resizable = if (isWindows) true else !isMaximized
        ) {
            window.minimumSize = Dimension(860, 580)

            var framelessActive by remember { mutableStateOf(false) }

            DisposableEffect(window) {
                windowRef = window
                if (isWindows) {
                    DesktopWindowEffects.applyBackgroundRecursive(window, useDarkChrome)
                    // Run native setup before showing the window so it never flashes white or shows
                    // the native caption bar on startup.
                    SwingUtilities.invokeLater {
                        try {
                            if (!window.isDisplayable) {
                                runCatching { window.addNotify() }
                            }
                            framelessActive = DesktopWindowEffects.installAndApply(
                                window,
                                useDarkChrome,
                                isMaximized
                            )
                        } finally {
                            if (!isClosing) {
                                isWindowVisible = true
                            }
                        }
                    }
                }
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
                    if (windowRef === window) {
                        windowRef = null
                    }
                }
            }

            LaunchedEffect(window, useDarkChrome, isMaximized, isWindowVisible) {
                if (isWindows && isWindowVisible && !isClosing) {
                    framelessActive = DesktopWindowEffects.installAndApply(
                        window,
                        useDarkChrome,
                        isMaximized
                    )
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
}
