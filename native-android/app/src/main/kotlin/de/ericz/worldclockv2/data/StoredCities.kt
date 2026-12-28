package de.ericz.worldclockv2.data

import android.util.Log
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.InvalidCityException
import de.ericz.worldclockv2.util.StrictJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

private const val TAG = "StoredCities"

/**
 * The cities of a stored list. One that cannot be read is left out, so it does
 * not take the others with it.
 */
fun readCities(stored: String?): List<City> =
    (readStoredJson(stored) as? JsonArray).orEmpty().mapNotNull(::readCity)

/** `null` if [json] cannot be read as a city. */
fun readCity(json: JsonElement): City? = try {
    City.fromJson(json)
} catch (e: InvalidCityException) {
    Log.w(TAG, "Unreadable city", e)
    null
}

/** `null` if nothing is stored or it is broken. */
fun readStoredJson(stored: String?): JsonElement? = try {
    stored?.let(StrictJson::parseToJsonElement)
} catch (e: IllegalArgumentException) {
    Log.w(TAG, "Unreadable preference", e)
    null
}
