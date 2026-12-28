package de.ericz.worldclockv2.ui.cities

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.shell.AppShell
import de.ericz.worldclockv2.ui.shell.ShellState
import de.ericz.worldclockv2.ui.shell.countShown
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The tests of test/pages/app_shell_test.dart that are about the page of the cities. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CitiesInShellTest {
    private lateinit var view: View

    private fun PageTest.showShell(
        app: TestApp,
        container: AppContainer = app.container,
        isOpen: () -> Boolean = { true },
    ) = setContent {
        WithDevice(app) {
            view = LocalView.current
            if (isOpen()) WorldClockApp(container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
        }
    }

    /** The services of [app] with Berlin and Tokyo, where everything stored goes through [storage]. */
    private fun containerWith(
        storage: HeldDispatcher,
        app: TestApp,
        preferences: Map<String, Any> = emptyMap(),
    ): AppContainer {
        val cities = JsonArray(listOf(City.Berlin, tokyo).map(City::toJson)).toString()
        val stored = preferences.map { (key, value) -> FlutterPreferences.PREFIX + key to value }
        return AppContainer(
            context = ApplicationProvider.getApplicationContext<Context>(),
            http = FakeWttr(),
            clock = { app.now },
            readAsset = { path -> if (path == CityRepository.CITIES_ASSET) cities else "{}" },
            preferences = FakePreferences(*stored.toTypedArray()),
            storage = storage,
            files = storage,
        )
    }

    private fun PageTest.openTab(label: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun PageTest.openCities() {
        openTab("Cities")
        // They are sorted in the background.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `beside the rail a checked city keeps its place`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, cities = manyCities)
        showShell(app)
        openCities()
        scrollList(400.dp)
        val before = cityTile("City 05").top().value
        cityTile("City 05").performClick()
        waitForIdle()
        assertTrue(isFavorite("City 05"))
        assertEquals(before, cityTile("City 05").top().value, 0.5f)
    }

    /** The clocks stay composed meanwhile, and to them it is the same city whatever it is called. */
    @Test
    fun `beside the rail a new name is shown everywhere at once and goes again`() = uiTest(Screen.Tablet) {
        showShell(TestApp(this))
        assertEquals("in the overview and beside it", 2, countShown("Berlin"))
        openCities()
        rename("Berlin", "Oma")
        assertEquals(listOf("Oma"), favoriteNames())
        assertEquals(listOf("Oma", "Tokyo"), listedNames())
        openTab("Clocks")
        assertEquals(2, countShown("Oma"))
        assertEquals(0, countShown("Berlin"))

        openCities()
        rename("Oma", "")
        assertEquals(listOf("Berlin", "Tokyo"), listedNames())
        openTab("Clocks")
        assertEquals(2, countShown("Berlin"))
        assertEquals(0, countShown("Oma"))
    }

    @Test
    fun `a city deleted beside the map does not come back`() = uiTest(Screen.Tablet) {
        val cabin = City(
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
        showShell(
            TestApp(this, cities = listOf(City.Berlin, tokyo, newYork), preferences = customCities(cabin)),
        )
        openCities()
        // Beside the rail, the list and the lines that part them.
        tapOnMap(cabin, center = City.Berlin, left = (80 + 1 + 380 + 1).dp)
        onNodeWithText("Cabin · 12:20").assertIsDisplayed()
        onNodeWithText("Add").assertIsDisplayed()

        onNode(hasContentDescription("Show menu") and isPlaced).performClick()
        onNode(hasText("Delete") and hasClickAction()).performClick()
        waitForIdle()
        onAllNodesWithText("Cabin · 12:20").assertCountEquals(0)
        onAllNodesWithText("Cabin").assertCountEquals(0)
        assertEquals(listOf("Berlin"), favoriteNames())
    }

    @Test
    fun `a custom city dialog that loads slowly stays in its tab`() = uiTest {
        val app = TestApp(this)
        val storage = HeldDispatcher()
        showShell(app, containerWith(storage, app))
        openCities()

        storage.isHeld = true
        onNodeWithContentDescription("Add custom city").performClick()
        openTab("Clocks")
        storage.isHeld = false
        waitForIdle()
        onAllNodesWithText("Add custom city").assertCountEquals(0)

        openTab("Cities")
        onAllNodesWithText("Add custom city").assertCountEquals(0)
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        onNodeWithText("Add custom city").assertIsDisplayed()
    }

    @Test
    fun `a city still being saved when the tab is changed comes to the clocks`() = uiTest {
        val app = TestApp(this)
        val storage = HeldDispatcher()
        showShell(app, containerWith(storage, app))
        openCities()

        storage.isHeld = true
        cityTile("Tokyo").performClick()
        openTab("Clocks")
        onNodeWithContentDescription("City 1 of 2").assertDoesNotExist()
        storage.isHeld = false
        waitForIdle()
        onNodeWithContentDescription("City 1 of 2").assertIsDisplayed()
    }

    /** It is stored in several steps, of which none may be lost. */
    @Test
    fun `a custom city still being deleted when the app is closed is deleted from everything stored`() = uiTest {
        val app = TestApp(this)
        val storage = HeldDispatcher()
        val home = custom(country = "Japan", flag = "jp.webp", name = "Home")
        val container = containerWith(storage, app, customCities(home) + favorites(home, tokyo))
        container.cities.saveWidgetCity(7, home)
        var isOpen by mutableStateOf(true)
        showShell(app, container) { isOpen }
        openCities()

        storage.isHeld = true
        onNode(hasContentDescription("Show menu") and isPlaced).performClick()
        onNode(hasText("Delete") and hasClickAction()).performClick()
        waitForIdle()
        isOpen = false
        waitForIdle()
        storage.isHeld = false
        waitForIdle()
        assertEquals(listOf(tokyo), container.cities.loadFavorites())
        assertEquals(emptyList<City>(), container.cities.loadCustomCities())
        assertEquals(emptyMap<Int, City>(), container.cities.loadWidgetCities())
    }

    @Test
    fun `a restored backup clears the search`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, tokyo, newYork))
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
        openCities()
        search("New")
        assertEquals(listOf("New York"), listedNames())
        openTab("Settings")
        app.store { saveFavorites(listOf(newYork, City.Berlin, tokyo)) }
        shell.onRestored()
        openCities()
        onAllNodes(hasSetTextAction() and hasText("New")).assertCountEquals(0)
        assertEquals(listOf("New York", "Berlin", "Tokyo"), favoriteNames())
        assertEquals(listOf("Berlin", "New York", "Tokyo"), listedNames())
    }

    /** What a screen reader gets for the node. The answer for one it must not know has no text. */
    private fun SemanticsNode.spoken(): String? {
        val info = view.accessibilityNodeProvider.createAccessibilityNodeInfo(id)
        return (info?.contentDescription ?: info?.text)?.toString()
    }

    @Test
    fun `screen readers do not get to the clocks behind the cities`() = uiTest {
        showShell(TestApp(this))
        fun nodes() = onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("Show all cities" in nodes().map { it.spoken() })

        openCities()
        onNode(hasContentDescription("Show all cities")).assertExists("the clocks are still there")
        val (shown, hidden) = nodes().partition { it.layoutInfo.isPlaced }
        assertTrue("Manage cities" in shown.map { it.spoken() })
        assertEquals(emptyList<String>(), hidden.mapNotNull { it.spoken() })
    }

    /** Runs what it is given at once, or only when it is not held anymore. */
    private class HeldDispatcher : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()
        var isHeld = false
            set(value) {
                field = value
                while (!field && waiting.isNotEmpty()) waiting.removeFirst().run()
            }

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (isHeld) waiting += block else block.run()
        }
    }
}
