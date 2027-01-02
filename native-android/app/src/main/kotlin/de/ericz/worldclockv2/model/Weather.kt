package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.time.isWithin
import de.ericz.worldclockv2.util.DartDateTime
import de.ericz.worldclockv2.util.dartRound
import de.ericz.worldclockv2.util.double
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.jsonNumber
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartIsoString
import de.ericz.worldclockv2.util.toUtcIsoString
import de.ericz.worldclockv2.util.weatherSymbol
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * A server of the user's choice can send anything, but a widget cannot take a
 * text of any length. Those of wttr.in are far shorter.
 */
private const val MAX_TEXT_LENGTH = 300

/** wttr.in sends three days of eight hours each. */
private const val MAX_DAYS = 7
private const val MAX_HOURS = 24

/** Formats a temperature like wttr.in does, e.g. `+18°C` or `-3°F`. */
fun formatTemperature(value: Int, fahrenheit: Boolean): String =
    "${if (value > 0) "+" else ""}$value°${if (fahrenheit) "F" else "C"}"

private fun summaryOf(symbol: String, description: String, temperature: Int, fahrenheit: Boolean): String =
    "$symbol $description ${formatTemperature(temperature, fahrenheit)}"

/** A part of the forecast and when it begins on the clocks of the city. */
data class HourlySlot(val time: LocalDateTime, val forecast: HourlyForecast)

/**
 * Current weather and a short forecast for one location, parsed from the
 * wttr.in JSON format (`?format=j1`).
 */
data class WeatherReport(
    val current: CurrentWeather,
    val days: List<DailyForecast>,
    val fetchedAt: Instant,
    /**
     * The place wttr.in found, such as `Steinrode, Thuringen`; `null` if it or
     * an older cache did not tell.
     */
    val place: String? = null,
) {
    /**
     * Whether the report is younger than [age] at [now]. One from the future
     * is not: the clock was set back since.
     */
    fun isYoungerThan(age: Duration, now: Instant): Boolean = isWithin(age, since = fetchedAt, now = now)

    /**
     * The days from the one of [cityNow], the time on the clocks of the city,
     * on. The first day of [days] may be over: after midnight, or while
     * offline.
     */
    fun upcomingDays(cityNow: LocalDateTime): List<DailyForecast> =
        days.filter { it.date >= cityNow.toLocalDate() }

    /** The forecast for the day of [cityNow], if there is one. */
    fun dayOf(cityNow: LocalDateTime): DailyForecast? = days.firstOrNull { it.date == cityNow.toLocalDate() }

    /**
     * The next [count] three-hourly slots after [cityNow], the time on the
     * clocks of the city, starting with the running slot.
     */
    fun upcomingHours(cityNow: LocalDateTime, count: Int = 8): List<HourlySlot> {
        val earliest = cityNow.minusMinutes(90)
        return days
            .flatMap { day ->
                day.hours.map { HourlySlot(day.date.atStartOfDay().plusHours(it.hour.toLong()), it) }
            }
            .filter { it.time > earliest }
            .take(count)
    }

    /** One-line summary like `☀️ Sunny +18°C`, at [night] with the moon. */
    fun summary(fahrenheit: Boolean, night: Boolean): String = current.summary(fahrenheit, night)

    fun toJson(): JsonObject = buildJsonObject {
        put("current", current.toJson())
        put("days", JsonArray(days.map(DailyForecast::toJson)))
        put("fetchedAt", fetchedAt.toUtcIsoString())
        if (place != null) put("place", place)
    }

    companion object {
        /**
         * Reads an answer of wttr.in; [lang] selects the translated
         * descriptions requested via `&lang=`. Throws an
         * [IllegalArgumentException] if the current temperature is missing or
         * a part has another form.
         */
        fun fromWttr(json: JsonElement, fetchedAt: Instant, lang: String? = null): WeatherReport {
            val answer = json.jsonObject
            val current = requireNotNull(answer.list("current_condition")?.firstOrNull()) { "No current weather" }
            val area = answer.list("nearest_area")?.firstOrNull() as? JsonObject ?: JsonObject(emptyMap())
            val latitude = area["latitude"].degrees(max = 90.0)
            val longitude = area["longitude"].degrees(max = 180.0)
            val location = if (latitude == null || longitude == null) null else LatLng(latitude, longitude)
            return WeatherReport(
                current = CurrentWeather.fromWttr(current.jsonObject, lang, location),
                days = answer.list("weather").orEmpty().take(MAX_DAYS)
                    .map { DailyForecast.fromWttr(it.jsonObject, lang) },
                fetchedAt = fetchedAt,
                place = placeOf(area),
            )
        }

        private fun placeOf(area: JsonObject): String? = listOf("areaName", "region")
            .mapNotNull { area.firstValue(it).string?.trim()?.ifEmpty { null } }
            .distinct()
            .joinToString(", ")
            .take(MAX_TEXT_LENGTH)
            .ifEmpty { null }

        /**
         * Reads a report from the cache, also one of an older version. Throws
         * an [IllegalArgumentException] if a value is missing or of a wrong
         * type.
         */
        fun fromJson(json: JsonElement): WeatherReport {
            val report = json.jsonObject
            return WeatherReport(
                current = CurrentWeather.fromJson(report.required("current").jsonObject),
                days = report.required("days").jsonArray.take(MAX_DAYS).map { DailyForecast.fromJson(it.jsonObject) },
                // Older versions stored the time of the device without its offset.
                fetchedAt = DartDateTime.parse(report.requiredText("fetchedAt")).toInstant(),
                place = if (report["place"].isAbsent) null else report.requiredText("place"),
            )
        }
    }
}

data class CurrentWeather(
    val code: Int,
    val description: String,
    val tempC: Int,
    val tempF: Int,
    val feelsLikeC: Int,
    val feelsLikeF: Int,
    val humidity: Int,
    val windKmph: Int,
    val windMph: Int,
    /** `null` when wttr.in or an older cache did not send it. */
    val uvIndex: Int? = null,
    /** Where wttr.in found the weather. */
    val location: LatLng? = null,
) {
    /** At [night] a clear sky shows the moon. */
    fun symbol(night: Boolean): String = weatherSymbol(code, night)

    fun temperature(fahrenheit: Boolean): Int = if (fahrenheit) tempF else tempC

    /** See [WeatherReport.summary]. */
    fun summary(fahrenheit: Boolean, night: Boolean): String =
        summaryOf(symbol(night), description, temperature(fahrenheit), fahrenheit)

    fun feelsLike(fahrenheit: Boolean): Int = if (fahrenheit) feelsLikeF else feelsLikeC

    fun toJson(): JsonObject = buildJsonObject {
        put("code", code)
        put("description", description)
        put("tempC", tempC)
        put("tempF", tempF)
        put("feelsLikeC", feelsLikeC)
        put("feelsLikeF", feelsLikeF)
        put("humidity", humidity)
        put("windKmph", windKmph)
        put("windMph", windMph)
        put("uvIndex", uvIndex)
        put("latitude", jsonNumber(location?.latitude))
        put("longitude", jsonNumber(location?.longitude))
    }

    companion object {
        fun fromWttr(json: JsonObject, lang: String?, location: LatLng?) = CurrentWeather(
            code = json["weatherCode"].number,
            description = json.description(lang),
            tempC = json.requiredNumber("temp_C"),
            tempF = json.requiredNumber("temp_F"),
            feelsLikeC = json["FeelsLikeC"].number,
            feelsLikeF = json["FeelsLikeF"].number,
            humidity = json["humidity"].number,
            windKmph = json["windspeedKmph"].number,
            windMph = json["windspeedMiles"].number,
            uvIndex = json["uvIndex"].notNegative,
            location = location,
        )

        fun fromJson(json: JsonObject) = CurrentWeather(
            code = json.requiredInt("code"),
            description = json.requiredText("description"),
            tempC = json.requiredInt("tempC"),
            tempF = json.requiredInt("tempF"),
            feelsLikeC = json.requiredInt("feelsLikeC"),
            feelsLikeF = json.requiredInt("feelsLikeF"),
            humidity = json.requiredInt("humidity"),
            windKmph = json.requiredInt("windKmph"),
            windMph = json.requiredInt("windMph"),
            uvIndex = json.optionalInt("uvIndex"),
            location = if (json["latitude"].isAbsent || json["longitude"].isAbsent) null
            else LatLng(json.requiredDouble("latitude"), json.requiredDouble("longitude")),
        )
    }
}

data class DailyForecast(
    /** Local date of the city. */
    val date: LocalDate,
    val minC: Int,
    val maxC: Int,
    val minF: Int,
    val maxF: Int,
    val hours: List<HourlyForecast>,
    /**
     * The day's highest UV index. Like the moon, `null` when wttr.in or an
     * older cache did not send it.
     */
    val uvIndex: Int? = null,
    val moonPhase: MoonPhase? = null,
    /** Lit part of the moon in percent. */
    val moonIllumination: Int? = null,
) {
    fun min(fahrenheit: Boolean): Int = if (fahrenheit) minF else minC

    fun max(fahrenheit: Boolean): Int = if (fahrenheit) maxF else maxC

    /** The midday forecast represents the day; falls back to the first slot. */
    val representative: HourlyForecast?
        get() = hours.firstOrNull { it.hour == 12 } ?: hours.firstOrNull()

    val chanceOfRain: Int get() = highest(HourlyForecast::chanceOfRain)

    val chanceOfSnow: Int get() = highest(HourlyForecast::chanceOfSnow)

    private fun highest(chance: (HourlyForecast) -> Int): Int = maxOf(0, hours.maxOfOrNull(chance) ?: 0)

    fun toJson(): JsonObject = buildJsonObject {
        put("date", date.atStartOfDay().toDartIsoString())
        put("minC", minC)
        put("maxC", maxC)
        put("minF", minF)
        put("maxF", maxF)
        put("hours", JsonArray(hours.map(HourlyForecast::toJson)))
        put("uvIndex", uvIndex)
        put("moonPhase", moonPhase?.storedName)
        put("moonIllumination", moonIllumination)
    }

    companion object {
        fun fromWttr(json: JsonObject, lang: String?): DailyForecast {
            val astronomy = json.list("astronomy")?.firstOrNull().orEmptyObject()
            return DailyForecast(
                date = DartDateTime.parse(json.requiredText("date")).dateTime.toLocalDate(),
                minC = json["mintempC"].number,
                maxC = json["maxtempC"].number,
                minF = json["mintempF"].number,
                maxF = json["maxtempF"].number,
                hours = json.list("hourly").orEmpty().take(MAX_HOURS)
                    .map { HourlyForecast.fromWttr(it.jsonObject, lang) },
                uvIndex = json["uvIndex"].notNegative,
                moonPhase = MoonPhase.fromWttr(astronomy["moon_phase"].text),
                moonIllumination = astronomy["moon_illumination"].notNegative,
            )
        }

        fun fromJson(json: JsonObject) = DailyForecast(
            date = DartDateTime.parse(json.requiredText("date")).dateTime.toLocalDate(),
            minC = json.requiredInt("minC"),
            maxC = json.requiredInt("maxC"),
            minF = json.requiredInt("minF"),
            maxF = json.requiredInt("maxF"),
            hours = json.required("hours").jsonArray.take(MAX_HOURS).map { HourlyForecast.fromJson(it.jsonObject) },
            uvIndex = json.optionalInt("uvIndex"),
            moonPhase = MoonPhase.entries.firstOrNull { it.storedName == json["moonPhase"].string },
            moonIllumination = json.optionalInt("moonIllumination"),
        )
    }
}

enum class MoonPhase(
    /** Stored in the weather cache. */
    val storedName: String,
    /** The English name wttr.in sends as `moon_phase`. */
    val wttrName: String,
    val symbol: String,
) {
    NewMoon("newMoon", "New Moon", "🌑"),
    WaxingCrescent("waxingCrescent", "Waxing Crescent", "🌒"),
    FirstQuarter("firstQuarter", "First Quarter", "🌓"),
    WaxingGibbous("waxingGibbous", "Waxing Gibbous", "🌔"),
    FullMoon("fullMoon", "Full Moon", "🌕"),
    WaningGibbous("waningGibbous", "Waning Gibbous", "🌖"),
    LastQuarter("lastQuarter", "Last Quarter", "🌗"),
    WaningCrescent("waningCrescent", "Waning Crescent", "🌘"),
    ;

    companion object {
        /** Ignores the case; `null` for a missing or unknown name. */
        fun fromWttr(name: String): MoonPhase? {
            val normalized = name.trim().lowercase()
            return entries.firstOrNull { it.wttrName.lowercase() == normalized }
        }
    }
}

/** Risk levels of the WHO UV index scale. */
enum class UvRisk {
    Low,
    Moderate,
    High,
    VeryHigh,
    Extreme,
    ;

    companion object {
        fun of(uvIndex: Int): UvRisk = when {
            uvIndex <= 2 -> Low
            uvIndex <= 5 -> Moderate
            uvIndex <= 7 -> High
            uvIndex <= 10 -> VeryHigh
            else -> Extreme
        }
    }
}

data class HourlyForecast(
    /** Hour of the day (0-23) in the city's local time. */
    val hour: Int,
    val code: Int,
    val description: String,
    val tempC: Int,
    val tempF: Int,
    val chanceOfRain: Int,
    val chanceOfSnow: Int = 0,
) {
    fun symbol(night: Boolean): String = weatherSymbol(code, night)

    fun temperature(fahrenheit: Boolean): Int = if (fahrenheit) tempF else tempC

    /** Like [WeatherReport.summary]. */
    fun summary(fahrenheit: Boolean, night: Boolean): String =
        summaryOf(symbol(night), description, temperature(fahrenheit), fahrenheit)

    fun toJson(): JsonObject = buildJsonObject {
        put("hour", hour)
        put("code", code)
        put("description", description)
        put("tempC", tempC)
        put("tempF", tempF)
        put("chanceOfRain", chanceOfRain)
        put("chanceOfSnow", chanceOfSnow)
    }

    companion object {
        fun fromWttr(json: JsonObject, lang: String?) = HourlyForecast(
            // wttr.in encodes the time as `0`, `300`, ..., `2100`.
            hour = json["time"].number / 100,
            code = json["weatherCode"].number,
            description = json.description(lang),
            tempC = json["tempC"].number,
            tempF = json["tempF"].number,
            chanceOfRain = json["chanceofrain"].number,
            chanceOfSnow = json["chanceofsnow"].number,
        )

        fun fromJson(json: JsonObject) = HourlyForecast(
            hour = json.requiredInt("hour"),
            code = json.requiredInt("code"),
            description = json.requiredText("description"),
            tempC = json.requiredInt("tempC"),
            tempF = json.requiredInt("tempF"),
            chanceOfRain = json.requiredInt("chanceOfRain"),
            // Missing in the cache of older versions.
            chanceOfSnow = json.optionalInt("chanceOfSnow") ?: 0,
        )
    }
}

/** The value as text of a limited length, whatever its type; empty for a missing one. */
private val JsonElement?.text: String
    get() = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.take(MAX_TEXT_LENGTH) ?: ""

/** What Dart reads as a number; Kotlin would also take `5d` and `NaN`. */
private val decimal = Regex("[+-]?([0-9]+([.][0-9]*)?|[.][0-9]+)([eE][+-]?[0-9]+)?")

/** One of the coordinates of a place on earth; `null` for anything else. */
private fun JsonElement?.degrees(max: Double): Double? =
    text.trim().takeIf(decimal::matches)?.toDouble()?.takeIf { it in -max..max }

private val JsonElement?.numberOrNull: Int?
    get() = text.trim().takeIf(decimal::matches)?.toDouble()
        ?.takeIf { it in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble() }
        ?.dartRound()?.toInt()

private val JsonElement?.number: Int get() = numberOrNull ?: 0

/** A missing temperature must not be shown as zero degrees. */
private fun JsonObject.requiredNumber(key: String): Int =
    requireNotNull(this[key].numberOrNull) { "No $key in the answer of the server" }

/** `null` for a missing or negative value, e.g. a broken UV index. */
private val JsonElement?.notNegative: Int? get() = text.trim().toIntOrNull()?.takeIf { it >= 0 }

/** A list, or `null` for a missing one. */
private fun JsonObject.list(key: String): JsonArray? = this[key].let { if (it.isAbsent) null else it!!.jsonArray }

private fun JsonElement?.orEmptyObject(): JsonObject =
    if (isAbsent) JsonObject(emptyMap()) else this!!.jsonObject

/** wttr.in wraps its texts: `[{"value": "Sunny"}]`. `null` for anything else. */
private fun JsonObject.firstValue(key: String): JsonElement? =
    ((this[key] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("value")

/** Prefers the translation (`lang_de`, ...) and falls back to English. */
private fun JsonObject.description(lang: String?): String =
    listOfNotNull(lang?.let { "lang_$it" }, "weatherDesc")
        .map { firstValue(it).text.trim() }
        .firstOrNull { it.isNotEmpty() }.orEmpty()

private fun JsonObject.required(key: String): JsonElement = requireNotNull(this[key]) { "$key is missing" }

private fun JsonObject.requiredText(key: String): String =
    requireNotNull(this[key].string) { "$key is no text" }.take(MAX_TEXT_LENGTH)

private fun JsonObject.requiredInt(key: String): Int =
    requireNotNull(optionalInt(key)) { "$key is missing" }

private fun JsonObject.optionalInt(key: String): Int? = this[key].let { value ->
    if (value.isAbsent) null else requireNotNull(value.int) { "$key is no integer" }.toInt()
}

private fun JsonObject.requiredDouble(key: String): Double =
    requireNotNull(this[key].double) { "$key is no number" }
