package de.ericz.worldclockv2.ui.theme

import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.StyleRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.res.use
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.ui.theme.color.hasSystemColors

/**
 * Android draws the splash before the app runs. So the app tells it in advance to have the color of the clocks
 * page the next time, by the mode and the color in the [settings]. Before Android 12 a splash cannot be changed
 * and stays blue.
 *
 * The color is only used when the app is opened anew. If Android has ended it in the background, the splash has
 * the colors and the mode of the device, as at the first start.
 *
 * The mode is part of the theme. Android could be told it with `setApplicationNightMode` as well, but once an
 * app has done that, Android 13 to 17 no longer store the language chosen for it, which is then gone after a
 * restart (`PackageConfigPersister.updateFromImpl`).
 */
@Composable
fun SplashColors(settings: Settings) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val activity = LocalActivity.current ?: return
    LaunchedEffect(activity, settings.themeMode, settings.useCustomColor, settings.customColor) {
        // It asks another process, which must not delay the first frame.
        withFrameNanos {}
        activity.splashScreen.setSplashScreenTheme(splashTheme(activity.resources, settings))
    }
}

/** One of the themes in splash.xml. For a color that cannot be chosen any more it is that of the device. */
@StyleRes
internal fun splashTheme(resources: Resources, settings: Settings): Int {
    val hasStoredColor = settings.useCustomColor || !hasSystemColors()
    val color = if (hasStoredColor) seedColors.indexOf(settings.customColor) + 1 else 0
    val themes = when (settings.themeMode) {
        ThemeMode.System -> R.array.splash_themes
        ThemeMode.Light -> R.array.splash_themes_light
        ThemeMode.Dark -> R.array.splash_themes_dark
    }
    return resources.obtainTypedArray(themes).use { it.getResourceId(color, 0) }
}
