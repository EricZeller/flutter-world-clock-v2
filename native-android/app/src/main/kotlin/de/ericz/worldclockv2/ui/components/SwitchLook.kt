package de.ericz.worldclockv2.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.theme.mix

/**
 * A moment of the animation of a switch.
 *
 * @param progress runs evenly from 0 (off) to 1 (on) and back
 * @param press runs to 1 while a finger is on the switch
 * @param isOn where the thumb moves to
 */
internal class SwitchMoment(
    progress: Float,
    press: Float,
    private val isOn: Boolean,
    private val isMoving: Boolean,
    followsFinger: Boolean,
    val isFocused: Boolean,
) {
    /** The place of the thumb; it overshoots a little unless it follows a finger. */
    val position = when {
        followsFinger -> progress
        isOn -> overshooting.transform(progress)
        else -> 1 - overshooting.transform(1 - progress)
    }
    val colorShare = (if (isOn) EaseOut else EaseIn).transform(progress)
    val pressed = FastOutSlowInEasing.transform(press)

    /** The size of the thumb in dp: larger below a finger, longer on its way. */
    val thumbSize: Size

    init {
        val still = Size(24 + 4 * pressed, 24 + 4 * pressed)
        val way = if (isOn) progress else 1 - progress
        thumbSize = when {
            press == 1f || way > ARRIVED -> still
            way <= LEFT -> lerp(still, stretched, leaving.transform(way / LEFT))
            else -> lerp(stretched, still, arriving.transform((way - LEFT) / (ARRIVED - LEFT)))
        }
    }

    fun offColor(colors: ColorScheme) =
        if (isActive || isMoving && isOn) colors.onSurfaceVariant else colors.outline

    fun onColor(colors: ColorScheme) =
        if (isActive || isMoving && !isOn) colors.primaryContainer else colors.onPrimary

    private val isActive get() = pressed > 0 || isFocused

    private companion object {
        val overshooting = CubicBezierEasing(0.175f, 0.885f, 0.32f, 1.275f)
        val leaving = CubicBezierEasing(0.31f, 0f, 0.56f, 1f)
        val arriving = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val stretched = Size(34f, 22f)
        const val LEFT = 0.11f
        const val ARRIVED = 0.83f
    }
}

/** Draws a switch as Flutter's `_SwitchPainter` does, centered in 60 x 48 dp. */
internal class SwitchLook(
    private val colors: ColorScheme,
    private val onIcon: Painter,
    private val offIcon: Painter,
) {
    fun DrawScope.draw(moment: SwitchMoment) {
        drawTrack(moment.colorShare)
        val position = if (layoutDirection == LayoutDirection.Ltr) moment.position else 1 - moment.position
        val thumb = Offset(20.dp.toPx() + position * travel.toPx(), size.height / 2)
        val halo = if (moment.isFocused) 1f else moment.pressed
        if (halo > 0) {
            val ink = mix(colors.onSurface, colors.primary, moment.position.coerceIn(0f, 1f))
            drawCircle(ink.copy(alpha = 0.1f), 20.dp.toPx() * halo, thumb)
        }
        drawThumb(moment, thumb)
    }

    private fun DrawScope.drawTrack(share: Float) {
        val topLeft = Offset(4.dp.toPx(), 8.dp.toPx())
        val area = Size(52.dp.toPx(), 32.dp.toPx())
        val corner = CornerRadius(area.height / 2)
        drawRoundRect(mix(colors.surfaceContainerHighest, colors.primary, share), topLeft, area, corner)
        val border = 2.dp.toPx()
        drawRoundRect(
            color = mix(colors.outline, Color.Transparent, share),
            topLeft = topLeft + Offset(border / 2, border / 2),
            size = Size(area.width - border, area.height - border),
            cornerRadius = corner,
            style = Stroke(border),
        )
    }

    private fun DrawScope.drawThumb(moment: SwitchMoment, center: Offset) {
        val area = moment.thumbSize * density
        drawRoundRect(
            color = mix(moment.offColor(colors), moment.onColor(colors), moment.colorShare),
            topLeft = center - Offset(area.width / 2, area.height / 2),
            size = area,
            cornerRadius = CornerRadius(area.height / 2),
        )
        val iconColor = mix(colors.surfaceContainerHighest, colors.onPrimaryContainer, moment.colorShare)
        val iconSize = 16.dp.toPx()
        translate(center.x - iconSize / 2, center.y - iconSize / 2) {
            with(if (moment.position < 0.5f) offIcon else onIcon) {
                draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(iconColor))
            }
        }
    }

    companion object {
        /** How far the thumb moves. */
        val travel = 20.dp
    }
}
