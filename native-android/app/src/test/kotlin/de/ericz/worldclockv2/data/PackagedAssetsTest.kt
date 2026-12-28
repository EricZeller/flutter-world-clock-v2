package de.ericz.worldclockv2.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.ZoneRules
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.time.utcOffset
import de.ericz.worldclockv2.util.PlaceNames
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the app loads from its APK. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PackagedAssetsTest {
    private val assets = ApplicationProvider.getApplicationContext<Context>().assets
    private val zones = TimeZones.load(assets)

    @Test
    fun `the time zones are packaged`() {
        assertEquals(LogicData.timeZones.names, zones.names)
        assertEquals(401, zones.names.size)
    }

    @Test
    fun `the names of every language are packaged`() {
        val munich = LogicData.city("Munich")
        val names = LogicData.languages.map { PlaceNames.load(assets, it, zones) }

        assertEquals(
            listOf("Munich", "München", "Múnich", "Munich", "Munique"),
            names.map { it.name(munich) },
        )
        assertEquals(
            listOf("Germany", "Deutschland", "Alemania", "Allemagne", "Alemanha"),
            names.map { it.country(munich) },
        )
        assertEquals("Germany", PlaceNames.load(assets, "it", zones).country(munich))
    }

    /** Up to version 1.4 the app offered Kyiv in this zone as well, and stored it with the city. */
    @Test
    fun `Europe-Kyiv is another name of Europe-Kiev`() {
        for ((now, offset) in listOf("2026-01-15T09:00:00Z" to 2L, "2026-07-01T09:00:00Z" to 3L)) {
            assertEquals(now, Duration.ofHours(offset), zones.utcOffset("Europe/Kyiv", Instant.parse(now)))
        }
        assertFalse("it is not offered twice", "Europe/Kyiv" in zones.names)
    }

    @Test
    fun `unknown zones fall back to UTC instead of throwing`() {
        assertEquals(ZoneRules.Utc, zones.find("Mars/Olympus_Mons"))
        val now = Instant.parse("2026-01-01T09:00:00Z")
        assertEquals("09:00", zones.formatTime("Mars/Olympus_Mons", now, use24Hour = true, showSeconds = false))
    }
}
