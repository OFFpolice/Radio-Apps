package com.offpolice.webradiobot.desktop

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Window
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JComponent
import javax.swing.JFrame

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
            Native.load("dwmapi", DesktopDwmApi::class.java)
        }.getOrNull()

        const val DWMWA_TRANSITIONS_FORCEDISABLED = 3
        const val DWMWA_USE_IMMERSIVE_DARK_MODE_LEGACY = 19
        const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
        const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
        const val DWMWA_BORDER_COLOR = 34
        const val DWMWA_CAPTION_COLOR = 35

        const val DWMWCP_DONOTROUND = 1
        const val DWMWCP_ROUND = 2
        const val DWMWA_COLOR_NONE = 0xFFFFFFFE.toInt()
    }
}

private interface DesktopGdi32Api : StdCallLibrary {
    fun CreateSolidBrush(color: Int): Pointer?

    companion object {
        val INSTANCE: DesktopGdi32Api? = runCatching {
            Native.load("gdi32", DesktopGdi32Api::class.java)
        }.getOrNull()
    }
}

private interface DesktopUser32Subclass : StdCallLibrary {
    interface WndProc : StdCallLibrary.StdCallCallback {
        fun callback(
            hwnd: WinDef.HWND,
            uMsg: Int,
            wParam: WinDef.WPARAM,
            lParam: WinDef.LPARAM
        ): WinDef.LRESULT
    }

    interface WndEnumProc : StdCallLibrary.StdCallCallback {
        fun callback(
            hwnd: WinDef.HWND,
            data: Pointer?
        ): Boolean
    }

    fun GetWindowLongPtrW(
        hwnd: WinDef.HWND,
        nIndex: Int
    ): Pointer?

    fun SetWindowLongPtrW(
        hwnd: WinDef.HWND,
        nIndex: Int,
        dwNewLong: WndProc
    ): Pointer?

    fun SetWindowLongPtrW(
        hwnd: WinDef.HWND,
        nIndex: Int,
        dwNewLong: Pointer
    ): Pointer?

    fun SetClassLongPtrW(
        hwnd: WinDef.HWND,
        nIndex: Int,
        dwNewLong: Pointer
    ): Pointer?

    fun CallWindowProcW(
        lpPrevWndFunc: Pointer,
        hwnd: WinDef.HWND,
        uMsg: Int,
        wParam: WinDef.WPARAM,
        lParam: WinDef.LPARAM
    ): WinDef.LRESULT

    fun EnumChildWindows(
        hWndParent: WinDef.HWND,
        lpEnumFunc: WndEnumProc,
        lParam: Pointer?
    ): Boolean

    fun GetClientRect(
        hwnd: WinDef.HWND,
        rect: WinDef.RECT
    ): Boolean

    fun FillRect(
        hdc: WinDef.HDC,
        lprc: WinDef.RECT,
        hbr: Pointer
    ): Int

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
        val INSTANCE: DesktopUser32Subclass? = runCatching {
            Native.load("user32", DesktopUser32Subclass::class.java)
        }.getOrNull()
    }
}

private data class SubclassEntry(
    val proc: DesktopUser32Subclass.WndProc,
    val prevProc: Pointer,
    val parentKey: Long = 0L
)

/**
 * Replaces the native caption bar on a REAL `WS_OVERLAPPEDWINDOW` (`undecorated = false,
 * transparent = false`) using universal `user32.dll` `SetWindowLongPtrW(GWLP_WNDPROC)` —
 * requiring no ComCtl32 v6 manifest in `jpackage` builds.
 *
 * Also subclasses child HWNDs (Compose/Skiko `SkiaLayer` canvas) so:
 * - Outer resize borders pass `HTTRANSPARENT` to the parent window when windowed
 *   (making all 8 edge/corner resize handles work natively with Windows cursors & Snap).
 * - Resizing is completely blocked when maximized (`IsZoomed`).
 * - `WM_ERASEBKGND` and `GCLP_HBRBACKGROUND` paint the exact theme background color
 *   on both parent and child HWNDs to eliminate white flashes on open, resize, restore, and close.
 */
object DesktopWindowEffects {
    val isWindows: Boolean by lazy {
        System.getProperty("os.name").orEmpty().lowercase().contains("win")
    }

    private const val GWLP_WNDPROC = -4
    private const val GCLP_HBRBACKGROUND = -10
    private const val SPI_GETCLIENTAREAANIMATION = 0x1042

    private const val WM_CREATE = 0x0001
    private const val WM_ERASEBKGND = 0x0014
    private const val WM_NCDESTROY = 0x0082
    private const val WM_NCCALCSIZE = 0x0083
    private const val WM_NCHITTEST = 0x0084
    private const val WM_PARENTNOTIFY = 0x0210

    private const val HTTRANSPARENT = -1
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

    // Exact colors matching DarkDesktopColors.bg (#121212) and LightDesktopColors.bg (#F5F5F7).
    private const val DARK_COLORREF = 0x00121212 // 0x00BBGGRR
    private const val LIGHT_COLORREF = 0x00F7F5F5 // 0x00BBGGRR
    private val darkAwtColor = Color(0x12, 0x12, 0x12)
    private val lightAwtColor = Color(0xF5, 0xF5, 0xF7)

    // Keep at most 2 immortal solid GDI brushes (dark + light) so class brushes never dangle.
    private val darkBrush: Pointer? by lazy {
        runCatching { DesktopGdi32Api.INSTANCE?.CreateSolidBrush(DARK_COLORREF) }.getOrNull()
    }
    private val lightBrush: Pointer? by lazy {
        runCatching { DesktopGdi32Api.INSTANCE?.CreateSolidBrush(LIGHT_COLORREF) }.getOrNull()
    }

    @Volatile
    private var currentUseDark: Boolean = true

    // Strong references prevent GC from collecting active native callback trampolines.
    private val activeSubclasses = ConcurrentHashMap<Long, SubclassEntry>()
    private val childSubclasses = ConcurrentHashMap<Long, SubclassEntry>()

    fun areSystemAnimationsEnabled(): Boolean {
        if (!isWindows) return true
        return runCatching {
            val api = DesktopUser32Subclass.INSTANCE ?: return@runCatching true
            val enabledRef = IntByReference(1)
            val ok = api.SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, enabledRef, 0)
            if (ok) enabledRef.value != 0 else true
        }.getOrDefault(true)
    }

    fun applyBackgroundRecursive(window: Window, useDark: Boolean) {
        currentUseDark = useDark
        val color = if (useDark) darkAwtColor else lightAwtColor
        runCatching { setAwtBackground(window, color) }
    }

    fun prepareForClose(window: Window, useDark: Boolean) {
        if (!isWindows) return
        applyBackgroundRecursive(window, useDark)
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)
            applyClassBackgroundBrush(hwnd, useDark)
            subclassAllChildren(hwnd, Pointer.nativeValue(ptr))
            DesktopDwmApi.INSTANCE?.let { dwm ->
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_CAPTION_COLOR,
                    IntByReference(if (useDark) DARK_COLORREF else LIGHT_COLORREF),
                    4
                )
            }
        }
    }

    /**
     * Installs the parent and child `WM_NCCALCSIZE` / `WM_NCHITTEST` / `WM_ERASEBKGND` subclasses
     * if not yet installed and applies DWM theme, shadow, animation, and corner attributes.
     *
     * @return `true` if the native caption bar is suppressed by our active parent subclass (so
     * callers know it is safe to show the single custom Compose title bar).
     */
    fun installAndApply(window: Window, useDark: Boolean, isMaximized: Boolean): Boolean {
        if (!isWindows) return false
        return runCatching {
            applyBackgroundRecursive(window, useDark)
            if (!window.isDisplayable) return@runCatching false

            val ptr = Native.getComponentPointer(window) ?: return@runCatching false
            val hwnd = WinDef.HWND(ptr)
            val key = Pointer.nativeValue(ptr)

            applyClassBackgroundBrush(hwnd, useDark)

            // Keep all standard overlapped window flags active so DWM runs real transitions.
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

            val subclassActive = installParentSubclassIfNeeded(hwnd, key)
            subclassAllChildren(hwnd, key)

            // Trigger immediate WM_NCCALCSIZE recalculation to remove the native title bar.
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
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_BORDER_COLOR,
                    IntByReference(DesktopDwmApi.DWMWA_COLOR_NONE),
                    4
                )
                dwm.DwmSetWindowAttribute(
                    hwnd,
                    DesktopDwmApi.DWMWA_CAPTION_COLOR,
                    IntByReference(if (useDark) DARK_COLORREF else LIGHT_COLORREF),
                    4
                )
                applyCornerAndShadow(dwm, hwnd, isMaximized)
            }
            subclassActive
        }.getOrDefault(false)
    }

    fun setMaximizedCornerState(window: Window, isMaximized: Boolean) {
        if (!isWindows) return
        runCatching {
            if (!window.isDisplayable) return@runCatching
            val ptr = Native.getComponentPointer(window) ?: return@runCatching
            val hwnd = WinDef.HWND(ptr)
            subclassAllChildren(hwnd, Pointer.nativeValue(ptr))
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
            uninstallChildrenForParent(key)
            val entry = activeSubclasses.remove(key) ?: return@runCatching
            DesktopUser32Subclass.INSTANCE?.SetWindowLongPtrW(
                WinDef.HWND(ptr),
                GWLP_WNDPROC,
                entry.prevProc
            )
        }
    }

    private fun setAwtBackground(component: Component, color: Color) {
        component.background = color
        if (component is JFrame) {
            component.rootPane?.let {
                it.background = color
                it.isOpaque = true
            }
            component.contentPane?.let {
                it.background = color
                (it as? JComponent)?.isOpaque = true
            }
            component.glassPane?.background = color
        }
        if (component is Container) {
            for (child in component.components) {
                setAwtBackground(child, color)
            }
        }
    }

    private fun applyClassBackgroundBrush(hwnd: WinDef.HWND, useDark: Boolean) {
        val brush = if (useDark) darkBrush else lightBrush
        if (brush != null) {
            runCatching {
                DesktopUser32Subclass.INSTANCE?.SetClassLongPtrW(hwnd, GCLP_HBRBACKGROUND, brush)
            }
        }
    }

    private fun fillBackground(user32: DesktopUser32Subclass, hwnd: WinDef.HWND, wParam: WinDef.WPARAM): Boolean {
        val brush = (if (currentUseDark) darkBrush else lightBrush) ?: return false
        val hdcPtr = wParam.toLong()
        if (hdcPtr == 0L) return false
        val rect = WinDef.RECT()
        if (!user32.GetClientRect(hwnd, rect)) return false
        user32.FillRect(WinDef.HDC(Pointer(hdcPtr)), rect, brush)
        return true
    }

    private fun installParentSubclassIfNeeded(hwnd: WinDef.HWND, key: Long): Boolean {
        if (activeSubclasses.containsKey(key)) return true
        val user32 = DesktopUser32Subclass.INSTANCE ?: return false

        val prevProcHolder = AtomicReference<Pointer?>(user32.GetWindowLongPtrW(hwnd, GWLP_WNDPROC))
        val proc = object : DesktopUser32Subclass.WndProc {
            override fun callback(
                hwnd: WinDef.HWND,
                uMsg: Int,
                wParam: WinDef.WPARAM,
                lParam: WinDef.LPARAM
            ): WinDef.LRESULT {
                val prev = prevProcHolder.get() ?: return WinDef.LRESULT(0)
                try {
                    when (uMsg) {
                        WM_ERASEBKGND -> {
                            if (fillBackground(user32, hwnd, wParam)) {
                                return WinDef.LRESULT(1)
                            }
                        }

                        WM_NCCALCSIZE -> {
                            // Suppress the entire native caption bar & frame borders while
                            // preserving all WS_OVERLAPPEDWINDOW flags for real DWM animations.
                            if (wParam.toLong() != 0L && lParam.toLong() != 0L && isWindowZoomed(hwnd)) {
                                val rectPtr = Pointer(lParam.toLong())
                                val padded = getSystemMetricForWindow(hwnd, SM_CXPADDEDBORDER)
                                val frameX = getSystemMetricForWindow(hwnd, SM_CXSIZEFRAME) + padded
                                val frameY = getSystemMetricForWindow(hwnd, SM_CYSIZEFRAME) + padded

                                rectPtr.setInt(0, rectPtr.getInt(0) + frameX)
                                rectPtr.setInt(4, rectPtr.getInt(4) + frameY)
                                rectPtr.setInt(8, rectPtr.getInt(8) - frameX)
                                rectPtr.setInt(12, rectPtr.getInt(12) - frameY)
                            }
                            return WinDef.LRESULT(0)
                        }

                        WM_NCHITTEST -> {
                            val defaultHit = user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
                            val hitCode = defaultHit.toLong().toInt()

                            if (isWindowZoomed(hwnd)) {
                                return if (hitCode in HTLEFT..HTBOTTOMRIGHT) {
                                    WinDef.LRESULT(HTCLIENT.toLong())
                                } else {
                                    defaultHit
                                }
                            }

                            val resizeHit = computeResizeHit(hwnd, lParam)
                            if (resizeHit != 0) {
                                return WinDef.LRESULT(resizeHit.toLong())
                            }
                            return defaultHit
                        }

                        WM_PARENTNOTIFY -> {
                            val event = (wParam.toLong() and 0xFFFFL).toInt()
                            if (event == WM_CREATE) {
                                val parentKey = Pointer.nativeValue(hwnd.pointer)
                                val childPtr = lParam.toLong()
                                if (childPtr != 0L) {
                                    installChildSubclassIfNeeded(WinDef.HWND(Pointer(childPtr)), hwnd, parentKey)
                                }
                                subclassAllChildren(hwnd, parentKey)
                            }
                        }

                        WM_NCDESTROY -> {
                            val parentKey = Pointer.nativeValue(hwnd.pointer)
                            uninstallChildrenForParent(parentKey)
                            val removed = activeSubclasses.remove(parentKey)
                            if (removed != null) {
                                user32.SetWindowLongPtrW(hwnd, GWLP_WNDPROC, removed.prevProc)
                            }
                            return user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
                        }
                    }
                } catch (_: Throwable) {
                    // Never allow an exception to escape a native Win32 callback.
                }
                return user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
            }
        }

        val prevPtr = user32.SetWindowLongPtrW(hwnd, GWLP_WNDPROC, proc) ?: return false
        if (Pointer.nativeValue(prevPtr) == 0L) return false
        prevProcHolder.set(prevPtr)
        activeSubclasses[key] = SubclassEntry(proc = proc, prevProc = prevPtr, parentKey = key)
        return true
    }

    private fun subclassAllChildren(parentHwnd: WinDef.HWND, parentKey: Long) {
        val user32 = DesktopUser32Subclass.INSTANCE ?: return
        runCatching {
            val enumProc = object : DesktopUser32Subclass.WndEnumProc {
                override fun callback(hwnd: WinDef.HWND, data: Pointer?): Boolean {
                    applyClassBackgroundBrush(hwnd, currentUseDark)
                    installChildSubclassIfNeeded(hwnd, parentHwnd, parentKey)
                    return true
                }
            }
            user32.EnumChildWindows(parentHwnd, enumProc, null)
        }
    }

    private fun installChildSubclassIfNeeded(
        childHwnd: WinDef.HWND,
        parentHwnd: WinDef.HWND,
        parentKey: Long
    ) {
        val childKey = Pointer.nativeValue(childHwnd.pointer)
        if (childKey == 0L || childSubclasses.containsKey(childKey)) return
        val user32 = DesktopUser32Subclass.INSTANCE ?: return

        applyClassBackgroundBrush(childHwnd, currentUseDark)

        val prevProcHolder = AtomicReference<Pointer?>(user32.GetWindowLongPtrW(childHwnd, GWLP_WNDPROC))
        val proc = object : DesktopUser32Subclass.WndProc {
            override fun callback(
                hwnd: WinDef.HWND,
                uMsg: Int,
                wParam: WinDef.WPARAM,
                lParam: WinDef.LPARAM
            ): WinDef.LRESULT {
                val prev = prevProcHolder.get() ?: return WinDef.LRESULT(0)
                try {
                    when (uMsg) {
                        WM_ERASEBKGND -> {
                            if (fillBackground(user32, hwnd, wParam)) {
                                return WinDef.LRESULT(1)
                            }
                        }

                        WM_NCHITTEST -> {
                            // Because WM_NCCALCSIZE removes the native frame, Compose/Skiko's
                            // child HWND fills 100% of the window rect. Passing outer edge hits
                            // through as HTTRANSPARENT lets the parent window handle resizing.
                            if (!isWindowZoomed(parentHwnd) && computeResizeHit(parentHwnd, lParam) != 0) {
                                return WinDef.LRESULT(HTTRANSPARENT.toLong())
                            }
                        }

                        WM_NCDESTROY -> {
                            val removed = childSubclasses.remove(Pointer.nativeValue(hwnd.pointer))
                            if (removed != null) {
                                user32.SetWindowLongPtrW(hwnd, GWLP_WNDPROC, removed.prevProc)
                            }
                            return user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
                        }
                    }
                } catch (_: Throwable) {
                    // Never allow an exception to escape a native Win32 callback.
                }
                return user32.CallWindowProcW(prev, hwnd, uMsg, wParam, lParam)
            }
        }

        val prevPtr = user32.SetWindowLongPtrW(childHwnd, GWLP_WNDPROC, proc) ?: return
        if (Pointer.nativeValue(prevPtr) == 0L) return
        prevProcHolder.set(prevPtr)
        childSubclasses[childKey] = SubclassEntry(proc = proc, prevProc = prevPtr, parentKey = parentKey)
    }

    private fun uninstallChildrenForParent(parentKey: Long) {
        val user32 = DesktopUser32Subclass.INSTANCE ?: return
        val iterator = childSubclasses.entries.iterator()
        while (iterator.hasNext()) {
            val (childKey, entry) = iterator.next()
            if (entry.parentKey == parentKey) {
                iterator.remove()
                runCatching {
                    user32.SetWindowLongPtrW(
                        WinDef.HWND(Pointer(childKey)),
                        GWLP_WNDPROC,
                        entry.prevProc
                    )
                }
            }
        }
    }

    private fun computeResizeHit(parentHwnd: WinDef.HWND, lParam: WinDef.LPARAM): Int {
        val lp = lParam.toLong()
        val x = (lp and 0xFFFFL).toShort().toInt()
        val y = ((lp ushr 16) and 0xFFFFL).toShort().toInt()
        val rect = WinDef.RECT()
        if (!User32.INSTANCE.GetWindowRect(parentHwnd, rect)) return 0

        val padded = getSystemMetricForWindow(parentHwnd, SM_CXPADDEDBORDER)
        val borderX = (getSystemMetricForWindow(parentHwnd, SM_CXSIZEFRAME) + padded).coerceAtLeast(8)
        val borderY = (getSystemMetricForWindow(parentHwnd, SM_CYSIZEFRAME) + padded).coerceAtLeast(8)
        val topBorderY = (getSystemMetricForWindow(parentHwnd, SM_CYSIZEFRAME) + padded).coerceAtLeast(6)

        val onLeft = x in rect.left until (rect.left + borderX)
        val onRight = x in (rect.right - borderX) until rect.right
        val onTop = y in rect.top until (rect.top + topBorderY)
        val onBottom = y in (rect.bottom - borderY) until rect.bottom

        return when {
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
    }

    private fun isWindowZoomed(hwnd: WinDef.HWND): Boolean {
        return runCatching { DesktopUser32Subclass.INSTANCE?.IsZoomed(hwnd) ?: false }.getOrDefault(false)
    }

    private fun getSystemMetricForWindow(hwnd: WinDef.HWND, index: Int): Int {
        return runCatching {
            val api = DesktopUser32Subclass.INSTANCE
            if (api != null) {
                val dpi = api.GetDpiForWindow(hwnd)
                if (dpi > 0) {
                    return@runCatching api.GetSystemMetricsForDpi(index, dpi)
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
        val margins = if (isMaximized) {
            DwmMargins(0, 0, 0, 0)
        } else {
            DwmMargins(0, 0, 0, 1)
        }
        dwm.DwmExtendFrameIntoClientArea(hwnd, margins)
    }
}
