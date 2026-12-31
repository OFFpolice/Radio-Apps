package com.offpolice.webradiobot.desktop

import com.sun.jna.Native
import com.sun.jna.Structure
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

@Structure.FieldOrder("cxLeftWidth", "cxRightWidth", "cyTopHeight", "cyBottomHeight")
internal class DwmMargins(
    @JvmField var cxLeftWidth: Int = 0,
    @JvmField var cxRightWidth: Int = 0,
    @JvmField var cyTopHeight: Int = 0,
    @JvmField var cyBottomHeight: Int = 0
) : Structure()

private interface DesktopDwmApi : StdCallLibrary {
    fun DwmSetWindowAttribute(
        hwnd: WinDef.HWND,
        dwAttribute: Int,
        pvAttribute: IntByReference,
        cbAttribute: Int
    ): Int

    fun DwmExtendFrameIntoClientArea(
        hwnd: WinDef.HWND,
        margins: DwmMargins
    ): Int

    companion object {
        val INSTANCE: DesktopDwmApi? = runCatching {
            Native.load("dwmapi", DesktopDwmApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()

        const val DWMWA_TRANSITIONS_FORCEDISABLED = 3
        const val DWMWA_USE_IMMERSIVE_DARK_MODE_LEGACY = 19
        const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
        const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
        const val DWMWA_BORDER_COLOR = 34

        const val DWMWCP_DONOTROUND = 1
        const val DWMWCP_ROUND = 2
        const val DWMWA_COLOR_NONE = 0xFFFFFFFE.toInt()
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
 * Configures our undecorated, non-layered (transparent = false) Windows 10/11 window so
 * the custom fixed-height Compose title bar never changes thickness on maximize while
 * keeping DWM animations, native drop shadow, and exact rounded/square corner state.
 */
object DesktopWindowEffects {
    val isWindows: Boolean by lazy {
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

    fun applyWindowEffects(window: Window, useDark: Boolean, isMaximized: Boolean) {
        if (!isWindows) return
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)

            // Keep system menu, minimize, and maximize style bits enabled so Windows DWM
            // plays native open/close/minimize/maximize/restore transitions without adding
            // a native WS_CAPTION title bar (our custom fixed 38.dp title bar is used).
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
                val darkFlag = if (useDark) 1 else 0
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_USE_IMMERSIVE_DARK_MODE,
                    IntByReference(darkFlag),
                    4
                )
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_USE_IMMERSIVE_DARK_MODE_LEGACY,
                    IntByReference(darkFlag),
                    4
                )
                // Suppress explicit outer DWM border ring so border thickness never jumps.
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_BORDER_COLOR,
                    IntByReference(DesktopDwmApi.DWMWA_COLOR_NONE),
                    4
                )
                applyCornerAndShadow(dwm, hwnd, isMaximized)
            }
        }
        applyMaximizedWorkArea(window)
    }

    /**
     * Switches Windows 11 DWM corners immediately between rounded (windowed) and crisp
     * square (maximized), and toggles the 1px DWM composition margin that enables native
     * drop shadows and DWM animation compositing without altering title bar height.
     */
    fun setMaximizedCornerState(window: Window, isMaximized: Boolean) {
        if (!isWindows) return
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)
            val dwm = DesktopDwmApi.INSTANCE ?: return@runCatching
            applyCornerAndShadow(dwm, hwnd, isMaximized)
        }
    }

    private fun applyCornerAndShadow(dwm: DesktopDwmApi, hwnd: WinDef.HWND, isMaximized: Boolean) {
        val cornerPref = if (isMaximized) {
            DesktopDwmApi.DWMWCP_DONOTROUND
        } else {
            DesktopDwmApi.DWMWCP_ROUND
        }
        dwm.DwmSetWindowAttribute(
            hwnd,
            DesktopDwmApi.DWMWA_WINDOW_CORNER_PREFERENCE,
            IntByReference(cornerPref),
            4
        )
        // A 1px bottom composition margin enables native DWM drop shadow & transitions
        // on undecorated non-layered windows without affecting our fixed top title bar.
        val margins = if (isMaximized) {
            DwmMargins(0, 0, 0, 0)
        } else {
            DwmMargins(0, 0, 0, 1)
        }
        dwm.DwmExtendFrameIntoClientArea(hwnd, margins)
    }

    /**
     * Computes the exact usable work area (excluding taskbar) for the monitor hosting
     * [window] so maximizing an undecorated window never covers the taskbar or overflows.
     */
    fun applyMaximizedWorkArea(window: Window) {
        runCatching {
            val frame = window as? Frame ?: return@runCatching
            val gc = window.graphicsConfiguration ?: return@runCatching
            val screenBounds = gc.bounds
            val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            frame.maximizedBounds = Rectangle(
                screenBounds.x + insets.left,
                screenBounds.y + insets.top,
                (screenBounds.width - insets.left - insets.right).coerceAtLeast(100),
                (screenBounds.height - insets.top - insets.bottom).coerceAtLeast(100)
            )
        }
    }
}
