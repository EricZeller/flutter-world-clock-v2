package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.util.StrictJson
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A time zone of a country from the tz database's zone.tab, bundled as
 * `data/country_zones.json`.
 */
class CountryZone(
    /** The IANA id, such as `America/Vancouver`. */
    val timeZone: String,
    /** Coordinates of the zone's principal location, such as Vancouver. */
    val latitude: Double,
    val longitude: Double,
    /**
     * Where in the country the zone applies, such as `MST - BC (most areas)`;
     * empty for a country with a single zone.
     */
    val comment: String = "",
    /**
     * The zones of the country that have shown the same time as this one for
     * decades and are offered as this one, by IANA id with their comment, such
     * as `Europe/Busingen` for `Europe/Berlin`. A custom city saved with one
     * of them still shows the right time.
     */
    val sameTime: Map<String, String> = emptyMap(),
) {
    companion object {
        /** The ISO code that keys a country's zones: `de` for the flag `de.webp`. */
        fun countryCode(flag: String): String = flag.substringBefore('.').lowercase()

        /**
         * Parses the asset: ISO code to `[zone, latitude, longitude]` lists,
         * with the comment appended if there is one, followed by the
         * [sameTime] zones if there are any.
         */
        fun parseAll(source: String): Map<String, List<CountryZone>> =
            StrictJson.parseToJsonElement(source).jsonObject.mapValues { (_, zones) ->
                zones.jsonArray.map { entry ->
                    val zone = entry.jsonArray
                    CountryZone(
                        timeZone = zone[0].jsonPrimitive.content,
                        latitude = zone[1].jsonPrimitive.double,
                        longitude = zone[2].jsonPrimitive.double,
                        comment = zone.getOrNull(3)?.jsonPrimitive?.content ?: "",
                        sameTime = zone.getOrNull(4)?.jsonObject
                            ?.mapValues { it.value.jsonPrimitive.content } ?: emptyMap(),
                    )
                }
            }
    }
}
