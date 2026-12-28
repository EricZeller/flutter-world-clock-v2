package de.ericz.worldclockv2.ui.theme

import android.os.Build
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Scales the texts in [content] with the font size of the system as Flutter does, by at most
 * [maxScale] as in `MediaQuery.withClampedTextScaling`.
 *
 * A dialog, popup or sheet is a window of its own, in which Compose sets its own scale again. Its
 * content needs this once more.
 */
@Composable
fun ProvideTextScale(maxScale: Float = Float.POSITIVE_INFINITY, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scaled = remember(density, maxScale) { TextScale(density, maxScale) }
    val typography = remember(scaled) { scaled.typography() }
    CompositionLocalProvider(LocalDensity provides scaled) {
        MaterialTheme(typography = typography) {
            CompositionLocalProvider(LocalTextStyle provides typography.bodyMedium, content = content)
        }
    }
}

/**
 * Before Android 14 the font size of the system enlarges all texts alike, and so does Flutter.
 * Compose enlarges big texts less on every version unless the scale is [linear].
 */
data class TextScale(
    private val system: Density,
    private val maxScale: Float = Float.POSITIVE_INFINITY,
    private val linear: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
) : Density {
    override val density = system.density
    override val fontScale = system.fontScale.coerceAtMost(maxScale)

    override fun TextUnit.toDp(): Dp =
        if (linear) (value * fontScale).dp
        else with(system) { toDp() }.coerceAtMost((value * maxScale).dp)

    override fun Dp.toSp(): TextUnit =
        if (linear) (value / fontScale).sp
        else maxOf(with(system) { toSp() }.value, value / maxScale).sp
}
