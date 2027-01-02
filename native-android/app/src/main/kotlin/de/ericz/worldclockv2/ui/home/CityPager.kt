package de.ericz.worldclockv2.ui.home

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * The city pages, starting at [initialPage] whenever they are built anew, such
 * as after the layout with the list beside the city.
 *
 * As in Flutter's `PageView` a [page] is built once a bit of it is in view and
 * not before, since that is when it asks for its weather. The pager of Compose
 * also builds the one after it; that one stays empty here.
 */
@Composable
fun CityPager(
    initialPage: Int,
    count: Int,
    onPageChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (index: Int) -> Unit,
) {
    val currentCount by rememberUpdatedState(count)
    val currentOnPageChanged by rememberUpdatedState(onPageChanged)
    val state = remember { PagerState(initialPage) { currentCount } }
    LaunchedEffect(state) {
        snapshotFlow { state.currentPage }.drop(1).collect { currentOnPageChanged(it) }
    }
    val density by rememberUpdatedState(LocalDensity.current)
    val fling = remember(state) { PageFling(state) { density } }
    // With pages of another size a fling would end beside its page, or is cancelled on the way.
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.pageSize }.collect {
            if (state.currentPageOffsetFraction == 0f) return@collect
            // A finger that still drags the pages cancels this, but not the effect.
            launch { state.scrollToPage(fling.target ?: state.currentPage) }
        }
    }
    HorizontalPager(
        state = state,
        modifier = modifier,
        flingBehavior = fling,
    ) { index ->
        val isInView by remember(state, index) {
            derivedStateOf {
                index == state.currentPage || state.layoutInfo.visiblePagesInfo.any { it.index == index }
            }
        }
        if (isInView) page(index)
    }
}

/**
 * Settles like Flutter's `PageView`: a fling leads to the next page in its
 * direction, however short it was; without one the nearest page is shown.
 */
private class PageFling(private val state: PagerState, private val density: () -> Density) : TargetedFlingBehavior {
    /** What Flutter takes for a fling: 18 dp within the 100 ms it measures the speed in. */
    private val minVelocity get() = with(density()) { 180.dp.toPx() }

    /** Where the last fling leads to, unless it has got there. */
    var target: Int? = null
        private set

    override suspend fun ScrollScope.performFling(
        initialVelocity: Float,
        onRemainingDistanceUpdated: (Float) -> Unit,
    ): Float {
        val position = state.currentPage + state.currentPageOffsetFraction
        val ahead = when {
            initialVelocity > minVelocity -> 0.5f
            initialVelocity < -minVelocity -> -0.5f
            else -> 0f
        }
        val target = (position + ahead).roundToInt().coerceIn(0, state.pageCount - 1)
        this@PageFling.target = target
        val distance = (target - position) * (state.layoutInfo.pageSize + state.layoutInfo.pageSpacing)
        onRemainingDistanceUpdated(distance)
        var scrolled = 0f
        AnimationState(initialValue = 0f, initialVelocity = initialVelocity).animateTo(distance, settling) {
            val step = value - scrolled
            val consumed = scrollBy(step)
            scrolled += consumed
            onRemainingDistanceUpdated(distance - scrolled)
            if (abs(step - consumed) > 0.5f) cancelAnimation()
        }
        this@PageFling.target = null
        return 0f
    }

    private companion object {
        /** The spring of Flutter's `ScrollPhysics`, whose mass is 0.5 and stiffness 100. */
        val settling = spring(dampingRatio = 1.1f, stiffness = 200f, visibilityThreshold = 1f)
    }
}
