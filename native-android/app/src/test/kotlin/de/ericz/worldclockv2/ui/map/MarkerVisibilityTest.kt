package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkerVisibilityTest {
    private fun somewhere(
        population: Int? = null,
        isCapital: Boolean = false,
        isCustom: Boolean = false,
    ) = city(
        name = "Somewhere",
        timeZone = "Europe/Berlin",
        population = population,
        isCapital = isCapital,
        isCustom = isCustom,
    )

    /** The zoom level from which the name of [city] is drawn. */
    private fun labelFrom(city: City) =
        listOf(1.0, 1.6, 3.0, 5.0).first { isLabelVisible(city, isSelected = false, scale = it) }

    @Test
    fun `draws big cities, capitals and custom cities at every zoom`() {
        val always = listOf(
            somewhere(population = 1_000_000),
            somewhere(population = 1000, isCapital = true),
            somewhere(isCustom = true),
            somewhere(),
        )
        for (big in always) assertTrue(isMarkerVisible(big, isSelected = false, scale = 1.0))
    }

    @Test
    fun `draws smaller cities once zoomed in`() {
        val small = somewhere(population = 600_000)
        assertFalse(isMarkerVisible(small, isSelected = false, scale = 1.0))
        assertTrue(isMarkerVisible(small, isSelected = false, scale = 2.0))
        assertTrue(isMarkerVisible(small, isSelected = true, scale = 1.0))
    }

    @Test
    fun `labels a selected city at every zoom level`() {
        assertTrue(isLabelVisible(somewhere(population = 1000), isSelected = true, scale = 1.0))
    }

    @Test
    fun `labels bigger cities sooner`() {
        assertEquals(1.6, labelFrom(somewhere(population = 8_000_000)), 0.0)
        assertEquals(3.0, labelFrom(somewhere(population = 2_000_000)), 0.0)
        assertEquals(5.0, labelFrom(somewhere(population = 600_000)), 0.0)
    }

    @Test
    fun `labels capitals like big cities`() {
        assertEquals(3.0, labelFrom(somewhere(population = 50_000, isCapital = true)), 0.0)
    }

    @Test
    fun `labels custom cities like metropolises`() {
        assertEquals(1.6, labelFrom(somewhere(isCustom = true)), 0.0)
    }

    @Test
    fun `labels a city of an older version without population late`() {
        assertEquals(5.0, labelFrom(somewhere()), 0.0)
    }

    @Test
    fun `draws the bundled cities from the zoom levels of Dart`() {
        val reference = mapReference("map_cities")
        val scales = reference.getValue("scales").doubles()
        fun firstScales(isVisible: (City, Boolean, Double) -> Boolean) = bundledCities
            .map { city -> scales.indexOfFirst { isVisible(city, false, it) } }
            .joinToString("")
        assertEquals(reference.getValue("markersFrom").jsonPrimitive.content, firstScales(::isMarkerVisible))
        assertEquals(reference.getValue("labelsFrom").jsonPrimitive.content, firstScales(::isLabelVisible))
    }
}
