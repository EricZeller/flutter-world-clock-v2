package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.doubleOfBits
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.testing.texts
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class DartTest {
    private val reference = LogicReference.load("logic_dart")

    @Test
    fun `JSON is read as strictly as by jsonDecode`() {
        val wrong = reference.list("json").mapNotNull { entry ->
            val source = entry.jsonArray[0].jsonPrimitive.content
            val expected = entry.jsonArray[1].takeUnless { it is JsonNull }?.texts
            val actual = read(source)
            if (actual == expected) null else "$source: $actual instead of $expected"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    /** The type and the value as the generator writes them, `null` for an error. */
    private fun read(source: String): List<String>? {
        val value = try {
            StrictJson.parseToJsonElement(source)
        } catch (_: IllegalArgumentException) {
            return null
        }
        return describe(value)
    }

    private fun describe(value: JsonElement): List<String> = when {
        value.isAbsent -> listOf("Null", "null")
        value.string != null -> listOf("String", "${value.string}")
        value.boolean != null -> listOf("bool", "${value.boolean}")
        value.int != null -> listOf("int", "${value.int}")
        value.double != null -> listOf("double", bits(value.double!!))
        else -> listOf("other", "$value")
    }

    private fun bits(value: Double) =
        java.lang.Long.toUnsignedString(value.toRawBits(), 16).padStart(16, '0')

    @Test
    fun `a whole number is a double as well`() {
        assertEquals(4.0, StrictJson.parseToJsonElement("4").double!!, 0.0)
        // Dart reads -0 as the int 0, which has no sign.
        assertEquals("0.0", StrictJson.parseToJsonElement("-0").double!!.dartString())
        assertEquals("-0.0", StrictJson.parseToJsonElement("-0.0").double!!.dartString())
    }

    @Test
    fun `quoted and missing values are no numbers`() {
        val json = StrictJson.parseToJsonElement("""{"number": 4, "text": "4", "null": null}""").jsonObject
        val values = listOf("number", "text", "null", "gone").map { json[it] }
        assertEquals(listOf(4L, null, null, null), values.map { it.int })
        assertEquals(listOf(4.0, null, null, null), values.map { it.double })
        assertEquals(listOf(null, "4", null, null), values.map { it.string })
        assertEquals(listOf(false, false, true, true), values.map { it.isAbsent })
    }

    @Test
    fun `numbers are rounded half away from zero`() {
        val wrong = reference.list("round").mapNotNull { entry ->
            val (bits, expected) = entry.texts
            val value = doubleOfBits(bits)
            if ("${value.dartRound()}" == expected) null
            else "$value: ${value.dartRound()} instead of $expected"
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun `numbers are written like in Dart`() {
        val wrong = reference.list("text").mapNotNull { entry ->
            val (bits, expected) = entry.texts
            val value = doubleOfBits(bits)
            if (value.dartString() == expected) null else "${value.dartString()} instead of $expected"
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
