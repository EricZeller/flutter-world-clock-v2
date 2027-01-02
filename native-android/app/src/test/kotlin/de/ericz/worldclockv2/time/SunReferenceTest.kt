package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.text
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sines of Dart and Java can differ in the last digit, so times may by a millisecond or two. */
class SunReferenceTest {
    private val reference = LogicReference.load("logic_sun")

    @Test
    fun `the sun is overhead where it is in Dart`() {
        for (entry in reference.list("subsolar points")) {
            val (now, latitude, longitude) = entry.jsonArray.map { it.jsonPrimitive }
            val sun = subsolarPoint(Instant.ofEpochMilli(now.long))
            assertEquals("$now", latitude.double, sun.latitude, 1e-9)
            assertEquals("$now", longitude.double, sun.longitude, 1e-9)
        }
    }

    @Test
    fun `it is day, twilight and night in the cities of Dart`() {
        for ((now, expected) in reference.map("daylight")) {
            val sun = subsolarPoint(Instant.ofEpochMilli(now.toLong()))
            val actual = LogicData.cities.joinToString("") { city ->
                daylightAt(LatLng(city.latitude!!, city.longitude!!), sun).name.take(1)
            }
            assertEquals(now, expected.text, actual)
        }
    }

    @Test
    fun `it is night in the cities of Dart`() {
        for ((now, expected) in reference.map("nights")) {
            val time = Instant.ofEpochMilli(now.toLong())
            assertEquals(now, expected.text, LogicData.cities.joinToString("") { if (isNightIn(it, time)) "N" else "D" })
        }
    }

    @Test
    fun `the sun of every city rises and sets when it does in Dart`() {
        val days = reference.list("days").map { Instant.ofEpochMilli(it.jsonPrimitive.long) }
        val expected = reference.map("cities")
        val ids = LogicData.cities.map { "${it.name}|${CountryZone.countryCode(it.flag)}" }
        assertEquals(ids, expected.keys.toList())
        for ((city, times) in LogicData.cities.zip(expected.values)) {
            for ((day, time) in days.zip(times.jsonArray)) {
                assertTimes("$city on $day", time, LogicData.timeZones.citySunTimes(city, day)!!, day)
            }
        }
    }

    @Test
    fun `the polar day and night begin and end when they do in Dart`() {
        for ((name, place) in reference.map("polar years")) {
            val (zone, latitude, longitude, year) = place.jsonArray
            val point = LatLng(latitude.jsonPrimitive.double, longitude.jsonPrimitive.double)
            assertEquals(365, year.jsonArray.size)
            year.jsonArray.forEachIndexed { index, expected ->
                val day = LocalDate.of(2026, 1, 1).plusDays(index.toLong())
                val noon = LogicData.timeZones.find(zone.text!!).instantOf(day.atTime(12, 0))
                assertTimes("$name on $day", expected, sunTimes(point, noon), noon)
            }
        }
    }

    @Test
    fun `the sun only rises or only sets on the days it does in Dart`() {
        val expected = reference.map("one of both")
        val days = LinkedHashMap<String, Pair<SunTimes, Instant>>()
        for (latitude in expected.keys.map { it.substringBefore(' ').toDouble() }.distinct()) {
            for (longitude in -180..<180 step 20) {
                for (day in 1..365) {
                    val noon = LocalDate.ofYearDay(2026, day).atTime(12, 0).toInstant(ZoneOffset.UTC) -
                        Duration.ofMinutes(4L * longitude)
                    val times = sunTimes(LatLng(latitude, longitude.toDouble()), noon)
                    if ((times.sunrise == null) != (times.sunset == null)) {
                        days["$latitude $longitude $day"] = times to noon
                    }
                }
            }
        }
        assertEquals(expected.keys.toList(), days.keys.toList())
        assertTrue("only sunrises", days.values.any { (times) -> times.sunset == null })
        assertTrue("only sunsets", days.values.any { (times) -> times.sunrise == null })
        for ((day, found) in days) assertTimes(day, expected.getValue(day), found.first, found.second)
    }

    /** Compares with the sunrise and sunset in milliseconds after [from]. */
    private fun assertTimes(message: String, expected: JsonElement, actual: SunTimes, from: Instant) {
        val values = expected.jsonArray
        for ((value, time) in listOf(values[0] to actual.sunrise, values[1] to actual.sunset)) {
            val difference = time?.let { Duration.between(from, it).toMillis() }
            val isSame = if (value is JsonNull || difference == null) value is JsonNull && difference == null
            else abs(difference - value.jsonPrimitive.long) <= 2
            if (!isSame) throw AssertionError("$message: $difference instead of $value")
        }
        // Only told where the sun does not both rise and set.
        values.getOrNull(2)?.let { assertEquals(message, it.jsonPrimitive.boolean, actual.isPolarDay) }
    }
}
