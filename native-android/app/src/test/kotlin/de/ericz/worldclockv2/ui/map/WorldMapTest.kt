package de.ericz.worldclockv2.ui.map

import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTrackpadInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w900dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class WorldMapTest {
    @get:Rule
    val compose = createComposeRule()

    private val funafuti = city("Funafuti", "Pacific/Funafuti")
    /** Tells an edited city apart from the one before, which it may equal. */
    private var cities by mutableStateOf(listOf(City.Berlin, tokyo, funafuti), referentialEqualityPolicy())
    private var selected by mutableStateOf(listOf(City.Berlin))
    private var highlighted by mutableStateOf<City?>(null)
    private var size by mutableStateOf(DpSize(400.dp, 800.dp))
    private var pixelRatio by mutableStateOf(1f)
    private var isActive by mutableStateOf(true)
    private val tapped = mutableListOf<City>()

    private var now = Instant.parse("2026-10-03T12:00:00Z")
    private val state = WorldMapState(landMask) { now }
    private val viewer = state.viewer

    private lateinit var scope: CoroutineScope

    private val map get() = compose.onNodeWithTag("map")

    private fun showMap() {
        compose.setContent {
            scope = rememberCoroutineScope()
            val device = LocalViewConfiguration.current
            // Android's touch slop, which is 16 pixels in Robolectric. The same object for each density, as a
            // new one makes the map listen anew in any case.
            val configuration = remember(device) {
                object : ViewConfiguration by device {
                    override val touchSlop get() = 8 * pixelRatio
                }
            }
            CompositionLocalProvider(
                LocalDensity provides Density(pixelRatio),
                LocalViewConfiguration provides configuration,
            ) {
                MaterialTheme {
                    view = LocalView.current
                    Box(Modifier.requiredSize(size).noteScrolling()) {
                        WorldMap(
                            state = state,
                            cities = cities,
                            selectedCities = selected,
                            highlighted = highlighted,
                            nameOf = City::name,
                            zones = timeZones,
                            onCityTap = { tapped += it },
                            modifier = Modifier.testTag("map"),
                            isActive = isActive,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private lateinit var view: View

    /** How far a touchpad scrolls to the right, by the events of Compose. */
    private var scrolled = 0f

    private fun Modifier.noteScrolling() = pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                scrolled += awaitPointerEvent(PointerEventPass.Initial).changes.first().panOffset.x
            }
        }
    }

    private fun change(change: () -> Unit) {
        compose.runOnUiThread(change)
        compose.waitForIdle()
    }

    /** The strip is found in another thread, which takes longer on a busy machine than the default allows. */
    private fun waitUntil(condition: () -> Boolean) = compose.waitUntil(timeoutMillis = 30_000, condition)

    /** Where [city] is on screen. */
    private fun placeOf(city: City): Offset {
        val place = viewer.projection.project(cityPosition(city))
        return Offset(
            (viewer.x + place.x * viewer.scale).toFloat(),
            (viewer.y + place.y * viewer.scale).toFloat(),
        )
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        map.performTouchInput(gesture)
        compose.waitForIdle()
    }

    private fun assertView(scale: Double, x: Double, y: Double, tolerance: Double = 0.01) {
        assertEquals("zoom level", scale, viewer.scale, tolerance)
        assertEquals("x", x, viewer.x, tolerance)
        assertEquals("y", y, viewer.y, tolerance)
    }

    @Test
    fun `keeps proportions and covers the screen`() {
        showMap()
        assertEquals(MapSize(2000.0, 800.0), viewer.projection.size)
    }

    @Test
    fun `opens centered on the selected city`() {
        selected = listOf(tokyo, City.Berlin)
        showMap()
        assertEquals(200f, placeOf(tokyo).x, 0.01f)
    }

    @Test
    fun `does not scroll past the edge of the map`() {
        selected = listOf(funafuti)
        showMap()
        assertView(scale = 1.0, x = 400.0 - 2000, y = 0.0)

        touch { swipe(Offset(300f, 400f), Offset(20f, 300f)) }
        assertView(scale = 1.0, x = 400.0 - 2000, y = 0.0)
    }

    @Test
    fun `draws finer land grids once zoomed in`() {
        showMap()
        assertEquals(0f, state.level, 0f)
        for ((scale, level) in listOf(4.0 to 1f, 12.0 to 2f, 8.5 to 2f, 5.0 to 1f, 1.0 to 0f, 20.0 to 2f)) {
            change { viewer.zoomTo(scale, 0.0, 0.0) }
            assertEquals("at $scale", level, state.level, 0f)
        }
    }

    @Test
    fun `the dots take a moment to split, and are soon back when the map is zoomed out fast`() {
        showMap()
        compose.mainClock.autoAdvance = false
        fun zoomTo(scale: Double) = compose.runOnUiThread {
            viewer.zoomTo(scale, 0.0, 0.0)
            Snapshot.sendApplyNotifications()
        }
        zoomTo(4.0)
        compose.mainClock.advanceTimeBy(375)
        assertEquals("half the way", 0.5f, state.level, 0.1f)
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1f, state.level, 0f)

        zoomTo(2.0)
        assertEquals("without waiting for the animation", landMask.finestAt(2.0), state.level, 0f)
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(0f, state.level, 0f)
    }

    @Test
    fun `tapping the name of a city selects it`() {
        selected = listOf(tokyo)
        showMap()
        // The names are where they were drawn last.
        map.captureToImage()
        touch { click(placeOf(tokyo) + Offset(40f, 0f)) }
        assertEquals(listOf(tokyo), tapped)
    }

    @Test
    fun `tapping a marker selects its city`() {
        selected = listOf(tokyo)
        showMap()
        touch { click(placeOf(tokyo)) }
        assertEquals(listOf(tokyo), tapped)
    }

    @Test
    fun `tapping next to all markers selects nothing`() {
        selected = listOf(tokyo)
        showMap()
        map.captureToImage()
        for (way in listOf(Offset(0f, 60f), Offset(-60f, 0f), Offset(90f, 0f))) {
            touch { click(placeOf(tokyo) + way) }
        }
        assertEquals(emptyList<City>(), tapped)
    }

    @Test
    fun `a tap reaches a marker within 24 pixels at every zoom level`() {
        showMap()
        for (scale in listOf(1.0, 6.0)) {
            change { viewer.zoomTo(scale, 200 - scale * 1074.44, 300 - scale * 174.89) }
            tapped.clear()
            touch { click(placeOf(City.Berlin) + Offset(0f, 23f)) }
            assertEquals(listOf(City.Berlin), tapped)
            touch { click(placeOf(City.Berlin) + Offset(0f, 25f)) }
            assertEquals(listOf(City.Berlin), tapped)
        }
    }

    @Test
    fun `a tap goes to the callback and the cities of the last composition`() {
        showMap()
        change { cities = listOf(City.Berlin) }
        change { cities += city("Potsdam", "Europe/Berlin", latitude = 45.0, longitude = 13.4) }
        touch { click(placeOf(cities.last())) }
        assertEquals(listOf("Potsdam"), tapped.map { it.name })
    }

    @Test
    fun `a finger moves the map, which goes on a bit when it is lifted`() {
        showMap()
        val start = viewer.x
        map.performTouchInput {
            down(Offset(300f, 400f))
            // The first 8 pixels only tell that it is no tap.
            moveBy(Offset(-10f, 0f))
            repeat(10) { moveBy(Offset(-10f, 0f)) }
        }
        compose.waitForIdle()
        assertEquals(start - 100, viewer.x, 0.01)

        compose.mainClock.autoAdvance = false
        map.performTouchInput { up() }
        compose.mainClock.advanceTimeByFrame()
        assertTrue(viewer.isMoving)
        compose.mainClock.advanceTimeBy(100)
        val underway = viewer.x
        compose.mainClock.advanceTimeBy(1000)
        assertTrue("$underway", underway < start - 100)
        assertTrue("${viewer.x}", viewer.x < underway)
        assertFalse(viewer.isMoving)
        assertEquals(emptyList<City>(), tapped)
    }

    @Test
    fun `two fingers zoom around the place between them, but not without end`() {
        showMap()
        val place = viewer.toMap(MapPoint(200.0, 400.0))
        touch {
            pinch(Offset(190f, 390f), Offset(100f, 200f), Offset(210f, 410f), Offset(300f, 600f), 400)
        }
        assertTrue("${viewer.scale}", viewer.scale > 5)
        val after = viewer.toMap(MapPoint(200.0, 400.0))
        assertEquals(place.x, after.x, 1.0)
        assertEquals(place.y, after.y, 1.0)

        repeat(3) {
            touch { pinch(Offset(190f, 390f), Offset(50f, 50f), Offset(210f, 410f), Offset(350f, 750f), 400) }
        }
        assertEquals(20.0, viewer.scale, 0.0)

        repeat(4) {
            touch { pinch(Offset(50f, 50f), Offset(190f, 390f), Offset(350f, 750f), Offset(210f, 410f), 400) }
        }
        assertEquals(1.0, viewer.scale, 0.0)
        assertEquals("the whole height is on screen again", 0.0, viewer.y, 0.0)
    }

    @Test
    fun `a double tap does not zoom`() {
        showMap()
        touch { doubleClick(placeOf(City.Berlin)) }
        assertEquals(1.0, viewer.scale, 0.0)
        assertEquals(listOf(City.Berlin, City.Berlin), tapped)
    }

    @Test
    fun `a gesture the system takes over is no tap`() {
        showMap()
        touch {
            down(placeOf(City.Berlin))
            cancel()
        }
        assertEquals(emptyList<City>(), tapped)
        touch { click(placeOf(City.Berlin)) }
        assertEquals("the next finger is one again", listOf(City.Berlin), tapped)
    }

    @Test
    fun `a finger that is lost while it moves the map lets go of it`() {
        showMap()
        val before = placeOf(City.Berlin)
        map.performTouchInput {
            down(Offset(300f, 400f))
            repeat(5) { moveBy(Offset(-10f, 0f)) }
        }
        compose.waitForIdle()
        assertTrue(viewer.isHeld)

        // Compose forgets the finger, as it does when the page moves beside the rail.
        change { pixelRatio = 1.5f }
        change { pixelRatio = 1f }
        assertFalse(viewer.isHeld)
        assertFalse(viewer.isMoving)
        touch { up() }
        change { scope.launch { state.resetView(cityPosition(City.Berlin)) } }
        assertEquals(before.x, placeOf(City.Berlin).x, 0.01f)
    }

    @Test
    fun `a mouse wheel zooms around the cursor`() {
        showMap()
        val place = viewer.toMap(MapPoint(100.0, 300.0))
        map.performMouseInput {
            moveTo(Offset(100f, 300f))
            scroll(-1f)
        }
        compose.waitForIdle()
        // 64 pixels per notch, of which 200 are a factor of e.
        assertEquals(exp(64 / 200.0), viewer.scale, 0.0001)
        assertEquals(place.x, viewer.toMap(MapPoint(100.0, 300.0)).x, 0.01)

        map.performMouseInput { scroll(5f) }
        compose.waitForIdle()
        assertEquals(1.0, viewer.scale, 0.0)
    }

    @Test
    fun `a mouse moves the map and taps a city`() {
        showMap()
        val start = viewer.x
        map.performMouseInput {
            moveTo(Offset(300f, 400f))
            press()
            // 2 pixels tell that it is no click.
            moveBy(Offset(-3f, 0f))
            repeat(5) { moveBy(Offset(-10f, 0f)) }
            advanceEventTime(100)
            release()
        }
        compose.waitForIdle()
        assertEquals(start - 50, viewer.x, 0.01)

        map.performMouseInput { click(placeOf(City.Berlin)) }
        compose.waitForIdle()
        assertEquals(listOf(City.Berlin), tapped)
    }

    /**
     * What Android sends for two fingers on a touchpad until it cancels them, such as for a finger on
     * the screen. The [axis] moves by [step] each time.
     */
    private fun cancelTouchpad(classification: Int, axis: Int, step: Float) {
        val fingers = if (classification == MotionEvent.CLASSIFICATION_PINCH) 2 else 1
        val start = 1000L
        fun send(time: Long, action: Int, count: Int = fingers, value: Float = 0f) {
            val properties = Array(count) { finger ->
                PointerProperties().apply {
                    id = finger
                    toolType = MotionEvent.TOOL_TYPE_FINGER
                }
            }
            val coordinates = Array(count) { finger ->
                PointerCoords().apply {
                    x = 200f + 50 * finger
                    y = 400f
                    pressure = 1f
                    if (finger == 0) setAxisValue(axis, value)
                }
            }
            val event = MotionEvent.obtain(
                start, start + time, action, count, properties, coordinates, 0, 0, 1f, 1f, 7, 0,
                InputDevice.SOURCE_MOUSE, 0, 0, classification,
            )
            checkNotNull(event)
            compose.runOnUiThread {
                if (action == MotionEvent.ACTION_HOVER_MOVE) view.dispatchGenericMotionEvent(event)
                else view.dispatchTouchEvent(event)
            }
        }
        val still = if (axis == MotionEvent.AXIS_GESTURE_PINCH_SCALE_FACTOR) 1f else 0f
        // Compose takes a pinch for one of a touchpad only where it knows the cursor.
        send(0, MotionEvent.ACTION_HOVER_MOVE, count = 1)
        send(0, MotionEvent.ACTION_DOWN, count = 1, value = still)
        if (fingers == 2) {
            send(0, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), value = still)
        }
        for (move in 1L..6) send(10 * move, MotionEvent.ACTION_MOVE, value = step)
        send(70, MotionEvent.ACTION_CANCEL, value = still)
        compose.waitForIdle()
    }

    @Test
    fun `fingers count in the pixels of the display, also of another one`() {
        showMap()
        touch { click(placeOf(City.Berlin)) }
        change {
            size = DpSize(200.dp, 400.dp)
            pixelRatio = 2f
        }
        touch { click(placeOf(City.Berlin) * 2f) }
        assertEquals(listOf(City.Berlin, City.Berlin), tapped)
    }

    @Test
    fun `a gesture on the touchpad that Android cancels leaves no finger on the map`() {
        showMap()
        fun assertTapReaches(city: City) {
            tapped.clear()
            // The map has moved on after the gesture.
            change { viewer.zoomTo(1.0, 0.0, 0.0) }
            change { viewer.zoomTo(1.0, 200.0 - placeOf(city).x, 0.0) }
            touch { click(placeOf(city)) }
            assertEquals(listOf(city), tapped)
        }

        val start = viewer.x
        cancelTouchpad(MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE, MotionEvent.AXIS_GESTURE_SCROLL_X_DISTANCE, 20f)
        assertFalse(viewer.isHeld)
        assertTrue("the map has moved", abs(viewer.x - start) > 50)
        assertFalse("and rests again", viewer.isMoving)
        touch { swipe(Offset(200f, 400f), Offset(260f, 500f)) }
        assertEquals("one finger does not zoom", 1.0, viewer.scale, 0.0)
        assertTapReaches(City.Berlin)

        cancelTouchpad(MotionEvent.CLASSIFICATION_PINCH, MotionEvent.AXIS_GESTURE_PINCH_SCALE_FACTOR, 1.1f)
        val scale = viewer.scale
        assertTrue("$scale", scale > 1.2)
        assertFalse(viewer.isMoving)
        touch { swipe(Offset(200f, 400f), Offset(260f, 500f)) }
        assertEquals(scale, viewer.scale, 0.0)
        assertTapReaches(City.Berlin)
    }

    @Test
    fun `two fingers on a touchpad move and zoom the map`() {
        showMap()
        val start = viewer.x
        map.performTrackpadInput {
            moveTo(Offset(200f, 400f))
            panStart()
            repeat(5) { panMoveBy(Offset(20f, 0f)) }
            advanceEventTime(100)
            panEnd()
        }
        compose.waitForIdle()
        // The first 20 pixels only tell that it is no tap.
        assertEquals(80.0, abs(viewer.x - start), 0.01)
        assertEquals("against the way the page would scroll", scrolled > 0, viewer.x < start)
        assertEquals(1.0, viewer.scale, 0.0)

        val place = viewer.toMap(MapPoint(200.0, 400.0))
        map.performTrackpadInput {
            scaleStart()
            repeat(10) { scaleChangeBy(1.1f) }
            advanceEventTime(100)
            scaleEnd()
        }
        compose.waitForIdle()
        assertTrue("${viewer.scale}", viewer.scale in 1.8..2.6)
        assertEquals(place.x, viewer.toMap(MapPoint(200.0, 400.0)).x, 1.0)
        assertEquals(emptyList<City>(), tapped)
    }

    /** Moves the map until [city] is in the middle of the screen. */
    private fun lookAt(city: City, scale: Double) {
        val place = viewer.projection.project(cityPosition(city))
        val screen = viewer.viewport
        viewer.zoomTo(scale, screen.width / 2 - scale * place.x, screen.height / 2 - scale * place.y)
    }

    @Test
    fun `keeps the zoom and the place when its size changes`() {
        showMap()
        change { lookAt(tokyo, scale = 6.0) }
        // Another favorite does not move it either.
        change { selected = listOf(funafuti) }
        for (changed in listOf(DpSize(400.dp, 480.dp), DpSize(401.dp, 480.dp), DpSize(900.dp, 700.dp))) {
            change { size = changed }
            assertEquals("$changed", 6.0, viewer.scale, 0.0)
            assertEquals("$changed", changed.width.value / 2, placeOf(tokyo).x, 0.01f)
            assertEquals("$changed", changed.height.value / 2, placeOf(tokyo).y, 0.01f)
        }
    }

    @Test
    fun `another size of display changes nothing either`() {
        showMap()
        change { lookAt(tokyo, scale = 6.0) }
        change {
            size = DpSize(200.dp, 400.dp)
            pixelRatio = 2f
        }
        assertEquals(MapSize(200.0, 400.0), viewer.viewport)
        assertEquals(6.0, viewer.scale, 0.0)
        assertEquals(100f, placeOf(tokyo).x, 0.01f)
        assertEquals(200f, placeOf(tokyo).y, 0.01f)
    }

    /** In the Flutter app the east end of the map moves Tokyo out of sight, as if the user had done it. */
    @Test
    fun `is where it was once the keyboard has come and gone`() {
        selected = listOf(tokyo)
        val whole = DpSize(899.dp, 743.dp)
        size = whole
        showMap()
        val (x, y) = viewer.x to viewer.y
        assertTrue("the end of the map keeps Tokyo from the middle", placeOf(tokyo).x > 899f / 2 + 1)
        repeat(3) {
            change { size = whole.copy(height = 363.dp) }
            change { size = whole }
        }
        assertView(scale = 1.0, x, y)

        // Unless the map was moved meanwhile.
        change { size = whole.copy(height = 363.dp) }
        change { lookAt(City.Berlin, scale = 3.0) }
        change { size = whole }
        assertEquals(899f / 2, placeOf(City.Berlin).x, 0.01f)
    }

    @Test
    fun `taps go through cities at the same place in turn`() {
        val (kassel, fulda) = listOf("Kassel", "Fulda").map { city(it, "Europe/Berlin", isCustom = true) }
        cities = listOf(kassel, tokyo, fulda)
        selected = listOf(kassel)
        showMap()
        repeat(3) {
            touch { click(placeOf(kassel)) }
            change { highlighted = tapped.last() }
        }
        assertEquals(listOf("Kassel", "Fulda", "Kassel"), tapped.map { it.name })
        change { highlighted = tokyo }
        touch { click(placeOf(kassel)) }
        assertEquals("the first one after a city elsewhere", kassel, tapped.last())
    }

    @Test
    fun `wide screens never crash while centering`() {
        // At this width the map rounds to a hair narrower than the screen.
        selected = listOf(tokyo)
        pixelRatio = 3.5f
        size = with(Density(3.5f)) { DpSize(3120.toDp(), 900.toDp()) }
        showMap()
        assertEquals(0.0, viewer.x, 0.001)
    }

    @Test
    fun `the strip is drawn once a city is tapped`() {
        showMap()
        assertNull(state.strip)

        change { highlighted = tokyo }
        waitUntil { state.strip != null }
        assertTrue(state.strip!!.contains(tokyo))
        assertFalse(state.strip!!.contains(City.Berlin))

        change { highlighted = City.Berlin }
        waitUntil { state.strip!!.contains(City.Berlin) }
        assertFalse(state.strip!!.contains(tokyo))

        change { highlighted = null }
        assertNull(state.strip)
    }

    @Test
    fun `the strip belongs to the cities of the list, also after one was edited`() {
        fun cabin(longitude: Double) =
            city("Cabin", "Asia/Tokyo", latitude = 0.0, longitude = longitude, isCustom = true)
        cities = listOf(City.Berlin, cabin(-100.0))
        highlighted = tokyo
        showMap()
        waitUntil { state.strip?.contains(0.0, -100.0) == true }

        change { cities = listOf(City.Berlin, cabin(100.0)) }
        waitUntil { state.strip?.contains(0.0, 100.0) == true }
        assertFalse(state.strip!!.contains(50.0, -10.0))
    }

    @Test
    fun `the strip is found again when the map is shown again, as clocks may have changed`() {
        val johannesburg = city("Johannesburg", "Africa/Johannesburg")
        cities = listOf(City.Berlin, johannesburg)
        highlighted = City.Berlin
        showMap()
        waitUntil { state.strip != null }
        assertTrue("as late as in Berlin in summer", state.strip!!.contains(johannesburg))

        change { isActive = false }
        now = Instant.parse("2026-11-03T12:00:00Z")
        change { isActive = true }
        waitUntil { !state.strip!!.contains(johannesburg) }
    }

    @Test
    fun `the nearest cities are found once per list`() {
        highlighted = tokyo
        showMap()
        waitUntil { state.strip != null }
        val nearest = state.placed(cities).nearest
        change { highlighted = City.Berlin }
        waitUntil { state.strip!!.contains(City.Berlin) }
        assertSame(nearest, state.placed(cities).nearest)

        change { cities = cities.toList() }
        assertNotSame("another list", nearest, state.placed(cities).nearest)
    }

    @Test
    fun `the sun stands still while the map is not shown`() {
        val suns = mutableListOf(state.sun)
        fun pass(minutes: Int) {
            now = now.plusSeconds(60L * minutes)
            compose.mainClock.advanceTimeBy(60_000L * minutes)
            compose.waitForIdle()
            suns += state.sun
        }
        showMap()
        pass(minutes = 1)
        assertNotEquals("moves every minute", suns[0], suns.last())

        change { isActive = false }
        pass(minutes = 3)
        assertEquals("stands still", suns[1], suns.last())

        change { isActive = true }
        assertNotEquals("the current sun at once", suns[1], state.sun)
        val shown = state.sun
        pass(minutes = 1)
        assertNotEquals(shown, suns.last())
    }

    /** Not a button of the size of the world. */
    @Test
    fun `screen readers hear what the map is and find no button there`() {
        showMap()
        map.assertContentDescriptionEquals("World map. The list has the same cities.").assertHasNoClickAction()
        map.onChildren().assertCountEquals(0)
    }

    @Test
    fun `an empty place and a map without selected cities cause no errors`() {
        selected = emptyList()
        size = DpSize.Zero
        showMap()
        assertEquals(MapSize(0.0, 0.0), viewer.viewport)

        change { size = DpSize(400.dp, 400.dp) }
        assertView(scale = 1.0, x = 0.0, y = 0.0)
        change { selected = listOf(tokyo) }
        change { size = DpSize(500.dp, 400.dp) }
        // What was in the middle stays there, which the west end of the map does not allow.
        assertView(scale = 1.0, x = 0.0, y = 0.0)

        change { size = DpSize(0.dp, 400.dp) }
        assertEquals("as big as it was last", MapSize(500.0, 400.0), viewer.viewport)
        change { size = DpSize(400.dp, 400.dp) }
        assertView(scale = 1.0, x = 0.0, y = 0.0)
    }

    @Test
    fun `goes back to the first selected city on request`() {
        showMap()
        val before = placeOf(City.Berlin)
        change { viewer.zoomTo(4.0, 0.0, 0.0) }
        assertEquals(4.0, viewer.scale, 0.0)

        change { scope.launch { state.resetView(cityPosition(City.Berlin)) } }
        assertEquals(1.0, viewer.scale, 0.0)
        assertEquals(before.x, placeOf(City.Berlin).x, 0.01f)
        assertEquals(before.y, placeOf(City.Berlin).y, 0.01f)
    }

    private fun TimeStrip.contains(city: City) =
        cityPosition(city).let { contains(it.latitude, it.longitude) }
}
