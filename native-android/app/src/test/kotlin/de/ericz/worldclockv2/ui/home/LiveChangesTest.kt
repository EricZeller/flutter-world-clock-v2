package de.ericz.worldclockv2.ui.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.shell.AppShell
import de.ericz.worldclockv2.ui.shell.ShellState
import de.ericz.worldclockv2.ui.shell.Tab
import de.ericz.worldclockv2.ui.shell.tab
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What changes on open pages without a restart. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LiveChangesTest : HomePageTesting() {
    @Test
    fun `every setting changes the page that is shown at once`() = uiTest {
        // With coordinates.
        val app = TestApp(this, cities = listOf(LogicData.city("Berlin"), LogicData.city("Tokyo")))
        show(app)
        fun count(matcher: SemanticsMatcher) =
            onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

        /** [old] is on the page before the [change] and [new] after it. */
        fun check(old: SemanticsMatcher? = null, new: SemanticsMatcher? = null, change: () -> Unit) {
            old?.let { assertEquals("${it.description} before", 1, count(it)) }
            new?.let { assertEquals("${it.description} before", 0, count(it)) }
            runOnIdle(change)
            waitForIdle()
            old?.let { assertEquals("${it.description} afterwards", 0, count(it)) }
            new?.let { assertEquals("${it.description} afterwards", 1, count(it)) }
        }

        val settings = app.container.settings
        check(old = sunTimes) { settings.setShowSunTimes(false) }
        check(old = hasText("Last quarter · 53%")) { settings.setShowMoonPhase(false) }
        check(textLike("""\d\d:\d\d:\d\d"""), textLike("""\d\d:\d\d:\d\d PM""")) {
            settings.setUse24Hour(false)
        }
        check(textLike("""\d\d:\d\d:\d\d PM"""), textLike("""\d\d:\d\d PM""")) {
            settings.setShowSeconds(false)
        }
        check(textLike("""Local time: \d\d:\d\d [AP]M"""), textLike("""Local time: \d\d:\d\d:\d\d [AP]M""")) {
            settings.setShowSecondsLocal(true)
        }
        check(hasText("☁️ Cloudy +20°C"), hasText("☁️ Cloudy +68°F")) {
            settings.setUseFahrenheit(true)
        }
        check(old = hasText("Time difference")) { settings.setShowTimeDiff(false) }
        check(old = hasText("Calendar week")) { settings.setShowCalendarWeek(false) }
        check(new = hasText("Day of year")) { settings.setShowDayOfYear(true) }
        check(new = hasText("UTC offset")) { settings.setShowUtcOffset(true) }
        check(new = hasText("IANA time zone")) { settings.setShowIanaZone(true) }
        check(new = hasText("Coordinates")) { settings.setShowCoordinates(true) }
        check(old = hasText("Germany, UTC+02:00")) { settings.setShowMoreInfo(false) }
        assertEquals("all of the extra info", 0, count(hasText("Coordinates")))
        check(hasContentDescription("Show all cities"), hasContentDescription("Show one city")) {
            settings.setHomeOverview(true)
        }
    }

    @Test
    fun `another language relabels all tabs and the widgets and asks for translated weather`() = uiTest {
        val app = TestApp(this, preferences = favorites(tokyo))
        val tabs = ShellState(confirmLeaveSettings = { true })
        var language by mutableStateOf("en")
        setAppContent(app) {
            DeviceConfigurationOverride(DeviceConfigurationOverride.Locales(LocaleList(language))) {
                CompositionLocalProvider(LocalPlaceNames provides app.container.placeNames(language)) {
                    AppShell(tabs, rememberSettingsPageState(), app.taps, {}, {}, {})
                }
            }
        }
        fun select(tab: Tab) {
            runOnIdle { tabs.select(tab) }
            waitForIdle()
        }
        // All of them are open while the language changes.
        select(Tab.Cities)
        assertShown("Your cities")
        select(Tab.Settings)
        assertShown("24-hour clock")
        select(Tab.Clocks)
        assertShown("Tokyo", "☁️ Cloudy +20°C")
        for (label in listOf("Clocks", "Map", "Cities", "Settings")) tab(label).assertIsDisplayed()
        assertEquals("Tokyo", app.widgets.current["city"])

        language = "de"
        assertShown("Tokio", "☁️ Wolkig +20°C")
        for (label in listOf("Uhren", "Karte", "Städte", "Einstellungen")) tab(label).assertIsDisplayed()
        assertEquals(listOf("format=j1", "format=j1&lang=de"), app.wttr.requests.map { it.query }.distinct())
        assertEquals("Tokio", app.widgets.current["city"])
        assertEquals("☁️ Wolkig +20°C", app.widgetWeather()[2])
        select(Tab.Cities)
        assertShown("Deine Städte")
        select(Tab.Settings)
        assertShown("24-Stunden-Format")
    }
}
