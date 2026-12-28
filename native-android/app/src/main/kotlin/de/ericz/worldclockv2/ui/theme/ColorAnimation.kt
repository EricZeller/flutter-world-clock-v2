package de.ericz.worldclockv2.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Fades from the last colors to [target] like Flutter's `MaterialApp`. */
@Composable
internal fun animatedColorScheme(target: ColorScheme): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target === to) return@LaunchedEffect
        from = mix(from, to, progress.value)
        progress.snapTo(0f)
        to = target
        progress.animateTo(1f, tween(FADE_MILLIS, easing = LinearEasing))
    }
    return mix(from, to, progress.value)
}

private const val FADE_MILLIS = 200

private fun mix(from: ColorScheme, to: ColorScheme, share: Float): ColorScheme {
    if (share == 0f) return from
    if (share == 1f) return to
    fun mix(color: ColorScheme.() -> Color) = mix(from.color(), to.color(), share)
    return ColorScheme(
        primary = mix { primary },
        onPrimary = mix { onPrimary },
        primaryContainer = mix { primaryContainer },
        onPrimaryContainer = mix { onPrimaryContainer },
        inversePrimary = mix { inversePrimary },
        secondary = mix { secondary },
        onSecondary = mix { onSecondary },
        secondaryContainer = mix { secondaryContainer },
        onSecondaryContainer = mix { onSecondaryContainer },
        tertiary = mix { tertiary },
        onTertiary = mix { onTertiary },
        tertiaryContainer = mix { tertiaryContainer },
        onTertiaryContainer = mix { onTertiaryContainer },
        background = mix { background },
        onBackground = mix { onBackground },
        surface = mix { surface },
        onSurface = mix { onSurface },
        surfaceVariant = mix { surfaceVariant },
        onSurfaceVariant = mix { onSurfaceVariant },
        surfaceTint = mix { surfaceTint },
        inverseSurface = mix { inverseSurface },
        inverseOnSurface = mix { inverseOnSurface },
        error = mix { error },
        onError = mix { onError },
        errorContainer = mix { errorContainer },
        onErrorContainer = mix { onErrorContainer },
        outline = mix { outline },
        outlineVariant = mix { outlineVariant },
        scrim = mix { scrim },
        surfaceBright = mix { surfaceBright },
        surfaceDim = mix { surfaceDim },
        surfaceContainer = mix { surfaceContainer },
        surfaceContainerHigh = mix { surfaceContainerHigh },
        surfaceContainerHighest = mix { surfaceContainerHighest },
        surfaceContainerLow = mix { surfaceContainerLow },
        surfaceContainerLowest = mix { surfaceContainerLowest },
        primaryFixed = mix { primaryFixed },
        primaryFixedDim = mix { primaryFixedDim },
        onPrimaryFixed = mix { onPrimaryFixed },
        onPrimaryFixedVariant = mix { onPrimaryFixedVariant },
        secondaryFixed = mix { secondaryFixed },
        secondaryFixedDim = mix { secondaryFixedDim },
        onSecondaryFixed = mix { onSecondaryFixed },
        onSecondaryFixedVariant = mix { onSecondaryFixedVariant },
        tertiaryFixed = mix { tertiaryFixed },
        tertiaryFixedDim = mix { tertiaryFixedDim },
        onTertiaryFixed = mix { onTertiaryFixed },
        onTertiaryFixedVariant = mix { onTertiaryFixedVariant },
    )
}

/** Like Flutter's `Color.lerp`; Compose's own `lerp` takes another way through the colors. */
internal fun mix(from: Color, to: Color, share: Float) = Color(
    red = from.red + (to.red - from.red) * share,
    green = from.green + (to.green - from.green) * share,
    blue = from.blue + (to.blue - from.blue) * share,
    alpha = from.alpha + (to.alpha - from.alpha) * share,
)
