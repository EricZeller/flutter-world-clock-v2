package de.ericz.worldclockv2.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import de.ericz.worldclockv2.ui.theme.easeOutCubic
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The lens of a [LensTabBar] that has tabs up to [lastIndex]. Places are counted in tabs: at 1.5 it covers
 * one half of the second and one of the third.
 */
@Stable
class Lens(selectedIndex: Int, private val lastIndex: Int) {
    var position by mutableFloatStateOf(selectedIndex.toFloat())
        private set

    /** The tab the lens covers most. */
    var nearestIndex = selectedIndex
        private set

    var isHeld by mutableStateOf(false)
        private set

    /** How often it was held and no longer is. */
    var releases by mutableIntStateOf(0)
        private set

    /** How far it is off the bar: 0 at rest and 1 a moment after a finger took hold of it. */
    val lift: Float get() = easeOutCubic.transform(raised)
    private var raised by mutableFloatStateOf(0f)

    /** The place of the lens as seen from the finger that holds it. */
    private var fromFinger = 0f

    /** The speed it was let go with, in tabs per second. */
    private var speed = 0f

    /** Counts what moves the lens, so that an animation ends once something else does. */
    private var motion = 0

    /** How much of the tab at [index] the lens covers. */
    fun coverOf(index: Int): Float = (1 - abs(index - position)).coerceAtLeast(0f)

    /**
     * A finger takes hold of the lens, which stays where it is if it is close to the [finger]. From
     * elsewhere it comes below it at once.
     */
    fun grab(finger: Float) {
        val below = (finger - 0.5f).coerceIn(0f, lastIndex.toFloat())
        motion++
        if (abs(below - position) >= REACH) position = below
        position = position.coerceIn(0f, lastIndex.toFloat())
        fromFinger = position - finger
        nearestIndex = position.roundToInt()
        isHeld = true
    }

    /** Follows the [finger], beyond the first and the last tab only a bit. */
    fun dragTo(finger: Float) {
        val wanted = finger + fromFinger
        val end = wanted.coerceIn(0f, lastIndex.toFloat())
        position = end + ((wanted - end) * 0.25f).coerceIn(-MAX_BEYOND, MAX_BEYOND)
        nearestIndex = position.roundToInt()
    }

    /**
     * The finger lets go, [speed] dp per second fast. Returns the tab the lens belongs to then: the nearest
     * one, or after a flick the one behind it, unless the finger had passed one on the way there.
     */
    fun release(speed: Float, tabWidth: Float, selectedIndex: Int): Int {
        val target = when {
            speed > FLICK_SPEED && nearestIndex <= selectedIndex -> nearestIndex + 1
            speed < -FLICK_SPEED && nearestIndex >= selectedIndex -> nearestIndex - 1
            else -> nearestIndex
        }.coerceIn(0, lastIndex)
        drop()
        nearestIndex = target
        // Another tab stops the lens before it springs there, in the Flutter app as well.
        if (target == selectedIndex) this.speed = (speed / tabWidth).coerceIn(-MAX_SPEED, MAX_SPEED)
        return target
    }

    /** Nothing holds the lens any more, so it goes back to the selected tab. */
    fun drop() {
        speed = 0f
        isHeld = false
        releases++
    }

    /** Springs to the tab at [index] unless a finger holds the lens. */
    suspend fun settleAt(index: Int) {
        if (isHeld) return
        val startSpeed = speed
        speed = 0f
        nearestIndex = index
        if (position == index.toFloat() && startSpeed == 0f) return
        val own = ++motion
        animate(position, index.toFloat(), startSpeed, lensSpring) { value, _ ->
            if (own == motion) position = value
        }
    }

    /** Lifts the lens while it [isHeld] and else puts it down again. */
    suspend fun followHold() {
        val target = if (isHeld) 1f else 0f
        if (raised == target) return
        val millis = abs(target - raised) * if (isHeld) LIFT_MILLIS else DROP_MILLIS
        val evenly = tween<Float>(millis.roundToInt(), easing = LinearEasing)
        animate(raised, target, animationSpec = evenly) { value, _ -> raised = value }
    }

    private companion object {
        /** From how far away the lens is taken hold of without a jump. */
        const val REACH = 0.75f
        const val MAX_BEYOND = 0.18f
        const val FLICK_SPEED = 350f
        const val MAX_SPEED = 8f
        const val LIFT_MILLIS = 160
        const val DROP_MILLIS = 220

        /** Flutter's `SpringDescription(mass: 1, stiffness: 420, damping: 28)`. */
        val lensSpring = spring(dampingRatio = 0.6831f, stiffness = 420f, visibilityThreshold = 0.001f)
    }
}

/**
 * Where a finger was lately, to tell how fast it is when it lets go. Flutter wants to know three places in
 * the last tenth of a second without a rest, the last one farther from the first than a tap may move. So
 * there is no speed after a stop, nor where the finger just turned back.
 */
internal class FingerTrack {
    private val places = ArrayDeque<Place>()

    fun add(change: PointerInputChange) {
        for (past in change.historical) add(past.uptimeMillis, past.position.x)
        add(change.uptimeMillis, change.position.x)
    }

    private fun add(time: Long, x: Float) {
        while (places.isNotEmpty() && time - places.first().time > HORIZON) places.removeFirst()
        if (places.isNotEmpty() && time - places.last().time > REST) places.clear()
        places += Place(time, x)
    }

    /** Pixels per second to the right for a finger that is lifted at [time]. */
    fun speedAt(time: Long, touchSlop: Float): Float {
        if (places.size < 3 || time - places.last().time > REST) return 0f
        if (abs(places.last().x - places.first().x) <= touchSlop) return 0f
        val tracker = VelocityTracker()
        for (place in places) tracker.addPosition(place.time, Offset(place.x, 0f))
        return tracker.calculateVelocity().x
    }

    private class Place(val time: Long, val x: Float)

    private companion object {
        /** In milliseconds. */
        const val HORIZON = 100L
        const val REST = 40L
    }
}
