package de.ericz.worldclockv2.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.model.MoonPhase
import de.ericz.worldclockv2.model.UvRisk
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.resourcesIn
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Port of test/utils/weather_labels_test.dart. */
@RunWith(AndroidJUnit4::class)
class WeatherTextsTest {
    @Test
    fun `the UV index names its risk level`() {
        val en = resourcesIn("en")
        assertEquals(
            listOf("0 · low", "3 · moderate", "6 · high", "8 · very high", "11 · extreme"),
            listOf(0, 3, 6, 8, 11).map { uvIndexText(en, it) },
        )
        val de = resourcesIn("de")
        assertEquals(
            listOf("2 · niedrig", "5 · mäßig", "7 · hoch", "10 · sehr hoch", "14 · extrem"),
            listOf(2, 5, 7, 10, 14).map { uvIndexText(de, it) },
        )
    }

    @Test
    fun `the moon phase is translated`() {
        val de = resourcesIn("de")
        assertEquals(
            listOf(
                "Neumond", "Zunehmende Sichel", "Erstes Viertel", "Zunehmender Mond",
                "Vollmond", "Abnehmender Mond", "Letztes Viertel", "Abnehmende Sichel",
            ),
            MoonPhase.entries.map { moonPhaseText(de, it) },
        )
        assertEquals("Full moon · 98%", moonPhaseText(resourcesIn("en"), MoonPhase.FullMoon, illumination = 98))
    }

    @Test
    fun `every language names every phase and risk level`() {
        for (language in LogicData.languages) {
            val resources = resourcesIn(language)
            val names = MoonPhase.entries.map { moonPhaseText(resources, it) }.toSet()
            val risks = listOf(0, 3, 6, 8, 11).map { uvIndexText(resources, it).substringAfter(" · ") }.toSet()
            assertEquals(language, MoonPhase.entries.size, names.size)
            assertEquals(language, UvRisk.entries.size, risks.size)
        }
    }

    @Test
    fun `tells why there is no weather`() {
        val en = resourcesIn("en")
        assertEquals("Loading...", weatherStatusText(en, failure = null, isLoading = true))
        assertEquals("Loading...", weatherStatusText(en, WeatherFailure.Server, isLoading = true))
        assertEquals("Weather unavailable", weatherStatusText(en, WeatherFailure.Server, isLoading = false))
        assertEquals("Connection error", weatherStatusText(en, WeatherFailure.Network, isLoading = false))
        assertEquals("Connection error", weatherStatusText(en, failure = null, isLoading = false))
    }
}
