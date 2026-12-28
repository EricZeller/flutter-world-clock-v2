package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The movement of the map against that of the real Flutter widget. */
class MapGesturesReferenceTest {
    private val markers =
        MapMarkers(MapCities(bundledCities), selected = listOf(City.Berlin), highlighted = null)

    @Test
    fun `centers the map on the city like Dart`() {
        for (entry in mapReference("map_centering").getValue("views").objects) {
            val name = entry.getValue("city").jsonPrimitive.content
            val (width, height) = entry.getValue("viewport").doubles()
            val viewer = MapViewer()
            viewer.resize(MapSize(width, height), cityPosition(bundledCities.first { it.name == name }))
            val (mapWidth, mapHeight) = entry.getValue("map").doubles()
            assertEquals("$name in $width x $height", MapSize(mapWidth, mapHeight), viewer.projection.size)
            assertView("$name in $width x $height", entry.getValue("view").doubles(), viewer)
        }
    }

    @Test
    fun `moves the map under fingers, a mouse and by itself like Dart`() {
        val reference = mapReference("map_gestures")
        val sequences = reference.getValue("sequences").jsonObject
        assertTrue(sequences.size > 20)
        for ((name, sequence) in sequences) play(name, sequence.jsonObject)
    }

    private fun play(name: String, sequence: JsonObject) {
        val viewer = MapViewer()
        viewer.resize(MapSize(400.0, 800.0), cityPosition(City.Berlin))
        val (scale, x, y) = sequence.getValue("start").doubles()
        viewer.zoomTo(scale, x, y)
        assertView("$name at the start", listOf(scale, x, y), viewer)

        var tapped: String? = null
        val gestures = MapGestures(viewer, touchSlop = 8.0) { place ->
            tapped = markers.closestTo(place, viewer.projection, viewer.drawnScale)?.name
        }
        val positions = mutableMapOf<Long, MapPoint>()
        for ((index, step) in sequence.getValue("steps").jsonArray.map { it.jsonArray }.withIndex()) {
            val what = step[0].jsonPrimitive.content
            val time = step[1].jsonPrimitive.long
            fun number(index: Int) = step[index].jsonPrimitive.double
            fun finger() = step[2].jsonPrimitive.long
            fun position() = MapPoint(number(3), number(4)).also { positions[finger()] = it }
            val result = when (what) {
                "down" -> 5.also { gestures.down(finger(), position(), time) }
                "mouse down" -> 5.also { gestures.down(finger(), position(), time, isMouse = true) }
                "move" -> 5.also { gestures.move(finger(), position(), time) }
                "up", "cancel" -> 3.also {
                    gestures.up(finger(), positions.getValue(finger()), time, isCanceled = what == "cancel")
                }
                "scroll" -> 5.also { viewer.zoomByWheel(number(4), MapPoint(number(2), number(3))) }
                "frame" -> 2.also { viewer.onFrame(time * 1_000_000) }
                else -> error(what)
            }
            gestures.settle()
            val message = "$name, step $index: $step"
            assertView(message, step.drop(result).take(3).map { it.jsonPrimitive.double }, viewer)
            if (what == "frame") assertEquals(message, number(5), viewer.drawnScale, ZOOM_TOLERANCE)
            assertEquals(message, (step.last() as JsonPrimitive).takeIf { it.isString }?.content, tapped)
            tapped = null
        }
        assertFalse("$name comes to rest", viewer.isMoving)
    }

    private fun assertView(message: String, expected: List<Double>, viewer: MapViewer) {
        assertEquals("$message: zoom level", expected[0], viewer.scale, ZOOM_TOLERANCE)
        assertEquals("$message: x", expected[1], viewer.x, TOLERANCE)
        assertEquals("$message: y", expected[2], viewer.y, TOLERANCE)
    }

    private companion object {
        /** Pixels: Dart calculates the speed of a finger in a higher precision than Compose. */
        const val TOLERANCE = 0.05
        const val ZOOM_TOLERANCE = 0.00001
    }
}
