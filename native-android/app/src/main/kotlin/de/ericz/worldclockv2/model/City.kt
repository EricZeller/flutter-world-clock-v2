package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.double
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.jsonNumber
import de.ericz.worldclockv2.util.string
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Thrown for a stored or imported city that cannot be read. */
class InvalidCityException(message: String) : Exception(message)

/**
 * A bundled city or one the user created. A city read from the preferences is
 * a new instance, so cities are equal by what identifies them: name, country,
 * time zone and whether they are custom.
 */
class City(
    val name: String,
    val country: String,
    val timeZone: String,
    val flag: String,
    val utc: String,
    val weatherZone: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /**
     * Inhabitants of a bundled city (GeoNames), which decides how far the map
     * has to be zoomed in for its name; `null` for a custom city.
     */
    val population: Int? = null,
    /** Whether a bundled city is the capital of its country. */
    val isCapital: Boolean = false,
    val isCustom: Boolean = false,
    label: String? = null,
) {
    /**
     * The name the user gave a favorite, shown instead of [name].
     *
     * It never changes, but with a `val` Compose would take a city for one
     * that it has already drawn if they are only [equal][equals], and keep
     * showing the old name. It does so with lists of cities in any case, so a
     * composable that gets one has to be a `NonSkippableComposable`.
     */
    var label: String? = label
        private set

    /** Tells the city apart from all others, by what [equals] compares. */
    val id: String get() = listOf(name, country, timeZone, isCustom).joinToString("|")

    /** This city with another [label], or without one. A blank one would leave the city without a name. */
    fun withLabel(label: String?) = City(
        name, country, timeZone, flag, utc, weatherZone, latitude, longitude,
        population, isCapital, isCustom, label?.takeIf { it.isNotBlank() },
    )

    fun toJson(): JsonObject = buildJsonObject {
        put("name", JsonPrimitive(name))
        put("country", JsonPrimitive(country))
        put("timeZone", JsonPrimitive(timeZone))
        put("flag", JsonPrimitive(flag))
        put("utc", JsonPrimitive(utc))
        put("weatherZone", JsonPrimitive(weatherZone))
        put("latitude", jsonNumber(latitude))
        put("longitude", jsonNumber(longitude))
        if (population != null) put("population", JsonPrimitive(population))
        if (isCapital) put("capital", JsonPrimitive(true))
        put("isCustom", JsonPrimitive(isCustom))
        if (label != null) put("label", JsonPrimitive(label))
    }

    override fun equals(other: Any?): Boolean =
        this === other || other is City && other.name == name && other.country == country &&
            other.timeZone == timeZone && other.isCustom == isCustom

    override fun hashCode(): Int {
        var result = name.hashCode()
        result = 31 * result + country.hashCode()
        result = 31 * result + timeZone.hashCode()
        return 31 * result + isCustom.hashCode()
    }

    override fun toString(): String = "City($name, $country, $timeZone, custom=$isCustom, label=$label)"

    companion object {
        /** City shown when nothing has been selected yet. */
        val Berlin = City(
            name = "Berlin",
            country = "Germany",
            timeZone = "Europe/Berlin",
            flag = "de.webp",
            utc = "+02:00",
            weatherZone = "Berlin",
        )

        /** Throws [InvalidCityException] for a missing text or a value of a wrong type. */
        fun fromJson(json: JsonElement): City {
            val city = json as? JsonObject ?: throw InvalidCityException("no object")
            fun text(key: String): String =
                city[key].string ?: throw InvalidCityException("no text in $key")
            fun number(key: String): Double? = city[key].let { value ->
                if (value.isAbsent) null
                else value.double ?: throw InvalidCityException("no number in $key")
            }
            return City(
                name = text("name"),
                country = text("country"),
                timeZone = text("timeZone"),
                flag = migrateFlag(text("flag")),
                utc = text("utc"),
                weatherZone = text("weatherZone"),
                latitude = number("latitude"),
                longitude = number("longitude"),
                population = number("population")?.toInt(),
                isCapital = city["capital"].boolean == true,
                isCustom = city["isCustom"].boolean == true,
                // A blank name would leave the city without one.
                label = city["label"].let { value ->
                    if (value.isAbsent) null
                    else value.string ?: throw InvalidCityException("no text in label")
                }?.takeIf { it.isNotBlank() },
            )
        }

        /**
         * Maps a stored flag file name to the bundled flag. Flags used to be
         * `<code>.png` and are now WebP files; cities saved by older versions
         * still name the PNG file.
         */
        fun migrateFlag(flag: String): String =
            if (flag.endsWith(".png")) flag.removeSuffix(".png") + ".webp" else flag
    }
}
