package com.offpolice.webradiobot.desktop

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.awt.Color
import java.awt.Window
import java.util.concurrent.ConcurrentHashMap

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

private interface DesktopComCtl32 : StdCallLibrary {
    interface SubclassProc : StdCallLibrary.StdCallCallback {
        fun callback(
            hwnd: WinDef.HWND,
            uMsg: Int,
            wParam: WinDef.WPARAM,
            lParam: WinDef.LPARAM,
            uIdSubclass: BaseTSD.ULONG_PTR,
            dwRefData: BaseTSD.ULONG_PTR
        ): WinDef.LRESULT
    }

    fun SetWindowSubclass(
        hwnd: WinDef.HWND,
        pfnSubclass: SubclassProc,
        uIdSubclass: BaseTSD.ULONG_PTR,
        dwRefData: BaseTSD.ULONG_PTR
    ): Boolean

    fun RemoveWindowSubclass(
        hwnd: WinDef.HWND,
        pfnSubclass: SubclassProc,
        uIdSubclass: BaseTSD.ULONG_PTR
    ): Boolean

    fun DefSubclassProc(
        hwnd: WinDef.HWND,
        uMsg: Int,
        wParam: WinDef.WPARAM,
        lParam: WinDef.LPARAM
    ): WinDef.LRESULT

    companion object {
        val INSTANCE: DesktopComCtl32? = runCatching {
            Native.load("comctl32", DesktopComCtl32::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()
    }
}

private interface DesktopUser32Extra : StdCallLibrary {
    fun SystemParametersInfoW(
        uiAction: Int,
        uiParam: Int,
        pvParam: IntByReference,
        fWinIni: Int
    ): Boolean

    fun IsZoomed(hwnd: WinDef.HWND): Boolean
    fun GetDpiForWindow(hwnd: WinDef.HWND): Int
    fun GetSystemMetricsForDpi(nIndex: Int, dpi: Int): Int

    companion object {
        val INSTANCE: DesktopUser32Extra? = runCatching {
            Native.load("user32", DesktopUser32Extra::class.java, W32APIOptions.DEFAULT_OPTIONS)
        }.getOrNull()
    }
}

/**
 * Installs a safe comctl32 Win32 subclass (`WM_NCCALCSIZE` + `WM_NCHITTEST`) on a REAL
 * `WS_OVERLAPPEDWINDOW` (`undecorated = false, transparent = false`) on Windows 10/11.
 *
 * This gives the exact industry-standard architecture used by VS Code, Discord, Spotify,
 * and Electron:
 * - 100% genuine native Windows DWM open/close/minimize/maximize/restore/Snap animations
 * - Our own fixed 38.dp Compose title bar with zero thickness jump on maximize
 * - Native Windows 11 rounded corners when windowed, crisp square corners when maximized
 * - Zero shifting DWM outer border ring (`DWMWA_COLOR_NONE`)
 * - Smooth native edge resizing when windowed, completely locked when maximized
 */
object DesktopWindowEffects {
    val isWindows: Boolean by lazy {
        System.getProperty("os.name").orEmpty().lowercase().contains("win")
    }

    private const val SPI_GETCLIENTAREAANIMATION = 0x1042

    private const val WM_NCDESTROY = 0x0082
    private const val WM_NCCALCSIZE = 0x0083
    private const val WM_NCHITTEST = 0x0084

    private const val HTCLIENT = 1
    private const val HTLEFT = 10
    private const val HTRIGHT = 11
    private const val HTTOP = 12
    private const val HTTOPLEFT = 13
    private const val HTTOPRIGHT = 14
    private const val HTBOTTOM = 15
    private const val HTBOTTOMLEFT = 16
    private const val HTBOTTOMRIGHT = 17

    private const val SM_CXSIZEFRAME = 32
    private const val SM_CYSIZEFRAME = 33
    private const val SM_CXPADDEDBORDER = 92

    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOZORDER = 0x0004
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_FRAMECHANGED = 0x0020

    private val SUBCLASS_ID = BaseTSD.ULONG_PTR(0x57524201L)

    // Strong references prevent GC from collecting active native callback trampolines.
    private val activeSubclasses = ConcurrentHashMap<Long, DesktopComCtl32.SubclassProc>()

    fun areSystemAnimationsEnabled(): Boolean {
        if (!isWindows) return true
        return runCatching {
            val api = DesktopUser32Extra.INSTANCE ?: return@runCatching true
            val enabledRef = IntByReference(1)
            val ok = api.SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, enabledRef, 0)
            if (ok) enabledRef.value != 0 else true
        }.getOrDefault(true)
    }

    fun installAndApply(window: Window, useDark: Boolean, isMaximized: Boolean) {
        if (!isWindows) return
        runCatching {
            // Avoid white flash during initial DWM open/resize transitions.
            window.background = if (useDark) Color(0x1E, 0x1E, 0x1E) else Color(0xFF, 0xFF, 0xFF)
            if (!window.isDisplayable) return@runCatching

            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)
            val key = Pointer.nativeValue(ptr)

            installFramelessSubclassIfNeeded(hwnd, key)

            // Ensure all standard overlapped window flags stay present so DWM always runs
            // real open/close/minimize/maximize/restore transitions.
            val currentStyle = User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_STYLE)
            val requiredFlags = WinUser.WS_CAPTION or
                WinUser.WS_THICKFRAME or
                WinUser.WS_SYSMENU or
                WinUser.WS_MINIMIZEBOX or
                WinUser.WS_MAXIMIZEBOX
            val updatedStyle = currentStyle or requiredFlags
            if (updatedStyle != currentStyle) {
                User32.INSTANCE.SetWindowLong(hwnd, WinUser.GWL_STYLE, updatedStyle)
            }

            // Force Windows to recompute the non-client frame via our WM_NCCALCSIZE handler.
            User32.INSTANCE.SetWindowPos(
                hwnd,
                null,
                0,
                0,
                0,
                0,
                SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED
            )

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
                // Suppress explicit outer DWM border ring so thickness never shifts on maximize.
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_BORDER_COLOR,
                    IntByReference(DesktopDwmApi.DWMWA_COLOR_NONE),
                    4
                )
                applyCornerAndShadow(dwm, hwnd, isMaximized)
            }
        }
    }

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

    fun uninstall(window: Window) {
        if (!isWindows) return
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val key = Pointer.nativeValue(ptr)
            val proc = activeSubclasses.remove(key) ?: return@runCatching
            DesktopComCtl32.INSTANCE?.RemoveWindowSubclass(WinDef.HWND(ptr), proc, SUBCLASS_ID)
        }
    }

    private fun installFramelessSubclassIfNeeded(hwnd: WinDef.HWND, key: Long) {
        if (activeSubclasses.containsKey(key)) return
        val comctl = DesktopComCtl32.INSTANCE ?: return

        val proc = object : DesktopComCtl32.SubclassProc {
            override fun callback(
                hWnd: WinDef.HWND,
                uMsg: Int,
                wParam: WinDef.WPARAM,
                lParam: WinDef.LPARAM,
                uIdSubclass: BaseTSD.ULONG_PTR,
                dwRefData: BaseTSD.ULONG_PTR
            ): WinDef.LRESULT {
                try {
                    when (uMsg) {
                        WM_NCCALCSIZE -> {
                            if (wParam.toLong() != 0L && lParam.toLong() != 0L) {
                                if (isWindowZoomed(hWnd)) {
                                    // When maximized, Windows extends WS_OVERLAPPEDWINDOW past the
                                    // monitor edges by the resize frame width. Inset rgrc[0] so
                                    // our custom 38.dp title bar starts at exact y = 0 with zero
                                    // clipping and zero taskbar overlap.
                                    val rectPtr = Pointer(lParam.toLong())
                                    val padded = getSystemMetricForWindow(hWnd, SM_CXPADDEDBORDER)
                                    val frameX = getSystemMetricForWindow(hWnd, SM_CXSIZEFRAME) + padded
                                    val frameY = getSystemMetricForWindow(hWnd, SM_CYSIZEFRAME) + padded

                                    val left = rectPtr.getInt(0)
                                    val top = rectPtr.getInt(4)
                                    val right = rectPtr.getInt(8)
                                    val bottom = rectPtr.getInt(12)

                                    rectPtr.setInt(0, left + frameX)
                                    rectPtr.setInt(4, top + frameY)
                                    rectPtr.setInt(8, right - frameX)
                                    rectPtr.setInt(12, bottom - frameY)
                                }
                                return WinDef.LRESULT(0)
                            }
                        }

                        WM_NCHITTEST -> {
                            val defaultHit = comctl.DefSubclassProc(hWnd, uMsg, wParam, lParam)
                            val hitCode = defaultHit.toLong().toInt()
                            val zoomed = isWindowZoomed(hWnd)

                            if (zoomed) {
                                // Explicitly block all edge/corner mouse resizing when maximized.
                                return if (hitCode in HTLEFT..HTBOTTOMRIGHT) {
                                    WinDef.LRESULT(HTCLIENT.toLong())
                                } else {
                                    defaultHit
                                }
                            }

                            // When windowed, provide smooth native edge/corner resize hit-testing
                            // matching the exact DPI-scaled Windows resize border thickness.
                            val lp = lParam.toLong()
                            val x = (lp and 0xFFFFL).toShort().toInt()
                            val y = ((lp ushr 16) and 0xFFFFL).toShort().toInt()
                            val rect = WinDef.RECT()
                            if (User32.INSTANCE.GetWindowRect(hWnd, rect)) {
                                val padded = getSystemMetricForWindow(hWnd, SM_CXPADDEDBORDER)
                                val borderX = (getSystemMetricForWindow(hWnd, SM_CXSIZEFRAME) + padded).coerceAtLeast(6)
                                val borderY = (getSystemMetricForWindow(hWnd, SM_CYSIZEFRAME) + padded).coerceAtLeast(6)

                                val onLeft = x in rect.left until (rect.left + borderX)
                                val onRight = x in (rect.right - borderX)..rect.right
                                val onTop = y in rect.top until (rect.top + borderY)
                                val onBottom = y in (rect.bottom - borderY)..rect.bottom

                                val resizeHit = when {
                                    onTop && onLeft -> HTTOPLEFT
                                    onTop && onRight -> HTTOPRIGHT
                                    onBottom && onLeft -> HTBOTTOMLEFT
                                    onBottom && onRight -> HTBOTTOMRIGHT
                                    onLeft -> HTLEFT
                                    onRight -> HTRIGHT
                                    onTop -> HTTOP
                                    onBottom -> HTBOTTOM
                                    else -> 0
                                }
                                if (resizeHit != 0) {
                                    return WinDef.LRESULT(resizeHit.toLong())
                                }
                            }
                            return defaultHit
                        }

                        WM_NCDESTROY -> {
                            val removed = activeSubclasses.remove(Pointer.nativeValue(hWnd.pointer))
                            if (removed != null) {
                                comctl.RemoveWindowSubclass(hWnd, removed, uIdSubclass)
                            }
                            return comctl.DefSubclassProc(hWnd, uMsg, wParam, lParam)
                        }
                    }
                } catch (_: Throwable) {
                    // Never allow an exception to escape a native Win32 callback.
                }
                return comctl.DefSubclassProc(hWnd, uMsg, wParam, lParam)
            }
        }

        if (comctl.SetWindowSubclass(hwnd, proc, SUBCLASS_ID, BaseTSD.ULONG_PTR(0))) {
            activeSubclasses[key] = proc
        }
    }

    private fun isWindowZoomed(hwnd: WinDef.HWND): Boolean {
        return runCatching { DesktopUser32Extra.INSTANCE?.IsZoomed(hwnd) ?: false }.getOrDefault(false)
    }

    private fun getSystemMetricForWindow(hwnd: WinDef.HWND, index: Int): Int {
        return runCatching {
            val extra = DesktopUser32Extra.INSTANCE
            if (extra != null) {
                val dpi = extra.GetDpiForWindow(hwnd)
                if (dpi > 0) {
                    return@runCatching extra.GetSystemMetricsForDpi(index, dpi)
                }
            }
            User32.INSTANCE.GetSystemMetrics(index)
        }.getOrElse {
            runCatching { User32.INSTANCE.GetSystemMetrics(index) }.getOrDefault(8)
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
        // A 1px bottom composition margin preserves the native Windows 11 drop shadow
        // and DWM animation pipeline while keeping our top custom title bar completely clean.
        val margins = if (isMaximized) {
            DwmMargins(0, 0, 0, 0)
        } else {
            DwmMargins(0, 0, 0, 1)
        }
        dwm.DwmExtendFrameIntoClientArea(hwnd, margins)
    }
}
