package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.time.isNightAt
import de.ericz.worldclockv2.time.subsolarPoint
import de.ericz.worldclockv2.util.DartDateTime
import de.ericz.worldclockv2.util.double
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.jsonNumber
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartIsoString
import de.ericz.worldclockv2.util.toLocalIsoString
import de.ericz.worldclockv2.util.weatherSymbol
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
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
) {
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

    /** One-line summary like `☀️ Sunny +18°C`, also used by the home widget. */
    fun summary(fahrenheit: Boolean, now: Instant): String =
        summaryOf(current.symbolAt(now), current.description, current.temperature(fahrenheit), fahrenheit)

    fun toJson(): JsonObject = buildJsonObject {
        put("current", current.toJson())
        put("days", JsonArray(days.map(DailyForecast::toJson)))
        put("fetchedAt", fetchedAt.toLocalIsoString())
    }

    companion object {
        /**
         * Reads an answer of wttr.in; [lang] selects the translated
         * descriptions requested via `&lang=`. Throws an
         * [IllegalArgumentException] if the current weather is missing or a
         * part has another form.
         */
        fun fromWttr(json: JsonElement, fetchedAt: Instant, lang: String? = null): WeatherReport {
            val answer = json.jsonObject
            val current = requireNotNull(answer.list("current_condition")?.firstOrNull()) { "No current weather" }
            val area = answer.list("nearest_area")?.firstOrNull().orEmptyObject()
            val latitude = area["latitude"].text.toDoubleOrNull()
            val longitude = area["longitude"].text.toDoubleOrNull()
            val location = if (latitude == null || longitude == null) null else LatLng(latitude, longitude)
            return WeatherReport(
                current = CurrentWeather.fromWttr(current.jsonObject, lang, location),
                days = answer.list("weather").orEmpty().take(MAX_DAYS)
                    .map { DailyForecast.fromWttr(it.jsonObject, lang, location) },
                fetchedAt = fetchedAt,
            )
        }

        /**
         * Reads a report from the cache, also one of an older version. Throws
         * an [IllegalArgumentException] if a value is missing or of a wrong
         * type.
         */
        fun fromJson(json: JsonElement): WeatherReport {
            val report = json.jsonObject
            val current = CurrentWeather.fromJson(report.required("current").jsonObject)
            return WeatherReport(
                current = current,
                days = report.required("days").jsonArray.take(MAX_DAYS).map {
                    DailyForecast.fromJson(it.jsonObject, current.location)
                },
                fetchedAt = DartDateTime.parse(report.requiredText("fetchedAt")).toInstant(),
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
    /** Where wttr.in found the weather; tells whether it is night there. */
    val location: LatLng? = null,
) {
    /** Symbol at [time]; a clear sky shows the moon after sunset. */
    fun symbolAt(time: Instant): String =
        weatherSymbol(code, night = location != null && isNightAt(location, time))

    fun temperature(fahrenheit: Boolean): Int = if (fahrenheit) tempF else tempC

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
            tempC = json["temp_C"].number,
            tempF = json["temp_F"].number,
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
    /**
     * Local times as sent by wttr.in, e.g. `07:11 AM` or `No sunrise`; empty
     * if there is none.
     */
    val sunrise: String,
    val sunset: String,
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
        put("sunrise", sunrise)
        put("sunset", sunset)
        put("hours", JsonArray(hours.map(HourlyForecast::toJson)))
        put("uvIndex", uvIndex)
        put("moonPhase", moonPhase?.storedName)
        put("moonIllumination", moonIllumination)
    }

    companion object {
        fun fromWttr(json: JsonObject, lang: String?, location: LatLng?): DailyForecast {
            val astronomy = json.list("astronomy")?.firstOrNull().orEmptyObject()
            val date = DartDateTime.parse(json.requiredText("date")).dateTime.toLocalDate()
            val (sunrise, sunset) = sunTimes(astronomy["sunrise"], astronomy["sunset"])
            val isNight = nightOf(date, sunrise, sunset, location)
            return DailyForecast(
                date = date,
                minC = json["mintempC"].number,
                maxC = json["maxtempC"].number,
                minF = json["mintempF"].number,
                maxF = json["maxtempF"].number,
                sunrise = sunrise,
                sunset = sunset,
                hours = json.list("hourly").orEmpty().take(MAX_HOURS)
                    .map { HourlyForecast.fromWttr(it.jsonObject, lang, isNight) },
                uvIndex = json["uvIndex"].notNegative,
                moonPhase = MoonPhase.fromWttr(astronomy["moon_phase"].text),
                moonIllumination = astronomy["moon_illumination"].notNegative,
            )
        }

        fun fromJson(json: JsonObject, location: LatLng?): DailyForecast {
            val date = DartDateTime.parse(json.requiredText("date")).dateTime.toLocalDate()
            val (sunrise, sunset) = sunTimes(json["sunrise"], json["sunset"])
            val isNight = nightOf(date, sunrise, sunset, location)
            return DailyForecast(
                date = date,
                minC = json.requiredInt("minC"),
                maxC = json.requiredInt("maxC"),
                minF = json.requiredInt("minF"),
                maxF = json.requiredInt("maxF"),
                sunrise = sunrise,
                sunset = sunset,
                hours = json.required("hours").jsonArray.take(MAX_HOURS)
                    .map { HourlyForecast.fromJson(it.jsonObject, isNight) },
                uvIndex = json.optionalInt("uvIndex"),
                moonPhase = MoonPhase.entries.firstOrNull { it.storedName == json["moonPhase"].string },
                moonIllumination = json.optionalInt("moonIllumination"),
            )
        }

        /** Where the sun does not rise or set, wttr.in sends midnight for both. */
        private fun sunTimes(sunrise: JsonElement?, sunset: JsonElement?): Pair<String, String> =
            if ((sunrise ?: JsonNull) == (sunset ?: JsonNull)) "" to "" else sunrise.text to sunset.text

        /**
         * Tells by the minutes since midnight what is before sunrise and after
         * sunset of [date].
         *
         * The hours, sunrise and sunset are all wall-clock times of the city,
         * so they are compared as they are; wttr.in does not tell the UTC
         * offset.
         */
        private fun nightOf(
            date: LocalDate,
            sunrise: String,
            sunset: String,
            location: LatLng?,
        ): (minutes: Int) -> Boolean {
            val rise = minutesOfDay(sunrise)
            val set = minutesOfDay(sunset)
            // Near the midnight sun the sun sets shortly after midnight and rises
            // again soon after.
            if (rise != null && set != null && set < rise) return { minutes -> minutes in set..<rise }
            if (rise != null && set != null) return { minutes -> minutes < rise || minutes >= set }
            // The sun rises and stays up past midnight, e.g. when the midnight
            // sun begins.
            if (rise != null) return { minutes -> minutes < rise }
            // The sun, up since the day before, sets and rises after midnight.
            if (set != null) return { minutes -> minutes >= set }
            // Polar day or night: the sun stays above or below the horizon all
            // day. It is polar day when the sun is over the same half of the
            // world as the location. Without a location every hour stays day.
            if (location == null) return { false }
            val sun = subsolarPoint(date.atStartOfDay().toInstant(ZoneOffset.UTC))
            val isPolarNight = sun.latitude * location.latitude < 0
            return { isPolarNight }
        }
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
    /** By the sunrise and sunset of its day. */
    val isNight: Boolean = false,
) {
    val symbol: String get() = weatherSymbol(code, night = isNight)

    fun temperature(fahrenheit: Boolean): Int = if (fahrenheit) tempF else tempC

    /** Like [WeatherReport.summary]. */
    fun summary(fahrenheit: Boolean): String =
        summaryOf(symbol, description, temperature(fahrenheit), fahrenheit)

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
        fun fromWttr(json: JsonObject, lang: String?, isNight: (minutes: Int) -> Boolean): HourlyForecast {
            // wttr.in encodes the time as `0`, `300`, ..., `2100`.
            val hour = json["time"].number / 100
            return HourlyForecast(
                hour = hour,
                code = json["weatherCode"].number,
                description = json.description(lang),
                tempC = json["tempC"].number,
                tempF = json["tempF"].number,
                chanceOfRain = json["chanceofrain"].number,
                chanceOfSnow = json["chanceofsnow"].number,
                isNight = isNight(hour * 60),
            )
        }

        fun fromJson(json: JsonObject, isNight: (minutes: Int) -> Boolean): HourlyForecast {
            val hour = json.requiredInt("hour")
            return HourlyForecast(
                hour = hour,
                code = json.requiredInt("code"),
                description = json.requiredText("description"),
                tempC = json.requiredInt("tempC"),
                tempF = json.requiredInt("tempF"),
                chanceOfRain = json.requiredInt("chanceOfRain"),
                // Missing in the cache of older versions.
                chanceOfSnow = json.optionalInt("chanceOfSnow") ?: 0,
                isNight = isNight(hour * 60),
            )
        }
    }
}

/** The value as text of a limited length, whatever its type; empty for a missing one. */
private val JsonElement?.text: String
    get() = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.take(MAX_TEXT_LENGTH) ?: ""

private val JsonElement?.numberOrNull: Int? get() = text.trim().toIntOrNull()

private val JsonElement?.number: Int get() = numberOrNull ?: 0

/** `null` for a missing or negative value, e.g. a broken UV index. */
private val JsonElement?.notNegative: Int? get() = numberOrNull?.takeIf { it >= 0 }

/** A list, or `null` for a missing one. */
private fun JsonObject.list(key: String): JsonArray? = this[key].let { if (it.isAbsent) null else it!!.jsonArray }

private fun JsonElement?.orEmptyObject(): JsonObject =
    if (isAbsent) JsonObject(emptyMap()) else this!!.jsonObject

/** Prefers the translation (`lang_de`, ...) and falls back to English. */
private fun JsonObject.description(lang: String?): String {
    val values = lang?.let { list("lang_$it") } ?: list("weatherDesc")
    return values?.firstOrNull()?.jsonObject?.get("value").text.trim()
}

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

private val clockTime = Regex("([0-9]{1,2}):([0-9]{2}) ([AP]M)")

/** Minutes since midnight of a wttr.in time like `07:11 AM`, or `null`. */
private fun minutesOfDay(raw: String): Int? {
    val (hour, minute, half) = clockTime.matchEntire(raw.trim())?.destructured ?: return null
    return (hour.toInt() % 12 + if (half == "PM") 12 else 0) * 60 + minute.toInt()
}
