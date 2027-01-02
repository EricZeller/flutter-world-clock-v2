package de.ericz.worldclockv2.ui.settings

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.ui.components.flutterShadow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val MIN_OPACITY = Settings.MIN_WIDGET_OPACITY
private const val MAX_OPACITY = 1.0

/** A finger that has not begun to scroll the page by then is meant for the slider. */
private const val MILLIS_UNTIL_NO_SCROLLING = 100L

/** How far an arrow key moves the slider, as a share of its length. */
private const val KEY_STEP = 0.05f

/** With the halo around it. */
private val thumbSize = 48.dp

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
    val isFocused by interactions.collectIsFocusedAsState()
    val isHeld = isPressed || isDragged
    val isActive = isHeld || isFocused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val held by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
        label = "held",
    )
    var width by remember { mutableIntStateOf(0) }
    var isUnfinished by remember { mutableStateOf(false) }
    val moveTo = { newPosition: Float ->
        isUnfinished = true
        state.value = newPosition
        onChange(newPosition * (MAX_OPACITY - MIN_OPACITY) + MIN_OPACITY)
    }
    val finish = {
        isUnfinished = false
        onChanged()
    }
    val currentMoveTo by rememberUpdatedState(moveTo)
    val thumbPx = with(LocalDensity.current) { thumbSize.toPx() }
    // The thumb comes to a finger that rests on the line. Compose waits until it moves or is lifted.
    LaunchedEffect(interactions, thumbPx) {
        interactions.interactions.collectLatest { press ->
            if (press !is PressInteraction.Press) return@collectLatest
            delay(MILLIS_UNTIL_NO_SCROLLING)
            currentMoveTo(((press.pressPosition.x - thumbPx / 2) / (width - thumbPx)).coerceIn(0f, 1f))
        }
    }
    // If that finger then scrolls the page after all, Compose does not report an end.
    LaunchedEffect(isHeld) { if (!isHeld && isUnfinished) finish() }
    fun onKey(event: KeyEvent): Boolean {
        val step = when (event.key) {
            Key.DirectionRight, Key.DirectionUp -> KEY_STEP
            Key.DirectionLeft, Key.DirectionDown -> -KEY_STEP
            else -> return false
        }
        when (event.type) {
            KeyEventType.KeyDown -> moveTo((state.value + step).coerceIn(0f, 1f))
            // Nothing is unfinished if the key only brought the focus here.
            KeyEventType.KeyUp -> if (isUnfinished) finish()
        }
        return true
    }
    val percent = "${(position * 100).roundToInt()}%"
    Slider(
        state = state,
        onValueChange = moveTo,
        modifier = Modifier
            .onSizeChanged { width = it.width }
            .onPreviewKeyEvent(::onKey)
            .semantics { stateDescription = percent },
        onValueChangeFinished = finish,
        interactionSource = interactions,
        thumb = {
            // The line leaves room for the halo at both ends.
            Box(
                Modifier.size(thumbSize).drawBehind {
                    if (isActive) drawCircle(colors.primary.copy(alpha = 0.1f), radius = size.width / 2 * held)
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
