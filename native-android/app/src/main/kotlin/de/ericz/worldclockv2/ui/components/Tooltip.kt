package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import de.ericz.worldclockv2.ui.theme.textStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class TooltipTrigger { Tap, LongPress }

/**
 * Flutter's tooltip: the [message] in a small box below [content] for a moment after the [trigger].
 */
@Composable
fun Tooltip(
    message: String,
    modifier: Modifier = Modifier,
    trigger: TooltipTrigger = TooltipTrigger.LongPress,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val state = remember(scope, view) { TooltipState(scope, view) }
    val gestures = when (trigger) {
        TooltipTrigger.Tap -> Modifier.pointerInput(state) { detectTapGestures { state.onTap() } }
        TooltipTrigger.LongPress -> Modifier.pointerInput(state) {
            awaitEachGesture {
                // Before the content sees it, whose own tap a long press takes away.
                awaitFirstDown(pass = PointerEventPass.Initial)
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    state.onLongPress()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    state.hideLater()
                }
            }
        }
    }
    Box(modifier.then(gestures), propagateMinConstraints = true) {
        content()
        if (state.isOpen) TooltipPopup(message, state)
    }
}

@Composable
private fun TooltipPopup(message: String, state: TooltipState) {
    val density = LocalDensity.current
    val isDark = ThemeExtras.isDark
    Popup(
        popupPositionProvider = remember(density) { BelowCenter(density) },
        onDismissRequest = state::hide,
    ) {
        ProvideTextScale {
            Box(
                Modifier
                    .graphicsLayer { alpha = state.opacity.value }
                    .heightIn(min = 32.dp)
                    .background(
                        color = if (isDark) Color.White.copy(alpha = 0.9f) else Color(0xE6616161),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = message,
                    color = if (isDark) Color.Black else Color.White,
                    style = textStyle(TextRole.BodyMedium),
                )
            }
        }
    }
}

private class TooltipState(private val scope: CoroutineScope, private val view: View) {
    var isOpen by mutableStateOf(false)
        private set
    val opacity = Animatable(0f)
    private var timer: Job? = null

    fun onTap() {
        if (!isOpen) view.playClickSound()
        show()
        hideLater()
    }

    fun onLongPress() {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        show()
    }

    private fun show() {
        timer?.cancel()
        isOpen = true
        scope.launch { opacity.animateTo(1f, tween(FADE_IN_MILLIS, easing = FastOutSlowInEasing)) }
    }

    fun hideLater() {
        timer?.cancel()
        timer = scope.launch {
            delay(SHOWN_MILLIS)
            fadeOut()
        }
    }

    fun hide() {
        timer?.cancel()
        timer = scope.launch { fadeOut() }
    }

    private suspend fun fadeOut() {
        opacity.animateTo(0f, tween(FADE_OUT_MILLIS, easing = FastOutSlowInEasing))
        isOpen = false
    }

    private companion object {
        const val FADE_IN_MILLIS = 150
        const val SHOWN_MILLIS = 1500L
        const val FADE_OUT_MILLIS = 75
    }
}

/** Starts 24 dp below the center of the anchor, or ends as far above it where there is no room. */
private class BelowCenter(private val density: Density) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = with(density) {
        val offset = 24.dp.roundToPx()
        val margin = 10.dp.roundToPx()
        val center = anchorBounds.center
        val fitsBelow = center.y + offset + popupContentSize.height <= windowSize.height - margin
        val fitsAbove = center.y - offset - popupContentSize.height >= margin
        val y = if (fitsBelow || !fitsAbove) {
            minOf(center.y + offset, windowSize.height - margin)
        } else {
            maxOf(center.y - offset - popupContentSize.height, margin)
        }
        val space = windowSize.width - popupContentSize.width
        val x = if (space <= 2 * margin) {
            space / 2
        } else {
            (center.x - popupContentSize.width / 2).coerceIn(margin, space - margin)
        }
        IntOffset(x, y)
    }
}
