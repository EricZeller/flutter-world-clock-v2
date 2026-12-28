package de.ericz.worldclockv2.ui.map

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.cities.PageTest
import de.ericz.worldclockv2.ui.cities.customCities
import de.ericz.worldclockv2.ui.cities.isPlaced
import de.ericz.worldclockv2.ui.cities.window
import de.ericz.worldclockv2.ui.components.assertBounds
import de.ericz.worldclockv2.ui.components.mediumEdges
import de.ericz.worldclockv2.ui.components.narrowEdges
import de.ericz.worldclockv2.ui.components.phoneEdges
import de.ericz.worldclockv2.ui.components.screenEdges
import de.ericz.worldclockv2.ui.shell.openTab
import java.time.Instant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tab with the map has its parts and its cities where the Flutter app has them. The numbers are the
 * bounds in pixels that a screen reader got from the Flutter app on an emulator, with these cities at this
 * time, and the city is the one that a tap at the same place found there.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapLayoutTest {
    private val bergdorf = City(
        name = "Bergdorf",
        country = "Australia",
        timeZone = "Australia/Eucla",
        flag = "au.webp",
        utc = "+08:45",
        weatherZone = "Bergdorf, Australia",
        latitude = -31.7167,
        longitude = 128.8667,
        isCustom = true,
    )
    private val stored = favorites(
        LogicData.city("Berlin"),
        LogicData.city("Honolulu").withLabel("Mama"),
        LogicData.city("Havana"),
        LogicData.city("Kathmandu"),
        LogicData.city("Reykjavik"),
        bergdorf,
    ) + customCities(bergdorf) + mapOf(
        PrefKeys.USE_CUSTOM_COLOR to true,
        PrefKeys.COLOR_INDEX to 8L,
        PrefKeys.CUSTOM_COLOR to (seedColors[8].toLong() and 0xffffffffL),
    )

    private fun PageTest.openMap(tab: String, edges: WindowInsetsCompat) {
        val start = Instant.parse("2026-12-28T06:35:00Z")
        val app = TestApp(this, cities = LogicData.cities, preferences = stored, start = start)
        app.insets = edges
        setContent {
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        waitForIdle()
        openTab(tab)
    }

    private fun PageTest.title() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and isPlaced)

    private fun PageTest.map(text: String = "World map. The list has the same cities.") =
        onNodeWithContentDescription(text)

    private fun PageTest.button(label: String) = onNode(hasText(label) and hasClickAction())

    /** Where the reference pictures were tapped. */
    private fun PageTest.tapThere() {
        window().performTouchInput { click(percentOffset(0.5f, 0.33f)) }
        waitForIdle()
    }

    @Test
    fun `on a phone`() = uiTest {
        openMap("Map", phoneEdges)
        title().assertBounds(472, 162, 608, 241)
        onNodeWithContentDescription("Reset map view").assertBounds(828, 139, 954, 265)
        onNodeWithContentDescription("Add custom city").assertBounds(954, 139, 1080, 265)
        map().assertBounds(0, 275, 1080, 2400)
        screenshot("map-en-light-12", window())
        tapThere()
        onNodeWithText("Prague · 07:35").assertIsDisplayed()
        button("Add").assertBounds(852, 1985, 1020, 2111)
        screenshot("map-en-light-12b", window())
    }

    @Test
    fun `on a phone in German in the dark`() = uiTest(language = "de", isDark = true) {
        openMap("Karte", phoneEdges)
        title().assertBounds(455, 162, 625, 241)
        onNodeWithContentDescription("Kartenansicht zurücksetzen").assertBounds(828, 139, 954, 265)
        onNodeWithContentDescription("Eigene Stadt hinzufügen").assertBounds(954, 139, 1080, 265)
        map("Weltkarte. Die Liste hat dieselben Städte.").assertBounds(0, 275, 1080, 2400)
        screenshot("map-de-dark-12", window())
        tapThere()
        onNodeWithText("Prag · 07:35").assertIsDisplayed()
        button("Hinzufügen").assertBounds(740, 1985, 1020, 2111)
        screenshot("map-de-dark-12b", window())
    }

    @Test
    fun `on a narrow phone with large letters`() = uiTest(Screen.Narrow, fontScale = 2f) {
        openMap("Map", narrowEdges)
        title().assertBounds(329, 110, 511, 217)
        onNodeWithContentDescription("Reset map view").assertBounds(588, 101, 714, 227)
        onNodeWithContentDescription("Add custom city").assertBounds(714, 101, 840, 227)
        map().assertBounds(0, 237, 840, 1680)
        screenshot("map-en-320-font2-12", window())
        tapThere()
        onNodeWithText("Berlin · 07:35").assertIsDisplayed()
        button("Remove").assertBounds(437, 1181, 780, 1307)
        screenshot("map-en-320-font2-12b", window())
    }

    @Test
    fun `beside the rail`() = uiTest(Screen.Medium) {
        openMap("Map", mediumEdges)
        title().assertBounds(957, 160, 1093, 239)
        onNodeWithContentDescription("Reset map view").assertBounds(1586, 137, 1712, 263)
        onNodeWithContentDescription("Add custom city").assertBounds(1712, 137, 1838, 263)
        map().assertBounds(213, 273, 1838, 2362)
        screenshot("map-en-700-12", window())
        tapThere()
        onNodeWithText("Luxembourg · 07:35").assertIsDisplayed()
        button("Add").assertBounds(1610, 2052, 1778, 2178)
        screenshot("map-en-700-12b", window())
    }

    @Test
    fun `on a phone in landscape`() = uiTest(Screen.Landscape) {
        openMap("Map", screenEdges(statusBar = 63, navigationBar = 63))
        title().assertBounds(1238, 97, 1374, 176)
        onNodeWithContentDescription("Reset map view").assertBounds(2148, 74, 2274, 200)
        onNodeWithContentDescription("Add custom city").assertBounds(2274, 74, 2400, 200)
        map().assertBounds(213, 210, 2400, 1080)
        screenshot("map-en-land-12", window())
        tapThere()
        onNodeWithText("Reykjavik · 06:35").assertIsDisplayed()
        button("Remove").assertBounds(2116, 865, 2340, 991)
        screenshot("map-en-land-12b", window())
    }

    @Test
    fun `on a tablet`() = uiTest(Screen.Tablet) {
        openMap("Map", screenEdges(statusBar = 85, navigationBar = 121))
        title().assertBounds(1309, 111, 1413, 171)
        onNodeWithContentDescription("Reset map view").assertBounds(2368, 93, 2464, 189)
        onNodeWithContentDescription("Add custom city").assertBounds(2464, 93, 2560, 189)
        map().assertBounds(162, 197, 2560, 1600)
        screenshot("map-en-tablet-12", window())
        tapThere()
        onNodeWithText("Brussels · 07:35").assertIsDisplayed()
        button("Add").assertBounds(2386, 1364, 2514, 1460)
        screenshot("map-en-tablet-12b", window())
    }
}
