package de.ericz.worldclockv2.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.pageInsets
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A message of [SnackBars], by which it can be closed. */
class SnackBar internal constructor(
    val text: String,
    val actionLabel: String?,
    internal val onAction: () -> Unit,
)

/**
 * The short messages of a page. They are shown one after another at its bottom, where the page places
 * the [SnackBarHost]. Like in Flutter a message goes after four seconds, one with a button only once
 * that is used or the message is closed.
 */
@Stable
class SnackBars internal constructor(private val scope: CoroutineScope) {
    /** The message that is shown, then those that wait. */
    private val queue = mutableStateListOf<SnackBar>()
    private val progress = Animatable(0f)
    private var timer: Job? = null
    private var isLeaving = false

    internal val current: SnackBar? get() = queue.firstOrNull()

    /** The share of the time that the shown message takes to come, 1 once it is there; it leaves backwards. */
    internal val arrival: Float get() = progress.value
    internal var fullHeight by mutableIntStateOf(0)

    /**
     * How much of the message is seen, in pixels from the bottom of the page; it covers the bottom inset
     * of the page as well. Buttons that read it for their place move along.
     */
    val height: Int get() = (fullHeight * FastOutSlowInEasing.transform(progress.value)).roundToInt()

    fun show(text: String, actionLabel: String? = null, onAction: () -> Unit = {}): SnackBar {
        val bar = SnackBar(text, actionLabel, onAction)
        queue += bar
        if (queue.size == 1) enter(bar)
        return bar
    }

    /** Has the shown message leave, after which the next one comes. */
    fun hideCurrent() {
        current?.let(::close)
    }

    /** Closes [bar], also if it was not shown yet. One that is gone already is left alone. */
    fun close(bar: SnackBar) {
        if (bar !== current) {
            queue.remove(bar)
        } else if (!isLeaving) {
            isLeaving = true
            timer?.cancel()
            scope.launch {
                progress.animateTo(0f, tween((MOVE_MILLIS * progress.value).toInt(), easing = LinearEasing))
                removeCurrent()
            }
        }
    }

    /** Takes [bar] away without letting it leave, as it was swiped away. */
    internal fun remove(bar: SnackBar) {
        if (bar !== current) return
        timer?.cancel()
        scope.launch {
            progress.snapTo(0f)
            if (bar === current) removeCurrent()
        }
    }

    private fun enter(bar: SnackBar) {
        timer = scope.launch {
            progress.animateTo(1f, tween(MOVE_MILLIS, easing = LinearEasing))
            if (bar.actionLabel != null) return@launch
            delay(SHOWN_MILLIS)
            close(bar)
        }
    }

    private fun removeCurrent() {
        queue.removeAt(0)
        isLeaving = false
        current?.let(::enter)
    }

    private companion object {
        const val MOVE_MILLIS = 250
        const val SHOWN_MILLIS = 4000L
    }
}

@Composable
fun rememberSnackBars(): SnackBars {
    val scope = rememberCoroutineScope()
    return remember(scope) { SnackBars(scope) }
}

/**
 * Flutter's `SnackBar` with fixed behavior for the messages in [snackBars]: over the whole width and
 * down to the edge of the screen, with its content above the bottom inset of the page.
 */
@Composable
fun SnackBarHost(snackBars: SnackBars, modifier: Modifier = Modifier) {
    val bar = snackBars.current ?: return
    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val content = measurable.measure(constraints)
                snackBars.fullHeight = content.height
                layout(content.width, snackBars.height) { content.place(0, 0) }
            }
            .semantics {
                liveRegion = LiveRegionMode.Polite
                dismiss { snackBars.remove(bar); true }
            },
    ) {
        key(bar) {
            SnackBarContent(bar, Modifier.swipedAway(snackBars::fullHeight) { snackBars.remove(bar) }) {
                bar.onAction()
                snackBars.close(bar)
            }
        }
    }
}

@Composable
private fun SnackBarContent(bar: SnackBar, modifier: Modifier, onAction: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = bar.actionLabel
    val width = LocalWindowInfo.current.containerDpSize.width - 30.dp
    val isActionBelow = label != null && isLongLabel(label, width)
    Column(
        modifier
            .background(colors.inverseSurface)
            .windowInsetsPadding(pageInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 24.dp, end = if (label == null) 24.dp else 0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = bar.text,
                modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                color = colors.inverseOnSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (label != null && !isActionBelow) SnackBarAction(label, onAction)
            if (isActionBelow) Spacer(Modifier.width(width * 0.4f))
        }
        if (label != null && isActionBelow) {
            SnackBarAction(label, onAction, Modifier.align(Alignment.End).padding(bottom = 14.dp))
        }
    }
}

/** Whether a button with this [label] takes more than a quarter of the [width]. */
@Composable
private fun isLongLabel(label: String, width: Dp): Boolean {
    // Flutter measures it without the font size of the system.
    val density = Density(LocalDensity.current.density)
    val text = rememberTextMeasurer().measure(label, MaterialTheme.typography.labelLarge, density = density)
    return with(density) { text.size.width.toDp() + 12.dp } > width * 0.25f
}

@Composable
private fun SnackBarAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var isUsed by remember { mutableStateOf(false) }
    TextButton(
        onClick = withClickSound {
            if (!isUsed) {
                isUsed = true
                onClick()
            }
        },
        modifier = modifier.padding(horizontal = 12.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary),
        contentPadding = PaddingValues(horizontal = 24.dp),
    ) { Text(label) }
}

/** Follows the finger down and calls [onSwipedAway] once let go far enough, like Flutter's `Dismissible`. */
@Composable
internal fun Modifier.swipedAway(height: () -> Int, onSwipedAway: () -> Unit): Modifier {
    var offset by remember { mutableFloatStateOf(0f) }
    val fling = with(LocalDensity.current) { 700.dp.toPx() }
    return draggable(
        state = rememberDraggableState { delta -> offset = (offset + delta).coerceAtLeast(0f) },
        orientation = Orientation.Vertical,
        onDragStopped = { velocity ->
            val isAway = velocity >= fling || velocity > -fling && offset > 0.4f * height()
            val end = if (isAway) height().toFloat() else 0f
            animate(offset, end, animationSpec = tween(durationMillis = 200)) { value, _ -> offset = value }
            if (isAway) onSwipedAway()
        },
    ).offset { IntOffset(0, offset.roundToInt()) }
}
