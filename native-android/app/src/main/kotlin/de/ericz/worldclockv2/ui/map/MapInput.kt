package de.ericz.worldclockv2.ui.map

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

/**
 * Moves the map of [viewer] with fingers, a mouse and a touchpad, and calls
 * [onTap] with the place of the map that was tapped. A mouse wheel, which
 * scrolls by [wheelStep] pixels elsewhere, zooms.
 *
 * Compose starts this anew when the page moves elsewhere, such as beside the
 * rail. It does not hear then that a finger is lifted, so it lets go of the map.
 */
fun Modifier.mapGestures(viewer: MapViewer, wheelStep: Float, onTap: (MapPoint) -> Unit): Modifier =
    this then MapGesturesElement(viewer, wheelStep, onTap)

private data class MapGesturesElement(
    val viewer: MapViewer,
    val wheelStep: Float,
    val onTap: (MapPoint) -> Unit,
) : ModifierNodeElement<MapGesturesNode>() {
    override fun create() = MapGesturesNode(this)

    override fun update(node: MapGesturesNode) = node.update(this)
}

/**
 * A `pointerInput` that also learns when Android cancels a gesture on the
 * touchpad, which Compose only tells a node.
 */
private class MapGesturesNode(private var element: MapGesturesElement) : DelegatingNode() {
    private var onCancel = {}

    private val pointers = delegate(
        SuspendingPointerInputModifierNode {
            val viewer = element.viewer
            val input = MapInput(viewer, density, viewConfiguration.touchSlop, element.wheelStep) { element.onTap(it) }
            try {
                coroutineScope {
                    var movement: Job? = null
                    fun moveOn() {
                        if (viewer.isMoving && movement?.isActive != true) movement = launch { viewer.moveOn() }
                    }
                    onCancel = {
                        input.cancelTouchpad()
                        moveOn()
                    }
                    awaitPointerEventScope {
                        while (true) {
                            input.handle(awaitPointerEvent())
                            moveOn()
                        }
                    }
                }
            } finally {
                viewer.endGesture(0.0, 0.0, 0.0)
            }
        },
    )

    init {
        delegate(CancelNode { onCancel() })
    }

    fun update(new: MapGesturesElement) {
        val isSameMap = new.viewer == element.viewer && new.wheelStep == element.wheelStep
        element = new
        if (!isSameMap) pointers.resetPointerInputHandler()
    }

    /** Compose only tells this node, not the one it delegates to. */
    override fun onDensityChange() = pointers.resetPointerInputHandler()
}

private class CancelNode(private val onCancel: () -> Unit) : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit

    override fun onCancelPointerInput() = onCancel()
}

/** Moves the map after a gesture until it rests. */
private suspend fun MapViewer.moveOn() {
    // Without animations it is there almost at once, like Flutter's.
    val speed = if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) 20 else 1
    do {
        val isMoving = withFrameNanos { onFrame(it * speed) }
    } while (isMoving)
}

/** Tells [MapGestures] what the pointers of Compose do, all of whose sizes are in pixels. */
private class MapInput(
    private val viewer: MapViewer,
    private val density: Float,
    touchSlop: Float,
    private val wheelStep: Float,
    onTap: (MapPoint) -> Unit,
) {
    private val gestures = MapGestures(viewer, touchSlop / density.toDouble(), onTap)

    /** How far fingers on a touchpad scrolled, and how far those of a pinch are apart. */
    private var scrolled = Offset.Zero
    private var spread = 0f

    /** The last event of [followTouchpad]. */
    private var touchpad: PointerInputChange? = null

    fun handle(event: PointerEvent) {
        when {
            event.type == PointerEventType.Scroll -> zoomWithWheel(event)
            event.changes.any { it.pressed || it.previousPressed } -> followFingers(event)
            else -> followTouchpad(event)
        }
    }

    private fun zoomWithWheel(event: PointerEvent) {
        val change = event.changes.first()
        val delta = change.scrollDelta.y * wheelStep / density
        if (delta == 0f) return
        viewer.zoomByWheel(delta.toDouble(), change.position.toMapPoint())
        change.consume()
    }

    private fun followFingers(event: PointerEvent) {
        val changes = event.changes
        // Where the fingers were since the last event, which their speed is taken from.
        for (sample in 0 until changes.maxOf { it.historical.size }) {
            for (change in changes) {
                val past = change.historical.getOrNull(sample) ?: continue
                gestures.move(change.id.value, past.position.toMapPoint(), past.uptimeMillis)
            }
            gestures.settle()
        }
        // A finger is lifted after the others moved; one that is added says nothing about them.
        if (changes.none { it.changedToDown() }) {
            for (change in changes) {
                if (!change.pressed) continue
                gestures.move(change.id.value, change.position.toMapPoint(), change.uptimeMillis)
            }
        }
        for (change in changes) {
            val isMouse = change.type == PointerType.Mouse
            if (change.changedToDown() && (!isMouse || event.buttons.isPrimaryPressed)) {
                gestures.down(change.id.value, change.position.toMapPoint(), change.uptimeMillis, isMouse)
            } else if (change.changedToUpIgnoreConsumed()) {
                // Consumed: the system took over, such as for its back gesture.
                val isCanceled = change.isConsumed
                gestures.up(change.id.value, change.position.toMapPoint(), change.uptimeMillis, isCanceled)
            }
        }
        gestures.settle()
        for (change in changes) {
            if (gestures.isMovingMap || change.pressed != change.previousPressed) change.consume()
        }
    }

    /**
     * Android reports two fingers that scroll or pinch on a touchpad as
     * fingers at the place of the cursor, which Flutter follows like those on
     * the screen. Compose only tells how far they went, so they are made into
     * fingers again, which do not tap though.
     */
    private fun followTouchpad(event: PointerEvent) {
        val change = event.changes.first()
        val time = change.uptimeMillis
        when (event.type) {
            PointerEventType.PanStart -> {
                scrolled = Offset.Zero
                gestures.down(SCROLLING_FINGER, change.position.toMapPoint(), time)
            }
            PointerEventType.PanMove, PointerEventType.PanEnd -> {
                for (past in change.historical) scrolled -= past.panOffset
                scrolled -= change.panOffset
                gestures.move(SCROLLING_FINGER, (change.position + scrolled).toMapPoint(), time)
                if (event.type == PointerEventType.PanEnd) endTouchpad(change)
            }
            PointerEventType.ScaleStart -> {
                spread = PINCH_SPREAD
                for (finger in PINCHING_FINGERS) {
                    gestures.down(finger, pinchingFinger(change.position, finger), time)
                }
            }
            PointerEventType.ScaleChange, PointerEventType.ScaleEnd -> {
                for (past in change.historical) spread *= past.scaleFactor
                spread *= change.scaleFactor
                for (finger in PINCHING_FINGERS) {
                    gestures.move(finger, pinchingFinger(change.position, finger), time)
                }
                if (event.type == PointerEventType.ScaleEnd) endTouchpad(change)
            }
            else -> return
        }
        touchpad = change
        gestures.settle()
        change.consume()
    }

    fun cancelTouchpad() {
        touchpad?.let(::endTouchpad)
    }

    /** Lifts the fingers of [followTouchpad] that are still down, where they were at its [last] event. */
    private fun endTouchpad(last: PointerInputChange) {
        val time = last.uptimeMillis
        gestures.up(SCROLLING_FINGER, (last.position + scrolled).toMapPoint(), time, isCanceled = true)
        for (finger in PINCHING_FINGERS) {
            gestures.up(finger, pinchingFinger(last.position, finger), time, isCanceled = true)
        }
    }

    private fun pinchingFinger(center: Offset, finger: Long): MapPoint {
        val side = if (finger == PINCHING_FINGERS.first) -1 else 1
        return Offset(center.x + side * spread / 2, center.y).toMapPoint()
    }

    private fun Offset.toMapPoint() = MapPoint(x / density.toDouble(), y / density.toDouble())

    private companion object {
        const val SCROLLING_FINGER = -1L
        val PINCHING_FINGERS = -3L..-2L

        /** How far apart the fingers of a pinch are at first, in pixels. */
        const val PINCH_SPREAD = 200f
    }
}
