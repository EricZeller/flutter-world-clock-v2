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

/**
 * Android draws the splash before the app runs. So the app tells it in advance to have the color of the clocks
 * page the next time, by the color and the mode in the [settings]. Until then, as at the first start, it has
 * the color of the device. Before Android 12 a splash cannot be changed and stays blue.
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
    val color = if (settings.useCustomColor) seedColors.indexOf(settings.customColor) + 1 else 0
    val mode = when (settings.themeMode) {
        ThemeMode.System -> 0
        ThemeMode.Light -> 1
        ThemeMode.Dark -> 2
    }
    return resources.obtainTypedArray(R.array.splash_themes).use { it.getResourceId(color * 3 + mode, 0) }
}
