package de.ericz.worldclockv2.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.theme.mix
import kotlin.math.abs

/**
 * Flutter's `CheckboxListTile`: a [ListTile] with a check box, which a tap anywhere on it changes.
 *
 * @param secondary is at the start and the check box at the end, or the other way round with
 * [isCheckboxFirst]
 */
@Composable
fun CheckboxTile(
    value: Boolean,
    onChange: (Boolean) -> Unit,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: @Composable () -> Unit = {},
    secondary: @Composable () -> Unit = {},
    isCheckboxFirst: Boolean = false,
    isThreeLine: Boolean = false,
    isCompact: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 24.dp),
) {
    val checkbox = @Composable {
        // Only the tile makes a sound in Flutter, and only it gets the focus.
        SoundEffectOnInteraction(enabled = false) {
            Checkbox(value, onChange, Modifier.focusProperties { canFocus = false }.clearAndSetSemantics {})
        }
    }
    ListTile(
        title = title,
        modifier = modifier.toggleable(value, role = Role.Checkbox, onValueChange = onChange),
        subtitle = subtitle,
        leading = if (isCheckboxFirst) checkbox else secondary,
        trailing = if (isCheckboxFirst) secondary else checkbox,
        isThreeLine = isThreeLine,
        isCompact = isCompact,
        contentPadding = contentPadding,
    )
}

/** Flutter's `Checkbox`. The one of Compose is larger and has another check mark. */
@Composable
private fun Checkbox(value: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val progress = remember { Animatable(if (value) 1f else 0f) }
    LaunchedEffect(value) {
        val target = if (value) 1f else 0f
        val millis = TOGGLE_MILLIS * abs(target - progress.value)
        progress.animateTo(target, tween(millis.toInt(), easing = LinearEasing))
    }
    Spacer(
        modifier
            .toggleable(
                value = value,
                interactionSource = interactions,
                indication = ripple(bounded = false, radius = 20.dp),
                role = Role.Checkbox,
                onValueChange = onChange,
            )
            .size(40.dp)
            .drawBehind {
                drawCheckbox(
                    progress = (if (value) EaseIn else EaseOut).transform(progress.value),
                    fill = colors.primary,
                    mark = if (value) colors.onPrimary else Color.Transparent,
                    border = if (isPressed) colors.onSurface else colors.onSurfaceVariant,
                )
            },
    )
}

private const val TOGGLE_MILLIS = 200

private const val BOX_SIZE = 18f
private const val STROKE = 2f
private val markStart = Offset(0.15f, 0.45f) * BOX_SIZE
private val markMiddle = Offset(0.4f, 0.7f) * BOX_SIZE
private val markEnd = Offset(0.85f, 0.25f) * BOX_SIZE

/**
 * Up to the half of [progress] the box shrinks a little and is filled while its border fades, then it
 * grows back and the check mark is drawn from left to right. In dp, like the numbers of Flutter.
 */
private fun DrawScope.drawCheckbox(progress: Float, fill: Color, mark: Color, border: Color) {
    val inset = 1 - abs(progress - 0.5f) * 2
    val boxSize = BOX_SIZE - inset * STROKE
    scale(density, pivot = center) {
        val origin = center - Offset(BOX_SIZE, BOX_SIZE) / 2f
        val topLeft = origin + Offset(inset, inset)
        drawRoundRect(
            color = mix(Color.Transparent, fill, (progress * 4).coerceAtMost(1f)),
            topLeft = topLeft,
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(2f),
        )
        if (progress <= 0.5f) {
            val width = STROKE * (1 - progress)
            drawRoundRect(
                color = mix(border, Color.Transparent, progress),
                topLeft = topLeft + Offset(width, width) / 2f,
                size = Size(boxSize - width, boxSize - width),
                cornerRadius = CornerRadius(2f - width / 2),
                style = Stroke(width),
            )
        } else {
            val drawn = (progress - 0.5f) * 2
            val path = Path().apply {
                moveTo(origin.x + markStart.x, origin.y + markStart.y)
                val middle = if (drawn < 0.5f) lerp(markStart, markMiddle, drawn * 2) else markMiddle
                lineTo(origin.x + middle.x, origin.y + middle.y)
                if (drawn >= 0.5f) {
                    val end = lerp(markMiddle, markEnd, drawn * 2 - 1)
                    lineTo(origin.x + end.x, origin.y + end.y)
                }
            }
            drawPath(path, mark, style = Stroke(STROKE))
        }
    }
}
