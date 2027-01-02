package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FavoritesOrderTest {
    /** Favorites of 100 pixels each. The first [shifted] behind the dragged one made room by moving up. */
    private fun places(count: Int, shifted: Int = 0) = List(count) { index ->
        RowPlace(index, top = index * 100 - if (index in 1..shifted) 100 else 0, height = 100)
    }

    @Test
    fun `a favorite makes room once half of it is covered`() {
        fun target(top: Float, current: Int, shifted: Int) =
            dropTarget(places(4, shifted), dragged = 0, current, top, top + 100)
        assertEquals(0, target(top = 0f, current = 0, shifted = 0))
        assertEquals(0, target(top = 49f, current = 0, shifted = 0))
        assertEquals("before the third", 2, target(top = 50f, current = 0, shifted = 0))
        assertEquals("it stays there", 2, target(top = 51f, current = 2, shifted = 1))
        assertEquals("back to its own place", 1, target(top = 50f, current = 2, shifted = 1))
        assertEquals("behind the last", 4, target(top = 270f, current = 2, shifted = 1))
        assertEquals("far below all", 4, target(top = 900f, current = 0, shifted = 0))
    }

    @Test
    fun `a favorite dragged up goes before the one it covers`() {
        val rows = places(3)
        fun target(top: Float) = dropTarget(rows, dragged = 2, current = 2, top, top + 100)
        assertEquals(2, target(top = 160f))
        assertEquals(1, target(top = 150f))
        assertEquals(0, target(top = 40f))
        assertEquals("far above all", 0, target(top = -500f))
    }

    @Test
    fun `the list scrolls faster the farther a favorite reaches over its edge`() {
        fun step(top: Float, up: Boolean = true, down: Boolean = true) =
            scrollStep(top, top + 100, viewport = 1000f, longest = 20f, canScrollUp = up, canScrollDown = down)
        assertEquals(0f, step(top = 0f))
        assertEquals(0f, step(top = 900f))
        assertEquals(-5f, step(top = -5f))
        assertEquals(-20f, step(top = -80f))
        assertEquals(7f, step(top = 907f))
        assertEquals(20f, step(top = 990f))
        assertEquals("at the top already", 0f, step(top = -80f, up = false))
        assertEquals("at the end already", 0f, step(top = 990f, down = false))
    }

    private fun TouchInjectionScope.drag(y: Int, steps: Int = 10) = repeat(steps) {
        moveBy(Offset(0f, y.dp.toPx() / steps))
    }

    private fun PageTest.showThree(onChange: () -> Unit = {}): TestApp {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(City.Berlin, tokyo, newYork),
        )
        showCities(app, onFavoritesChanged = onChange)
        return app
    }

    @Test
    fun `favorites are reordered by their handles`() = uiTest {
        var changes = 0
        val app = showThree { changes++ }
        handle(2).performTouchInput {
            down(center)
            drag(-200)
        }
        waitForIdle()
        assertEquals("nothing is stored on the way", 0, changes)
        assertEquals(listOf(City.Berlin, tokyo, newYork), app.container.cities.loadFavorites())
        handle(2).performTouchInput { up() }
        waitForIdle()
        assertEquals(listOf("New York", "Berlin", "Tokyo"), favoriteNames())
        assertEquals(listOf(newYork, City.Berlin, tokyo), app.container.cities.loadFavorites())
        assertEquals("the order is stored once", 1, changes)

        handle(0).performTouchInput {
            down(center)
            drag(80)
            up()
        }
        waitForIdle()
        assertEquals(listOf("Berlin", "New York", "Tokyo"), favoriteNames())
        assertEquals(2, changes)
    }

    @Test
    fun `the others make room for the dragged favorite and stay when it is dropped`() = uiTest {
        showThree()
        fun top(details: String) = onNodeWithText(details, useUnmergedTree = true).top()
        val germany = "Germany, UTC+02:00"
        val japan = "Japan, UTC+09:00"
        val states = "United States, UTC-04:00"
        val (first, second, third) = listOf(top(germany), top(japan), top(states))
        handle(0).performTouchInput {
            down(center)
            drag(90)
        }
        waitForIdle()
        assertEquals("Tokyo is in the first place", first, top(japan))
        assertEquals("New York stays", third, top(states))
        mainClock.autoAdvance = false
        handle(0).performTouchInput { up() }
        repeat(30) {
            mainClock.advanceTimeByFrame()
            assertEquals("Tokyo stays where it is", first, top(japan))
        }
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(listOf("Tokyo", "Berlin", "New York"), favoriteNames())
        assertEquals(listOf(first, second, third), listOf(top(japan), top(germany), top(states)))
    }

    @Test
    fun `a favorite that is dropped where it was changes nothing`() = uiTest {
        var changes = 0
        showThree { changes++ }
        handle(0).performTouchInput {
            down(center)
            drag(30)
            up()
        }
        waitForIdle()
        assertEquals(listOf("Berlin", "Tokyo", "New York"), favoriteNames())
        assertEquals(0, changes)
    }

    @Test
    fun `the list scrolls while a favorite is held over its end`() = uiTest {
        val many = manyCities.take(21)
        var changes = 0
        val app = TestApp(this, cities = manyCities, preferences = favorites(*many.toTypedArray()))
        showCities(app) { changes++ }
        val start = handle(0).top()
        val end = list().getUnclippedBoundsInRoot().bottom
        handle(0).performTouchInput {
            down(center)
            // The lower edge of the row, which is a little below its handle, reaches over the end.
            drag((end - start).value.toInt() - 40, steps = 30)
        }
        waitForIdle()
        // Its place is out of sight by now, and it is still held.
        cityTile("City 30").assertExists()
        assertEquals(0, changes)
        list().performTouchInput { up() }
        waitForIdle()
        assertEquals(many.drop(1) + City.Berlin, app.container.cities.loadFavorites())
        assertEquals(1, changes)
    }

    @Test
    fun `a second finger on another handle takes over`() = uiTest {
        var changes = 0
        val app = showThree { changes++ }
        val (first, last) = listOf(0, 2).map { handle(it).getUnclippedBoundsInRoot() }
        fun TouchInjectionScope.centerOf(bounds: DpRect) = Offset(
            ((bounds.left + bounds.right) / 2).toPx(),
            ((bounds.top + bounds.bottom) / 2).toPx(),
        )
        window().performTouchInput {
            down(0, centerOf(last))
            repeat(10) { moveBy(0, Offset(0f, -20.dp.toPx())) }
            down(1, centerOf(first))
            repeat(10) { moveBy(1, Offset(0f, 8.dp.toPx())) }
            // The first finger does not have its favorite anymore.
            moveBy(0, Offset(0f, 5.dp.toPx()))
            up(0)
        }
        waitForIdle()
        assertEquals(0, changes)
        window().performTouchInput { up(1) }
        waitForIdle()
        assertEquals(listOf("Tokyo", "Berlin", "New York"), favoriteNames())
        assertEquals(listOf(tokyo, City.Berlin, newYork), app.container.cities.loadFavorites())
        assertEquals(1, changes)
    }

    @Test
    fun `a favorite removed by a second finger ends the drag`() = uiTest {
        val app = showThree()
        handle(2).performTouchInput {
            down(0, center)
            repeat(10) { moveBy(0, Offset(0f, -10.dp.toPx())) }
            // The button to remove Berlin is left of the handles, two rows up.
            down(1, center + Offset(-44.dp.toPx(), -144.dp.toPx()))
            up(1)
        }
        waitForIdle()
        handle(1).performTouchInput { up(0) }
        waitForIdle()
        assertEquals(listOf("Tokyo", "New York"), favoriteNames())
        assertEquals(listOf(tokyo, newYork), app.container.cities.loadFavorites())
        assertTrue(handle(0).top() < handle(1).top())
    }

    /**
     * A tap can come after the last frame of the settling and before what follows from it. The page has
     * not been composed again by then, so here nothing tells the order that a favorite is gone.
     */
    @Test
    fun `a favorite removed while the dropped one settles leaves the others in their order`() {
        for (isRemoved in listOf(false, true)) uiTest {
            var favorites = listOf(City.Berlin, tokyo, newYork)
            val rows = cityRows(favorites, favorites, suggestion = null)
            val moves = mutableListOf<Pair<Int, Int>>()
            lateinit var order: FavoritesOrder
            setContent {
                val list = rememberLazyListState()
                order = FavoritesOrder(
                    list, ListPosition(list), rememberCoroutineScope(), density, rememberGraphicsLayer(),
                    rows = { rows },
                    count = { favorites.size },
                    onScrolled = {},
                    onMove = { from, to -> moves += from to to },
                )
                LazyColumn(state = list) {
                    items(rows.size, key = { rows[it].key }) { Spacer(Modifier.fillMaxWidth().height(50.dp)) }
                }
            }
            waitForIdle()
            mainClock.autoAdvance = false
            val drag = runOnUiThread { checkNotNull(order.start(0)) }
            mainClock.advanceTimeBy(300)
            runOnUiThread {
                order.dragTo(drag, with(density) { 80.dp.toPx() })
                order.drop(drag)
            }
            mainClock.advanceTimeBy(100)
            assertEquals("it still settles", drag, order.drag)
            if (isRemoved) favorites = favorites - tokyo
            mainClock.advanceTimeBy(300)
            assertEquals(if (isRemoved) emptyList() else listOf(0 to 2), moves)
            assertNull(order.drag)
        }
    }
}
