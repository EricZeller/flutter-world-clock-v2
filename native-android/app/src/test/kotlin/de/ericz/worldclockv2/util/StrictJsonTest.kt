package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.testing.DataReference
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictJsonTest {
    private val formats = DataReference.load("data_formats")

    @Test
    fun `reads the same JSON as Dart and rejects the same mistakes`() {
        val samples = formats.getValue("json").jsonArray.map { it.jsonObject }
        assertTrue(samples.size > 500)
        for (sample in samples) {
            val source = sample["source"].string!!
            val value = try {
                StrictJson.parseToJsonElement(source).asDartReadsIt().toDartJson()
            } catch (_: IllegalArgumentException) {
                null
            }
            assertEquals(source, sample["value"].string, value)
        }
    }

    // Dart has no limit; no file or answer the app reads comes near this one.
    @Test
    fun `rejects JSON that is nested too deeply instead of crashing`() {
        val nested = StrictJson.parseToJsonElement("[".repeat(300) + "]".repeat(300))
        assertEquals("[".repeat(300) + "]".repeat(300), nested.toString())
        assertThrows(IllegalArgumentException::class.java) {
            StrictJson.parseToJsonElement("[".repeat(100_000) + "]".repeat(100_000))
        }
    }

    @Test
    fun `writes doubles like Dart`() {
        for (text in formats.getValue("doubles").jsonArray.map { it.string!! }) {
            assertEquals(text, text.toDouble().dartString())
            assertEquals(text, jsonNumber(text.toDouble()).toString())
        }
    }

    @Test
    fun `has no number for infinity`() {
        assertEquals("null", jsonNumber(null).toString())
        assertThrows(IllegalArgumentException::class.java) { jsonNumber(Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { jsonNumber(Double.POSITIVE_INFINITY) }
    }

    @Test
    fun `escapes texts like Dart`() {
        val json = buildJsonObject { put("a", "\u0000\b\t\n\u000B\u000C\r\u001f\"\\/ä\u007f\u2028😀\ud83d") }
        // jsonEncode of the same text in Dart.
        assertEquals(
            "{\"a\":\"\\u0000\\b\\t\\n\\u000b\\f\\r\\u001f\\\"\\\\/ä\u007f\u2028😀\\ud83d\"}",
            json.toDartJson(),
        )
        assertEquals("\udc35\ud83d", StrictJson.parseToJsonElement(JsonPrimitive("\udc35\ud83d").toDartJson()).string)
    }

    @Test
    fun `decodes UTF-8 like Dart`() {
        for (sample in formats.getValue("utf8").jsonArray.map { it.jsonObject }) {
            val bytes = sample.getValue("bytes").jsonArray.map { it.int!!.toByte() }.toByteArray()
            val text = try {
                bytes.decodeUtf8()
            } catch (_: IllegalArgumentException) {
                null
            }
            assertEquals("${sample["bytes"]}", sample["text"].string, text)
        }
    }

    /** With the numbers as the types Dart reads them as: `1E5` is a double, `-0` an integer. */
    private fun JsonElement.asDartReadsIt(): JsonElement = when (this) {
        is JsonObject -> JsonObject(mapValues { it.value.asDartReadsIt() })
        is JsonArray -> JsonArray(map { it.asDartReadsIt() })
        is JsonPrimitive -> int?.let(::JsonPrimitive) ?: double?.let(::jsonNumber) ?: this
    }
}
