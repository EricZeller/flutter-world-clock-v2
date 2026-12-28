package de.ericz.worldclockv2.ui.map

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.cities.PageTest
import de.ericz.worldclockv2.ui.cities.besideTheList
import de.ericz.worldclockv2.ui.cities.cityTile
import de.ericz.worldclockv2.ui.cities.customCities
import de.ericz.worldclockv2.ui.cities.favoriteNames
import de.ericz.worldclockv2.ui.cities.isPlaced
import de.ericz.worldclockv2.ui.cities.tapOnMap
import de.ericz.worldclockv2.ui.cities.window
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.shell.AppShell
import de.ericz.worldclockv2.ui.shell.ShellState
import de.ericz.worldclockv2.ui.shell.countShown
import de.ericz.worldclockv2.ui.shell.openTab
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The tab with the map in the whole app: what it shares with the other tabs and what it does not. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MapInShellTest {
    private val cairo = City(
        "Cairo", "Egypt", "Africa/Cairo", "eg.webp", "+03:00", "Cairo", latitude = 30.04, longitude = 31.24,
    )
    private val cabin = City(
        name = "Cabin",
        country = "Germany",
        timeZone = "Europe/Berlin",
        flag = "de.webp",
        utc = "+02:00",
        weatherZone = "Cabin",
        latitude = 48.0,
        longitude = 2.0,
        isCustom = true,
    )

    /** The rail and the line beside it. */
    private val besideTheRail = 81.dp
    private val mapText = "World map. The list has the same cities."

    private fun PageTest.startApp(app: TestApp, container: AppContainer = app.container) {
        setContent {
            WithDevice(app) {
                WorldClockApp(container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        waitForIdle()
    }

    private fun PageTest.openCities() {
        openTab("Cities")
        // They are sorted in the background.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun PageTest.button(label: String) = onNode(hasText(label) and hasClickAction())

    @Test
    fun `what is a favorite on the map is one in the cities, and the other way round`() = uiTest {
        startApp(TestApp(this, cities = listOf(City.Berlin, cairo)))
        openTab("Map")
        tapOnMap(cairo, center = City.Berlin)
        button("Add").performClick()
        openCities()
        assertEquals(listOf("Berlin", "Cairo"), favoriteNames())

        cityTile("Cairo").performClick()
        openTab("Map")
        tapOnMap(cairo, center = City.Berlin)
        button("Add").assertIsDisplayed()
    }

    @Test
    fun `a city deleted in the cities takes its message and its marker with it`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, tokyo), preferences = customCities(cabin))
        startApp(app)
        openTab("Map")
        tapOnMap(cabin, center = City.Berlin)
        onNodeWithText("Cabin · 12:20").assertIsDisplayed()

        openCities()
        onNode(hasContentDescription("Show menu") and isPlaced).performClick()
        button("Delete").performClick()
        openTab("Map")
        onAllNodesWithText("Cabin · 12:20").assertCountEquals(0)
        tapOnMap(cabin, center = City.Berlin)
        onAllNodesWithText("Cabin · 12:20").assertCountEquals(0)
    }

    @Test
    fun `a custom city dialog that loads slowly stays in its tab`() = uiTest {
        val app = TestApp(this)
        val storage = HeldDispatcher()
        val cities = JsonArray(listOf(City.Berlin.toJson())).toString()
        val container = AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            http = FakeWttr(),
            clock = { app.now },
            readAsset = { path -> if (path == CityRepository.CITIES_ASSET) cities else "{}" },
            preferences = FakePreferences(),
            storage = storage,
            files = storage,
        )
        startApp(app, container)
        openTab("Map")

        storage.isHeld = true
        onNodeWithContentDescription("Add custom city").performClick()
        openTab("Clocks")
        storage.isHeld = false
        waitForIdle()
        onAllNodesWithText("Add custom city").assertCountEquals(0)

        openTab("Map")
        onAllNodesWithText("Add custom city").assertCountEquals(0)
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        onNodeWithText("Add custom city").assertIsDisplayed()
    }

    @Test
    fun `after a restored backup the map begins anew`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, tokyo, cairo))
        val shell = ShellState { true }
        setAppContent(app) {
            AppShell(
                state = shell,
                settingsState = rememberSettingsPageState(),
                taps = app.taps,
                onShowAbout = {},
                onShowWidgetSettings = {},
                onShowWidgetCity = {},
            )
        }
        openTab("Map")
        tapOnMap(cairo, center = City.Berlin)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()

        openTab("Settings")
        app.store { saveFavorites(listOf(tokyo, City.Berlin)) }
        runOnUiThread { shell.onRestored() }
        openTab("Map")
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        tapOnMap(tokyo, center = tokyo)
        onNodeWithText("Tokyo · 19:20").assertIsDisplayed()
        button("Remove").assertIsDisplayed()
    }

    @Test
    fun `the map beside the list is another one with its own place and message`() = uiTest(Screen.Tablet) {
        startApp(TestApp(this, cities = listOf(City.Berlin, cairo)))
        openTab("Map")
        // To the west, slowly enough to stay there.
        window().performTouchInput {
            swipe(center, center + Offset(150.dp.toPx(), 0f), durationMillis = 2000)
        }
        tapOnMap(cairo, center = City.Berlin, left = besideTheRail)
        assertEquals("it was moved away", 0, countShown("Cairo · 13:20"))

        openCities()
        tapOnMap(cairo, center = City.Berlin, left = besideTheRail + besideTheList)
        assertEquals(1, countShown("Cairo · 13:20"))
        openTab("Map")
        assertEquals(0, countShown("Cairo · 13:20"))
        tapOnMap(cairo, center = City.Berlin, left = besideTheRail)
        assertEquals("it is still where it was moved to", 0, countShown("Cairo · 13:20"))
    }

    @Test
    fun `screen readers get from the buttons to the map, its message and the tabs`() = uiTest {
        startApp(TestApp(this, cities = listOf(City.Berlin, cairo)))
        openTab("Map")
        val buttons = listOf("Map", "Reset map view", "Add custom city")
        val tabs = listOf("Clocks", "Map", "Cities", "Settings")
        assertEquals(buttons + mapText + tabs, readingOrder())
        tapOnMap(cairo, center = City.Berlin)
        assertEquals(buttons + mapText + listOf("Cairo · 13:20", "Add") + tabs, readingOrder())
    }

    @Test
    fun `screen readers get from the rail to the page and there to the map last`() = uiTest(Screen.Tablet) {
        startApp(TestApp(this, cities = listOf(City.Berlin, cairo)))
        openTab("Map")
        val tabs = listOf("Clocks", "Map", "Cities", "Settings")
        val page = listOf("Map", "Reset map view", "Add custom city", mapText)
        assertEquals(tabs + page, readingOrder())
        tapOnMap(cairo, center = City.Berlin, left = besideTheRail)
        assertEquals(tabs + page + listOf("Cairo · 13:20", "Add"), readingOrder())

        openCities()
        val order = readingOrder()
        assertEquals("$order", tabs + listOf("Cities", "Sort by", "Add custom city"), order.take(7))
        assertEquals("$order", mapText, order.last())
        tapOnMap(cairo, center = City.Berlin, left = besideTheRail + besideTheList)
        assertEquals(order + listOf("Cairo · 13:20", "Add"), readingOrder())
    }
}
