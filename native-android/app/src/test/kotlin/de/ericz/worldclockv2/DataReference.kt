package de.ericz.worldclockv2

import java.time.ZoneId
import java.util.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Text of a file in the test resources. */
fun resourceText(path: String): String =
    checkNotNull(DataReference::class.java.getResourceAsStream(path)) { "$path is missing" }
        .use { it.readBytes().decodeToString() }

/**
 * Values that the Dart code of the Flutter app produced, written by
 * `tools/reference/data_reference_test.dart`.
 */
object DataReference {
    fun load(name: String): JsonObject = Json.parseToJsonElement(resourceText("/reference/$name.json")).jsonObject
}

/** Runs [block] as on a device in [zone]. */
fun <T> withDeviceZone(zone: String, block: () -> T): T {
    val before = TimeZone.getDefault()
    TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of(zone)))
    try {
        return block()
    } finally {
        TimeZone.setDefault(before)
    }
}
