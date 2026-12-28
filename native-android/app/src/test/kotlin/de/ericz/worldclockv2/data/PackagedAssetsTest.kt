package de.ericz.worldclockv2.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.ZoneRules
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.util.PlaceNames
import java.time.Instant
import org.junit.Assert.assertEquals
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

    @Test
    fun `unknown zones fall back to UTC instead of throwing`() {
        assertEquals(ZoneRules.Utc, zones.find("Mars/Olympus_Mons"))
        assertEquals(
            "09:00",
            zones.formatTime(
                "Mars/Olympus_Mons", Instant.parse("2026-01-01T09:00:00Z"), use24Hour = true, showSeconds = false,
            ),
        )
    }
}
