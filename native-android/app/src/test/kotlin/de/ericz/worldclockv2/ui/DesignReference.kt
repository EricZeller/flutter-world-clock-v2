package de.ericz.worldclockv2.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What the Flutter app shows, written by
 * `native-android/tools/reference/<name>_reference_test.dart`.
 */
fun designReference(name: String): JsonObject {
    val file = checkNotNull(object {}.javaClass.getResource("/reference/$name.json")) { "No reference $name" }
    return Json.parseToJsonElement(file.readText()).jsonObject
}

val JsonElement.number: Float get() = jsonPrimitive.float
val JsonElement.text: String get() = jsonPrimitive.content
