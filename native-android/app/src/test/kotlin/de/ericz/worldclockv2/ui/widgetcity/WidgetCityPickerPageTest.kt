package de.ericz.worldclockv2.ui.widgetcity

import android.content.SharedPreferences
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareAfter
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.widget.WidgetColors
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetCityPickerPageTest {
    private var isDone = false
    private var isShown by mutableStateOf(true)
    private lateinit var view: View
    private lateinit var colors: ColorScheme

    private fun AndroidComposeUiTest<ComponentActivity>.showPicker(app: TestApp, widgetId: Int = 5): TestApp {
        setAppContent(app) {
            view = LocalView.current
            colors = MaterialTheme.colorScheme
            if (isShown) WidgetCityPickerPage(widgetId, onDone = { isDone = true })
        }
        return app
    }

    private val TestApp.storedWidgetCities: String
        get() = stored.values["flutter.${CityRepository.WIDGET_CITIES}"].toString()

    private fun widgetCity(widgetId: Int, city: City) =
        CityRepository.WIDGET_CITIES to JsonObject(mapOf("$widgetId" to city.toJson())).toString()

    /** Whether the city is the marked one, in each list it is in. */
    private fun AndroidComposeUiTest<ComponentActivity>.isMarked(name: String): Boolean =
        onAllNodesWithText(name).fetchSemanticsNodes()
            .map { it.config.getOrNull(SemanticsProperties.Selected) == true }.distinct().single()

    @Test
    fun `lists the favorites first and marks the widget city`() = uiTest {
        showPicker(TestApp(this, preferences = favorites(tokyo)))
        onNodeWithText("City for this widget").assertIsDisplayed()
        onNodeWithText("Your cities").assertIsDisplayed()
        onNodeWithText("All cities").assertIsDisplayed()
        onNodeWithContentDescription("Back").assertDoesNotExist()
        assertEquals("the app bar", colors.primaryContainer, onRoot().captureToImage().toPixelMap()[2, 2])
        onAllNodesWithText("Tokyo").assertCountEquals(2)
        assertTrue("a new widget shows the first favorite", isMarked("Tokyo"))
        assertEquals(false, isMarked("Berlin"))
    }

    @Test
    fun `shows and finds the countries in the app language`() = uiTest(language = "de") {
        showPicker(TestApp(this))
        // Berlin is a favorite and one of all cities.
        onAllNodesWithText("Deutschland, UTC+02:00").assertCountEquals(2)

        val field = onNode(hasSetTextAction() and hasText("Stadt oder Land suchen"))
        field.performTextInput("deutschland")
        onNodeWithText("1 Treffer").assertExists()
        onNodeWithText("Berlin").assertIsDisplayed()
        onNodeWithText("Tokio").assertDoesNotExist()
        onNodeWithText("Deine Städte").assertDoesNotExist()
        onNodeWithText("Alle Städte").assertDoesNotExist()
        onNode(hasSetTextAction() and hasText("deutschland")).assertExists()
    }

    @Test
    fun `lists custom cities first and all others by their name`() = uiTest {
        val village = City(
            name = "Zell", country = "", timeZone = "Europe/Berlin", flag = "", utc = "+02:00",
            weatherZone = "Zell", isCustom = true,
        )
        // Versions up to 1.14 could store a city twice, which is loaded once.
        val twice = JsonArray(listOf(village.toJson(), village.toJson())).toString()
        showPicker(
            TestApp(
                this,
                cities = listOf(tokyo, newYork, City.Berlin),
                preferences = mapOf(CityRepository.CUSTOM_CITIES to twice),
            ),
        )
        val names = onAllNodes(hasText("UTC", substring = true)).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].first().text }
        assertEquals(listOf("Berlin", "Zell", "Berlin", "New York", "Tokyo"), names)
    }

    @Test
    fun `sorting the cities and preparing the search do not hold up the page`() = uiTest {
        val tasks = ArrayDeque<Runnable>()
        val container = AppContainer(
            context = checkNotNull(activity).applicationContext,
            http = FakeWttr(),
            readAsset = { JsonArray(listOf(tokyo, City.Berlin).map(City::toJson)).toString() },
            preferences = FakePreferences(),
            storage = Dispatchers.Unconfined,
            files = Dispatchers.Unconfined,
            computation = object : CoroutineDispatcher() {
                override fun dispatch(context: CoroutineContext, block: Runnable) {
                    tasks += block
                }
            },
        )
        setAppContent(TestApp(this)) {
            CompositionLocalProvider(LocalAppContainer provides container) {
                WidgetCityPickerPage(widgetId = 5, onDone = {})
            }
        }
        waitForIdle()
        onAllNodesWithText("Berlin").assertCountEquals(0)
        assertEquals("the cities are being sorted", 1, tasks.size)

        runOnUiThread { tasks.removeFirst().run() }
        waitForIdle()
        onAllNodesWithText("Berlin").assertCountEquals(2)
        onAllNodesWithText("Tokyo").assertCountEquals(1)
        assertEquals("the search is prepared before anything is typed", 1, tasks.size)
    }

    @Test
    fun `choosing a city saves it and ends the configuration`() = uiTest {
        val app = TestApp(this)
        val widget = app.widgets.place()
        showPicker(app, widget)
        onNodeWithText("Tokyo").performClick()
        waitForIdle()
        assertTrue(isDone)
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(view).lastHapticFeedbackPerformed())
        assertTrue(app.storedWidgetCities.contains("\"$widget\":"))
        assertEquals("Tokyo", app.widgets.current["city_$widget"])
        assertEquals("Berlin", app.widgets.current["city"])
        assertEquals("at once, and again with the weather", 2, app.widgets.updates)
    }

    @Test
    fun `a slow download delays the configuration only briefly`() = uiTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = TestApp(this, wttr = wttr)
        val widget = app.widgets.place()
        // The app itself waits for the server as well, as it was opened just before.
        val before = app.container.homeWidgetSync.sync(
            activity!!.resources, City::name, WidgetColors(background = 0, primary = 0, secondary = 0),
        )
        showPicker(app, widget)
        assertTrue(before.isActive)
        mainClock.autoAdvance = false
        onNodeWithText("Tokyo").performClick()
        mainClock.advanceTimeBy(200)
        // The widget shows the chosen city right away.
        assertEquals("Tokyo", app.widgets.current["city_$widget"])
        assertTrue(app.widgets.current["weather_$widget"].toString().contains("Loading..."))
        onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        // It is 4 dp high below the app bar and moves the page down.
        onNode(hasSetTextAction()).assertTopPositionInRootIsEqualTo(56.dp + 4.dp + 8.dp)
        assertEquals(false, isDone)

        // Further taps change nothing.
        onAllNodesWithText("Berlin")[0].performClick()
        mainClock.advanceTimeBy(4_500)
        assertEquals(false, isDone)
        assertTrue(isMarked("Tokyo"))
        mainClock.advanceTimeBy(500)
        assertTrue(isDone)
        assertEquals("Tokyo", app.widgets.current["city_$widget"])
        assertEquals("nobody waits any longer", "[]", app.widgets.current["weather_$widget"])

        // The weather still reaches the widget.
        wttr.hold?.complete(Unit)
        mainClock.advanceTimeBy(500)
        assertTrue(app.widgets.current["weather_$widget"].toString().contains("Cloudy +20°C"))
    }

    @Test
    fun `reconfiguring marks the current city of the widget`() = uiTest {
        showPicker(TestApp(this, preferences = mapOf(widgetCity(5, tokyo))))
        assertTrue(isMarked("Tokyo"))
        assertEquals(false, isMarked("Berlin"))
    }

    @Test
    fun `leaving the page meanwhile keeps the chosen city`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr().apply { hold = CompletableDeferred() })
        val widget = app.widgets.place()
        showPicker(app, widget)
        onNodeWithText("Tokyo").performClick()
        isShown = false
        waitForIdle()
        mainClock.advanceTimeBy(6_000)
        assertEquals(false, isDone)
        assertTrue(app.storedWidgetCities.contains("Tokyo"))
    }

    @Test
    fun `favorites are shown and found by a name of the user's own`() = uiTest {
        showPicker(TestApp(this, preferences = favorites(City.Berlin, tokyo.withLabel("Mama"))))
        onAllNodesWithText("Mama").assertCountEquals(2)
        onAllNodesWithText("Tokyo, Japan, UTC+09:00").assertCountEquals(2)

        onNode(hasSetTextAction()).performTextInput("mama")
        onNodeWithText("1 result").assertExists()
        onNode(hasText("Mama") and hasClickAction()).assertIsDisplayed()
        onNodeWithText("Berlin").assertDoesNotExist()
    }

    /** In the Flutter app that makes sure that the other two are not outdated. */
    @Test
    fun `the cities of the widgets are read before all others`() = uiTest {
        val reads = mutableListOf<String>()
        val container = AppContainer(
            context = checkNotNull(activity).applicationContext,
            http = FakeWttr(),
            preferences = NotedPreferences(FakePreferences(), reads),
            storage = Dispatchers.Unconfined,
            files = Dispatchers.Unconfined,
            computation = Dispatchers.Unconfined,
        )
        setAppContent(TestApp(this)) {
            CompositionLocalProvider(LocalAppContainer provides container) {
                WidgetCityPickerPage(widgetId = 5, onDone = {})
            }
        }
        waitForIdle()
        val keys = listOf(CityRepository.WIDGET_CITIES, CityRepository.CUSTOM_CITIES, CityRepository.FAVORITES)
        assertEquals(keys, reads.map { it.removePrefix("flutter.") }.filter { it in keys }.distinct())
    }

    /** Writes the keys of all values that are read to [reads]. */
    private class NotedPreferences(
        private val stored: SharedPreferences,
        private val reads: MutableList<String>,
    ) : SharedPreferences by stored {
        override fun getAll(): Map<String, *> {
            val all: Map<String, *> = stored.all
            return object : Map<String, Any?> by all {
                override fun get(key: String): Any? {
                    reads += key
                    return all[key]
                }
            }
        }
    }

    @Test
    fun `a city whose flag the app does not have has a star`() = uiTest {
        val atlantis = City(
            name = "Atlantis", country = "Ocean", timeZone = "Europe/Berlin", flag = "does_not_exist.webp",
            utc = "+01:00", weatherZone = "Atlantis", isCustom = true,
        )
        showPicker(TestApp(this, cities = listOf(City.Berlin, atlantis)))
        val tile = onNodeWithText("Atlantis").getUnclippedBoundsInRoot()
        // In the middle of the 40 dp that a flag takes, which start 16 dp from the edge.
        val star = tile.copy(right = tile.left).squareAfter(24.dp, gap = (16 + 8).dp)
        picture("picker-star", onRoot()).assertIcon(R.drawable.ic_star_rounded, colors.onSurfaceVariant, star)
    }
}
