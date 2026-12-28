package de.ericz.worldclockv2.ui.theme.color

import android.R.color as AndroidColor
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * The colors the Flutter app makes from the custom color [seed]:
 * `ColorScheme.fromSeed(...).harmonized()`.
 */
fun seedColorScheme(seed: Int, isDark: Boolean): ColorScheme = fromSeed(seed, isDark).harmonized()

/**
 * The colors the Flutter app makes from the Material You palettes of the device, which
 * [systemColor] reads by their ids in `android.R.color`. They are not those of Compose's
 * `dynamicLightColorScheme`: the package dynamic_color 1.9.0 takes only the older roles from the
 * palettes and makes the newer ones, such as the surface containers, from the primary color.
 */
@RequiresApi(Build.VERSION_CODES.S)
fun systemColorScheme(isDark: Boolean, systemColor: (Int) -> Int): ColorScheme {
    fun color(light: Int, dark: Int) = Color(systemColor(if (isDark) dark else light))
    val primary = color(light = AndroidColor.system_accent1_600, dark = AndroidColor.system_accent1_200)
    val error = errorColors(isDark)
    return fromSeed(primary.toArgb(), isDark).copy(
        primary = primary,
        onPrimary = color(AndroidColor.system_accent1_0, AndroidColor.system_accent1_800),
        primaryContainer = color(AndroidColor.system_accent1_100, AndroidColor.system_accent1_700),
        onPrimaryContainer = color(AndroidColor.system_accent1_900, AndroidColor.system_accent1_100),
        inversePrimary = color(AndroidColor.system_accent1_200, AndroidColor.system_accent1_600),
        secondary = color(AndroidColor.system_accent2_600, AndroidColor.system_accent2_200),
        onSecondary = color(AndroidColor.system_accent2_0, AndroidColor.system_accent2_800),
        secondaryContainer = color(AndroidColor.system_accent2_100, AndroidColor.system_accent2_700),
        onSecondaryContainer = color(AndroidColor.system_accent2_900, AndroidColor.system_accent2_100),
        tertiary = color(AndroidColor.system_accent3_600, AndroidColor.system_accent3_200),
        onTertiary = color(AndroidColor.system_accent3_0, AndroidColor.system_accent3_800),
        tertiaryContainer = color(AndroidColor.system_accent3_100, AndroidColor.system_accent3_700),
        onTertiaryContainer = color(AndroidColor.system_accent3_900, AndroidColor.system_accent3_100),
        onErrorContainer = error(10, 80),
        surface = color(AndroidColor.system_neutral1_10, AndroidColor.system_neutral1_900),
        onSurface = color(AndroidColor.system_neutral1_900, AndroidColor.system_neutral1_100),
        surfaceVariant = color(AndroidColor.system_neutral2_100, AndroidColor.system_neutral2_700),
        onSurfaceVariant = color(AndroidColor.system_neutral2_700, AndroidColor.system_neutral2_200),
        surfaceTint = primary,
        inverseSurface = color(AndroidColor.system_neutral1_800, AndroidColor.system_neutral1_100),
        inverseOnSurface = color(AndroidColor.system_neutral1_50, AndroidColor.system_neutral1_800),
        outline = color(AndroidColor.system_neutral2_500, AndroidColor.system_neutral2_400),
        outlineVariant = color(AndroidColor.system_neutral2_200, AndroidColor.system_neutral2_700),
        scrim = color(AndroidColor.system_neutral1_1000, AndroidColor.system_neutral1_1000),
    ).harmonized()
}

/** One color of each palette of the device, by which a change of the wallpaper shows. */
@RequiresApi(Build.VERSION_CODES.S)
val systemPalettes = listOf(
    AndroidColor.system_accent1_600,
    AndroidColor.system_accent2_600,
    AndroidColor.system_accent3_600,
    AndroidColor.system_neutral1_600,
    AndroidColor.system_neutral2_600,
)

/**
 * Flutter's `ColorScheme.fromSeed` in its default variant, which only differs by the tones for
 * light and dark.
 */
private fun fromSeed(seed: Int, isDark: Boolean): ColorScheme {
    val hue = hctOf(seed).hue
    val primary = colors(hue, chroma = 36.0, isDark)
    val secondary = colors(hue, chroma = 16.0, isDark)
    val tertiary = colors(hue + 60, chroma = 24.0, isDark)
    val neutral = colors(hue, chroma = 6.0, isDark)
    val neutralVariant = colors(hue, chroma = 8.0, isDark)
    val error = errorColors(isDark)
    return ColorScheme(
        primary = primary(40, 80),
        onPrimary = primary(100, 20),
        primaryContainer = primary(90, 30),
        onPrimaryContainer = primary(30, 90),
        inversePrimary = primary(80, 40),
        secondary = secondary(40, 80),
        onSecondary = secondary(100, 20),
        secondaryContainer = secondary(90, 30),
        onSecondaryContainer = secondary(30, 90),
        tertiary = tertiary(40, 80),
        onTertiary = tertiary(100, 20),
        tertiaryContainer = tertiary(90, 30),
        onTertiaryContainer = tertiary(30, 90),
        background = neutral(98, 6),
        onBackground = neutral(10, 90),
        surface = neutral(98, 6),
        onSurface = neutral(10, 90),
        surfaceVariant = neutralVariant(90, 30),
        onSurfaceVariant = neutralVariant(30, 80),
        surfaceTint = primary(40, 80),
        inverseSurface = neutral(20, 90),
        inverseOnSurface = neutral(95, 20),
        error = error(40, 80),
        onError = error(100, 20),
        errorContainer = error(90, 30),
        onErrorContainer = error(30, 90),
        outline = neutralVariant(50, 60),
        outlineVariant = neutralVariant(80, 30),
        scrim = neutral(0, 0),
        surfaceBright = neutral(98, 24),
        surfaceDim = neutral(87, 6),
        surfaceContainer = neutral(94, 12),
        surfaceContainerHigh = neutral(92, 17),
        surfaceContainerHighest = neutral(90, 22),
        surfaceContainerLow = neutral(96, 10),
        surfaceContainerLowest = neutral(100, 4),
        primaryFixed = primary(90, 90),
        primaryFixedDim = primary(80, 80),
        onPrimaryFixed = primary(10, 10),
        onPrimaryFixedVariant = primary(30, 30),
        secondaryFixed = secondary(90, 90),
        secondaryFixedDim = secondary(80, 80),
        onSecondaryFixed = secondary(10, 10),
        onSecondaryFixedVariant = secondary(30, 30),
        tertiaryFixed = tertiary(90, 90),
        tertiaryFixedDim = tertiary(80, 80),
        onTertiaryFixed = tertiary(10, 10),
        onTertiaryFixedVariant = tertiary(30, 30),
    )
}

/** Returns the color for a tone in light and another one in dark colors. */
private fun colors(hue: Double, chroma: Double, isDark: Boolean): (light: Int, dark: Int) -> Color =
    { light, dark -> Color(argbOf(hue, chroma, (if (isDark) dark else light).toDouble())) }

private fun errorColors(isDark: Boolean) = colors(hue = 25.0, chroma = 84.0, isDark)

private fun ColorScheme.harmonized(): ColorScheme {
    fun Color.harmonized() = Color(harmonize(toArgb(), primary.toArgb()))
    return copy(
        error = error.harmonized(),
        onError = onError.harmonized(),
        errorContainer = errorContainer.harmonized(),
        onErrorContainer = onErrorContainer.harmonized(),
    )
}
