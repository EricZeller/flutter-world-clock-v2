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
        val highlighted = bundledCity(reference.getValue("highlighted").jsonPrimitive.content)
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
    fun `selected cities are on top of the others and the highlighted one on top of all`() {
        val lagos = city("Lagos", "Africa/Lagos")
        val cities = MapCities(listOf(City.Berlin, tokyo, lagos))
        fun order(vararg selected: City, highlighted: City?) =
            MapMarkers(cities, selected.toList(), highlighted).order.map(cities.all::get)

        assertEquals(listOf(City.Berlin, tokyo, lagos), order(City.Berlin, highlighted = null))
        val berlinOnTop = listOf(City.Berlin, tokyo, lagos)
        assertEquals("no favorite itself", berlinOnTop, order(tokyo, highlighted = City.Berlin))
        assertEquals("one of the favorites", berlinOnTop, order(City.Berlin, tokyo, highlighted = City.Berlin))
        val markers = MapMarkers(cities, selected = listOf(tokyo), highlighted = City.Berlin)
        assertEquals(listOf(true, true, false), markers.isSelected.toList())
    }

    @Test
    fun `custom cities come before the others, and those by how many people live there`() {
        val small = city("Small", "Europe/Berlin", population = 600_000)
        val big = city("Big", "Europe/Berlin", population = 9_000_000)
        val unknown = city("Unknown", "Europe/Berlin")
        val cabin = city("Cabin", "Europe/Berlin", isCustom = true)
        val cities = MapCities(listOf(unknown, small, big, cabin, tokyo))
        val order = MapMarkers(cities, selected = listOf(tokyo), highlighted = null).order
        assertEquals(listOf(tokyo, cabin, big, small, unknown), order.map(cities.all::get))
    }
}
