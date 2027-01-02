package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.util.DateNames
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CityTimeTest {
    private val zones = LogicData.timeZones

    /** During daylight saving time in Europe and the US. */
    private val summer = Instant.parse("2026-07-01T12:34:56Z")
    private val winter = Instant.parse("2026-01-15T08:05:09Z")

    private fun time(zone: String, now: Instant, use24Hour: Boolean, showSeconds: Boolean) =
        zones.formatTime(zone, now, use24Hour, showSeconds)

    private fun hours(hours: Long) = Duration.ofHours(hours)

    // formatTimeInZone

    @Test
    fun `formats 24h time with and without seconds`() {
        assertEquals("14:34:56", time("Europe/Berlin", summer, use24Hour = true, showSeconds = true))
        assertEquals("21:34", time("Asia/Tokyo", summer, use24Hour = true, showSeconds = false))
    }

    @Test
    fun `formats 12h time`() {
        assertEquals("08:34 AM", time("America/New_York", summer, use24Hour = false, showSeconds = false))
        assertEquals("01:35:09 PM", time("Asia/Kolkata", winter, use24Hour = false, showSeconds = true))
    }

    @Test
    fun `respects daylight saving time`() {
        assertEquals("09:05", time("Europe/Berlin", winter, use24Hour = true, showSeconds = false))
    }

    /** Android would write `a. m.` in Spanish and other digits in Arabic. */
    @Test
    fun `clocks, offsets and coordinates are the same in every language of the device`() {
        val before = Locale.getDefault()
        try {
            for (language in listOf("en", "de", "es", "fr", "pt", "ar-EG", "fa")) {
                Locale.setDefault(Locale.forLanguageTag(language))
                val hasOtherDigits = language == "ar-EG" || language == "fa"
                assertEquals("$language is in use", hasOtherDigits, "%d".format(9) != "9")
                assertEquals(
                    language,
                    listOf(
                        "09:05", "09:05:09 AM", "08:34 AM", "21:34", "9 PM",
                        "UTC+05:30", "33.87° S, 151.21° E", "15. Jan.",
                    ),
                    listOf(
                        time("Europe/Berlin", winter, use24Hour = true, showSeconds = false),
                        time("Europe/Berlin", winter, use24Hour = false, showSeconds = true),
                        time("America/New_York", summer, use24Hour = false, showSeconds = false),
                        formatHour(zones.wallClock("Asia/Tokyo", summer), use24Hour = true),
                        formatHour(zones.wallClock("Asia/Tokyo", summer), use24Hour = false),
                        zones.liveUtcOffset("Asia/Kolkata", winter),
                        formatCoordinates(-33.8688, 151.2093),
                        DateNames.of("de").monthAndDay(LocalDate.of(2026, 1, 15)),
                    ),
                )
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    // differenceToLocal

    @Test
    fun `the difference is the zone offset minus the local offset`() {
        for ((device, tokyo, kolkata) in listOf(
            Triple("Europe/Berlin", hours(7), Duration.ofMinutes(210)),
            Triple("America/New_York", hours(13), Duration.ofMinutes(570)),
            Triple("UTC", hours(9), Duration.ofMinutes(330)),
        )) {
            withDeviceZone(device) {
                assertEquals(device, tokyo, zones.differenceToLocal("Asia/Tokyo", summer))
                assertEquals(device, kolkata, zones.differenceToLocal("Asia/Kolkata", summer))
            }
        }
    }

    @Test
    fun `the difference can be more than a day`() {
        val difference = zones.differenceToLocal("Pacific/Kiritimati", summer, offsetsOf("Pacific/Pago_Pago"))
        assertEquals("+25:00", formatOffset(difference))
    }

    // formatOffset

    @Test
    fun `formats positive, negative and zero offsets`() {
        assertEquals("+02:00", formatOffset(hours(2)))
        assertEquals("-05:30", formatOffset(hours(-5) - Duration.ofMinutes(30)))
        assertEquals("+00:00", formatOffset(Duration.ZERO))
        assertEquals("+13:45", formatOffset(hours(13) + Duration.ofMinutes(45)))
    }

    // listedUtcOffset

    @Test
    fun `the listed offset is that of 1 July, like the bundled cities list it`() {
        assertEquals("-07:00", zones.listedUtcOffset("America/Vancouver", winter))
        assertEquals("+02:00", zones.listedUtcOffset("Europe/Berlin", winter))
        assertEquals("+10:00", zones.listedUtcOffset("Australia/Sydney", summer))
        assertEquals("+08:00", zones.listedUtcOffset("Australia/Perth", summer))
        assertEquals("+05:45", zones.listedUtcOffset("Asia/Kathmandu", summer))
        assertEquals("-02:30", zones.listedUtcOffset("America/St_Johns", summer))
    }

    @Test
    fun `the listed offset keeps western Canada on fixed offsets after July 2026`() {
        val december = Instant.parse("2026-12-01T00:00:00Z")
        fun offsetIn(zone: String) = formatOffset(zones.utcOffset(zone, december))

        assertEquals("-07:00", offsetIn("America/Vancouver"))
        assertEquals("-06:00", offsetIn("America/Edmonton"))
        assertEquals("-05:00", offsetIn("America/Winnipeg"))
        assertEquals("-06:00", offsetIn("America/Inuvik"))
        assertEquals("-08:00", offsetIn("America/Los_Angeles"))
        assertEquals("-07:00", zones.listedUtcOffset("America/Vancouver", december))
    }

    @Test
    fun `the listed offset is that of the year on the device`() {
        // Almaty went from +06:00 to +05:00 in March 2024.
        val newYear = Instant.parse("2023-12-31T20:00:00Z")

        assertEquals("+06:00", zones.listedUtcOffset("Asia/Almaty", newYear, offsetsOf("Europe/London")))
        assertEquals("+05:00", zones.listedUtcOffset("Asia/Almaty", newYear, offsetsOf("Asia/Tokyo")))
    }

    // formatUpdateTime

    private fun updateTime(time: String, use24Hour: Boolean, language: String) = formatUpdateTime(
        time = LocalDateTime.parse(time).toInstant(ZoneOffset.UTC),
        now = Instant.parse("2026-10-03T18:00:00Z"),
        use24Hour = use24Hour,
        names = DateNames.of(language),
        deviceOffset = { Duration.ZERO },
    )

    @Test
    fun `an update of today shows only the time`() {
        assertEquals("17:05", updateTime("2026-10-03T17:05", use24Hour = true, language = "en"))
        assertEquals("05:05 PM", updateTime("2026-10-03T17:05", use24Hour = false, language = "en"))
    }

    @Test
    fun `an older update shows the date as well`() {
        assertEquals("Oct 1, 09:30", updateTime("2026-10-01T09:30", use24Hour = true, language = "en"))
        assertEquals("1. Okt., 09:30", updateTime("2026-10-01T09:30", use24Hour = true, language = "de"))
    }

    @Test
    fun `an update is dated by the clocks of the device`() {
        val time = Instant.parse("2026-10-02T23:30:00Z")
        val now = Instant.parse("2026-10-03T08:00:00Z")
        fun on(device: String) = withDeviceZone(device) {
            formatUpdateTime(time, now, use24Hour = true, names = DateNames.of("en"))
        }
        assertEquals("01:30", on("Europe/Berlin"))
        assertEquals("Oct 2, 23:30", on("UTC"))
        assertEquals("Oct 2, 19:30", on("America/New_York"))
    }

    // wallClockIn

    @Test
    fun `returns the local wall-clock time of the zone`() {
        assertEquals(LocalDateTime.parse("2026-07-01T21:34:56"), zones.wallClock("Asia/Tokyo", summer))
        assertEquals(LocalDateTime.parse("2026-01-15T03:05:09"), zones.wallClock("America/New_York", winter))
    }

    @Test
    fun `wall clocks show a time that the clocks of the device skip`() {
        // The clocks in Berlin go from 02:00 to 03:00 that day.
        withDeviceZone("Europe/Berlin") {
            val now = Instant.parse("2026-03-28T17:30:00Z")
            assertEquals(LocalDateTime.parse("2026-03-29T02:30:00"), zones.wallClock("Asia/Tokyo", now))
            assertEquals("02:30", time("Asia/Tokyo", now, use24Hour = true, showSeconds = false))
        }
    }

    @Test
    fun `wall clocks go to the second`() {
        val now = Instant.parse("2026-07-01T12:34:56.789Z")
        val expected = LocalDateTime.parse("2026-07-01T14:34:56")
        assertEquals(expected, zones.wallClock("Europe/Berlin", now))
        assertEquals(expected, deviceWallClock(now, offsetsOf("Europe/Berlin")))
    }

    @Test
    fun `the clocks of the device follow its time zone`() {
        withDeviceZone("Europe/Berlin") {
            assertEquals(hours(2), deviceTimeZoneOffset(summer))
            assertEquals(hours(1), deviceTimeZoneOffset(winter))
            assertEquals(LocalDateTime.parse("2026-07-01T14:34:56"), deviceWallClock(summer))
        }
        withDeviceZone("Asia/Kathmandu") {
            assertEquals(Duration.ofMinutes(345), deviceTimeZoneOffset(summer))
        }
    }

    // calendarDaysBetween

    @Test
    fun `counts calendar days`() {
        val today = LocalDate.of(2026, 10, 3)
        assertEquals(1, calendarDaysBetween(today, LocalDate.of(2026, 10, 4)))
        assertEquals(0, calendarDaysBetween(today, today))
        assertEquals(2, calendarDaysBetween(today, LocalDate.of(2026, 10, 5)))
        assertEquals(-1, calendarDaysBetween(today, LocalDate.of(2026, 10, 2)))
    }

    @Test
    fun `days are not affected by daylight saving changes of the device`() {
        // Local dates around the European spring and autumn changes.
        withDeviceZone("Europe/Berlin") {
            assertEquals(1, calendarDaysBetween(LocalDate.of(2026, 3, 28), LocalDate.of(2026, 3, 29)))
            assertEquals(1, calendarDaysBetween(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 3, 30)))
            assertEquals(1, calendarDaysBetween(LocalDate.of(2026, 10, 24), LocalDate.of(2026, 10, 25)))
        }
    }

    // nextDifferenceChange

    private val inBerlin = offsetsOf("Europe/Berlin")

    private fun assertToTheMinute(message: String, expected: String, actual: Instant) = assertTrue(
        "$message: $actual",
        Duration.between(Instant.parse(expected), actual).abs() <= Duration.ofMinutes(1),
    )

    @Test
    fun `finds the weeks New York is only five hours behind Berlin`() {
        fun next(now: String) = zones.nextDifferenceChange("America/New_York", Instant.parse(now), inBerlin)!!

        val spring = next("2027-03-10T12:00:00Z")
        assertEquals(hours(-5), spring.difference)
        assertToTheMinute("when the clocks change in New York", "2027-03-14T07:00:00Z", spring.at)

        val back = next("2027-03-16T12:00:00Z")
        assertEquals(hours(-6), back.difference)
        assertToTheMinute("when they change in Berlin", "2027-03-28T01:00:00Z", back.at)
    }

    @Test
    fun `finds a change of the clocks of the device alone`() {
        val next = zones.nextDifferenceChange("Asia/Tokyo", Instant.parse("2026-10-23T12:00:00Z"), inBerlin)!!

        assertEquals(hours(8), next.difference)
        assertToTheMinute("when the clocks change in Berlin", "2026-10-25T01:00:00Z", next.at)
    }

    @Test
    fun `the next change of the difference is the same all day long`() {
        // Palestine changes its clocks 26 hours before Europe, Lord Howe by
        // half an hour, half an hour before Sydney.
        for ((zone, device, from) in listOf(
            Triple("Asia/Hebron", "Europe/Berlin", "2027-10-26T00:00:00Z"),
            Triple("Australia/Lord_Howe", "Australia/Sydney", "2026-03-28T00:00:00Z"),
        )) {
            val found = (0L..<48).map { hour ->
                zones.nextDifferenceChange(zone, Instant.parse(from) + hours(hour), offsetsOf(device))?.difference
            }
            assertEquals("$zone $found", 1, found.distinct().size)
        }
    }

    @Test
    fun `the difference stays while both change at once or neither does`() {
        for ((zone, day) in listOf(
            "Europe/Athens" to "2027-03-20",
            "Europe/London" to "2026-10-20",
            "Europe/Berlin" to "2026-10-20",
            "Asia/Tokyo" to "2026-10-01",
            "Asia/Tokyo" to "2026-12-24",
        )) {
            val now = Instant.parse("${day}T00:00:00Z")
            assertNull("$zone $day", zones.nextDifferenceChange(zone, now, inBerlin))
        }
    }

    @Test
    fun `ignores the hour between two zones changing one after the other`() {
        // New York changes at 07:00 UTC, Chicago at 08:00.
        val change = Instant.parse("2027-03-14T07:00:00Z")
        val inChicago = offsetsOf("America/Chicago")
        for (hour in 0L..<15 * 24) {
            val now = startOfMonth(2027, 3) + hours(hour)
            if (now == change) continue
            assertNull("$now", zones.nextDifferenceChange("America/New_York", now, inChicago))
        }
    }

    // isWithin

    @Test
    fun `a time is within an age until it is that old, and never from the future`() {
        val quarter = Duration.ofMinutes(15)
        fun isWithin(passed: Duration) = isWithin(quarter, since = summer, now = summer + passed)
        assertTrue(isWithin(Duration.ZERO))
        assertTrue(isWithin(quarter.minusNanos(1)))
        assertFalse(isWithin(quarter))
        assertFalse(isWithin(Duration.ofNanos(-1)))
    }

    // offsetChanges

    @Test
    fun `finds every change of the clocks with the offset from then on`() {
        val now = Instant.parse("2026-10-01T00:00:00Z")
        assertEquals(
            listOf(
                OffsetStart(Instant.parse("2026-10-25T01:00:00Z"), hours(1)),
                OffsetStart(Instant.parse("2027-03-28T01:00:00Z"), hours(2)),
                OffsetStart(Instant.parse("2027-10-31T01:00:00Z"), hours(1)),
            ),
            zones.offsetChanges("Europe/Berlin", now, within = Duration.ofDays(400)).toList(),
        )
        assertEquals(emptyList<OffsetStart>(), zones.offsetChanges("Asia/Tokyo", now, Duration.ofDays(730)).toList())
    }

    // nextOffsetChange

    @Test
    fun `finds the end of daylight saving time in Berlin`() {
        val next = zones.nextOffsetChange("Europe/Berlin", Instant.parse("2026-10-16T12:00:00Z"))

        assertEquals(OffsetChange(Instant.parse("2026-10-25T01:00:00Z"), hours(-1)), next)
    }

    @Test
    fun `finds the start of daylight saving time in New York`() {
        val next = zones.nextOffsetChange("America/New_York", Instant.parse("2026-03-01T00:00:00Z"))

        assertEquals(OffsetChange(Instant.parse("2026-03-08T07:00:00Z"), hours(1)), next)
    }

    @Test
    fun `ignores changes beyond the window`() {
        val now = Instant.parse("2026-10-01T00:00:00Z")

        assertNull(zones.nextOffsetChange("Europe/Berlin", now))
        assertNotNull(zones.nextOffsetChange("Europe/Berlin", now, within = Duration.ofDays(30)))
    }

    @Test
    fun `finds no change in zones without daylight saving time`() {
        assertNull(zones.nextOffsetChange("Asia/Tokyo", Instant.parse("2026-10-16T00:00:00Z")))
    }

    /**
     * British Columbia (tzdata 2026b), Alberta (2026c), the Northwest
     * Territories (2026d) and Manitoba (2026e) stay on their summer offsets
     * instead of falling back on 2026-11-01.
     */
    @Test
    fun `announces no fall back in western Canada after July 2026`() {
        val october = Instant.parse("2026-10-18T00:00:00Z")
        val july = Instant.parse("2026-07-02T00:00:00Z")
        for (zone in listOf("America/Vancouver", "America/Edmonton", "America/Winnipeg", "America/Inuvik")) {
            assertNull(zone, zones.nextOffsetChange(zone, october))
            assertNull(zone, zones.nextOffsetChange(zone, july, within = Duration.ofDays(365)))
        }
    }

    // isoWeekNumber, dayOfYear

    @Test
    fun `weeks handle regular dates and Jan 1 and Dec 31 ISO edge cases`() {
        assertEquals(1, isoWeekNumber(LocalDate.of(2026, 1, 1)))
        assertEquals(52, isoWeekNumber(LocalDate.of(2023, 1, 1)))
        assertEquals(53, isoWeekNumber(LocalDate.of(2020, 12, 31)))
        assertEquals(53, isoWeekNumber(LocalDate.of(2021, 1, 1)))
        assertEquals(1, isoWeekNumber(LocalDate.of(2021, 1, 4)))
        assertEquals(51, isoWeekNumber(LocalDate.of(2026, 12, 14)))
    }

    @Test
    fun `counts 1-based days in normal and leap years`() {
        assertEquals(1, dayOfYear(LocalDate.of(2026, 1, 1)))
        assertEquals(60, dayOfYear(LocalDate.of(2026, 3, 1)))
        assertEquals(365, dayOfYear(LocalDate.of(2026, 12, 31)))
        assertEquals(61, dayOfYear(LocalDate.of(2024, 3, 1)))
        assertEquals(366, dayOfYear(LocalDate.of(2024, 12, 31)))
    }

    // liveUtcOffset

    @Test
    fun `formats live UTC offset including DST and half-hour zones`() {
        assertEquals("UTC+01:00", zones.liveUtcOffset("Europe/Berlin", winter))
        assertEquals("UTC+02:00", zones.liveUtcOffset("Europe/Berlin", summer))
        assertEquals("UTC-05:00", zones.liveUtcOffset("America/New_York", winter))
        assertEquals("UTC+05:30", zones.liveUtcOffset("Asia/Kolkata", winter))
        assertEquals("UTC+00:00", zones.liveUtcOffset("Europe/London", winter))
    }

    // formatCoordinates

    @Test
    fun `formats N and S, E and W with two decimal places`() {
        assertEquals("52.52° N, 13.41° E", formatCoordinates(52.52, 13.406))
        assertEquals("33.87° S, 151.21° E", formatCoordinates(-33.8688, 151.2093))
        assertEquals("40.71° N, 74.01° W", formatCoordinates(40.7128, -74.006))
        assertEquals("34.60° S, 58.38° W", formatCoordinates(-34.6037, -58.3816))
        assertEquals("0.00° N, 0.00° E", formatCoordinates(0.0, 0.0))
        assertEquals("0.00° N, 0.00° E", formatCoordinates(-0.001, -0.004))
    }

    // ZoneRules.instantOf

    @Test
    fun `a time that the clocks skip counts as the one after the gap`() {
        fun clock(zone: String, local: String): String {
            val instant = zones.find(zone).instantOf(LocalDateTime.parse(local))
            return time(zone, instant, use24Hour = true, showSeconds = false)
        }
        assertEquals("03:30", clock("Europe/Berlin", "2026-03-29T02:30"))
        assertEquals("03:30", clock("America/New_York", "2026-03-08T02:30"))
        assertEquals("02:45", clock("Australia/Lord_Howe", "2026-10-04T02:15"))
    }

    @Test
    fun `a time that the clocks show twice is the second in Berlin and the first in New York`() {
        fun instant(zone: String, local: String) = zones.find(zone).instantOf(LocalDateTime.parse(local))

        assertEquals(Instant.parse("2026-10-25T01:30:00Z"), instant("Europe/Berlin", "2026-10-25T02:30"))
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), instant("America/New_York", "2026-11-01T01:30"))
    }
}
