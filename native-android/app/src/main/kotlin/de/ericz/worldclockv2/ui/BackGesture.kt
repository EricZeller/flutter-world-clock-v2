package de.ericz.worldclockv2.ui

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * A page under the finger of a back gesture, as Flutter's `PredictiveBackPageTransitionsBuilder` moves it:
 * it shrinks a little and gives way to the finger, so that what is below shows at its edges. Once the finger
 * is lifted, the page grows again and fades out to the right. If the gesture is taken back, it returns.
 *
 * Android tells how far the finger is from version 14 on. Before, and with the back button, a page closes
 * without this.
 */
@Stable
internal class BackGesture {
    /** From the first move until the page is gone or in its place again. */
    var isActive by mutableStateOf(false)
        private set

    private val progress = Animatable(0f)
    private var isFromRight = false
    private var moved by mutableFloatStateOf(0f)

    /** The share of the time that has passed since the finger was lifted. */
    private val leaving = Animatable(0f)

    /** The finger is where [event] tells, and was where [start] tells when it began to move. */
    suspend fun follow(start: BackEventCompat, event: BackEventCompat) {
        if (start.isOfButton) return
        isFromRight = start.swipeEdge == BackEventCompat.EDGE_RIGHT
        moved = event.touchY - start.touchY
        progress.snapTo(event.progress)
        isActive = true
    }

    suspend fun leave() = leaving.animateTo(1f, tween(PAGE_MILLIS, easing = LinearEasing))

    suspend fun takeBack() {
        moved = 0f
        progress.animateTo(0f, tween((PAGE_MILLIS * progress.value).roundToInt(), easing = LinearEasing))
        isActive = false
    }

    suspend fun reset() {
        isActive = false
        progress.snapTo(0f)
        leaving.snapTo(0f)
    }

    fun GraphicsLayerScope.place(corners: Shape) {
        val look = gestureLook(size, progress.value, isFromRight, moved, leaving.value)
        scaleX = look.scale
        scaleY = look.scale
        translationX = look.shift.x
        translationY = look.shift.y
        alpha = look.alpha
        shape = corners
        clip = true
    }
}

/** The button has no place on the screen, or the upper left corner on some versions of Android. */
private val BackEventCompat.isOfButton: Boolean
    get() = touchX.isNaN() || touchY.isNaN() || progress == 0f && touchX == 0f && touchY == 0f

/** How a page looks during a back gesture; the [shift] is that of its center. */
internal data class GestureLook(val scale: Float, val shift: Offset, val alpha: Float)

/**
 * The look of a page of this [size] when the finger has come so far, with its [progress] from 0 to 1, and has
 * [moved] up or down by so many pixels. [leaving] is the share of the time since it was lifted.
 */
internal fun Density.gestureLook(
    size: Size,
    progress: Float,
    isFromRight: Boolean,
    moved: Float,
    leaving: Float,
): GestureLook {
    fun maxShift(length: Float) = length / 20 - 8.dp.toPx()
    // Flutter divides pixels by dp here.
    val height = size.height / density
    val vertical = easeOut.transform((abs(moved) / height).coerceAtMost(1f)) * sign(moved)
    val byFinger = Offset(
        x = progress * maxShift(size.width) * if (isFromRight) -1 else 1,
        y = vertical * maxShift(size.height),
    )
    val gone = leavingEasing(leaving)
    val scale = 1 - 0.1f * progress * leavingEasing(1 - leaving)
    return GestureLook(
        scale = scale,
        shift = lerp(byFinger, Offset(size.height / 10, 0f), gone) * scale,
        alpha = 1 - gone,
    )
}

/** Takes 400 of the [PAGE_MILLIS]. */
private fun leavingEasing(share: Float) = emphasized.transform((share * PAGE_MILLIS / 400).coerceAtMost(1f))

private val easeOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/** Like the corners of the display, which cut off those of a page that is in its place. */
internal fun displayCorners(view: View): Shape {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return RectangleShape
    val insets = view.rootWindowInsets ?: return RectangleShape
    val (topLeft, topRight, bottomRight, bottomLeft) = listOf(
        RoundedCorner.POSITION_TOP_LEFT,
        RoundedCorner.POSITION_TOP_RIGHT,
        RoundedCorner.POSITION_BOTTOM_RIGHT,
        RoundedCorner.POSITION_BOTTOM_LEFT,
    ).map { insets.getRoundedCorner(it)?.radius?.toFloat() ?: 0f }
    return AbsoluteRoundedCornerShape(topLeft, topRight, bottomRight, bottomLeft)
}
