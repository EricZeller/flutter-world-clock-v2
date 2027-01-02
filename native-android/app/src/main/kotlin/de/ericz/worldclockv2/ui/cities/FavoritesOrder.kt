package de.ericz.worldclockv2.ui.cities

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How long the favorites take to make room, and the dragged one to settle. */
private const val MOVE_MILLIS = 250

/** The list scrolls in steps of this time and of a length between these two. */
private const val SCROLL_STEP_MILLIS = 20
private val smallestStep = 1.dp
private val longestStep = 20.dp

/**
 * Lets the user put the favorites in another order by their handles, as
 * Flutter's `SliverReorderableList` does: the dragged row follows the finger
 * above everything else, the others make room for it, and the list scrolls
 * while the row reaches over its top or end. The order changes once, when the
 * row has settled where it was dropped.
 */
@Stable
class FavoritesOrder(
    private val list: LazyListState,
    private val position: ListPosition,
    private val scope: CoroutineScope,
    private val density: Density,
    /** What the dragged row looks like. */
    internal val picture: GraphicsLayer,
    private val rows: () -> List<CityRow>,
    /** How many favorites there are, also while a search hides them. */
    private val count: () -> Int,
    private val onScrolled: () -> Unit,
    private val onMove: (from: Int, to: Int) -> Unit,
) {
    /** The favorite [index] of [count] on its way, [height] pixels high. */
    @Stable
    internal class Drag(val index: Int, val count: Int, val height: Int, private val start: Float) {
        /** How far the finger moved since it touched the handle. */
        var distance by mutableFloatStateOf(0f)

        /** Where the finger holds the row, in pixels below the top of the list. */
        val held: Float get() = start + distance

        /** The favorite it is put before, or the number of favorites to be the last one. */
        var target by mutableIntStateOf(index)

        /** 1 while the row is held, and on its way to 0 once it is dropped. */
        val lift = Animatable(0f)

        /** Where it settles; `null` if it is still held or its place is out of sight. */
        var place: Float? by mutableStateOf(null)

        /** Where the row is drawn. */
        val top: Float
            get() = place?.let { it + (held - it) * EaseOut.transform(lift.value) } ?: held
    }

    internal var drag: Drag? by mutableStateOf(null)
        private set

    private var scrolling: Job? = null

    /** How far the favorite [index] makes room for the dragged one. */
    internal fun shiftOf(index: Int): Int {
        val drag = drag ?: return 0
        return when (index) {
            in drag.target until drag.index -> drag.height
            in drag.index + 1 until drag.target -> -drag.height
            else -> 0
        }
    }

    /** The index of the favorite that [item] shows; `null` for all other rows. */
    private fun favoriteOf(item: LazyListItemInfo): Int? =
        (rows().getOrNull(item.index) as? CityRow.Favorite)?.index

    /** The favorites in sight, where they are once they have made room. */
    private fun places(): List<RowPlace> = list.layoutInfo.visibleItemsInfo.mapNotNull { item ->
        favoriteOf(item)?.let { index -> RowPlace(index, item.offset + shiftOf(index), item.size) }
    }

    /** Lifts the favorite [index], if it is in sight. */
    internal fun start(index: Int): Drag? {
        val row = places().firstOrNull { it.index == index } ?: return null
        val drag = Drag(index, count(), row.height, row.top.toFloat())
        this.drag = drag
        scope.launch { drag.lift.animateTo(1f, tween(MOVE_MILLIS, easing = LinearEasing)) }
        return drag
    }

    /** Has no effect if another finger has ended this [drag]. */
    internal fun dragTo(drag: Drag, distance: Float) {
        if (drag !== this.drag) return
        drag.distance = distance
        updateTarget(drag)
        scrollAtEdges(drag)
    }

    private fun updateTarget(drag: Drag) {
        drag.target = dropTarget(places(), drag.index, drag.target, drag.held, drag.held + drag.height)
    }

    private fun scrollAtEdges(drag: Drag) {
        // The next step goes by the new place of the row.
        if (scrolling?.isActive == true || nextStep(drag) == 0f) return
        scrolling = scope.launch {
            list.scroll {
                var start = withFrameNanos { it }
                var step = nextStep(drag)
                while (step != 0f) {
                    var scrolled = 0f
                    do {
                        val now = withFrameNanos { it }
                        val share = ((now - start) / 1_000_000f / SCROLL_STEP_MILLIS).coerceAtMost(1f)
                        scrollBy(step * share - scrolled)
                        scrolled = step * share
                        if (share == 1f) start = now
                    } while (share < 1f)
                    onScrolled()
                    updateTarget(drag)
                    step = nextStep(drag)
                }
            }
        }
    }

    private fun nextStep(drag: Drag): Float = with(density) {
        val step = scrollStep(
            top = drag.held,
            bottom = drag.held + drag.height,
            viewport = list.layoutInfo.viewportEndOffset.toFloat(),
            longest = longestStep.toPx(),
            canScrollUp = list.canScrollBackward,
            canScrollDown = list.canScrollForward,
        )
        if (abs(step) < smallestStep.toPx()) 0f else step
    }

    internal fun drop(drag: Drag) {
        if (drag !== this.drag) return
        scrolling?.cancel()
        drag.place = placeOf(drag)
        scope.launch {
            val millis = (MOVE_MILLIS * drag.lift.value).roundToInt()
            drag.lift.animateTo(0f, tween(millis, easing = LinearEasing))
            if (this@FavoritesOrder.drag !== drag) return@launch
            // One may have been removed just now, before the page could cancel this.
            if (count() == drag.count) finish(drag) else cancel()
        }
    }

    /** Where the gap for the dragged row is; `null` if it is out of sight. */
    private fun placeOf(drag: Drag): Float? {
        val places = places().associateBy { it.index }
        val top = when (drag.target) {
            drag.index, drag.index + 1 -> places[drag.index]?.top
            0 -> places[0]?.let { it.top - drag.height }
            else -> places[drag.target - 1]?.bottom
        }
        return top?.toFloat()
    }

    private fun finish(drag: Drag) {
        val to = if (drag.target > drag.index) drag.target - 1 else drag.target
        if (to != drag.index) {
            // All rows but the dragged one are already where they will be.
            list.layoutInfo.visibleItemsInfo.firstOrNull { favoriteOf(it) != drag.index }?.let { row ->
                val shift = favoriteOf(row)?.let(::shiftOf) ?: 0
                position.keepAt(row.key as String, row.offset + shift)
            }
            onMove(drag.index, to)
        }
        this.drag = null
    }

    /** Puts everything back as it was before the row was dragged. */
    fun cancel() {
        scrolling?.cancel()
        drag = null
    }
}

/** A favorite in the list, from [top] on in pixels. */
internal class RowPlace(val index: Int, val top: Int, val height: Int) {
    val middle get() = top + height / 2f
    val bottom get() = top + height
}

/**
 * Before which favorite the one with the index [dragged] is put while it
 * reaches from [top] to [bottom]: another one of [rows] makes room once half
 * of it is covered. [current] is the answer so far.
 */
internal fun dropTarget(rows: List<RowPlace>, dragged: Int, current: Int, top: Float, bottom: Float): Int {
    var target = current
    for (row in rows) {
        when {
            row.index == dragged -> if (bottom >= row.middle && bottom <= row.bottom) target = dragged
            top >= row.top && top <= row.middle -> return row.index
            bottom >= row.middle && bottom <= row.bottom -> return row.index + 1
            row.bottom < top && target <= row.index -> target = row.index + 1
            bottom < row.top && target > row.index -> target = row.index
        }
    }
    return target
}

/** How far the list scrolls next, up if negative, while a row reaches from [top] to [bottom] over its edge. */
internal fun scrollStep(
    top: Float,
    bottom: Float,
    viewport: Float,
    longest: Float,
    canScrollUp: Boolean,
    canScrollDown: Boolean,
): Float = when {
    top < 0 && canScrollUp -> -min(-top, longest)
    bottom > viewport && canScrollDown -> min(bottom - viewport, longest)
    else -> 0f
}

/**
 * For the row of the favorite [index]: makes room for the dragged one, or
 * leaves its place empty while it is dragged itself, see [DraggedFavorite].
 */
@Composable
internal fun Modifier.placedBy(order: FavoritesOrder, index: Int): Modifier {
    val drag = order.drag ?: return this
    if (index == drag.index) {
        return drawWithContent { order.picture.record { this@drawWithContent.drawContent() } }
    }
    val target = order.shiftOf(index).toFloat()
    val shift = remember(drag) { Animatable(target) }
    LaunchedEffect(shift, target) { shift.animateTo(target, tween(MOVE_MILLIS, easing = EaseInOut)) }
    return graphicsLayer { translationY = shift.value }
}

/**
 * For the handle of the favorite [index]: it moves the row once it is dragged
 * in any direction, without a long press. A tap still goes to the row.
 */
@Composable
internal fun Modifier.dragHandle(order: FavoritesOrder, index: Int): Modifier {
    val row = LocalPinnableContainer.current
    val currentIndex by rememberUpdatedState(index)
    return pointerInput(order, row) {
        awaitEachGesture {
            val down = awaitFirstDown()
            order.cancel()
            var distance = Offset.Zero
            var drag: FavoritesOrder.Drag? = null
            // Without it the row, and this gesture with it, would be gone once it is scrolled out of sight.
            var pin: PinnableContainer.PinnedHandle? = null
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    distance += change.positionChange()
                    if (!change.pressed) {
                        if (drag != null) {
                            change.consume()
                            order.drop(drag)
                            drag = null
                        }
                        break
                    }
                    if (drag == null && distance.getDistance() > viewConfiguration.touchSlop) {
                        drag = order.start(currentIndex) ?: break
                        pin = row?.pin()
                    }
                    if (drag != null) {
                        change.consume()
                        order.dragTo(drag, distance.y)
                    }
                }
            } finally {
                pin?.release()
                if (drag != null && drag === order.drag) order.cancel()
            }
        }
    }
}
