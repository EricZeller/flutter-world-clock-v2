package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.time.utcOffset
import java.time.Instant
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Test

/** Names, details and search texts of the cities in every language, in winter and summer. */
class PlaceNamesReferenceTest {
    private val winter = Instant.parse("2026-01-15T08:05:09Z")
    private val summer = Instant.parse("2026-07-01T12:34:56Z")
    private val reference = LogicReference.load("logic_cities")

    @Test
    fun `cities with many names are described like in Dart`() {
        val samples = reference.map("samples")
        assertEquals(14, samples.size)
        for ((id, expected) in samples) {
            assertEquals(id, expected.texts, describe(LogicData.cities.single { id(it) == id }))
        }
    }

    @Test
    fun `custom and renamed cities are described like in Dart`() {
        for (entry in reference.list("other cities")) {
            val (json, expected) = entry.jsonArray
            assertEquals("$json", expected.texts, describe(City.fromJson(json)))
        }
    }

    @Test
    fun `every city is described like in Dart`() {
        assertEquals(852, LogicData.cities.size)
        reference.assertLines("cities", LogicData.cities.associate { id(it) to describe(it) })
    }

    private fun id(city: City) = "${city.name}|${CountryZone.countryCode(city.flag)}"

    /** The lines that `describe` of the generator writes. */
    private fun describe(city: City): List<String> = buildList {
        val offsets = listOf(winter, summer).map { LogicData.timeZones.utcOffset(city.timeZone, it).seconds }
        add("${city.timeZone} ${offsets.joinToString(" ")}")
        for (language in LogicData.languages) {
            val names = LogicData.placeNames(language)
            val all = listOf(language, names.name(city), names.cityName(city), names.country(city)) +
                names.otherNames(city)
            add(all.joinToString("|"))
            for (now in listOf(winter, summer)) {
                add(names.details(city, now))
                add(names.searchText(city, now))
            }
        }
    }
}
