package de.ericz.worldclockv2.util

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.truncate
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
            .firstOrNull { it.toString().toDouble() == this }
    }
}

/** Like Dart's `round`: half away from zero, also below it. */
fun Double.dartRound(): Long {
    val whole = truncate(this)
    return (if (abs(this - whole) < 0.5) whole else whole + sign).toLong()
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
