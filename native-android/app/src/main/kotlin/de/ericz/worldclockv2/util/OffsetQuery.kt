package de.ericz.worldclockv2.util

import java.time.Duration

/** A UTC offset that is searched for, and the [rest] of what was typed. */
class OffsetQuery(val offset: Duration, val rest: String)

/** What `\s` is in Dart. On the JVM and on Android it is less, and not the same. */
private const val SPACE =
    "[\\t-\\r \\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000\\ufeff]"
private const val SIGN = "[+\\-\\u2212]"
private const val START = "(?<=^|$SPACE|,)"
private const val END = "(?=$SPACE|,|\$)"

/** The groups are the sign, after UTC or on its own, the hours and the minutes. */
private val offsetPattern = Regex(
    "$START(?:(?:utc|gmt)$SPACE*($SIGN)$SPACE*|($SIGN))([0-9]{1,2})(?::?([0-9]{2}))?$END" +
        "|$START(?:utc|gmt)(?!$SPACE*$SIGN)$END",
    RegexOption.IGNORE_CASE,
)

/**
 * The first UTC offset in [query], such as `+1`, `UTC-05:00` or `gmt + 5:30`; UTC alone is the offset zero.
 * `null` if there is none, and also if the first one has 60 minutes or more: then all of it is searched for
 * as it is.
 */
fun offsetQueryOf(query: String): OffsetQuery? {
    val match = offsetPattern.find(query) ?: return null
    val (signAfterUtc, signAlone, hours, minutes) = match.destructured
    if (minutes.isNotEmpty() && minutes.toInt() >= 60) return null
    val size = Duration.ofHours(hours.ifEmpty { "0" }.toLong())
        .plusMinutes(minutes.ifEmpty { "0" }.toLong())
    val sign = signAfterUtc + signAlone
    return OffsetQuery(
        offset = if (sign.isEmpty() || sign == "+") size else size.negated(),
        rest = query.replaceRange(match.range, " "),
    )
}
