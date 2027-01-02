package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.time.ZoneRules
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.time.listedUtcOffset
import de.ericz.worldclockv2.time.utcOffset
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** If one of these fails, run: dart run tool/generate_time_zones.dart */
class TimeZoneAssetsTest {
    private val zones = LogicData.timeZones
    private val cities = LogicData.cities
    private val countryZones =
        CountryZone.parseAll(repositoryFile("assets/data/country_zones.json").readText())

    private fun offset(zone: String, now: String): Duration {
        assertTrue(zone, zone in zones.names)
        return zones.utcOffset(zone, Instant.parse(now))
    }

    private fun hours(hours: Long) = Duration.ofHours(hours)

    @Test
    fun `every bundled city has a time zone in the shipped database`() {
        assertEquals(emptyList<Any>(), cities.filter { it.timeZone !in zones.names })
    }

    /**
     * Custom cities without a bundled city in their zone get the same, see
     * [listedUtcOffset]. The year is utcYear of tool/generate_time_zones.dart.
     */
    @Test
    fun `every bundled city lists the offset of 1 July as its utc`() {
        val year = Instant.parse("2027-01-01T00:00:00Z")
        val wrong = cities.filter { it.utc != zones.listedUtcOffset(it.timeZone, year) { Duration.ZERO } }
        assertEquals(emptyList<String>(), wrong.map { "${it.name} (${it.timeZone}): ${it.utc}" })
    }

    // The time zones of the countries

    @Test
    fun `the zones of the countries are all in the shipped database`() {
        val missing = countryZones.mapValues { (_, zonesOf) -> zonesOf.map { it.timeZone } - zones.names }
        assertEquals(emptyMap<String, Any>(), missing.filterValues { it.isNotEmpty() })
    }

    @Test
    fun `zones exist for every country of the bundled cities`() {
        val codes = cities.map { CountryZone.countryCode(it.flag) }.toSet()
        assertEquals(
            "Kosovo has no zone of its own in the tz database and offers the zone of its city",
            setOf("xk"),
            codes - countryZones.keys,
        )
        assertEquals("only countries of the app are bundled", emptySet<String>(), countryZones.keys - codes)
    }

    @Test
    fun `the zones of a country include those of its bundled cities`() {
        val missing = cities.filter { city ->
            val offered = countryZones[CountryZone.countryCode(city.flag)] ?: return@filter false
            offered.none { it.timeZone == city.timeZone }
        }
        assertEquals(
            "an alias such as Europe/Kyiv is listed under the name its cities use, Europe/Kiev",
            emptyList<Any>(),
            missing,
        )
    }

    @Test
    fun `offer all zones of large countries`() {
        fun zonesOf(code: String) = countryZones.getValue(code).map { it.timeZone }

        val canada = listOf("America/Vancouver", "America/Toronto", "America/Halifax", "America/St_Johns")
        assertTrue(zonesOf("ca").containsAll(canada))
        assertTrue(zonesOf("au").containsAll(listOf("Australia/Perth", "Australia/Sydney")))
        val russia = listOf("Europe/Moscow", "Asia/Novosibirsk", "Asia/Vladivostok")
        assertTrue(zonesOf("ru").containsAll(russia))
        assertTrue(zonesOf("us").size > 20)
        assertEquals(listOf("Asia/Hong_Kong"), zonesOf("hk"))
        assertEquals(setOf("Europe/Kiev", "Europe/Simferopol"), zonesOf("ua").toSet())
    }

    @Test
    fun `fold zones that have had the same time since 1981`() {
        val germany = countryZones.getValue("de").single()
        assertEquals("Europe/Berlin", germany.timeZone)
        assertEquals("the only zone of a country needs no comment", "", germany.comment)
        assertEquals(mapOf("Europe/Busingen" to "Busingen"), germany.sameTime)

        val newYork = countryZones.getValue("us").single { it.timeZone == "America/New_York" }
        assertEquals("Eastern (most areas)", newYork.comment)
        assertTrue(newYork.sameTime.keys.containsAll(listOf("America/Detroit", "America/Kentucky/Louisville")))
        assertEquals(
            "Ceuta had other rules until the 1980s",
            listOf("Europe/Madrid", "Africa/Ceuta", "Atlantic/Canary"),
            countryZones.getValue("es").map { it.timeZone },
        )
    }

    /** Custom cities may have been saved with them. */
    @Test
    fun `keep the folded zones in the shipped database`() {
        val offered = countryZones.values.flatten().map { it.timeZone }.toSet()
        for (zone in countryZones.values.flatten()) {
            for (name in zone.sameTime.keys) {
                assertTrue("$name is shipped", name in zones.names)
                assertTrue("$name is not offered as well", name !in offered)
                val folded = zones.find(name)
                val shown = zones.find(zone.timeZone)
                // The offsets only change at transitions, so comparing them at
                // every transition of both zones covers all instants.
                val instants = folded.transitionAt + shown.transitionAt +
                    Instant.parse("2000-01-01T00:00:00Z").toEpochMilli()
                assertTrue(
                    "$name is the same as ${zone.timeZone}",
                    instants.all { folded.ruleAt(it).offset == shown.ruleAt(it).offset },
                )
            }
        }
    }

    @Test
    fun `zones have the coordinates of their principal location`() {
        for (zone in countryZones.values.flatten()) {
            assertTrue(zone.timeZone, zone.latitude in -90.0..90.0)
            assertTrue(zone.timeZone, zone.longitude in -180.0..180.0)
        }
        val perth = countryZones.getValue("au").single { it.timeZone == "Australia/Perth" }
        assertEquals(-31.95, perth.latitude, 0.01)
        assertEquals(115.85, perth.longitude, 0.01)
        assertEquals("Western Australia (most areas)", perth.comment)
    }

    // The rules

    @Test
    fun `alias zones keep their daylight saving rules`() {
        val summer = "2026-07-01T00:00:00Z"
        val winter = "2026-01-15T00:00:00Z"

        assertEquals(hours(2), offset("Europe/Stockholm", summer))
        assertEquals(hours(1), offset("Europe/Amsterdam", winter))
        assertEquals(hours(3), offset("Europe/Kiev", summer))
        assertEquals(Duration.ZERO, offset("Africa/Accra", summer))
        assertEquals(hours(-4), offset("America/St_Lucia", winter))
        assertEquals(hours(-4), offset("America/New_York", summer))
        assertEquals(hours(11), offset("Australia/Sydney", winter))
    }

    @Test
    fun `a custom city saved with Europe-Busingen keeps its time`() {
        fun time(zone: String, now: String) =
            zones.formatTime(zone, Instant.parse(now), use24Hour = true, showSeconds = false)

        for (now in listOf("2026-01-15T09:00:00Z", "2026-07-01T09:00:00Z")) {
            assertEquals(time("Europe/Berlin", now), time("Europe/Busingen", now))
        }
        assertEquals("Europe/Busingen", zones.find("Europe/Busingen").name)
        assertEquals("11:00", time("Europe/Busingen", "2026-07-01T09:00:00Z"))
    }

    /** If this fails, the asset is older than tzdata 2026e, see tool/generate_time_zones.dart. */
    @Test
    fun `the shipped database has the 2026 rules of western Canada`() {
        val december = "2026-12-01T00:00:00Z"

        assertEquals(hours(-7), offset("America/Vancouver", december))
        assertEquals(hours(-6), offset("America/Edmonton", december))
        assertEquals(hours(-5), offset("America/Winnipeg", december))
        assertEquals(hours(-6), offset("America/Inuvik", december))
        assertEquals(hours(1), offset("Europe/Berlin", december))
    }

    @Test
    fun `the shipped database keeps Cuba on summer time until November 2027`() {
        assertEquals(hours(-4), offset("America/Havana", "2026-12-01T00:00:00Z"))
        assertEquals(hours(-5), offset("America/Havana", "2027-12-01T00:00:00Z"))
    }

    @Test
    fun `UTC needs no zone of its own`() {
        assertEquals(ZoneRules.Utc, zones.find("UTC"))
    }
}
