package de.ericz.worldclockv2.ui.map

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.MotionDurationScale
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.text
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MapResetTest {
    private val state = WorldMapState(landMask)
    private val viewer = state.viewer
    private val frames = BroadcastFrameClock()
    private var time = 0L

    private fun view() = listOf(viewer.scale, viewer.x, viewer.y)

    /** A map on a phone, zoomed in far away from Berlin. */
    private fun zoomIn(city: City = City.Berlin) {
        viewer.resize(MapSize(400.0, 800.0), cityPosition(city))
        viewer.zoomTo(6.0, -9000.0, -3000.0)
    }

    private fun reset(city: City = City.Berlin, context: CoroutineContext = EmptyCoroutineContext): Job =
        CoroutineScope(Dispatchers.Unconfined + frames + context).launch { state.resetView(cityPosition(city)) }

    private fun pass(count: Int = 1) = repeat(count) {
        frames.sendFrame(time * 1_000_000)
        time += 16
    }

    @Test
    fun `goes back to the first favorite as in the Flutter app`() {
        val cities = listOf(City.Berlin, tokyo, city("Funafuti", "Pacific/Funafuti")).associateBy { it.name }
        for (case in designReference("calmer_design").getValue("resets").objects) {
            val city = cities.getValue(case.getValue("city").text)
            val (width, height) = listOf("width", "height").map { case.getValue(it).jsonPrimitive.double }
            val start = case.getValue("start").doubles()
            val expected = case.getValue("frames").jsonArray.map { it.doubles() }
            viewer.resize(MapSize(width, height), cityPosition(city))
            val (scale, x, y) = start
            viewer.zoomTo(scale, x, y)
            assertEquals("the place it begins at", start, view())

            reset(city)
            expected.forEachIndexed { frame, values ->
                pass()
                for ((part, value) in view().withIndex()) {
                    // Flutter calculates its curves to a thousandth only.
                    val tolerance = 0.005 * abs(expected.last()[part] - start[part]) + 0.001
                    assertEquals("$city $frame", values[part], value, tolerance)
                }
            }
            assertEquals(1.0, viewer.scale, 0.0)
        }
    }

    @Test
    fun `a finger or a wheel ends it where the map is`() {
        for (disturb in listOf(
            { viewer.startGesture(MapPoint(200.0, 400.0)) },
            { viewer.zoomByWheel(-64.0, MapPoint(200.0, 400.0)) },
        )) {
            zoomIn()
            reset()
            pass(5)
            assertTrue("${view()}", viewer.scale in 1.1..5.0)
            disturb()
            val stopped = view()
            pass(30)
            assertEquals(stopped, view())
            viewer.endGesture(0.0, 0.0, 0.0)
        }
    }

    @Test
    fun `does nothing while a finger holds the map`() {
        zoomIn()
        viewer.startGesture(MapPoint(200.0, 400.0))
        val before = view()
        assertTrue(reset().isCompleted)
        pass(5)
        assertEquals(before, view())
        assertTrue(viewer.isHeld)
    }

    @Test
    fun `stops a map that is still moving`() {
        zoomIn()
        viewer.startGesture(MapPoint(200.0, 400.0))
        viewer.updateGesture(MapPoint(250.0, 400.0), 1.0)
        viewer.endGesture(5000.0, 0.0, 0.0)
        assertTrue(viewer.isMoving)
        reset()
        assertFalse(viewer.isMoving)
        pass(30)
        assertEquals(listOf(1.0, 200 - viewer.projection.project(cityPosition(City.Berlin)).x, 0.0), view())
    }

    @Test
    fun `gets there as well when it is asked for again on the way`() {
        zoomIn()
        reset()
        pass(5)
        reset()
        pass(30)
        assertEquals(listOf(1.0, 200 - viewer.projection.project(cityPosition(City.Berlin)).x, 0.0), view())
    }

    @Test
    fun `is there at once without animations`() {
        zoomIn()
        val still = object : MotionDurationScale {
            override val scaleFactor = 0f
        }
        reset(context = still)
        pass(2)
        assertEquals(1.0, viewer.scale, 0.0)
        assertEquals(0.0, viewer.y, 0.0)
    }

    @Test
    fun `an empty map stays as it is`() {
        val before = view()
        assertTrue(reset().isCompleted)
        assertEquals(before, view())
    }
}
