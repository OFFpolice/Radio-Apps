package com.offpolice.webradiobot.desktop

import com.sun.jna.Native
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window

private interface DesktopDwmApi : StdCallLibrary {
    fun DwmSetWindowAttribute(
        hwnd: WinDef.HWND,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int
    ): Int

    companion object {
        val INSTANCE: DesktopDwmApi? = runCatching {
            Native.load("dwmapi", DesktopDwmApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()

        const val DWMWA_TRANSITIONS_FORCEDISABLED = 3
        const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
        const val DWMWCP_DONOTROUND = 1
    }
}

private interface DesktopUser32Extra : StdCallLibrary {
    fun SystemParametersInfoW(
        uiAction: Int,
        uiParam: Int,
        pvParam: IntByReference,
        fWinIni: Int
    ): Boolean

    companion object {
        val INSTANCE: DesktopUser32Extra? = runCatching {
            Native.load("user32", DesktopUser32Extra::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()
    }
}

/**
 * Safely enables native Windows 10/11 window animations (minimize, maximize, restore,
 * and DWM transitions) on our undecorated Compose window without adding a native
 * caption bar or breaking transparent rounded corners.
 */
object DesktopWindowEffects {
    private val isWindows: Boolean by lazy {
        System.getProperty("os.name").orEmpty().lowercase().contains("win")
    }

    private const val SPI_GETCLIENTAREAANIMATION = 0x1042
    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOZORDER = 0x0004
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_FRAMECHANGED = 0x0020

    fun areSystemAnimationsEnabled(): Boolean {
        if (!isWindows) return true
        return runCatching {
            val api = DesktopUser32Extra.INSTANCE ?: return@runCatching true
            val enabledRef = IntByReference(1)
            val ok = api.SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, enabledRef, 0)
            if (ok) enabledRef.value != 0 else true
        }.getOrDefault(true)
    }

    fun enableNativeAnimations(window: Window) {
        if (!isWindows) return
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)

            // Add system menu, minimize, and maximize style bits so Windows DWM animates
            // minimize/maximize/restore without introducing a native WS_CAPTION title bar.
            val currentStyle = User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_STYLE)
            val desiredFlags = WinUser.WS_SYSMENU or WinUser.WS_MINIMIZEBOX or WinUser.WS_MAXIMIZEBOX
            val updatedStyle = currentStyle or desiredFlags
            if (updatedStyle != currentStyle) {
                User32.INSTANCE.SetWindowLong(hwnd, WinUser.GWL_STYLE, updatedStyle)
                User32.INSTANCE.SetWindowPos(
                    hwnd,
                    null,
                    0,
                    0,
                    0,
                    0,
                    SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED
                )
            }

            DesktopDwmApi.INSTANCE?.let { dwm ->
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_TRANSITIONS_FORCEDISABLED,
                    IntByReference(0),
                    4
                )
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_WINDOW_CORNER_PREFERENCE,
                    IntByReference(DesktopDwmApi.DWMWCP_DONOTROUND),
                    4
                )
            }
        }
        applyMaximizedWorkArea(window)
    }

    /**
     * Computes the usable screen work area (excluding the Windows taskbar) for the
     * monitor currently hosting [window] and applies it as [Frame.setMaximizedBounds]
     * so undecorated maximize fills the screen cleanly on any DPI/multi-monitor setup.
     */
    fun applyMaximizedWorkArea(window: Window) {
        runCatching {
            val frame = window as? Frame ?: return@runCatching
            val gc = window.graphicsConfiguration ?: return@runCatching
            val screenBounds = gc.bounds
            val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            val workArea = Rectangle(
                screenBounds.x + insets.left,
                screenBounds.y + insets.top,
                (screenBounds.width - insets.left - insets.right).coerceAtLeast(100),
                (screenBounds.height - insets.top - insets.bottom).coerceAtLeast(100)
            )
            frame.maximizedBounds = workArea
        }
    }
}
