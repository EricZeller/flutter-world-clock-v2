package de.ericz.worldclockv2.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Tells taps on the map, moving it with a finger and zooming it with several
 * apart, as the gesture recognizers of Flutter do for `InteractiveViewer`
 * with a tap detector in it. All in logical pixels and milliseconds.
 *
 * A gesture begins once the first finger has moved by [touchSlop], from where
 * the finger is then. It ends and begins anew whenever a finger is added or
 * lifted, so the map never jumps to the middle of other fingers.
 */
class MapGestures(
    private val viewer: MapViewer,
    private val touchSlop: Double,
    /** Called with the point of the map that was tapped. */
    private val onTap: (MapPoint) -> Unit,
) {
    private val pointers = LinkedHashMap<Long, Pointer>()

    /** The first finger as long as it may become a tap. */
    private var tap: Tap? = null
    private var hasLeftTap = false
    private var state = State.Idle

    /** The middle of the fingers and their mean distance to it. */
    private var focus = MapPoint(0.0, 0.0)
    private var span = 0.0

    /** Those when the fingers on the map last changed or the gesture began. */
    private var startFocus = focus
    private var startSpan = 0.0
    private var zoomSpeed = Speed()

    /** Whether the map moves with the fingers, so nothing else may. */
    val isMovingMap: Boolean get() = state == State.Moving

    fun down(id: Long, position: MapPoint, time: Long, isMouse: Boolean = false) {
        if (pointers.isEmpty()) {
            state = State.Undecided
            hasLeftTap = false
            tap = Tap(id, position, MapPoint(viewer.x, viewer.y), viewer.scale)
        }
        pointers[id] = Pointer(position, isMouse)
        val wasWaiting = state == State.Waiting
        changeFingers(velocity = MapPoint(0.0, 0.0), time)
        if (wasWaiting) {
            begin()
            update(time)
        }
    }

    fun move(id: Long, position: MapPoint, time: Long) {
        val pointer = pointers[id] ?: return
        pointer.speed.add(time, position)
        moveTo(id, pointer, position, time)
    }

    /**
     * To be called after the fingers that moved at the same time. A gesture
     * that begins because the first of them left its tap does so from the
     * middle of where all of them are by then.
     */
    fun settle() {
        if (state == State.Undecided && hasLeftTap) decideForMoving()
    }

    fun up(id: Long, position: MapPoint, time: Long, isCanceled: Boolean = false) {
        val pointer = pointers[id] ?: return
        if (position != pointer.position) moveTo(id, pointer, position, time)
        pointers.remove(id)
        changeFingers(pointer.speed.at(time).limited(), time)
        val tap = tap?.takeIf { it.id == id }
        if (tap != null) {
            this.tap = null
            if (!isCanceled) onTap(tap.placeOf(position))
        }
        if (pointers.isEmpty()) state = State.Idle
    }

    private fun moveTo(id: Long, pointer: Pointer, position: MapPoint, time: Long) {
        pointer.position = position
        measure()
        when (state) {
            State.Moving -> update(time)
            State.Waiting -> {
                begin()
                update(time)
            }
            State.Undecided -> {
                val slop = if (pointer.isMouse) MOUSE_SLOP else touchSlop
                val spanSlop = if (pointer.isMouse) MOUSE_SLOP else SPAN_SLOP
                val tap = tap
                if (abs(span - startSpan) > spanSlop || focus.distanceTo(startFocus) > 2 * slop) {
                    decideForMoving()
                    update(time)
                } else if (tap != null && tap.id == id && position.distanceTo(tap.start) > touchSlop) {
                    this.tap = null
                    hasLeftTap = true
                }
            }
            State.Idle -> {}
        }
    }

    private fun decideForMoving() {
        tap = null
        startFocus = focus
        startSpan = span
        begin()
    }

    private fun begin() {
        state = State.Moving
        viewer.startGesture(focus)
    }

    private fun update(time: Long) {
        val zoom = if (startSpan > 0) span / startSpan else 1.0
        zoomSpeed.add(time, MapPoint(zoom, 0.0))
        viewer.updateGesture(focus, zoom)
    }

    /** Ends the gesture of the fingers so far; the next one begins as soon as one of them moves. */
    private fun changeFingers(velocity: MapPoint, time: Long) {
        measure()
        startFocus = focus
        startSpan = span
        if (state == State.Moving) {
            viewer.endGesture(velocity.x, velocity.y, zoomSpeed.at(time).x)
            state = State.Waiting
        }
        zoomSpeed = Speed()
    }

    private fun measure() {
        val positions = pointers.values.map { it.position }
        val count = positions.size.coerceAtLeast(1)
        focus = MapPoint(positions.sumOf { it.x } / count, positions.sumOf { it.y } / count)
        span = positions.sumOf { it.distanceTo(focus) } / count
    }

    private enum class State {
        /** No finger is on the map. */
        Idle,

        /** It may become a tap as well as a gesture. */
        Undecided,
        Moving,

        /** The fingers changed since they last moved the map. */
        Waiting,
    }

    private class Pointer(var position: MapPoint, val isMouse: Boolean) {
        val speed = Speed()
    }

    /**
     * A finger that may become a tap. It counts for the place of the map that
     * was under it when it touched down, although the map may still move:
     * [origin] and [scale] are those of the map at that time.
     */
    private class Tap(val id: Long, val start: MapPoint, val origin: MapPoint, val scale: Double) {
        fun placeOf(position: MapPoint) =
            MapPoint((position.x - origin.x) / scale, (position.y - origin.y) / scale)
    }

    /** The speed per second of a value over the last tenth of a second. */
    private class Speed {
        private val tracker = VelocityTracker()
        private var last = 0L

        /** The values since the last moment without any. */
        private var count = 0

        fun add(time: Long, value: MapPoint) {
            tracker.addPosition(time, Offset(value.x.toFloat(), value.y.toFloat()))
            count = if (time - last > STOPPED_AFTER) 1 else count + 1
            last = time
        }

        /**
         * Nothing once the value has not changed for a moment, as under a
         * finger that rests before it is lifted. Nor from only two values, by
         * which Compose would already tell a speed but Flutter does not.
         */
        fun at(time: Long): MapPoint {
            if (time - last > STOPPED_AFTER || count < MIN_VALUES) return MapPoint(0.0, 0.0)
            val velocity = tracker.calculateVelocity()
            return MapPoint(velocity.x.toDouble(), velocity.y.toDouble())
        }
    }

    private companion object {
        /** How much the mean distance of the fingers changes before they zoom. */
        const val SPAN_SLOP = 18.0
        const val MOUSE_SLOP = 1.0
        const val MAX_FLING_VELOCITY = 8000.0
        const val STOPPED_AFTER = 40L
        const val MIN_VALUES = 3

        fun MapPoint.distanceTo(other: MapPoint) = hypot(x - other.x, y - other.y)

        fun MapPoint.limited(): MapPoint {
            val speed = hypot(x, y)
            if (speed <= MAX_FLING_VELOCITY) return this
            return MapPoint(x / speed * MAX_FLING_VELOCITY, y / speed * MAX_FLING_VELOCITY)
        }
    }
}
