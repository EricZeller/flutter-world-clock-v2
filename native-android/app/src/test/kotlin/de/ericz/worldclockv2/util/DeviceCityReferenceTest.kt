package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.text
import java.time.Instant
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceCityReferenceTest {
    private val zones = LogicData.timeZones
    private val reference = LogicReference.load("logic_device_city")

    @Test
    fun `devices get the city of Dart`() {
        val now = Instant.parse("2026-01-15T08:05:09Z")
        for (entry in reference.list("samples")) {
            val (zone, country, expected) = entry.jsonArray.map { it.text }
            val city = deviceCity(LogicData.cities, zones, country, now, offsetsOf(zone!!))
            assertEquals("$zone $country", expected, city?.name)
        }
    }

    @Test
    fun `a device in every zone and country gets the city of Dart`() {
        val byCountry = LogicData.cities.groupBy { CountryZone.countryCode(it.flag) }
        val instants = listOf(
            "2026-01-15T08:05:09Z", "2026-07-01T12:34:56Z", "2026-12-31T12:30:00Z", "2027-01-01T00:30:00Z",
        ).map(Instant::parse)
        val lines = zones.names.sorted().associateWith { zone ->
            instants.flatMap { now ->
                byCountry.mapNotNull { (code, cities) ->
                    deviceCity(cities, zones, code.uppercase(), now, offsetsOf(zone))
                        ?.let { "${now.epochSecond} $code ${it.name}" }
                }
            }
        }
        reference.assertLines("zones", lines.filterValues { it.isNotEmpty() })
    }
}
