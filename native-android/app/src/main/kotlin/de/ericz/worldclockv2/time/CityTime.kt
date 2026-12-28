package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.util.DateNames
import de.ericz.worldclockv2.util.dartRound
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.TimeZone
import kotlin.math.abs

private val twoWeeks: Duration = Duration.ofDays(14)

/** The UTC offset of the device's time zone at [instant]. */
fun deviceTimeZoneOffset(instant: Instant): Duration =
    Duration.ofMillis(TimeZone.getDefault().getOffset(instant.toEpochMilli()).toLong())

/** The time on the clocks of the device at [now], to the second. */
fun deviceWallClock(
    now: Instant,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
): LocalDateTime = LocalDateTime.ofInstant(now + deviceOffset(now), ZoneOffset.UTC)
    .truncatedTo(ChronoUnit.SECONDS)

/** The UTC offset of [timeZone] at [now]. */
fun TimeZones.utcOffset(timeZone: String, now: Instant): Duration = find(timeZone).offsetAt(now)

/**
 * The time on the clocks of [timeZone] at [now], to the second, suitable for
 * comparing with the local times in a weather forecast. It has no zone, so
 * that the device's own daylight saving time never shifts it.
 */
fun TimeZones.wallClock(timeZone: String, now: Instant): LocalDateTime =
    find(timeZone).wallClockAt(now).truncatedTo(ChronoUnit.SECONDS)

fun TimeZones.formatTime(
    timeZone: String,
    now: Instant,
    use24Hour: Boolean,
    showSeconds: Boolean,
): String = formatClock(wallClock(timeZone, now), use24Hour, showSeconds)

/**
 * Whether [since] is less than [age] before [now]. A time in the future is
 * not: the clock was set back since.
 */
fun isWithin(age: Duration, since: Instant, now: Instant): Boolean {
    val passed = Duration.between(since, now)
    return !passed.isNegative && passed < age
}

/** Offset of [timeZone] relative to the device's local time zone. */
fun TimeZones.differenceToLocal(
    timeZone: String,
    now: Instant,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
): Duration = utcOffset(timeZone, now) - deviceOffset(now)

/** The current UTC offset of [timeZone], e.g. `UTC+01:00`. */
fun TimeZones.liveUtcOffset(timeZone: String, now: Instant): String =
    "UTC${formatOffset(utcOffset(timeZone, now))}"

/**
 * The UTC offset of [timeZone] as the bundled cities list it in their `utc`:
 * the offset on 1 July of the current year, which is summer time on the
 * northern half of the world, such as `-07:00` for America/Vancouver. Only
 * stored; the app shows the current one, see [liveUtcOffset].
 */
fun TimeZones.listedUtcOffset(
    timeZone: String,
    now: Instant,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
): String {
    val july = startOfMonth(deviceWallClock(now, deviceOffset).year, 7)
    return formatOffset(utcOffset(timeZone, july))
}

/** Midnight UTC on the first day of the month. */
internal fun startOfMonth(year: Int, month: Int): Instant =
    LocalDate.of(year, month, 1).atStartOfDay().toInstant(ZoneOffset.UTC)

/** A UTC [offset] and when it begins. */
data class OffsetStart(val at: Instant, val offset: Duration)

/**
 * The changes of the UTC offset of [timeZone] after [now] and within [within]
 * of it, each with the offset from then on.
 */
fun TimeZones.offsetChanges(timeZone: String, now: Instant, within: Duration): Sequence<OffsetStart> {
    val zone = find(timeZone)
    val start = now.toEpochMilli()
    val end = start + within.toMillis()
    return sequence {
        var offset = zone.ruleAt(start).offset
        for (at in zone.transitionAt) {
            if (at <= start) continue
            if (at > end) break
            val next = zone.ruleAt(at).offset
            if (next == offset) continue
            offset = next
            yield(OffsetStart(Instant.ofEpochMilli(at), next))
        }
    }
}

data class OffsetChange(val at: Instant, val change: Duration)

/**
 * The next change of the UTC offset of [timeZone] (daylight saving time)
 * within [within] from [now], or `null` if there is none.
 */
fun TimeZones.nextOffsetChange(
    timeZone: String,
    now: Instant,
    within: Duration = twoWeeks,
): OffsetChange? = offsetChanges(timeZone, now, within).firstOrNull()
    ?.let { OffsetChange(it.at, it.offset - utcOffset(timeZone, now)) }

data class DifferenceChange(val at: Instant, val difference: Duration)

/**
 * When the time difference between [timeZone] and the device changes next
 * within [within] from [now] and what it is from then on, or `null` if it
 * stays the same. It changes when only one of the two changes its clocks: New
 * York is five hours behind Berlin instead of six for two or three weeks each
 * March.
 *
 * Changes that last less than a day are left out, such as the hour between the
 * clocks of New York and Chicago changing.
 */
fun TimeZones.nextDifferenceChange(
    timeZone: String,
    now: Instant,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
    within: Duration = twoWeeks,
): DifferenceChange? {
    val zone = find(timeZone)
    fun difference(instant: Instant) = zone.offsetAt(instant) - deviceOffset(instant)
    val before = difference(now)
    fun isChanged(instant: Instant) = difference(instant) != before

    for (day in 1..within.toDays()) {
        var after = now + Duration.ofDays(day)
        if (!isChanged(after)) continue
        // The device only tells its offset, not when it changes, so the
        // minute is searched for within the day.
        var until = after - Duration.ofDays(1)
        while (Duration.between(until, after) > Duration.ofMinutes(1)) {
            val middle = until + Duration.between(until, after).dividedBy(2)
            if (isChanged(middle)) after = middle else until = middle
        }
        val settled = after + Duration.ofDays(1)
        if (isChanged(settled)) return DifferenceChange(after, difference(settled))
    }
    return null
}

/** Formats an offset like `+02:00` or `-05:30`. */
fun formatOffset(offset: Duration): String {
    val totalMinutes = offset.toMinutes().toInt()
    val sign = if (totalMinutes < 0) '-' else '+'
    return "$sign${twoDigits(abs(totalMinutes) / 60)}:${twoDigits(abs(totalMinutes) % 60)}"
}

/**
 * [time] as `17:05` or `05:05 PM`, in every language. Written without a
 * formatter, whose texts would depend on the Android version.
 */
fun formatClock(time: LocalDateTime, use24Hour: Boolean, showSeconds: Boolean): String = buildString {
    append(twoDigits(if (use24Hour) time.hour else hourOf12(time)))
    append(':').append(twoDigits(time.minute))
    if (showSeconds) append(':').append(twoDigits(time.second))
    if (!use24Hour) append(' ').append(halfOfDay(time))
}

/** The hour of a forecast, `17:00` or `5 PM`. */
fun formatHour(time: LocalDateTime, use24Hour: Boolean): String =
    if (use24Hour) formatClock(time, use24Hour = true, showSeconds = false)
    else "${hourOf12(time)} ${halfOfDay(time)}"

private fun hourOf12(time: LocalDateTime) = (time.hour + 11) % 12 + 1

private fun halfOfDay(time: LocalDateTime) = if (time.hour < 12) "AM" else "PM"

private fun twoDigits(number: Int) = number.toString().padStart(2, '0')

/**
 * Time of a past update on the clocks of the device; includes the date unless
 * it was on the same day.
 */
fun formatUpdateTime(
    time: Instant,
    now: Instant,
    use24Hour: Boolean,
    names: DateNames,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
): String {
    val updated = deviceWallClock(time, deviceOffset)
    val clock = formatClock(updated, use24Hour, showSeconds = false)
    val sameDay = updated.toLocalDate() == deviceWallClock(now, deviceOffset).toLocalDate()
    return if (sameDay) clock else "${names.monthAndDay(updated.toLocalDate())}, $clock"
}

/** Number of calendar days from [from] to [to]. */
fun calendarDaysBetween(from: LocalDate, to: LocalDate): Int =
    ChronoUnit.DAYS.between(from, to).toInt()

/** ISO 8601 week number (1..53) for [date]. */
fun isoWeekNumber(date: LocalDate): Int {
    val thursday = date.plusDays(4L - date.dayOfWeek.value)
    return (thursday.dayOfYear - 1) / 7 + 1
}

/** 1-based day of the year (1..366) for [date]. */
fun dayOfYear(date: LocalDate): Int = date.dayOfYear

/** Geographic coordinates with 2 decimal places, e.g. `52.52° N, 13.41° E`. */
fun formatCoordinates(latitude: Double, longitude: Double): String {
    fun format(degrees: Double, positive: Char, negative: Char): String {
        val hundredths = (degrees * 100).dartRound().toInt()
        val direction = if (hundredths >= 0) positive else negative
        return "${abs(hundredths) / 100}.${twoDigits(abs(hundredths) % 100)}° $direction"
    }
    return "${format(latitude, 'N', 'S')}, ${format(longitude, 'E', 'W')}"
}
