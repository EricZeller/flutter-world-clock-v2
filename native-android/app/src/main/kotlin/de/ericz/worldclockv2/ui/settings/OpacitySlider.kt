package de.ericz.worldclockv2.ui.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import de.ericz.worldclockv2.ui.components.flutterShadow
import kotlin.math.roundToInt

private const val MIN_OPACITY = 0.1
private const val MAX_OPACITY = 1.0

/**
 * Flutter's `Slider`: its line is thinner than in newer versions of Material, and its thumb is round.
 * [onChange] is called while it moves and [onChanged] once it is let go.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OpacitySlider(opacity: Double, onChange: (Double) -> Unit, onChanged: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val position = ((opacity - MIN_OPACITY) / (MAX_OPACITY - MIN_OPACITY)).toFloat().coerceIn(0f, 1f)
    val state = rememberSliderState(position)
    SideEffect { state.value = position }

    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val isDragged by interactions.collectIsDraggedAsState()
    val isHeld = isPressed || isDragged
    val held by animateFloatAsState(
        targetValue = if (isHeld) 1f else 0f,
        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
        label = "held",
    )
    val percent = "${(position * 100).roundToInt()}%"
    Slider(
        state = state,
        onValueChange = {
            state.value = it
            onChange(it * (MAX_OPACITY - MIN_OPACITY) + MIN_OPACITY)
        },
        modifier = Modifier.semantics { stateDescription = percent },
        onValueChangeFinished = onChanged,
        interactionSource = interactions,
        thumb = {
            // As large as the halo around it, for which the line leaves room at both ends.
            Box(
                Modifier.size(48.dp).drawBehind {
                    if (isHeld) drawCircle(colors.primary.copy(alpha = 0.1f), radius = size.width / 2 * held)
                },
                contentAlignment = Alignment.Center,
            ) {
                Spacer(
                    Modifier
                        .size(20.dp)
                        .flutterShadow(lerp(1.dp, 6.dp, held), CircleShape)
                        .background(colors.primary, CircleShape),
                )
            }
        },
        track = { SliderLine(it.value, colors.primary, colors.surfaceContainerHighest) },
    )
}

@Composable
private fun SliderLine(position: Float, active: Color, inactive: Color) = Spacer(
    Modifier.fillMaxWidth().height(6.dp).drawBehind {
        val thumb = size.width * position
        val end = 2.dp.toPx()
        if (thumb < size.width - end) {
            drawRoundRect(
                color = inactive,
                topLeft = Offset(thumb - end, 1.dp.toPx()),
                size = Size(size.width - thumb + end, 4.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
        if (thumb > end) {
            drawRoundRect(
                color = active,
                size = Size(thumb + end, size.height),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    },
)
