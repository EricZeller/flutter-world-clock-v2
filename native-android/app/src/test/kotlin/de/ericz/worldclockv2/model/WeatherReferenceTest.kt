package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartIsoString
import de.ericz.worldclockv2.util.toDartJson
import de.ericz.worldclockv2.util.weatherSymbol
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compares the weather model with what the Dart code makes of the same data. */
class WeatherReferenceTest {
    private val reference = DataReference.load("data_weather")

    private fun samples(key: String) = reference.getValue(key).jsonArray.map { it.jsonObject }

    @Test
    fun `every weather code has the symbol of the Flutter app`() {
        for ((code, symbols) in reference.getValue("symbols").jsonObject) {
            val (day, night) = symbols.jsonArray.map { it.string }
            assertEquals(code, day, weatherSymbol(code.toInt()))
            assertEquals("$code at night", night, weatherSymbol(code.toInt(), night = true))
        }
        assertEquals("✨", weatherSymbol(0))
    }

    @Test
    fun `temperatures are formatted alike`() {
        for ((value, celsius, fahrenheit) in reference.getValue("temperatures").jsonArray.map { it.jsonArray }) {
            assertEquals(celsius.string, formatTemperature(value.int!!.toInt(), fahrenheit = false))
            assertEquals(fahrenheit.string, formatTemperature(value.int!!.toInt(), fahrenheit = true))
        }
    }

    @Test
    fun `an answer of the server makes the same report, or none if it is broken`() {
        val fetchedAt = LocalDateTime.of(2026, 10, 3, 17, 20, 1, 234_567_000)
            .atZone(ZoneId.systemDefault()).toInstant()
        assertTrue(samples("answers").size > 80)
        for (sample in samples("answers")) {
            val name = "${sample["name"].string} (${sample["lang"].string})"
            val report = orNull {
                val answer = StrictJson.parseToJsonElement(sample["source"].string!!)
                WeatherReport.fromWttr(answer, fetchedAt, sample["lang"].string)
            }
            assertReport(name, sample["report"], report)
        }
    }

    @Test
    fun `a cached report is read alike, or dropped if it is broken`() {
        for (sample in samples("cached")) {
            val report = orNull { WeatherReport.fromJson(StrictJson.parseToJsonElement(sample["source"].string!!)) }
            assertReport(sample["name"].string!!, sample["report"], report)
        }
    }

    private fun assertReport(name: String, expected: JsonElement?, report: WeatherReport?) {
        if (expected.isAbsent) {
            assertEquals(name, null, report)
            return
        }
        val values = expected as JsonObject
        checkNotNull(report) { "$name: no report" }
        assertEquals(name, values["json"].string, report.toJson().toDartJson())
        assertEquals(
            "$name: symbols",
            values.getValue("symbols").jsonArray.map { it.string },
            listOf("00", "06", "12", "18").map { report.current.symbolAt(Instant.parse("2026-10-03T$it:00:00Z")) },
        )
        assertEquals(
            "$name: nights",
            values.getValue("nights").jsonArray.map { it.string },
            report.days.map { day -> day.hours.joinToString("") { if (it.isNight) "1" else "0" } },
        )
        for ((index, day) in values.getValue("days").jsonArray.map { it.jsonArray }.withIndex()) {
            val forecast = report.days[index]
            assertEquals("$name: rain", day[0].int, forecast.chanceOfRain.toLong())
            assertEquals("$name: snow", day[1].int, forecast.chanceOfSnow.toLong())
            assertEquals("$name: representative", day[2].int, forecast.representative?.hour?.toLong())
            assertEquals("$name: summary", day[3].string, forecast.representative?.summary(fahrenheit = true))
        }
        for (upcoming in values["upcoming"]?.jsonArray.orEmpty().map { it.jsonObject }) {
            val now = LocalDateTime.parse(upcoming["now"].string!!)
            assertEquals(
                "$name: hours after $now",
                upcoming.getValue("hours").jsonArray.map { it.string },
                report.upcomingHours(now).map { it.time.toDartIsoString() },
            )
            assertEquals("$name: days from $now", upcoming["days"].int, report.upcomingDays(now).size.toLong())
            assertEquals("$name: today at $now", upcoming["today"].boolean, report.dayOf(now) != null)
        }
    }

    private fun orNull(read: () -> WeatherReport): WeatherReport? = try {
        read()
    } catch (_: IllegalArgumentException) {
        null
    }
}
