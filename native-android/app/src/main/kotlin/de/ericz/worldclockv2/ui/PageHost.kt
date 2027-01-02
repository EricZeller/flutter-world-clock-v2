package de.ericz.worldclockv2.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import de.ericz.worldclockv2.ui.components.KeyTarget
import de.ericz.worldclockv2.ui.components.takeKeys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Shows [page] above [base]. Unlike a navigation library it keeps [base] with
 * all of its state while it is covered, as Flutter's navigator does, so a
 * search, a scroll position or a loaded weather report is still there
 * afterwards. [base] is told whether it is covered, to pause its clocks.
 *
 * The transition is the one of Flutter's Material pages: both move by a
 * quarter of the width, the new one fades in, the old one out. A back gesture
 * moves only [page], see [BackGesture]. [onBack] has to take it away.
 *
 * What opens gets the focus. A field in [base] would else keep it, and with it
 * the keyboard, as [base] is only out of sight.
 */
@Composable
fun <T : Any> PageHost(
    page: T?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    base: @Composable (isCovered: Boolean) -> Unit,
    content: @Composable (T) -> Unit,
) {
    val state = remember { SeekableTransitionState<T?>(null) }
    val transition = rememberTransition(state, label = "page")
    val gesture = remember { BackGesture() }
    val scope = rememberCoroutineScope()
    // Still drawn while it leaves.
    var drawn by remember { mutableStateOf(page) }

    LaunchedEffect(page) {
        if (page != null) {
            gesture.reset()
            drawn = page
            state.animateTo(page)
        } else {
            if (gesture.isActive) {
                state.snapTo(null)
                gesture.leave()
            } else {
                state.animateTo(null)
            }
            drawn = null
            gesture.reset()
        }
    }
    PredictiveBackHandler(enabled = page != null) { events ->
        var start: BackEventCompat? = null
        try {
            events.collect { event -> gesture.follow(start ?: event.also { start = it }, event) }
            onBack()
        } catch (e: CancellationException) {
            // This coroutine has ended with the gesture.
            scope.launch { gesture.takeBack() }
            throw e
        }
    }

    val isCovered = transition.currentState != null && transition.targetState != null
    val view = LocalView.current
    val corners = remember(gesture.isActive) { displayCorners(view) }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        // Its place in the tree must not change, or it would start anew.
        Box(
            if (gesture.isActive) Modifier
            else Modifier.placedIf(!isCovered).pageMotion(transition, hiddenShift = -SHIFT) { it == null },
        ) { base(page != null) }
        drawn?.let { shown ->
            key(shown) {
                val motion =
                    if (gesture.isActive) Modifier.graphicsLayer { with(gesture) { place(corners) } }
                    else Modifier.pageMotion(transition, hiddenShift = SHIFT) { it != null }
                val keys = remember { KeyTarget() }
                LaunchedEffect(keys) { keys.requestFocus() }
                Box(motion.blockTouchesBelow().takeKeys(keys)) { content(shown) }
            }
        }
    }
}

internal const val PAGE_MILLIS = 450
private const val SHIFT = 0.25f

private val firstHalf = CubicBezierEasing(0.05f / 0.166666f, 0f, 0.133333f / 0.166666f, 0.06f / 0.4f)
private val secondHalf =
    CubicBezierEasing(
        (0.208333f - 0.166666f) / (1 - 0.166666f), (0.82f - 0.4f) / 0.6f,
        (0.25f - 0.166666f) / (1 - 0.166666f), 1f,
    )

/** Flutter's `Curves.easeInOutCubicEmphasized`: two curves that meet at (1/6, 0.4). */
internal val emphasized = Easing { fraction ->
    if (fraction < 0.166666f) firstHalf.transform(fraction / 0.166666f) * 0.4f
    else 0.4f + secondHalf.transform((fraction - 0.166666f) / (1 - 0.166666f)) * 0.6f
}

@Composable
private fun <T> Modifier.pageMotion(
    transition: Transition<T>,
    hiddenShift: Float,
    isShown: (T) -> Boolean,
): Modifier {
    val shift by transition.animateFloat(
        transitionSpec = { tween(PAGE_MILLIS, easing = emphasized) },
        label = "shift",
    ) { if (isShown(it)) 0f else hiddenShift }
    val alpha by transition.animateFloat(
        transitionSpec = {
            // The new page has faded in after three quarters, the old one out after one.
            val share = if (isShown(targetState)) 0.75f else 0.25f
            tween((PAGE_MILLIS * share).toInt(), easing = LinearEasing)
        },
        label = "alpha",
    ) { if (isShown(it)) 1f else 0f }
    return graphicsLayer {
        translationX = shift * size.width
        this.alpha = alpha
    }
}

/** Keeps what is hidden out of drawing, touch and screen readers without disposing it. */
fun Modifier.placedIf(isPlaced: Boolean): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { if (isPlaced) placeable.place(0, 0) }
}

/**
 * Takes the touches beside the buttons of a page, which else reach what is below while it is still or
 * again drawn. They must not be consumed, as this would cancel those on the buttons.
 */
private fun Modifier.blockTouchesBelow(): Modifier = pointerInput(Unit) {}
