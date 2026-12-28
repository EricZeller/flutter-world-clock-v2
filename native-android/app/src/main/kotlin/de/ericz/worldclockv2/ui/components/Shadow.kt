package de.ericz.worldclockv2.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativePaint
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The shadow that Flutter draws below a surface: a blurred copy of it in a darker [color], moved
 * down by the [elevation] and blurred as far. The shadows of Android look different, the more the
 * higher a surface is.
 *
 * Compose's own `dropShadow` would look the same, but keeps a picture of every size and color it
 * has had, which adds up while a card grows or the theme fades.
 */
@Composable
fun Modifier.flutterShadow(elevation: Dp, shape: Shape, color: Color = Color.Black): Modifier {
    val shadow = remember { BlurredShape() }
    return drawBehind { with(shadow) { draw(shape, elevation, offset = elevation, spotColor(color)) } }
}

/**
 * Flutter's `BoxShadow`: a copy of the surface in the [color] itself, with a [blur] and moved down by
 * [offset]. [strength] is the share of both color and offset; what it reads only draws the shadow again.
 */
@Composable
internal fun Modifier.boxShadow(
    blur: Dp,
    offset: Dp,
    shape: Shape,
    color: Color,
    strength: () -> Float,
): Modifier {
    val shadow = remember { BlurredShape() }
    return drawBehind {
        val share = strength()
        if (share <= 0.01f) return@drawBehind
        with(shadow) { draw(shape, blur, offset * share, color.copy(alpha = color.alpha * share)) }
    }
}

/** Draws a shape blurred and keeps the picture of it until the shape changes. */
private class BlurredShape {
    private var pictured: Any? = null
    private lateinit var picture: ImageBitmap

    fun DrawScope.draw(shape: Shape, blur: Dp, offset: Dp, color: Color) {
        if (size.isEmpty() || blur.value <= 0) return
        // The standard deviation of the blur, as Flutter's engine calculates it.
        val sigma = (blur.value * SIGMA_PER_RADIUS + 0.5f) * density
        val margin = 3 * sigma
        // What is that blurred needs few pixels.
        val scale = maxOf(1f, sigma / 8)
        val key = listOf(shape, size, sigma, layoutDirection)
        if (key != pictured) {
            picture = picture(shape, sigma, margin, scale)
            pictured = key
        }
        drawImage(
            image = picture,
            dstOffset = IntOffset((-margin).roundToInt(), (offset.toPx() - margin).roundToInt()),
            dstSize = IntSize((picture.width * scale).roundToInt(), (picture.height * scale).roundToInt()),
            colorFilter = ColorFilter.tint(color),
        )
    }

    private fun DrawScope.picture(shape: Shape, sigma: Float, margin: Float, scale: Float): ImageBitmap {
        val area = Size(size.width + 2 * margin, size.height + 2 * margin) / scale
        val picture =
            ImageBitmap(ceil(area.width).toInt(), ceil(area.height).toInt(), ImageBitmapConfig.Alpha8)
        val paint = Paint()
        paint.nativePaint.maskFilter =
            BlurMaskFilter((sigma - 0.5f) / SIGMA_PER_RADIUS, BlurMaskFilter.Blur.NORMAL)
        Canvas(picture).apply {
            scale(1 / scale, 1 / scale)
            translate(margin, margin)
            drawOutline(shape.createOutline(size, layoutDirection, this@picture), paint)
        }
        return picture
    }
}

private const val SIGMA_PER_RADIUS = 0.57735f

/** The color of the shadow that light of this [color] leaves, from Skia's `SkShadowUtils`. */
private fun spotColor(color: Color): Color = with(color) {
    val alpha = alpha * 0.25f
    val luminance = (maxOf(red, green, blue) + minOf(red, green, blue)) / 2
    val alphaFactor = (2.6f + (-2.66667f + 1.06667f * alpha) * alpha) * alpha
    val colorFactor = (3.544762f + (-4.891428f + 2.3466f * luminance) * luminance) * luminance
    val grayAlpha = alpha * (1 - 0.4f * luminance)
    val colorAlpha = (alphaFactor * colorFactor).coerceIn(0f, 1f) * (1 - grayAlpha)
    val total = colorAlpha + grayAlpha
    val share = if (total == 0f) 0f else colorAlpha / total
    Color(red * share, green * share, blue * share, total)
}
