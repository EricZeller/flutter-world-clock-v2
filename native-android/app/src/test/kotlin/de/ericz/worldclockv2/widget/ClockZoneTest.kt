package de.ericz.worldclockv2.widget

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.time.utcOffset
import java.time.Duration
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The zones of the clocks in the widgets, on phones with new and with old time zone data. */
class ClockZoneTest {
    private val zones = LogicData.timeZones

    private fun clockZone(zone: String, now: String, phone: (String, Instant) -> Duration) =
        zones.clockZone(zone, Instant.parse(now), phone)

    /** A phone that still changes the clocks in Vancouver, as was the rule until 2026. */
    private fun oldPhone(zone: String, at: Instant): Duration =
        if (zone == "America/Vancouver") zones.utcOffset("America/Los_Angeles", at) else zones.utcOffset(zone, at)

    @Test
    fun `a zone the phone knows as well is named, also when its clocks change soon`() {
        for ((zone, now) in listOf(
            "Europe/Berlin" to "2026-12-28T12:00:00Z",
            "Europe/Berlin" to "2026-10-24T23:30:00Z",
            "Australia/Lord_Howe" to "2026-10-03T12:00:00Z",
            "Asia/Kathmandu" to "2026-07-01T00:00:00Z",
        )) {
            assertEquals(zone, clockZone(zone, now, ::oldPhone))
        }
    }

    @Test
    fun `where the phone has old rules the offset of the app counts`() {
        assertEquals("GMT-07:00", clockZone("America/Vancouver", "2026-12-28T12:00:00Z", ::oldPhone))
        // In summer they are the same.
        assertEquals("America/Vancouver", clockZone("America/Vancouver", "2026-07-01T12:00:00Z", ::oldPhone))
    }

    /** No update comes just when it does so, since the clocks do not change by the rules of the app. */
    @Test
    fun `the offset counts already a day before the phone changes the clocks wrongly`() {
        // At 9:00 UTC on 1 November.
        assertEquals("America/Vancouver", clockZone("America/Vancouver", "2026-10-31T08:59:00Z", ::oldPhone))
        assertEquals("GMT-07:00", clockZone("America/Vancouver", "2026-10-31T09:00:00Z", ::oldPhone))
    }

    @Test
    fun `a zone the phone does not know has its offset, unless that is what the phone takes for it`() {
        val now = "2026-12-28T12:00:00Z"
        fun unknown(zone: String, at: Instant): Duration = Duration.ZERO
        assertEquals("GMT+05:45", clockZone("Asia/Kathmandu", now, ::unknown))
        assertEquals("GMT-02:30", clockZone("America/St_Johns", "2026-07-01T12:00:00Z", ::unknown))
        assertEquals("Africa/Abidjan", clockZone("Africa/Abidjan", now, ::unknown))
    }

    /** Whatever the time zone data of this computer is. */
    @Test
    fun `every clock shows the time of the app`() {
        for (now in listOf("2026-01-15T08:00:00Z", "2026-07-01T12:00:00Z", "2026-12-28T12:00:00Z").map(Instant::parse)) {
            for (zone in zones.names) {
                val shown = TimeZone.getTimeZone(zones.clockZone(zone, now)).getOffset(now.toEpochMilli())
                assertEquals("$zone at $now", zones.utcOffset(zone, now).toMillis(), shown.toLong())
            }
        }
    }

    @Test
    fun `knows when the clocks change next`() {
        val now = Instant.parse("2026-12-28T12:00:00Z")
        assertEquals(Instant.parse("2027-03-28T01:00:00Z"), zones.nextClockChange("Europe/Berlin", now))
        assertNull(zones.nextClockChange("Asia/Tokyo", now))
        assertNull("for good since 2026", zones.nextClockChange("America/Vancouver", now))
    }
}
