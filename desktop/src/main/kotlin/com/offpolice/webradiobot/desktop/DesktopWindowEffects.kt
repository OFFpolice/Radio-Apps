package com.offpolice.webradiobot.desktop

import com.sun.jna.Native
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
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
        const val DWMWA_USE_IMMERSIVE_DARK_MODE_LEGACY = 19
        const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
        const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
        const val DWMWA_BORDER_COLOR = 34
        const val DWMWA_CAPTION_COLOR = 35
        const val DWMWA_TEXT_COLOR = 36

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
 * Configures native Windows 10/11 window presentation so real DWM system animations
 * (open, close, minimize, maximize, restore, Snap) work natively with zero rounding
 * on corners and theme-matched caption colors.
 */
object DesktopWindowEffects {
    private val isWindows: Boolean by lazy {
        System.getProperty("os.name").orEmpty().lowercase().contains("win")
    }

    /**
     * Use the real native Win32 frame on Windows so DWM handles open, close, minimize,
     * maximize, restore, Snap Layouts, and locked mouse resizing when maximized natively.
     */
    val usesNativeWindowChrome: Boolean
        get() = isWindows

    private const val SPI_GETCLIENTAREAANIMATION = 0x1042

    private fun toColorRef(r: Int, g: Int, b: Int): Int {
        return ((b and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (r and 0xFF)
    }

    fun areSystemAnimationsEnabled(): Boolean {
        if (!isWindows) return true
        return runCatching {
            val api = DesktopUser32Extra.INSTANCE ?: return@runCatching true
            val enabledRef = IntByReference(1)
            val ok = api.SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, enabledRef, 0)
            if (ok) enabledRef.value != 0 else true
        }.getOrDefault(true)
    }

    fun applyNativeWindowAppearance(window: Window, useDark: Boolean) {
        if (!isWindows) return
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)
            val dwm = DesktopDwmApi.INSTANCE ?: return@runCatching

            // Ensure Windows DWM open/close/minimize/maximize/restore transitions are enabled.
            dwm.DwmSetWindowAttribute(
                hwnd,
                DesktopDwmApi.DWMWA_TRANSITIONS_FORCEDISABLED,
                IntByReference(0),
                4
            )

            // Enable native Windows 11 rounded corners (Windows automatically squares them when maximized).
            dwm.DwmSetWindowAttribute(
                hwnd,
                DesktopDwmApi.DWMWA_WINDOW_CORNER_PREFERENCE,
                IntByReference(DesktopDwmApi.DWMWCP_ROUND),
                4
            )

            // Match native title bar dark/light mode to the app theme.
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

            // Match Windows 11 caption bar and text colors to our CardBg/TextPrimary, and
            // disable the explicit outer DWM border color so thickness never shifts on maximize.
            val captionColor = if (useDark) toColorRef(0x1E, 0x1E, 0x1E) else toColorRef(0xFF, 0xFF, 0xFF)
            val textColor = if (useDark) toColorRef(0xFF, 0xFF, 0xFF) else toColorRef(0x00, 0x00, 0x00)

            dwm.DwmSetWindowAttribute(
                hwnd,
                DesktopDwmApi.DWMWA_CAPTION_COLOR,
                IntByReference(captionColor),
                4
            )
            dwm.DwmSetWindowAttribute(
                hwnd,
                DesktopDwmApi.DWMWA_TEXT_COLOR,
                IntByReference(textColor),
                4
            )
            dwm.DwmSetWindowAttribute(
                hwnd,
                DesktopDwmApi.DWMWA_BORDER_COLOR,
                IntByReference(DesktopDwmApi.DWMWA_COLOR_NONE),
                4
            )
        }
    }
}
