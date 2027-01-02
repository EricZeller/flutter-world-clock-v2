package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The pager behaves like Flutter's `PageView` where the one of Compose would not. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CityPagerTest {
    /** The pages that are built. */
    private val built = mutableListOf<Int>()
    private val changes = mutableListOf<Int>()

    private fun AndroidComposeUiTest<ComponentActivity>.showPager(initialPage: Int = 0) {
        setContent {
            CityPager(initialPage, count = 4, onPageChanged = { changes += it }, Modifier.fillMaxSize()) { index ->
                DisposableEffect(Unit) {
                    built += index
                    onDispose { built -= index }
                }
                Text("page $index", Modifier.fillMaxSize())
            }
        }
        waitForIdle()
    }

    /** Moves the finger by a share of the width and, if it [rests], keeps it there before it is lifted. */
    private fun TouchInjectionScope.drag(share: Float, millis: Long, rests: Boolean = false) {
        val start = Offset(if (share < 0) width * 0.9f else width * 0.1f, centerY)
        val steps = (millis / eventPeriodMillis).toInt().coerceAtLeast(1)
        down(start)
        repeat(steps) { step -> moveTo(start + Offset(share * width * (step + 1) / steps, 0f)) }
        if (rests) repeat(20) { move() }
        up()
    }

    @Test
    fun `starts at the given page and builds no other`() = uiTest {
        showPager(initialPage = 2)
        onNodeWithText("page 2").assertIsDisplayed()
        assertEquals(listOf(2), built)
        assertEquals(emptyList<Int>(), changes)
    }

    @Test
    fun `builds the next page once a bit of it is in view, but none ahead`() = uiTest {
        showPager()
        onRoot().performTouchInput {
            down(center)
            moveBy(Offset(-viewConfiguration.touchSlop, 0f))
            moveBy(Offset(-5f, 0f))
        }
        waitForIdle()
        assertEquals(listOf(0, 1), built)
        // More of it does not change that.
        onRoot().performTouchInput { repeat(10) { moveBy(Offset(-width * 0.03f, 0f)) } }
        waitForIdle()
        assertEquals(listOf(0, 1), built)
        assertEquals(emptyList<Int>(), changes)

        // The page is gone again when the finger takes it back.
        onRoot().performTouchInput {
            repeat(12) { moveBy(Offset(width * 0.03f, 0f)) }
            repeat(20) { move() }
            up()
        }
        waitForIdle()
        assertEquals(listOf(0), built)
        assertEquals(emptyList<Int>(), changes)
    }

    @Test
    fun `changes the page when half of it is in view, before the finger is lifted`() = uiTest {
        showPager()
        onRoot().performTouchInput {
            down(Offset(width * 0.95f, centerY))
            repeat(14) { moveBy(Offset(-width * 0.05f, 0f)) }
        }
        waitForIdle()
        assertEquals(listOf(1), changes)
        onRoot().performTouchInput { up() }
        waitForIdle()
        onNodeWithText("page 1").assertIsDisplayed()
        assertEquals(listOf(1), built)
    }

    @Test
    fun `a short fling leads to the next page and no further`() = uiTest {
        showPager()
        onRoot().performTouchInput { drag(-0.2f, millis = 100) }
        waitForIdle()
        assertEquals(listOf(1), changes)
        assertEquals(listOf(1), built)

        onRoot().performTouchInput { drag(-0.8f, millis = 60) }
        waitForIdle()
        assertEquals(listOf(1, 2), changes)

        onRoot().performTouchInput { drag(0.2f, millis = 100) }
        waitForIdle()
        assertEquals(listOf(1, 2, 1), changes)
        onNodeWithText("page 1").assertIsDisplayed()
    }

    @Test
    fun `a fling is enough that is too slow for the pager of Compose`() = uiTest {
        showPager()
        // 250 dp per second; Compose asks for 400.
        onRoot().performTouchInput { drag(-80.dp.toPx() / width, millis = 320) }
        waitForIdle()
        assertEquals(listOf(1), changes)
    }

    @Test
    fun `without a fling the nearest page is shown`() = uiTest {
        showPager()
        onRoot().performTouchInput { drag(-0.4f, millis = 200, rests = true) }
        waitForIdle()
        assertEquals(listOf(0), built)
        onRoot().performTouchInput { drag(-0.7f, millis = 200, rests = true) }
        waitForIdle()
        assertEquals(listOf(1), built)
        assertEquals(listOf(1), changes)
    }

    @Test
    fun `goes on to a whole page if its width changes on the way`() = uiTest {
        var width by mutableStateOf(400.dp)
        setContent {
            val size = Modifier.width(width).fillMaxHeight()
            CityPager(0, count = 4, onPageChanged = { changes += it }, size) { index ->
                DisposableEffect(Unit) {
                    built += index
                    onDispose { built -= index }
                }
                Text("page $index", Modifier.fillMaxSize())
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
        onRoot().performTouchInput { drag(-0.2f, millis = 100) }
        mainClock.advanceTimeBy(32)
        assertEquals("less than half of the way", emptyList<Int>(), changes)
        val underway = onNodeWithText("page 1").getBoundsInRoot().left
        assertTrue("$underway", underway in 200.dp..390.dp)

        width = 250.dp
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(listOf(1), built)
        val page = onNodeWithText("page 1").getBoundsInRoot()
        assertEquals(0f, page.left.value, 0.5f)
        assertEquals(250f, page.width.value, 0.5f)
    }

    @Test
    fun `stays at the first page`() = uiTest {
        showPager()
        onRoot().performTouchInput { drag(0.5f, millis = 100) }
        waitForIdle()
        assertEquals(listOf(0), built)
        assertEquals(emptyList<Int>(), changes)
    }
}
