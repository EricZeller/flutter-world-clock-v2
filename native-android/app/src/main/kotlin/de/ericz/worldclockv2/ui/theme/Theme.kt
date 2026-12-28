package de.ericz.worldclockv2.ui.theme

import android.os.Build
import android.view.View
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.core.view.WindowCompat
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.ui.theme.color.hasSystemColors
import de.ericz.worldclockv2.ui.theme.color.seedColorScheme
import de.ericz.worldclockv2.ui.theme.color.systemColorScheme
import de.ericz.worldclockv2.ui.theme.color.systemPalettes
import de.ericz.worldclockv2.widget.WidgetColors

/**
 * The colors, fonts and icons of the system bars as in the Flutter app: the Material You colors of
 * the device unless the user picked a custom color or the device has none.
 */
@Composable
fun WorldClockTheme(settings: Settings, content: @Composable () -> Unit) {
    val isDark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = appColorScheme(settings, isDark)
    SystemBarIcons(isDark)
    MaterialTheme(colorScheme = animatedColorScheme(colors)) {
        ProvideTextScale {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                LocalIndication provides InkWellIndication(isDark),
                LocalIsDark provides isDark,
                LocalWidgetColors provides remember(colors) { colors.widgetColors() },
                content = content,
            )
        }
    }
}

@Composable
private fun appColorScheme(settings: Settings, isDark: Boolean): ColorScheme {
    if (settings.useCustomColor || !hasSystemColors()) {
        return remember(settings.customColor, isDark) { seedColorScheme(settings.customColor, isDark) }
    }
    // Read again whenever the configuration changes, as it does with the colors of the wallpaper.
    val resources = LocalResources.current
    val palettes = systemPalettes.map { resources.getColor(it, null) }
    return remember(palettes, isDark) { systemColorScheme(isDark) { resources.getColor(it, null) } }
}

@Composable
private fun SystemBarIcons(isDark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    // With each change of it, enableEdgeToEdge() goes by the mode of the system again.
    val configuration = LocalConfiguration.current
    LaunchedEffect(window, configuration, isDark) { window.setSystemBarIcons(isDark) }
}

/**
 * Dark icons on light colors and light ones on dark, by the mode of the app instead of the
 * system's. Flutter's app bars do the same. Every window has its own, so dialogs have to set them
 * too.
 */
fun Window.setSystemBarIcons(isDark: Boolean) {
    val bars = WindowCompat.getInsetsController(this, decorView)
    bars.isAppearanceLightStatusBars = !isDark
    // Before Android 15 the bar is black, see MainActivity.
    val hasBlackBar = Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM
    bars.isAppearanceLightNavigationBars = !isDark && !hasBlackBar
}

/**
 * Before Android 9 a window gives the focus to its first text field when it opens, and again whenever a
 * field has lost it, so the keyboard would open by itself and stay after "Done". The view around the
 * content takes that focus instead.
 */
fun Window.keepFocusFromFields() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return
    findViewById<View>(android.R.id.content).isFocusableInTouchMode = true
}

private val LocalIsDark = staticCompositionLocalOf { false }

/** What Flutter's `ThemeData` has besides the color scheme. */
object ThemeExtras {
    val isDark: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalIsDark.current

    /** An icon that is not in a button, a bar or a list tile, which have their own color for it. */
    val iconColor: Color
        @Composable @ReadOnlyComposable
        get() = if (isDark) Color.White else Color(0xDD000000)

    /** Behind the selected item of an open dropdown button. */
    val focusColor: Color
        @Composable @ReadOnlyComposable
        get() = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.12f)

    /** The text and icons of a disabled list tile. */
    val disabledColor: Color
        @Composable @ReadOnlyComposable
        get() = if (isDark) Color(0x62FFFFFF) else Color(0x61000000)
}

/** The colors the home screen widgets get, without those in between while the theme changes. */
val LocalWidgetColors = staticCompositionLocalOf<WidgetColors> { error("no WorldClockTheme") }

private fun ColorScheme.widgetColors() = WidgetColors(
    background = primaryContainer.toArgb(),
    primary = onPrimaryContainer.toArgb(),
    secondary = primary.toArgb(),
)
