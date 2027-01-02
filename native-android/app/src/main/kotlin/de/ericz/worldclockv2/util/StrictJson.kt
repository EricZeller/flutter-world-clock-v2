package de.ericz.worldclockv2.util

import java.nio.charset.CharacterCodingException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

/**
 * Reads JSON as strictly as Dart's `jsonDecode`. kotlinx.serialization alone
 * also takes `[01]`, `[hello]` and line breaks within a string, so data that
 * is broken for the Flutter app would count as readable here.
 */
object StrictJson {
    private val words = setOf("true", "false", "null")
    private val number = Regex("-?(0|[1-9][0-9]*)([.][0-9]+)?([eE][+-]?[0-9]+)?")
    private const val SEPARATORS = " \t\n\r,:[]{}"

    /** Throws an [IllegalArgumentException] if [source] is no JSON. */
    fun parseToJsonElement(source: String): JsonElement {
        checkTokens(source)
        return Json.parseToJsonElement(source)
    }

    private fun checkTokens(source: String) {
        var at = 0
        while (at < source.length) {
            at = when (source[at]) {
                in SEPARATORS -> at + 1
                '"' -> endOfString(source, at)
                else -> endOfWord(source, at)
            }
        }
    }

    /** Leaves a wrong escape and a missing quotation mark to the parser. */
    private fun endOfString(source: String, start: Int): Int {
        var at = start + 1
        while (at < source.length) {
            when (source[at]) {
                '"' -> return at + 1
                '\\' -> at += 2
                in '\u0000'..'\u001f' -> throw SerializationException("Control character in a string at $at")
                else -> at++
            }
        }
        return at
    }

    private fun endOfWord(source: String, start: Int): Int {
        var end = start
        while (end < source.length && source[end] != '"' && source[end] !in SEPARATORS) end++
        val word = source.substring(start, end)
        if (word !in words && !number.matches(word)) {
            throw SerializationException("Unexpected \"$word\" at $start")
        }
        return end
    }
}

/** A number as Dart's `jsonEncode` writes it, `0.0001` instead of `1.0E-4`; `null` stays null. */
@OptIn(ExperimentalSerializationApi::class)
fun jsonNumber(value: Double?): JsonPrimitive {
    require(value == null || value.isFinite()) { "JSON has no $value" }
    return JsonUnquotedLiteral(value?.dartString())
}

@OptIn(ExperimentalSerializationApi::class)
private val indented = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

private val loneSurrogate = Regex("[\\uD800-\\uDFFF]")

/**
 * This JSON as Dart's `jsonEncode` writes it, or its `JsonEncoder.withIndent`
 * with two spaces if it is [pretty]. An emoji that was cut in half is escaped,
 * since UTF-8 has no bytes for it.
 */
fun JsonElement.toDartJson(pretty: Boolean = false): String {
    val json = if (pretty) indented.encodeToString(JsonElement.serializer(), this) else toString()
    return loneSurrogate.replace(json) { "\\u" + it.value.single().code.toString(16) }
}

/**
 * Reads UTF-8 like Dart's `utf8.decode`: a byte order mark at the start is
 * left out, and broken bytes throw an [IllegalArgumentException].
 */
fun ByteArray.decodeUtf8(): String = try {
    decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
} catch (e: CharacterCodingException) {
    throw IllegalArgumentException("Not UTF-8", e)
}
