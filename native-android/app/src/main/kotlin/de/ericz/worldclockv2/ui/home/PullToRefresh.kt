package de.ericz.worldclockv2.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import kotlinx.coroutines.launch

/**
 * A column that scrolls and calls [onRefresh] when it is pulled down from its
 * top, also when it is not high enough to scroll. The finger has to start
 * there: moving on after scrolling back does not count. The indicator is that of
 * Material with the colors and the way of moving of Flutter's
 * `RefreshIndicator`. It stays until [onRefresh] returns.
 */
@Composable
fun RefreshableColumn(
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = remember { ScrollState(0) },
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    val indicator = remember { RefreshIndicatorState() }
    val isIndicatorShown by remember { derivedStateOf { indicator.distanceFraction > 0f } }
    var isRefreshing by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    var startsAtTop by remember { mutableStateOf(true) }
    Box {
        Column(
            modifier = modifier
                .onSizeChanged { height = it.height }
                .pointerInput(scrollState) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        startsAtTop = scrollState.value == 0
                    }
                }
                .pullToRefresh(
                    isRefreshing = isRefreshing,
                    state = indicator,
                    enabled = startsAtTop,
                    // A quarter of the height for the finger, of whose way half is counted.
                    threshold = with(LocalDensity.current) { (height / 8f).toDp() },
                    onRefresh = {
                        isRefreshing = true
                        scope.launch {
                            try {
                                currentOnRefresh()
                            } finally {
                                isRefreshing = false
                            }
                        }
                    },
                )
                .verticalScroll(scrollState)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        if (isIndicatorShown) {
            val label = stringResource(R.string.refresh)
            PullToRefreshDefaults.Indicator(
                state = indicator,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        scaleX = indicator.scale
                        scaleY = indicator.scale
                        // The middle of the indicator while it refreshes, 64 dp below the top.
                        transformOrigin = TransformOrigin(0.5f, 64.dp.toPx() / size.height)
                    }
                    .semantics { contentDescription = label },
                containerColor = MaterialTheme.colorScheme.surface,
                color = MaterialTheme.colorScheme.primary,
                maxDistance = 84.dp,
            )
        }
    }
}

/**
 * Moves the indicator like Flutter: the finger pulls it half as far again as
 * it then stays, and it shrinks where it is when the refresh is done.
 */
private class RefreshIndicatorState : PullToRefreshState {
    private val position = Animatable(0f)
    private val size = Animatable(1f)
    private var isRefreshing = false

    val scale: Float get() = size.value

    /** 1 where the indicator stays during a refresh. */
    override val distanceFraction: Float get() = position.value

    override val isAnimating: Boolean get() = position.isRunning || size.isRunning

    override suspend fun snapTo(targetValue: Float) {
        position.snapTo(1.5f * targetValue.coerceAtMost(1f))
    }

    override suspend fun animateToThreshold() {
        isRefreshing = true
        position.animateTo(1f, tween(durationMillis = 150, easing = LinearEasing))
    }

    override suspend fun animateToHidden() {
        val hiding = tween<Float>(durationMillis = 200, easing = LinearEasing)
        if (isRefreshing) {
            isRefreshing = false
            size.animateTo(0f, hiding)
            position.snapTo(0f)
            size.snapTo(1f)
        } else {
            position.animateTo(0f, hiding)
        }
    }
}
