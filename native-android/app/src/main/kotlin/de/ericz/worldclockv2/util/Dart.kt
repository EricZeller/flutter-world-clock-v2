package de.ericz.worldclockv2.util

import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.floor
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
    val magnitude = abs(this)
    if (magnitude in 1e-6..<1e21) {
        val plain = BigDecimal(toString()).toPlainString()
        return if ('.' in plain) plain else "$plain.0"
    }
    val (mantissa, exponent) = toString().split('E')
    val sign = if (exponent.startsWith("-")) "" else "+"
    return "${mantissa.removeSuffix(".0")}e$sign$exponent"
}

/** Like Dart's `round`: half away from zero, also below it. */
fun Double.dartRound(): Long =
    if (this < 0) -floor(-this + 0.5).toLong() else floor(this + 0.5).toLong()

/** Reads JSON as strictly as Dart's `jsonDecode`. */
val StrictJson = Json { isLenient = false }

/** A JSON string; `null` for anything else, also for an unquoted value. */
val JsonElement?.string: String?
    get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A JSON number without fraction, which Dart reads as an `int`. */
val JsonElement?.int: Long?
    get() = number?.takeIf { text -> text.none { it == '.' || it == 'e' || it == 'E' } }
        ?.toLongOrNull()

/** Any JSON number. */
val JsonElement?.double: Double?
    get() = number?.toDoubleOrNull()

val JsonElement?.boolean: Boolean?
    get() = (this as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toBooleanStrictOrNull()

/** Whether the value is missing or `null`. */
val JsonElement?.isAbsent: Boolean
    get() = this == null || this is JsonNull

private val JsonElement?.number: String?
    get() = (this as? JsonPrimitive)
        ?.takeIf { !it.isString && it !is JsonNull && it.content.toBooleanStrictOrNull() == null }
        ?.content
