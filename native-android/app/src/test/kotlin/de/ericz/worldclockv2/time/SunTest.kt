package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.testing.LogicData
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SunTest {
    private val zones = LogicData.timeZones
    private val longyearbyen = LatLng(78.22, 15.65)

    private fun timesOn(date: LocalDate, point: LatLng, timeZone: String): SunTimes =
        sunTimes(point, zones.find(timeZone).instantOf(date.atTime(12, 0)))

    private fun timesOn(date: String, point: LatLng, timeZone: String) =
        timesOn(LocalDate.parse(date), point, timeZone)

    /** The time on the clocks of [timeZone] to the nearest minute. */
    private fun clock(time: Instant, timeZone: String) =
        zones.formatTime(timeZone, time.plusSeconds(30), use24Hour = true, showSeconds = false)

    /**
     * Compares with the times published by the US Naval Observatory,
     * https://aa.usno.navy.mil/data/RS_OneDay
     */
    private fun assertPublished(
        timeZone: String,
        point: LatLng,
        vararg days: Triple<String, String, String>,
    ) {
        for ((date, sunrise, sunset) in days) {
            val times = timesOn(date, point, timeZone)
            for ((time, published) in listOf(times.sunrise!! to sunrise, times.sunset!! to sunset)) {
                val near = listOf(-1L, 0, 1).map { clock(time + Duration.ofMinutes(it), timeZone) }
                assertTrue("$date: $published is not in $near", published in near)
            }
        }
    }

    @Test
    fun `the sun of Berlin matches the published times`() = assertPublished(
        "Europe/Berlin", LatLng(52.52, 13.41),
        Triple("2026-03-20", "06:09", "18:19"),
        Triple("2026-06-21", "04:43", "21:33"),
        Triple("2026-12-21", "08:15", "15:54"),
    )

    @Test
    fun `the sun of New York matches the published times`() = assertPublished(
        "America/New_York", LatLng(40.71, -74.01),
        Triple("2026-03-20", "06:59", "19:08"),
        Triple("2026-06-21", "05:25", "20:31"),
        Triple("2026-12-21", "07:17", "16:32"),
    )

    @Test
    fun `the sun of Nairobi matches the published times`() = assertPublished(
        "Africa/Nairobi", LatLng(-1.28, 36.82),
        Triple("2026-03-20", "06:37", "18:43"),
        Triple("2026-06-21", "06:33", "18:36"),
        Triple("2026-12-21", "06:25", "18:37"),
    )

    @Test
    fun `the sun of Auckland matches the published times`() = assertPublished(
        "Pacific/Auckland", LatLng(-36.85, 174.76),
        Triple("2026-03-20", "07:23", "19:33"),
        Triple("2026-06-21", "07:34", "17:12"),
        Triple("2026-12-21", "05:58", "20:40"),
    )

    /** Two hours ahead of its sun. */
    @Test
    fun `the sun of Ürümqi matches the published times`() = assertPublished(
        "Asia/Urumqi", LatLng(43.8, 87.6),
        Triple("2026-03-20", "06:13", "18:21"),
        Triple("2026-06-21", "04:28", "19:55"),
        Triple("2026-12-21", "07:40", "16:35"),
    )

    /** In June the sun sets after midnight. */
    @Test
    fun `the sun of Reykjavik matches the published times`() = assertPublished(
        "Atlantic/Reykjavik", LatLng(64.14, -21.9),
        Triple("2026-03-20", "07:28", "19:43"),
        Triple("2026-06-21", "02:55", "00:04"),
        Triple("2026-12-21", "11:22", "15:29"),
    )

    @Test
    fun `the sun of Longyearbyen matches the published times`() = assertPublished(
        "Arctic/Longyearbyen", longyearbyen,
        Triple("2026-03-20", "05:52", "18:22"),
    )

    @Test
    fun `near the poles the sun can stay up or down all day`() {
        val summer = timesOn("2026-06-21", longyearbyen, "Arctic/Longyearbyen")
        assertEquals(SunTimes(sunrise = null, sunset = null, isPolarDay = true), summer)

        val winter = timesOn("2026-12-21", longyearbyen, "Arctic/Longyearbyen")
        assertEquals(SunTimes(sunrise = null, sunset = null, isPolarDay = false), winter)

        // McMurdo keeps the time of New Zealand.
        assertTrue(timesOn("2026-12-21", LatLng(-77.85, 166.67), "Pacific/Auckland").isPolarDay)
    }

    @Test
    fun `the sun still rises or sets once when the midnight sun begins`() {
        // The night before and after differ from midday by enough to tell.
        val tromso = LatLng(69.65, 18.96)
        val begins = timesOn("2030-05-18", tromso, "Europe/Oslo")
        assertEquals("00:50", clock(begins.sunrise!!, "Europe/Oslo"))
        assertNull(begins.sunset)
        assertTrue(timesOn("2030-06-21", tromso, "Europe/Oslo").isPolarDay)

        val ends = timesOn("2027-08-24", longyearbyen, "Arctic/Longyearbyen")
        assertNull(ends.sunrise)
        val sunset = clock(ends.sunset!!, "Arctic/Longyearbyen")
        assertTrue(sunset, sunset in listOf("00:44", "00:45"))
    }

    @Test
    fun `it is night from the sunset to the sunrise`() {
        val minute = Duration.ofMinutes(1)
        for ((zone, point) in listOf(
            "Europe/Berlin" to LatLng(52.52, 13.41),
            "Atlantic/Reykjavik" to LatLng(64.14, -21.9),
            "Africa/Nairobi" to LatLng(-1.28, 36.82),
            "Pacific/Auckland" to LatLng(-36.85, 174.76),
        )) {
            for (date in listOf("2026-03-20", "2026-06-21", "2026-12-24")) {
                val times = timesOn(date, point, zone)
                for ((time, isNightBefore) in listOf(times.sunrise!! to true, times.sunset!! to false)) {
                    assertEquals("$zone $date", isNightBefore, isNightAt(point, time - minute))
                    assertEquals("$zone $date", !isNightBefore, isNightAt(point, time + minute))
                }
            }
        }
    }

    @Test
    fun `the sunset follows the sunrise on every day of the year`() {
        for ((zone, point) in listOf(
            // Far from the sun of their time zone, on both sides of the date line.
            "Pacific/Kiritimati" to LatLng(1.87, -157.4),
            "Pacific/Pago_Pago" to LatLng(-14.28, -170.7),
            "Pacific/Apia" to LatLng(-13.83, -171.77),
            "Asia/Kamchatka" to LatLng(53.04, 158.65),
        )) {
            for (day in 0L..<365) {
                val date = LocalDate.of(2026, 1, 1).plusDays(day)
                val times = timesOn(date, point, zone)
                val length = Duration.between(times.sunrise, times.sunset)
                assertTrue("$zone $date: $length", length.toHours() in 7..17)
                assertEquals("$zone $date", date, zones.wallClock(zone, times.sunrise!!).toLocalDate())
            }
        }
    }

    // citySunTimes

    @Test
    fun `the sun of a city is that of the day in the city`() {
        // Already the 22nd in Tokyo.
        val tokyo = City(
            name = "Tokyo",
            country = "Japan",
            timeZone = "Asia/Tokyo",
            flag = "jp.webp",
            utc = "+09:00",
            weatherZone = "Tokyo",
            latitude = 35.69,
            longitude = 139.69,
        )
        val times = zones.citySunTimes(tokyo, Instant.parse("2026-12-21T20:00:00Z"))!!

        assertEquals("06:47", clock(times.sunrise!!, "Asia/Tokyo"))
        assertEquals(22, zones.wallClock("Asia/Tokyo", times.sunrise).dayOfMonth)
    }

    @Test
    fun `the sun of a custom city is that of the place of its weather`() {
        val custom = City(
            name = "Home",
            country = "Germany",
            timeZone = "Europe/Berlin",
            flag = "de.webp",
            utc = "+02:00",
            weatherZone = "Munich",
            latitude = 52.52,
            longitude = 13.41,
            isCustom = true,
        )
        val now = Instant.parse("2026-12-21T12:00:00Z")

        assertNull("only the position of the time zone is known", zones.citySunTimes(custom, now))
        val times = zones.citySunTimes(custom, now, weatherLocation = LatLng(48.14, 11.58))!!
        assertEquals("08:01", clock(times.sunrise!!, "Europe/Berlin"))
        assertEquals("16:22", clock(times.sunset!!, "Europe/Berlin"))
        assertFalse(times.isPolarDay)
    }

    @Test
    fun `tells whether it is night in the city`() {
        fun mcMurdo(isCustom: Boolean) = City(
            name = "McMurdo",
            country = "Antarctica",
            timeZone = "Pacific/Auckland",
            flag = "aq.webp",
            utc = "+12:00",
            weatherZone = "McMurdo",
            latitude = -77.85,
            longitude = 166.67,
            isCustom = isCustom,
        )
        for (hour in 0L..<24) {
            val after = Duration.ofHours(hour)
            assertFalse(isNightIn(mcMurdo(isCustom = false), Instant.parse("2026-12-21T00:00:00Z") + after))
            assertTrue(isNightIn(mcMurdo(isCustom = false), Instant.parse("2026-06-21T00:00:00Z") + after))
        }
        val night = Instant.parse("2026-12-21T22:00:00Z")
        val custom = mcMurdo(isCustom = true)
        assertFalse("its place is unknown", isNightIn(custom, night))
        assertTrue(isNightIn(custom, night, weatherLocation = LatLng(48.14, 11.58)))
    }

    @Test
    fun `the sun is unknown for a city without coordinates`() {
        val tokyo = City("Tokyo", "Japan", "Asia/Tokyo", "jp.webp", "+09:00", "Tokyo")
        assertNull(zones.citySunTimes(tokyo, Instant.parse("2026-12-21T12:00:00Z")))
    }

    /** Such as a favorite of an older version that is no longer bundled. */
    @Test
    fun `the sun of a city without coordinates is that of the place of its weather`() {
        val tokyo = City("Tokyo", "Japan", "Asia/Tokyo", "jp.webp", "+09:00", "Tokyo")
        val now = Instant.parse("2026-12-21T20:00:00Z")
        val times = zones.citySunTimes(tokyo, now, weatherLocation = LatLng(35.69, 139.69))!!

        assertEquals("06:47", clock(times.sunrise!!, "Asia/Tokyo"))
    }
}
