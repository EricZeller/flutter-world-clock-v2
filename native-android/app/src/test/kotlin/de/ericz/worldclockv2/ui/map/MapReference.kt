package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.TimeZones
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * What the Dart code of the map calculates, written by
 * `tools/reference/map_reference_test.dart`.
 */
fun mapReference(name: String): JsonObject =
    Json.parseToJsonElement(File("src/test/resources/reference/$name.json").readText()) as JsonObject

fun JsonElement.doubles(): List<Double> = jsonArray.map { it.jsonPrimitive.double }

val JsonElement.objects: List<JsonObject> get() = jsonArray.map { it as JsonObject }

/** The 32-bit FNV-1a hash of numbers of 32 bits each. */
fun hash(values: Iterable<Int>): Long {
    var hash = 0x811c9dc5.toInt()
    for (value in values) {
        for (shift in 0 until 32 step 8) hash = (hash xor (value shr shift and 0xff)) * 0x01000193
    }
    return hash.toLong() and 0xffffffffL
}

val landMask = LandMask(File("src/main/assets/${LandMask.ASSET}").readBytes())

val timeZones = TimeZones(File("../../assets/${TimeZones.ASSET}").readBytes())

val bundledCities: List<City> =
    Json.parseToJsonElement(File("../../assets/data/cities.json").readText()).jsonArray.map(City::fromJson)

fun bundledCity(name: String): City = bundledCities.first { it.name == name }

fun city(
    name: String,
    timeZone: String,
    latitude: Double? = null,
    longitude: Double? = null,
    population: Int? = null,
    isCapital: Boolean = false,
    isCustom: Boolean = false,
) = City(
    name = name,
    country = "",
    timeZone = timeZone,
    flag = "",
    utc = "",
    weatherZone = name,
    latitude = latitude,
    longitude = longitude,
    population = population,
    isCapital = isCapital,
    isCustom = isCustom,
)

val tokyo = city("Tokyo", "Asia/Tokyo")
