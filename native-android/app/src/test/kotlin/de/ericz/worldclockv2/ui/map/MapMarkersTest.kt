package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapMarkersTest {
    @Test
    fun `the cities are placed again once the list changed`() {
        val lagos = city("Lagos", "Africa/Lagos")
        val cities = mutableListOf(City.Berlin, tokyo)
        val placed = MapCities(cities)
        assertTrue(placed.isOf(cities))
        assertFalse(placed.isOf(listOf(City.Berlin, tokyo)))
        cities[1] = lagos
        assertFalse("a city was edited", placed.isOf(cities))
        assertTrue(MapCities(cities).isOf(cities))
        cities += city("Johannesburg", "Africa/Johannesburg")
        assertFalse("a city was added", placed.isOf(cities))
    }

    @Test
    fun `an edited city that equals the one before is placed again`() {
        fun cabin(latitude: Double) =
            city("Cabin", "Europe/Oslo", latitude = latitude, longitude = 10.0, isCustom = true)
        val cities = mutableListOf(cabin(60.0))
        val placed = MapCities(cities)
        cities[0] = cabin(65.0)
        assertEquals(cabin(60.0), cities[0])
        assertFalse(placed.isOf(cities))
    }

    @Test
    fun `a tap is for the closest marker that is drawn, like in Dart`() {
        val reference = mapReference("map_taps")
        val name = reference.getValue("highlighted").jsonPrimitive.content
        val highlighted = bundledCities.first { it.name == name }
        val markers = MapMarkers(MapCities(bundledCities), selected = listOf(City.Berlin), highlighted)
        val (width, height) = reference.getValue("map").doubles()
        val projection = MapProjection(MapSize(width, height))
        for (tap in reference.getValue("taps").jsonArray.map { it.jsonArray }) {
            val (scale, x, y) = tap.take(3).map { it.jsonPrimitive.double }
            assertEquals(
                "$tap",
                tap.getOrNull(3)?.jsonPrimitive?.contentOrNull,
                markers.closestTo(MapPoint(x, y), projection, scale)?.name,
            )
        }
    }

    @Test
    fun `selected cities and the highlighted one are on top`() {
        val cities = MapCities(listOf(City.Berlin, tokyo, city("Lagos", "Africa/Lagos")))
        val markers = MapMarkers(cities, selected = listOf(tokyo), highlighted = City.Berlin)
        assertEquals(listOf(true, true, false), markers.isOnTop.toList())
    }
}
