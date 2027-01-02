package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.time.liveUtcOffset
import java.time.Instant
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CitySortingReferenceTest {
    private val winter = Instant.parse("2026-01-15T08:05:09Z")
    private val summer = Instant.parse("2026-07-01T12:34:56Z")
    private val reference = LogicReference.load("logic_sorting")

    /** Custom cities come after the bundled ones, like in the app. */
    private val cities = LogicData.cities + LogicReference.load("logic_cities").list("other cities")
        .map { City.fromJson(it.jsonArray[0]) }
        .filter { it.isCustom }

    /** The cities at the [positions] in the unsorted list. */
    private fun citiesAt(positions: JsonElement): List<City> =
        positions.jsonArray.map { cities[it.jsonPrimitive.int] }

    @Test
    fun `cities are sorted by name like in Dart in every language`() {
        for ((language, expected) in reference.map("city")) {
            val names = LogicData.placeNames(language)
            fun shown(city: City) = "${if (city.isCustom) "custom " else ""}${names.cityName(city)}"
            assertEquals(
                language,
                citiesAt(expected).map(::shown),
                sortCities(cities, CitySort.City, names, winter).map(::shown),
            )
        }
    }

    @Test
    fun `cities are sorted by country like in Dart in every language`() {
        for ((language, expected) in reference.map("country")) {
            val names = LogicData.placeNames(language)
            fun shown(city: City) = listOf("${city.isCustom}", names.country(city), names.cityName(city))
            assertEquals(
                language,
                citiesAt(expected).map(::shown),
                sortCities(cities, CitySort.Country, names, winter).map(::shown),
            )
        }
    }

    @Test
    fun `cities are sorted by offset and then by name like in Dart in both seasons`() {
        for ((season, now) in listOf("winter" to winter, "summer" to summer)) {
            for ((language, expected) in reference.map("utc in $season")) {
                val names = LogicData.placeNames(language)
                fun shown(city: City) =
                    listOf("${city.isCustom}", LogicData.timeZones.liveUtcOffset(city.timeZone, now), names.cityName(city))
                assertEquals(
                    "$season in $language",
                    citiesAt(expected).map(::shown),
                    sortCities(cities, CitySort.Utc, names, now).map(::shown),
                )
            }
        }
    }

    @Test
    fun `cities are sorted by continent and then by name like in Dart`() {
        for ((language, expected) in reference.map("continent")) {
            val names = LogicData.placeNames(language)
            fun shown(city: City) = listOf("${city.isCustom}", city.timeZone, names.cityName(city))
            assertEquals(
                language,
                citiesAt(expected).map(::shown),
                sortCities(cities, CitySort.Continent, names, winter).map(::shown),
            )
        }
    }

    @Test
    fun `the search finds the cities of Dart in every language`() {
        for (language in LogicData.languages) {
            val names = LogicData.placeNames(language)
            for ((query, expected) in reference["found in $language"].jsonObject) {
                assertEquals(
                    "$query in $language",
                    citiesAt(expected).map { names.details(it, winter) + it.name },
                    filterCities(cities, query, names, winter).map { names.details(it, winter) + it.name },
                )
            }
        }
    }

    @Test
    fun `the search finds the offsets of the season like in Dart`() {
        val names = LogicData.placeNames("en")
        val offsets = reference.map("offsets in summer")
        assertTrue(offsets.size > 40)
        for ((query, expected) in offsets) {
            assertEquals(
                query,
                citiesAt(expected).map { names.details(it, summer) + it.name },
                filterCities(cities, query, names, summer).map { names.details(it, summer) + it.name },
            )
        }
    }
}
