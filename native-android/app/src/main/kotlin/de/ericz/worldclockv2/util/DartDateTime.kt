package de.ericz.worldclockv2.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A time as Dart's `DateTime.parse` reads it: one on the clocks of the device,
 * or in UTC if the text ends with `Z` or an offset ([isUtc]).
 */
class DartDateTime private constructor(val dateTime: LocalDateTime, val isUtc: Boolean) {
    /**
     * A time that the clocks of the device show twice counts as the first, one
     * that they skip as the one after the gap; both like in Dart.
     */
    fun toInstant(): Instant =
        dateTime.atZone(if (isUtc) ZoneOffset.UTC else ZoneId.systemDefault()).toInstant()

    companion object {
        private val format = Regex(
            "([+-]?[0-9]{4,6})-?([0-9]{2})-?([0-9]{2})" +
                "(?:[ T]([0-9]{2})(?::?([0-9]{2})(?::?([0-9]{2})(?:[.,]([0-9]+))?)?)?" +
                "( ?[zZ]| ?([-+])([0-9]{2})(?::?([0-9]{2}))?)?)?",
        )

        /**
         * Throws an [IllegalArgumentException] for another format. Too high
         * numbers count on, as in Dart: 31 June is 1 July.
         */
        fun parse(text: String): DartDateTime {
            val match = requireNotNull(format.matchEntire(text)) { "Invalid date format: $text" }
            val parts = match.groupValues
            fun number(index: Int): Long = parts[index].ifEmpty { "0" }.toLong()
            val offset = (number(10) * 60 + number(11)) * if (parts[9] == "-") -1 else 1
            val microseconds = parts[7].take(6).padEnd(6, '0').toLong()
            val dateTime = LocalDate.of(number(1).toInt(), 1, 1)
                .plusMonths(number(2) - 1)
                .plusDays(number(3) - 1)
                .atStartOfDay()
                .plusHours(number(4))
                .plusMinutes(number(5) - offset)
                .plusSeconds(number(6))
                .plusNanos(microseconds * 1000)
            return DartDateTime(dateTime, isUtc = parts[8].isNotEmpty())
        }
    }
}

private val withMilliseconds = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS", Locale.ROOT)
private val withMicroseconds = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS", Locale.ROOT)

/** Like Dart's `toIso8601String`, which writes microseconds only if there are any. */
fun LocalDateTime.toDartIsoString(): String =
    format(if (nano / 1000 % 1000 == 0) withMilliseconds else withMicroseconds)

/** This instant on the clocks of the device, as Dart writes a local time: without an offset. */
fun Instant.toLocalIsoString(): String = LocalDateTime.ofInstant(this, ZoneId.systemDefault()).toDartIsoString()

/** This instant in UTC, which Dart marks with a `Z`. */
fun Instant.toUtcIsoString(): String = LocalDateTime.ofInstant(this, ZoneOffset.UTC).toDartIsoString() + "Z"
