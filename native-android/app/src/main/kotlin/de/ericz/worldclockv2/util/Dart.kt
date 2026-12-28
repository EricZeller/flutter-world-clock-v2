package de.ericz.worldclockv2.util

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.truncate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * The number as Dart writes it, so that files and preferences look the same
 * from both apps: `0.0001` instead of `1.0E-4`.
 */
fun Double.dartString(): String {
    if (isNaN() || isInfinite() || this == 0.0) return toString()
    val shortest = shortestDecimal()
    if (abs(this) in 1e-6..<1e21) {
        val plain = shortest.toPlainString()
        return if ('.' in plain) plain else "$plain.0"
    }
    val digits = shortest.unscaledValue().abs().toString()
    val exponent = digits.length - 1 - shortest.scale()
    return buildString {
        if (this@dartString < 0) append('-')
        append(digits[0])
        if (digits.length > 1) append('.').append(digits, 1, digits.length)
        append(if (exponent < 0) "e" else "e+").append(exponent)
    }
}

/**
 * The decimal with the fewest digits that is read as this number, preferably
 * the nearest one. `Double.toString` only finds it in newer versions of Java.
 */
private fun Double.shortestDecimal(): BigDecimal {
    val exact = BigDecimal(this)
    return (1..17).firstNotNullOf { digits ->
        listOf(RoundingMode.HALF_EVEN, RoundingMode.DOWN, RoundingMode.UP)
            .map { exact.round(MathContext(digits, it)) }
            .firstOrNull { it.toDouble() == this }
    }
}

/** Like Dart's `round`: half away from zero, also below it. */
fun Double.dartRound(): Long {
    val whole = truncate(this)
    return (if (abs(this - whole) < 0.5) whole else whole + sign).toLong()
}

/**
 * Reads JSON as strictly as Dart's `jsonDecode`. The parser of
 * kotlinx.serialization takes any text without quotes for a value, such as
 * `abc`, `01` or `NaN`, and any character in quotes for text.
 */
object StrictJson {
    private const val BETWEEN_VALUES = "[]{},: \t\r\n"

    /** Throws a [SerializationException] if [text] is no JSON. */
    fun parseToJsonElement(text: String): JsonElement {
        checkValues(text)
        return Json.parseToJsonElement(text)
    }

    private fun checkValues(text: String) {
        var at = 0
        while (at < text.length) {
            when (text[at]) {
                in BETWEEN_VALUES -> at++
                '"' -> at = endOfString(text, at)
                else -> {
                    val start = at
                    while (at < text.length && text[at] != '"' && text[at] !in BETWEEN_VALUES) at++
                    val value = text.substring(start, at)
                    if (value != "true" && value != "false" && value != "null" && !isNumber(value)) {
                        throw SerializationException("Unexpected value at $start: $value")
                    }
                }
            }
        }
    }

    private fun endOfString(text: String, start: Int): Int {
        var at = start + 1
        while (at < text.length && text[at] != '"') {
            if (text[at] < ' ') throw SerializationException("Control character at $at")
            at += if (text[at] == '\\') 2 else 1
        }
        return at + 1
    }

    private fun isNumber(text: String): Boolean {
        var at = if (text.startsWith('-')) 1 else 0
        fun next(characters: String) = at < text.length && text[at] in characters
        fun hasDigits(): Boolean {
            val start = at
            while (next("0123456789")) at++
            return at > start
        }
        if (next("0")) at++ else if (!hasDigits()) return false
        if (next(".")) {
            at++
            if (!hasDigits()) return false
        }
        if (next("eE")) {
            at++
            if (next("+-")) at++
            if (!hasDigits()) return false
        }
        return at == text.length
    }
}

/** A JSON string; `null` for anything else, also for an unquoted value. */
val JsonElement?.string: String?
    get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A JSON number without fraction, which Dart reads as an `int`. */
val JsonElement?.int: Long?
    get() = number?.takeIf { text -> text.none { it == '.' || it == 'e' || it == 'E' } }
        ?.toLongOrNull()

/** Any JSON number. */
val JsonElement?.double: Double?
    get() = int?.toDouble() ?: number?.toDoubleOrNull()

val JsonElement?.boolean: Boolean?
    get() = (this as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toBooleanStrictOrNull()

/** Whether the value is missing or `null`. */
val JsonElement?.isAbsent: Boolean
    get() = this == null || this is JsonNull

private val JsonElement?.number: String?
    get() = (this as? JsonPrimitive)
        ?.takeIf { !it.isString && it !is JsonNull && it.content.toBooleanStrictOrNull() == null }
        ?.content
