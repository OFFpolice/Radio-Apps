package com.offpolice.webradiobot.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.offpolice.webradiobot.shared.SharedThemeSetting

@Immutable
class DesktopThemeColors(
    val bg: Color,
    val cardBg: Color,
    val searchBg: Color,
    val activeCardBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color
)

val DarkDesktopColors = DesktopThemeColors(
    bg = Color(0xFF121212),
    cardBg = Color(0xFF1E1E1E),
    searchBg = Color(0xFF2C2C2C),
    activeCardBg = Color(0x26C2185B),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB0B0B0),
    textMuted = Color(0xFF6E6E6E),
    divider = Color(0x33FFFFFF)
)

val LightDesktopColors = DesktopThemeColors(
    bg = Color(0xFFF5F5F7),
    cardBg = Color(0xFFFFFFFF),
    searchBg = Color(0xFFE2E2E5),
    activeCardBg = Color(0x1CC2185B),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF333333),
    textMuted = Color(0xFF777777),
    divider = Color(0x24000000)
)

val PrimaryPink = Color(0xFFE91E63)
val SecondaryPink = Color(0xFFC2185B)
val LightPink = Color(0xFFF06292)

val LocalDesktopColors = staticCompositionLocalOf { DarkDesktopColors }

val DarkBg @Composable get() = LocalDesktopColors.current.bg
val CardBg @Composable get() = LocalDesktopColors.current.cardBg
val SearchBg @Composable get() = LocalDesktopColors.current.searchBg
val ActiveCardBg @Composable get() = LocalDesktopColors.current.activeCardBg
val DividerColor @Composable get() = LocalDesktopColors.current.divider
val TextPrimary @Composable get() = LocalDesktopColors.current.textPrimary
val TextSecondary @Composable get() = LocalDesktopColors.current.textSecondary
val TextMuted @Composable get() = LocalDesktopColors.current.textMuted

private val systemPrefersDark: Boolean by lazy {
    detectSystemDarkTheme()
}

private fun detectSystemDarkTheme(): Boolean {
    return try {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        when {
            os.contains("win") -> {
                val proc = ProcessBuilder(
                    "reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                    "/v", "AppsUseLightTheme"
                ).redirectErrorStream(true).start()
                val out = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                when {
                    out.contains("0x1") -> false
                    out.contains("0x0") -> true
                    else -> true
                }
            }
            os.contains("mac") -> {
                val proc = ProcessBuilder("defaults", "read", "-g", "AppleInterfaceStyle")
                    .redirectErrorStream(true).start()
                val out = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                out.contains("Dark", ignoreCase = true)
            }
            else -> {
                val proc = ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")
                    .redirectErrorStream(true).start()
                val out = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                if (out.contains("prefer-light", ignoreCase = true)) false else true
            }
        }
    } catch (_: Exception) {
        true
    }
}

fun resolveDesktopDarkTheme(themeSetting: SharedThemeSetting): Boolean = when (themeSetting) {
    SharedThemeSetting.DARK -> true
    SharedThemeSetting.LIGHT -> false
    SharedThemeSetting.SYSTEM -> systemPrefersDark
}

@Composable
fun WebRadioDesktopTheme(
    themeSetting: SharedThemeSetting,
    content: @Composable () -> Unit
) {
    val useDark = resolveDesktopDarkTheme(themeSetting)
    val targetColors = if (useDark) DarkDesktopColors else LightDesktopColors
    val animationsEnabled = remember { DesktopWindowEffects.areSystemAnimationsEnabled() }
    val animSpec = remember(animationsEnabled) { tween<Color>(if (animationsEnabled) 220 else 0) }
    val bg by animateColorAsState(targetColors.bg, animationSpec = animSpec)
    val cardBg by animateColorAsState(targetColors.cardBg, animationSpec = animSpec)
    val searchBg by animateColorAsState(targetColors.searchBg, animationSpec = animSpec)
    val activeCardBg by animateColorAsState(targetColors.activeCardBg, animationSpec = animSpec)
    val textPrimary by animateColorAsState(targetColors.textPrimary, animationSpec = animSpec)
    val textSecondary by animateColorAsState(targetColors.textSecondary, animationSpec = animSpec)
    val textMuted by animateColorAsState(targetColors.textMuted, animationSpec = animSpec)
    val divider by animateColorAsState(targetColors.divider, animationSpec = animSpec)
    val colors = DesktopThemeColors(
        bg = bg,
        cardBg = cardBg,
        searchBg = searchBg,
        activeCardBg = activeCardBg,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textMuted = textMuted,
        divider = divider
    )
    val m3Scheme = if (useDark) {
        darkColorScheme(
            primary = PrimaryPink,
            secondary = SecondaryPink,
            background = colors.bg,
            surface = colors.cardBg,
            onPrimary = Color.White,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = PrimaryPink,
            secondary = SecondaryPink,
            background = colors.bg,
            surface = colors.cardBg,
            onPrimary = Color.White,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    }

    CompositionLocalProvider(LocalDesktopColors provides colors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}
