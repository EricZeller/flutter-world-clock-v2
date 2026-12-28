package de.ericz.worldclockv2.ui.theme

import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Lets the font size of the system enlarge the texts in [content] by at most [maxScale], like
 * Flutter's `MediaQuery.withClampedTextScaling`.
 */
@Composable
fun ProvideTextScale(maxScale: Float = Float.POSITIVE_INFINITY, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val limit = minOf(maxScale, LocalMaxTextScale.current)
    val typography = remember(density, limit) { density.typography(limit) }
    // MaterialTheme sets its own.
    val indication = LocalIndication.current
    MaterialTheme(typography = typography) {
        CompositionLocalProvider(
            LocalMaxTextScale provides limit,
            LocalTextStyle provides typography.bodyMedium,
            LocalIndication provides indication,
            content = content,
        )
    }
}

internal val LocalMaxTextScale = compositionLocalOf { Float.POSITIVE_INFINITY }

/** The size of something that grows along with the texts, such as an icon beside them. */
@Composable
@ReadOnlyComposable
fun scaledWithText(size: Float): Dp = LocalDensity.current.textSize(size, LocalMaxTextScale.current)

/**
 * The size of the letters of a text with this [fontSize]. Before Android 14 the font size of the
 * system enlarges all texts alike, and so does Flutter ([isLinear]). Compose enlarges big ones less
 * on every version, so its `sp` cannot be used as they are.
 */
internal fun Density.textSize(
    fontSize: Float,
    maxScale: Float,
    isLinear: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
): Dp {
    val size = if (isLinear) (fontSize * fontScale).dp else fontSize.sp.toDp()
    return size.coerceAtMost((fontSize * maxScale).dp)
}
