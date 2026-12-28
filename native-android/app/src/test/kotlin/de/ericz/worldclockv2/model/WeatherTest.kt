package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.weatherSymbol
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of test/models/weather_test.dart. */
class WeatherTest {
    private val fetchedAt = Instant.parse("2026-10-03T15:20:00Z")
    private val fixture = StrictJson.parseToJsonElement(resourceText("/fixtures/wttr_berlin_de.json"))

    private fun parse(lang: String? = null) = WeatherReport.fromWttr(fixture, fetchedAt, lang)

    private fun parseAnswer(answer: String) =
        WeatherReport.fromWttr(StrictJson.parseToJsonElement(answer.trimIndent()), fetchedAt)

    /** The report as it comes back from the cache, after [edit]. */
    private fun WeatherReport.cached(edit: (JsonObject) -> JsonObject = { it }) =
        WeatherReport.fromJson(StrictJson.parseToJsonElement(edit(toJson()).toString()))

    private fun JsonObject.edit(key: String, edit: (JsonElement) -> JsonElement) =
        JsonObject(this + (key to edit(getValue(key))))

    private fun JsonObject.editDays(edit: (JsonObject) -> JsonObject) =
        edit("days") { days -> JsonArray(days.jsonArray.map { edit(it.jsonObject) }) }

    // WeatherReport.fromWttr

    @Test
    fun `parses the current conditions`() {
        val current = parse(lang = "de").current
        assertEquals(119, current.code)
        assertEquals("☁️", current.symbol(night = false))
        assertEquals("Wolkig", current.description)
        assertEquals(20, current.temperature(fahrenheit = false))
        assertEquals(68, current.temperature(fahrenheit = true))
        assertEquals(20, current.feelsLike(fahrenheit = false))
        assertEquals(68, current.feelsLike(fahrenheit = true))
        assertEquals(60, current.humidity)
        assertEquals(5, current.windKmph)
        assertEquals(3, current.windMph)
    }

    @Test
    fun `falls back to the trimmed English description`() {
        assertEquals("Cloudy", parse().current.description)
        assertEquals("Cloudy", parse(lang = "xx").current.description)
    }

    @Test
    fun `parses three days with astronomy and hourly forecasts`() {
        val report = parse(lang = "de")
        assertEquals(3, report.days.size)
        val today = report.days.first()
        assertEquals(LocalDate.of(2026, 10, 3), today.date)
        assertEquals(15, today.min(fahrenheit = false))
        assertEquals(20, today.max(fahrenheit = false))
        assertEquals(59, today.min(fahrenheit = true))
        assertEquals(69, today.max(fahrenheit = true))
        assertEquals(listOf(0, 3, 6, 9, 12, 15, 18, 21), today.hours.map { it.hour })
        assertEquals("Örtlich Regen", today.hours[3].description)
        assertEquals(27, today.chanceOfRain)
        assertEquals(12, today.representative!!.hour)
        assertEquals("Bedeckt", today.representative!!.description)
    }

    @Test
    fun `tolerates missing optional fields`() {
        val report = parseAnswer(
            """
            {"current_condition": [{"temp_C": "5", "temp_F": "41", "weatherCode": "113"}],
            "weather": [{"date": "2026-01-01"}]}
            """,
        )
        assertEquals(5, report.current.tempC)
        assertEquals("", report.current.description)
        val day = report.days.first()
        assertEquals(emptyList<HourlyForecast>(), day.hours)
        assertNull(day.representative)
        assertEquals(0, day.chanceOfRain)
        assertNull(report.current.uvIndex)
        assertNull(day.uvIndex)
        assertNull(day.moonPhase)
        assertNull(day.moonIllumination)
    }

    // UV index and moon phase

    private fun parseWith(value: JsonPrimitive, phase: String, lit: String) = parseAnswer(
        """
        {"current_condition": [{"temp_C": "5", "temp_F": "41", "uvIndex": $value}],
        "weather": [{"date": "2026-01-01", "uvIndex": $value,
        "astronomy": [{"moon_phase": "$phase", "moon_illumination": "$lit"}]}]}
        """,
    )

    @Test
    fun `UV index and moon phase are parsed for now and each day`() {
        val report = parse()
        assertEquals(0, report.current.uvIndex)
        assertEquals(listOf(2, 2, 1), report.days.map { it.uvIndex })
        assertEquals(
            listOf(MoonPhase.LastQuarter, MoonPhase.WaningCrescent, MoonPhase.WaningCrescent),
            report.days.map { it.moonPhase },
        )
        assertEquals(listOf(53, 42, 32), report.days.map { it.moonIllumination })
    }

    @Test
    fun `UV index and moon phase accept numbers, padded strings and any case`() {
        val report = parseWith(JsonPrimitive(7), phase = " full MOON ", lit = " 100 ")
        assertEquals(7, report.current.uvIndex)
        assertEquals(7, report.days.first().uvIndex)
        assertEquals(MoonPhase.FullMoon, report.days.first().moonPhase)
        assertEquals(100, report.days.first().moonIllumination)
    }

    @Test
    fun `UV index and moon phase stay unknown for garbage`() {
        for (garbage in listOf("", "n/a", "4.5", "-1", "Blue Moon", "Fullmoon")) {
            val report = parseWith(JsonPrimitive(garbage), phase = garbage, lit = garbage)
            assertNull(garbage, report.current.uvIndex)
            assertNull(garbage, report.days.first().uvIndex)
            assertNull(garbage, report.days.first().moonPhase)
            assertNull(garbage, report.days.first().moonIllumination)
        }
    }

    @Test
    fun `knows all eight phases wttr_in sends`() {
        val names = listOf(
            "New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous",
            "Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent",
        )
        assertEquals(MoonPhase.entries, names.map(MoonPhase::fromWttr))
        assertEquals("🌑🌒🌓🌔🌕🌖🌗🌘", MoonPhase.entries.joinToString("") { it.symbol })
    }

    @Test
    fun `UV risk follows the WHO scale`() {
        val expected = listOf(
            UvRisk.Low, UvRisk.Low, UvRisk.Low, UvRisk.Moderate, UvRisk.Moderate, UvRisk.Moderate,
            UvRisk.High, UvRisk.High, UvRisk.VeryHigh, UvRisk.VeryHigh, UvRisk.VeryHigh,
            UvRisk.Extreme, UvRisk.Extreme,
        )
        assertEquals(expected, (0..12).map(UvRisk::of))
    }

    @Test
    fun `UV index and moon phase survive the cache`() {
        val restored = parse().cached()
        assertEquals(0, restored.current.uvIndex)
        assertEquals(2, restored.days.first().uvIndex)
        assertEquals(MoonPhase.LastQuarter, restored.days.first().moonPhase)
        assertEquals(53, restored.days.first().moonIllumination)
    }

    @Test
    fun `older caches without UV index and moon phase still load`() {
        val restored = parse().cached { report ->
            report.edit("current") { JsonObject(it.jsonObject - "uvIndex") }
                .editDays { JsonObject(it - "uvIndex" - "moonPhase" - "moonIllumination") }
        }
        assertNull(restored.current.uvIndex)
        assertNull(restored.days.first().uvIndex)
        assertNull(restored.days.first().moonPhase)
        assertNull(restored.days.first().moonIllumination)
        assertEquals("☁️ Cloudy +20°C", restored.summary(fahrenheit = false, night = false))
    }

    @Test
    fun `an unknown cached phase is dropped`() {
        val restored = parse().cached { report ->
            report.editDays { JsonObject(it + ("moonPhase" to JsonPrimitive("blueMoon"))) }
        }
        assertNull(restored.days.first().moonPhase)
    }

    // summary

    @Test
    fun `summary matches the wttr_in one-line format`() {
        assertEquals("☁️ Wolkig +20°C", parse(lang = "de").summary(fahrenheit = false, night = false))
        assertEquals("☁️ Cloudy +68°F", parse().summary(fahrenheit = true, night = false))
    }

    @Test
    fun `formats temperatures with sign`() {
        assertEquals("+18°C", formatTemperature(18, fahrenheit = false))
        assertEquals("0°C", formatTemperature(0, fahrenheit = false))
        assertEquals("-3°F", formatTemperature(-3, fahrenheit = true))
    }

    @Test
    fun `survives a JSON round trip for the cache`() {
        val report = parse(lang = "de")
        assertEquals(report, report.cached())
    }

    // limits for what a server sends

    @Test
    fun `texts of a server are cut, since a widget takes no longer ones`() {
        val long = "x".repeat(1_200_000)
        val text = """[{"value": "$long"}]"""
        val answer = parseAnswer(
            """
            {"current_condition": [{"temp_C": "5", "temp_F": "41", "weatherDesc": $text}],
            "weather": [{"date": "2026-01-01", "hourly": [{"weatherDesc": $text}]}],
            "nearest_area": [{"areaName": $text}]}
            """,
        )
        val normal = parse()
        val day = normal.days.first()
        val cached = normal.copy(
            current = normal.current.copy(description = long),
            days = listOf(day.copy(hours = day.hours.map { it.copy(description = long) })),
            place = long,
        ).cached()
        for (report in listOf(answer, cached)) {
            assertEquals("x".repeat(300), report.place)
            assertEquals("x".repeat(300), report.current.description)
            assertEquals(setOf("x".repeat(300)), report.days.single().hours.map { it.description }.toSet())
        }
    }

    @Test
    fun `not more than a week of 24 hours each is read`() {
        val hours = List(100) { "{}" }
        val days = List(100) { """{"date": "2026-01-01", "hourly": $hours}""" }
        val answer = parseAnswer("""{"current_condition": [{"temp_C": "5", "temp_F": "41"}], "weather": $days}""")
        val normal = parse()
        val day = normal.days.first()
        val cached = normal.copy(days = List(100) { day.copy(hours = List(100) { day.hours.first() }) }).cached()
        for (report in listOf(answer, cached)) {
            assertEquals(List(7) { 24 }, report.days.map { it.hours.size })
        }
    }

    // the day in the city

    @Test
    fun `the day in the city is not the first one after midnight or while offline`() {
        val report = parse()
        val nextDay = LocalDateTime.of(2026, 10, 4, 0, 15)
        assertEquals(LocalDate.of(2026, 10, 4), report.dayOf(nextDay)!!.date)
        assertEquals(
            listOf(LocalDate.of(2026, 10, 4), LocalDate.of(2026, 10, 5)),
            report.upcomingDays(nextDay).map { it.date },
        )
    }

    @Test
    fun `the day in the city is unknown once the forecast is used up`() {
        val after = LocalDateTime.of(2026, 10, 6, 0, 0)
        assertNull(parse().dayOf(after))
        assertEquals(emptyList<DailyForecast>(), parse().upcomingDays(after))
    }

    // the chance of snow

    private fun snowy() = parseAnswer(
        """
        {"current_condition": [{"temp_C": "-3", "temp_F": "27", "weatherCode": "326"}],
        "weather": [{"date": "2026-12-26", "hourly": [
        {"time": "0", "chanceofrain": "0", "chanceofsnow": "58"},
        {"time": "300", "chanceofrain": "7", "chanceofsnow": "31"}]}]}
        """,
    )

    @Test
    fun `the chance of snow is the highest of the day`() {
        val day = snowy().days.first()
        assertEquals(listOf(58, 31), day.hours.map { it.chanceOfSnow })
        assertEquals(58, day.chanceOfSnow)
        assertEquals(7, day.chanceOfRain)
    }

    @Test
    fun `the chance of snow survives the cache`() {
        assertEquals(58, snowy().cached().days.first().chanceOfSnow)
    }

    @Test
    fun `the chance of snow is none in the cache of older versions, which still loads`() {
        val restored = snowy().cached { report ->
            report.editDays { day ->
                day.edit("hours") { hours ->
                    JsonArray(hours.jsonArray.map { JsonObject(it.jsonObject - "chanceOfSnow") })
                }
            }
        }
        assertEquals(0, restored.days.first().chanceOfSnow)
    }

    // upcomingHours

    @Test
    fun `upcoming hours start with the running slot and continue into the next day`() {
        val slots = parse().upcomingHours(LocalDateTime.of(2026, 10, 3, 17, 19))
        assertEquals(8, slots.size)
        assertEquals(LocalDateTime.of(2026, 10, 3, 18, 0), slots.first().time)
        assertEquals(20, slots.first().forecast.tempC)
        assertEquals(LocalDateTime.of(2026, 10, 4, 0, 0), slots[2].time)
        assertEquals(LocalDateTime.of(2026, 10, 4, 15, 0), slots.last().time)
    }

    @Test
    fun `upcoming hours include a slot that started less than 90 minutes ago`() {
        val slots = parse().upcomingHours(LocalDateTime.of(2026, 10, 3, 16, 0))
        assertEquals(LocalDateTime.of(2026, 10, 3, 15, 0), slots.first().time)
    }

    @Test
    fun `there are no upcoming hours when the forecast is outdated`() {
        assertTrue(parse().upcomingHours(LocalDateTime.of(2026, 11, 1, 0, 0)).isEmpty())
    }

    // weatherSymbol

    @Test
    fun `uses the wttr_in emoji`() {
        assertEquals("☀️", weatherSymbol(113))
        assertEquals("⛅️", weatherSymbol(116))
        assertEquals("🌦", weatherSymbol(176))
        assertEquals("🌩", weatherSymbol(389))
        assertEquals("✨", weatherSymbol(999))
    }

    @Test
    fun `haze, dust and smoke are fog, also where wttr_in has no emoji`() {
        for (code in 125..161 step 3) assertEquals("$code", "🌫", weatherSymbol(code))
    }

    // night

    @Test
    fun `a clear sky shows the moon at night`() {
        assertEquals("🌙", weatherSymbol(113, night = true))
        assertEquals("☁️", weatherSymbol(116, night = true))
        assertEquals("☁️", weatherSymbol(119, night = true))
        assertEquals("🌧", weatherSymbol(176, night = true))
        assertEquals("🌧", weatherSymbol(266, night = true))
        assertEquals("🌦", weatherSymbol(176))
        assertEquals("☀️", weatherSymbol(113))
    }

    @Test
    fun `the summary has the symbol of the night`() {
        val report = parse().let { it.copy(current = it.current.copy(code = 113)) }
        assertEquals("🌙 Cloudy +20°C", report.summary(fahrenheit = false, night = true))
        assertEquals("☀️ Cloudy +20°C", report.summary(fahrenheit = false, night = false))
        val evening = report.days.last().hours.last()
        assertEquals("⛅️", evening.symbol(night = false))
        assertEquals("☁️", evening.symbol(night = true))
        assertEquals("☁️ Partly Cloudy +62°F", evening.summary(fahrenheit = true, night = true))
    }

    @Test
    fun `the location survives the cache`() {
        assertEquals(LatLng(52.517, 13.4), parse().cached().current.location)
    }

    @Test
    fun `older caches without a location still load`() {
        val restored = parse().cached { report ->
            report.edit("current") { JsonObject(it.jsonObject - "latitude" - "longitude") }
        }
        assertNull(restored.current.location)
    }

    // the age of a report

    @Test
    fun `the age does not depend on the time zone the device is in`() {
        val json = withDeviceZone("Asia/Tokyo") { parse().toJson() }
        assertEquals("2026-10-03T15:20:00.000Z", json["fetchedAt"].string)
        for (zone in listOf("America/New_York", "Europe/Berlin", "UTC")) {
            withDeviceZone(zone) { assertEquals(zone, fetchedAt, WeatherReport.fromJson(json).fetchedAt) }
        }
    }

    @Test
    fun `the age of older versions is read as local time`() {
        val json = JsonObject(parse().toJson() + ("fetchedAt" to JsonPrimitive("2026-10-03T17:20:00.000")))
        withDeviceZone("Europe/Berlin") { assertEquals(fetchedAt, WeatherReport.fromJson(json).fetchedAt) }
        withDeviceZone("America/New_York") {
            assertEquals(fetchedAt + Duration.ofHours(6), WeatherReport.fromJson(json).fetchedAt)
        }
    }

    @Test
    fun `a report is not young when it comes from the future`() {
        val quarter = Duration.ofMinutes(15)
        fun isYoung(after: Duration) = parse().isYoungerThan(quarter, now = fetchedAt + after)
        assertTrue(isYoung(Duration.ZERO))
        assertTrue(isYoung(Duration.ofMinutes(14)))
        assertFalse(isYoung(quarter))
        assertFalse(isYoung(Duration.ofMinutes(-1)))
    }

    // odd answers

    private fun parseCurrent(vararg current: Pair<String, String>, lang: String? = null): CurrentWeather {
        val values = current.joinToString { (key, value) -> "\"$key\": $value" }
        val answer = StrictJson.parseToJsonElement("""{"current_condition": [{$values}]}""")
        return WeatherReport.fromWttr(answer, fetchedAt, lang).current
    }

    @Test
    fun `a missing temperature is an error, not zero degrees`() {
        for (broken in listOf("null", "\"\"", "\"n/a\"", "\"NaN\"", "\"5d\"", "\"1e999\"", "true", "[5]")) {
            for (key in listOf("temp_C", "temp_F")) {
                val values = mapOf("temp_C" to "\"10\"", "temp_F" to "\"50\"") + (key to broken)
                assertThrows("$key $broken", IllegalArgumentException::class.java) {
                    parseCurrent(*values.toList().toTypedArray())
                }
            }
        }
        assertThrows(IllegalArgumentException::class.java) { parseCurrent("temp_C" to "\"10\"") }
    }

    @Test
    fun `decimals are rounded`() {
        val current = parseCurrent("temp_C" to "\"18.5\"", "temp_F" to "65.3", "FeelsLikeC" to "\"-0.5\"")
        assertEquals(19, current.tempC)
        assertEquals(65, current.tempF)
        assertEquals("away from zero", -1, current.feelsLikeC)
        assertEquals("a missing one", 0, current.feelsLikeF)
    }

    @Test
    fun `an empty translation falls back to English`() {
        for (translation in listOf("[]", """[{"value": " "}]""", "null", """"Sonnig"""", "[{}]", """["x"]""")) {
            val current = parseCurrent(
                "temp_C" to "\"18\"", "temp_F" to "\"64\"", "lang_de" to translation,
                "weatherDesc" to """[{"value": "Cloudy "}]""", lang = "de",
            )
            assertEquals(translation, "Cloudy", current.description)
        }
    }

    @Test
    fun `knows the place wttr_in found`() {
        fun at(area: String) = parseAnswer(
            """{"current_condition": [{"temp_C": "7", "temp_F": "45"}], "nearest_area": [$area]}""",
        )
        fun named(area: String, region: String) =
            """{"areaName": [{"value": "$area"}], "region": [{"value": "$region"}]}"""

        val report = at(named("Steinrode", "Thuringen"))
        assertEquals("Steinrode, Thuringen", report.place)
        assertEquals("Steinrode, Thuringen", report.cached().place)
        assertEquals("Berlin", at(named("Berlin", " Berlin ")).place)
        assertEquals("Hessen", at(named(" ", "Hessen")).place)
        assertNull(at("""{"latitude": "52.5"}""").place)
        assertNull(at("null").place)
        assertFalse("is only stored if it is known", "place" in at("null").toJson())
    }

    @Test
    fun `a place that is not on earth is none`() {
        fun locationOf(area: String) = parseAnswer(
            """{"current_condition": [{"temp_C": "7", "temp_F": "45"}], "nearest_area": [$area]}""",
        ).current.location
        fun at(latitude: String, longitude: String) =
            locationOf("""{"latitude": "$latitude", "longitude": "$longitude"}""")

        assertEquals(LatLng(90.0, -180.0), at("90", "-180"))
        assertEquals(LatLng(-90.0, 180.0), at("-90", "180"))
        assertEquals(LatLng(52.5, 13.4), at(" 52.5 ", "13.4"))
        for ((latitude, longitude) in listOf(
            "91" to "13.4", "-90.1" to "13.4", "52.5" to "181", "52.5" to "-180.5", "NaN" to "13.4",
            "Infinity" to "13.4", "52.5" to "-Infinity", "52.5d" to "13.4", "" to "13.4",
        )) {
            assertNull("$latitude, $longitude", at(latitude, longitude))
        }
        for (area in listOf("\"not a map\"", "5", "[]", "null")) assertNull(area, locationOf(area))
    }
}
