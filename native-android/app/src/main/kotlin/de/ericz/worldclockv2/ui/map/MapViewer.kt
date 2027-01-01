package de.ericz.worldclockv2.ui.map

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.util.dartRound
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow

/**
 * The part of the map on screen, in logical pixels: a point of the map is
 * drawn at its place times [scale] plus [x] and [y].
 *
 * It moves like Flutter's `InteractiveViewer`, which the map was shown in up
 * to version 1.14, with the same friction and limits: never past an edge of
 * the map and never smaller than the screen.
 */
@Stable
class MapViewer {
    var x by mutableDoubleStateOf(0.0)
        private set
    var y by mutableDoubleStateOf(0.0)
        private set
    var scale by mutableDoubleStateOf(1.0)
        private set

    /**
     * The zoom level the map is drawn for, which decides about its dots,
     * markers and labels. It follows [scale] in steps; in between the map is
     * merely drawn bigger or smaller.
     */
    var drawnScale by mutableDoubleStateOf(1.0)
        private set

    var viewport by mutableStateOf(MapSize(0.0, 0.0))
        private set

    /** The projection onto the map as big as it is without zoom. */
    var projection by mutableStateOf(MapProjection(viewport))
        private set

    /**
     * The place meant to be in the middle of the screen, in parts of the width
     * and height of the map. An edge of the map can keep it from there, but only
     * the user changes it, so the map is where it was once a keyboard has come
     * and gone.
     */
    private var middle: MapPoint? = null

    /** Where on screen the map was zoomed last. */
    var focus = MapPoint(0.0, 0.0)
        private set

    private var gesture: Gesture? = null
    private var inertia: Inertia? = null

    /** Whether the map moves on by itself after a gesture, see [onFrame]. */
    val isMoving: Boolean get() = inertia != null

    /** Whether fingers move the map. */
    val isHeld: Boolean get() = gesture != null

    /**
     * Shows the map in a [viewport] of another size. It opens with its whole
     * height or width and [center] in the middle, as far as its edges allow, or
     * without one at its north west corner, and keeps its zoom level and its
     * place from then on.
     */
    fun resize(viewport: MapSize, center: LatLng?) {
        if (viewport == this.viewport || viewport.width == 0.0 || viewport.height == 0.0) return
        this.viewport = viewport
        projection = MapProjection(viewport.coveringMap())
        inertia = null
        val middle = middle ?: partOfMap(center?.let(projection::project) ?: placeInTheMiddle())
        this.middle = middle
        moveTo(
            scale,
            viewport.width / 2 - scale * middle.x * projection.size.width,
            viewport.height / 2 - scale * middle.y * projection.size.height,
        )
    }

    /** Has [center] in the middle as soon as the edges of the map allow it at another size. */
    fun aimAt(center: LatLng) {
        middle = partOfMap(projection.project(center))
    }

    /** The point of the map at a point of the screen. */
    fun toMap(screen: MapPoint) = MapPoint((screen.x - x) / scale, (screen.y - y) / scale)

    fun startGesture(focus: MapPoint) {
        inertia = null
        gesture = Gesture(scale, toMap(focus))
    }

    /**
     * Keeps the place of the map that was under [focus], the middle of the
     * fingers, when the gesture began under it, [zoom] times as big as then.
     */
    fun updateGesture(focus: MapPoint, zoom: Double) {
        val gesture = gesture ?: return
        if (gesture.kind != GestureKind.Zoom) {
            gesture.kind = if (zoom == 1.0) GestureKind.Pan else GestureKind.Zoom
        }
        gesture.focus = focus
        this.focus = focus
        val scale = if (gesture.kind == GestureKind.Zoom) limited(gesture.startScale * zoom) else scale
        keepUnder(focus, gesture.place, scale)
        // At an edge of the map another place is under the fingers now.
        gesture.place = toMap(focus)
    }

    /** Lets the map go at a speed in logical pixels and in zoom levels per second. */
    fun endGesture(velocityX: Double, velocityY: Double, zoomVelocity: Double) {
        val gesture = gesture ?: return
        this.gesture = null
        inertia = when (gesture.kind) {
            GestureKind.Pan -> pan(velocityX, velocityY)
            GestureKind.Zoom -> zoom(gesture.focus, zoomVelocity)
            null -> null
        }
    }

    /**
     * Zooms with a mouse wheel that would scroll down by [delta] logical
     * pixels, the place at [focus] staying where it is.
     */
    fun zoomByWheel(delta: Double, focus: MapPoint) {
        this.focus = focus
        keepUnder(focus, toMap(focus), limited(scale * exp(-delta / PIXELS_PER_ZOOM)))
    }

    /** Zooms to [scale] with the north west corner of the map at [x] and [y], if the edges allow. */
    fun zoomTo(scale: Double, x: Double, y: Double) = show(limited(scale), x, y)

    /**
     * Moves the map on after a gesture, at the [time] of a frame in
     * nanoseconds. Returns whether it goes on moving.
     */
    fun onFrame(time: Long): Boolean {
        val inertia = inertia ?: return false
        val start = inertia.start ?: time.also { inertia.start = it }
        val passed = (time - start) / 1e6 / inertia.millis
        if (passed > 1 || inertia.millis == 0L) {
            this.inertia = null
            return false
        }
        inertia.show(1 - (1 - passed).pow(2))
        return true
    }

    private fun pan(velocityX: Double, velocityY: Double): Inertia? {
        val speed = hypot(velocityX, velocityY)
        if (speed <= MIN_FLING_VELOCITY) return null
        val startX = x
        val startY = y
        val wayX = -velocityX / ln(FRICTION)
        val wayY = -velocityY / ln(FRICTION)
        return Inertia(secondsUntil(MIN_PAN_SPEED, speed)) { done ->
            show(scale, startX + wayX * done, startY + wayY * done)
        }
    }

    private fun zoom(focus: MapPoint, velocity: Double): Inertia? {
        if (abs(velocity) < MIN_ZOOM_VELOCITY) return null
        val startScale = scale
        val seconds = secondsUntil(MIN_ZOOM_VELOCITY, abs(velocity))
        val way = velocity / 10 * (ZOOM_FRICTION.pow(seconds) - 1) / ln(ZOOM_FRICTION)
        return Inertia(seconds) { done -> keepUnder(focus, toMap(focus), limited(startScale + way * done)) }
    }

    /** How long the map takes from [speed] down to [slowest], which counts as resting. */
    private fun secondsUntil(slowest: Double, speed: Double) = ln(slowest / speed) / ln(FRICTION / 100)

    private fun limited(scale: Double) = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    private fun keepUnder(focus: MapPoint, place: MapPoint, scale: Double) =
        show(scale, focus.x - scale * place.x, focus.y - scale * place.y)

    /** Shows what the user moved the map to. */
    private fun show(scale: Double, x: Double, y: Double) {
        moveTo(scale, x, y)
        middle = partOfMap(placeInTheMiddle())
    }

    private fun placeInTheMiddle() = toMap(MapPoint(viewport.width / 2, viewport.height / 2))

    private fun partOfMap(place: MapPoint) =
        MapPoint(place.x / projection.size.width, place.y / projection.size.height)

    private fun moveTo(scale: Double, x: Double, y: Double) {
        this.scale = scale
        // min: rounding can make the map a hair narrower than the viewport.
        this.x = x.coerceIn(min(0.0, viewport.width - scale * projection.size.width), 0.0)
        this.y = y.coerceIn(min(0.0, viewport.height - scale * projection.size.height), 0.0)
        if (abs(scale - drawnScale) > SCALE_STEP) drawnScale = scale
    }

    private enum class GestureKind { Pan, Zoom }

    private class Gesture(val startScale: Double, var place: MapPoint) {
        var kind: GestureKind? = null
        var focus = place
    }

    /** How the map moves on after a gesture: [show] takes the part of the way that is done. */
    private class Inertia(seconds: Double, val show: (done: Double) -> Unit) {
        val millis = (seconds * 1000).dartRound()
        var start: Long? = null
    }

    companion object {
        const val MIN_SCALE = 1.0

        /**
         * How far the map zooms in: enough to tell cities 20 km apart on a
         * phone, with finer dot grids on the way, see [levelAt].
         */
        const val MAX_SCALE = 20.0

        private const val SCALE_STEP = 0.05

        /** The drag coefficients of `InteractiveViewer`. */
        private const val FRICTION = 0.0000135
        private const val PIXELS_PER_ZOOM = 200
        private const val ZOOM_FRICTION = FRICTION * PIXELS_PER_ZOOM

        /** Slower gestures leave the map where it is. */
        private const val MIN_FLING_VELOCITY = 50.0
        private const val MIN_ZOOM_VELOCITY = 0.1

        /** The speed at which a fling counts as over. */
        private const val MIN_PAN_SPEED = 10.0
    }
}
