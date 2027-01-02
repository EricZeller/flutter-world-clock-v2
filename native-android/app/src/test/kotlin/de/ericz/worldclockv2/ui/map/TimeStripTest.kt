package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import java.time.Instant
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTime
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The land with the time of the tapped city. */
class TimeStripTest {
    private val lagos = city("Lagos", "Africa/Lagos")
    private val johannesburg = city("Johannesburg", "Africa/Johannesburg")
    private val all = listOf(City.Berlin, tokyo, lagos, johannesburg)

    private operator fun TimeStrip.contains(city: City) =
        cityPosition(city).let { contains(it.latitude, it.longitude) }

    /** Cities all over the map. */
    private fun scattered(count: Int) = List(count) { i ->
        city(
            name = "City $i",
            timeZone = "Europe/Berlin",
            latitude = -58.0 + i * 37 % 140,
            longitude = -179.0 + i * 101 % 358,
        )
    }

    @Test
    fun `belongs to the nearest city`() {
        val nearest = NearestCities(all)
        assertSame("Munich", City.Berlin, nearest.at(coarseCellAt(48.1, 11.6)))
        assertSame("Sapporo", tokyo, nearest.at(coarseCellAt(43.1, 141.3)))
        assertSame("Cape Town", johannesburg, nearest.at(coarseCellAt(-33.9, 18.4)))
        assertSame(
            "Samoa: 48 degrees across the date line, not 312",
            tokyo,
            nearest.at(coarseCellAt(-13.8, -171.8)),
        )
        assertNull(NearestCities(emptyList()).at(coarseCellAt(0.0, 0.0)))
    }

    @Test
    fun `is the same as when every city is compared`() {
        val cities = scattered(60)
        val nearest = NearestCities(cities)
        for (cell in 0 until COARSE_ROWS * COARSE_COLUMNS step 53) {
            val latitude = MAP_NORTH - (cell / COARSE_COLUMNS + 0.5) * COARSE_STEP
            val longitude = -180 + (cell % COARSE_COLUMNS + 0.5) * COARSE_STEP
            fun distance(city: City): Double {
                var dx = abs(city.longitude!! - longitude)
                if (dx > 180) dx = 360 - dx
                dx *= cos(latitude * PI / 180)
                val dy = city.latitude!! - latitude
                return dx * dx + dy * dy
            }
            assertEquals("cell $cell", cities.minOf(::distance), distance(nearest.at(cell)!!), 1e-9)
        }
    }

    @Test
    fun `is found fast enough for a tap`() {
        val cities = scattered(850)
        // The shortest, as other processes may hold up one of them.
        val time = List(3) { measureTime { NearestCities(cities) } }.min()
        assertTrue("comparing every city with every cell takes seconds here: $time", time < 500.milliseconds)
    }

    @Test
    fun `shares its offset right now, whatever the zone`() {
        val nearest = NearestCities(all)
        val summer = nearest.stripOf(City.Berlin, timeZones, Instant.parse("2026-07-01T00:00:00Z"))
        assertTrue(City.Berlin in summer)
        assertTrue("summer time in Berlin", johannesburg in summer)
        assertFalse(lagos in summer)
        assertFalse(tokyo in summer)

        val winter = nearest.stripOf(City.Berlin, timeZones, Instant.parse("2026-01-01T00:00:00Z"))
        assertTrue(lagos in winter)
        assertFalse(johannesburg in winter)
    }

    @Test
    fun `finds the nearest of the bundled cities like Dart`() {
        val nearest = NearestCities(bundledCities)
        val indexes = IdentityHashMap<City, Int>()
        bundledCities.forEachIndexed { index, city -> indexes[city] = index }
        val rows = List(COARSE_ROWS) { row ->
            hash(List(COARSE_COLUMNS) { indexes.getValue(nearest.at(row * COARSE_COLUMNS + it)) })
        }
        val expected = mapReference("map_cities").getValue("nearestRowHashes").jsonArray
        assertEquals(expected.map { it.jsonPrimitive.long }, rows)
    }

    @Test
    fun `covers the land of Dart, before and after the clocks change`() {
        val nearest = NearestCities(bundledCities)
        for (strip in mapReference("map_cities").getValue("strips").objects) {
            val name = strip.getValue("city").jsonPrimitive.content
            val now = strip.getValue("now").jsonPrimitive.content
            val cells = nearest.stripOf(bundledCity(name), timeZones, Instant.parse(now)).cells
            assertEquals("$name $now", strip.getValue("cells").jsonPrimitive.int, cells.count { it })
            assertEquals(
                "$name $now",
                strip.getValue("hash").jsonPrimitive.long,
                hash(cells.map { if (it) 1 else 0 }),
            )
        }
    }
}
