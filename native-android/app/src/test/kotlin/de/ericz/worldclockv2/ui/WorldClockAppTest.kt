package de.ericz.worldclockv2.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WidgetRecorder
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.shell.countShown
import de.ericz.worldclockv2.ui.shell.openTab
import de.ericz.worldclockv2.ui.shell.shown
import de.ericz.worldclockv2.ui.shell.tab
import de.ericz.worldclockv2.widget.WidgetIntents
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private typealias UiTest = AndroidComposeUiTest<ComponentActivity>

/** The whole app: its language and what a tap on a home screen widget opens. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WorldClockAppTest {
    private val widgets = WidgetRecorder(ApplicationProvider.getApplicationContext())
    private val widgetOfNewYork by lazy { widgets.place() }
    private val widgetOfBerlin by lazy { widgets.place() }

    /** The app with Berlin and Tokyo as favorites and, on the home screen, a widget for New York. */
    private fun UiTest.startApp(
        vararg preferences: Pair<String, Any>,
        tappedFavorite: Int? = null,
        tappedWidget: Int? = null,
    ): TestApp {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(City.Berlin, tokyo) + preferences +
                (CityRepository.WIDGET_CITIES to JsonObject(mapOf("$widgetOfNewYork" to newYork.toJson())).toString()),
        )
        app.size = DpSize(480.dp, 840.dp)
        app.taps.value = tappedFavorite?.let(WidgetIntents::favoriteUri) ?: tappedWidget?.let(WidgetIntents::widgetUri)
        setContent {
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        waitForIdle()
        return app
    }

    private fun UiTest.tapFavorite(app: TestApp, index: Int) {
        app.taps.value = WidgetIntents.favoriteUri(index)
        waitForIdle()
    }

    private fun UiTest.tapWidget(app: TestApp, id: Int) {
        app.taps.value = WidgetIntents.widgetUri(id)
        waitForIdle()
    }

    private fun UiTest.assertShows(city: String, position: Int) {
        shown(city).assertIsDisplayed()
        onNodeWithContentDescription("City $position of 2").assertIsDisplayed()
    }

    @Test
    fun `a tapped widget starts the app with its city`() = uiTest {
        val app = startApp(tappedFavorite = 1)
        assertShows("Tokyo", 2)
        assertEquals(1L, app.stored.getLong("flutter.${CityRepository.CURRENT_INDEX}", -1))
        assertEquals(
            "Berlin only for the widgets that show the first favorite, New York for its own",
            setOf("/Tokyo", "/Berlin", "/New%20York"),
            app.wttr.requests.map { it.path }.toSet(),
        )
        assertEquals("a tap counts only once", null, app.taps.value)
    }

    @Test
    fun `a widget without a city of its own opens the first favorite`() = uiTest {
        startApp(tappedWidget = widgetOfBerlin)
        assertShows("Berlin", 1)
    }

    @Test
    fun `a widget is tapped while the app shows another city`() = uiTest {
        val app = startApp()
        assertShows("Berlin", 1)
        tapFavorite(app, 1)
        assertShows("Tokyo", 2)
        tapFavorite(app, 1)
        assertShows("Tokyo", 2)
        tapFavorite(app, 0)
        assertShows("Berlin", 1)
    }

    @Test
    fun `a tap leads out of the overview, another tab, a page and an open forecast`() = uiTest {
        val app = startApp(PrefKeys.HOME_OVERVIEW to true)
        onNodeWithContentDescription("Show one city").assertIsDisplayed()
        tapFavorite(app, 1)
        onNodeWithContentDescription("Show all cities").assertIsDisplayed()
        assertShows("Tokyo", 2)

        openTab("Settings")
        tapFavorite(app, 0)
        assertShows("Berlin", 1)

        openTab("Settings")
        onNodeWithText("Widget settings").performScrollTo().performClick()
        onNodeWithText("Background opacity").assertIsDisplayed()
        tapFavorite(app, 1)
        onNodeWithText("Background opacity").assertDoesNotExist()
        assertShows("Tokyo", 2)

        shown("☁️ Cloudy +20°C").performClick()
        onNodeWithText("Next hours").assertIsDisplayed()
        tapFavorite(app, 0)
        onNodeWithText("Next hours").assertDoesNotExist()
        assertShows("Berlin", 1)
    }

    @Test
    fun `a city that is no favorite opens on a page of its own`() = uiTest {
        val app = startApp(tappedWidget = widgetOfNewYork)
        shown("New York").assertIsDisplayed()
        onNodeWithContentDescription("Back").assertIsDisplayed()

        tapWidget(app, widgetOfNewYork)
        assertEquals(1, countShown("New York"))
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()
        onNodeWithContentDescription("Back").assertDoesNotExist()
        assertShows("Berlin", 1)
    }

    @Test
    fun `back closes a page above the tabs and leaves the tabs as they are`() = uiTest {
        startApp()
        openTab("Settings")
        onNode(hasSetTextAction()).performScrollTo().performTextReplacement("https://wttr.example.org")
        onNodeWithText("Widget settings").performScrollTo().performClick()
        onNodeWithText("Preview").assertIsDisplayed()

        runOnUiThread { activity!!.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
        onNodeWithText("Preview").assertDoesNotExist()
        onNodeWithText("Unsaved changes").assertDoesNotExist()
        shown("Widget settings").assertIsDisplayed()
    }

    @Test
    fun `a name of the user's own is shown everywhere at once and goes again`() = uiTest {
        startApp()
        fun rename(from: String, to: String) {
            openTab("Cities")
            onAllNodesWithText(from, substring = true).onFirst().performClick()
            onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(to)
            onNodeWithText("OK").performClick()
            waitForIdle()
        }

        rename("Berlin", "Oma")
        openTab("Clocks")
        assertShows("Oma", 1)
        assertEquals(0, countShown("Berlin"))
        onNodeWithContentDescription("Show all cities").performClick()
        shown("Oma").assertIsDisplayed()
        openTab("Settings")
        onNodeWithText("Widget settings").performScrollTo().performClick()
        waitForIdle()
        assertEquals("in the preview of the widgets", 1, countShown("Oma"))
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()

        rename("Oma", "")
        openTab("Clocks")
        shown("Berlin").assertIsDisplayed()
        assertEquals(0, countShown("Oma"))
    }

    @Test
    fun `a tap does not throw away what is being entered`() = uiTest {
        val app = startApp()
        openTab("Cities")
        onAllNodesWithText("Berlin", substring = true).onFirst().performClick()
        onNodeWithText("Custom name").assertIsDisplayed()
        onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("Oma")
        tapFavorite(app, 1)
        onNodeWithText("Oma").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()

        openTab("Settings")
        onNode(hasSetTextAction() and hasText("https://wttr.in"))
            .performScrollTo().performTextReplacement("https://wttr.example.org")
        tapFavorite(app, 1)
        onNodeWithText("Unsaved changes").assertIsDisplayed()
        onNodeWithText("OK").performClick()
        shown("https://wttr.example.org").assertIsDisplayed()
        assertEquals(null, app.taps.value)
    }

    @Test
    fun `the app follows a supported language of the device and is in English otherwise`() {
        val tabs = mapOf(
            "it-rIT" to "Clocks",
            "zh-rCN" to "Clocks",
            "ar-rEG" to "Clocks",
            "de-rAT" to "Uhren",
            "pt-rPT" to "Relógios",
            "pt-rBR" to "Relógios",
        )
        for ((device, label) in tabs) uiTest {
            RuntimeEnvironment.setQualifiers("+$device")
            activity!!.recreate()
            startApp()
            tab(label).assertIsDisplayed()
            onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertTextEquals(label)
        }
    }

    @Test
    fun `the layout runs from left to right in every device language`() = uiTest(language = "ar") {
        startApp()
        val clocks = tab("Clocks").fetchSemanticsNode().boundsInRoot
        val settings = tab("Settings").fetchSemanticsNode().boundsInRoot
        assertEquals(true, clocks.right <= settings.left)
    }
}
