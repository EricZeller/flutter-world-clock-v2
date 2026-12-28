package de.ericz.worldclockv2.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.isPlaced
import de.ericz.worldclockv2.widget.WidgetIntents
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a tap on a home screen widget closes in the app and what it leaves alone. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetTapsInAppTest {
    private fun AndroidComposeUiTest<ComponentActivity>.startApp(): TestApp {
        val app = TestApp(
            this, cities = listOf(City.Berlin, tokyo, newYork), preferences = favorites(City.Berlin, tokyo),
        )
        setContent {
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        waitForIdle()
        return app
    }

    private fun AndroidComposeUiTest<ComponentActivity>.openCities() {
        onNode(hasText("Cities") and hasClickAction()).performClick()
        // They are sorted in the background.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.tapWidget(app: TestApp, uri: Uri) {
        app.taps.value = uri
        waitForIdle()
        assertNull("a tap counts only once", app.taps.value)
    }

    /** The list of the cities, which stays composed behind the clocks, has the same [details]. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertShows(details: String, position: Int) {
        onNode(hasText(details) and isPlaced).assertIsDisplayed()
        onNodeWithContentDescription("City $position of 2").assertIsDisplayed()
    }

    // The first half of "closes a menu and the last question about the server"
    // in test/pages/widget_tap_test.dart; ShellStateTest has the other.
    @Test
    fun `a tap closes a menu in the cities`() = uiTest {
        val app = startApp()
        openCities()
        onNodeWithContentDescription("Sort by").performClick()
        onNodeWithText("Country").assertIsDisplayed()
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        onNodeWithText("Country").assertDoesNotExist()
        assertShows("Japan, UTC+09:00", 2)
    }

    @Test
    fun `a tap leaves a city or a name that is being entered alone`() = uiTest {
        val app = startApp()
        // In the Flutter app the one on the map is closed.
        onNode(hasText("Map") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        onNodeWithText("Cancel").performClick()
        waitForIdle()

        openCities()
        onNode(hasContentDescription("Add custom city") and isPlaced).performClick()
        waitForIdle()
        val fields = onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(isDialog()),
        )
        fields[0].performTextInput("Cabin")
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        onNodeWithText("Cabin").assertIsDisplayed()
        // Also with the list of a field above it.
        fields[1].performClick()
        waitForIdle()
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        onNodeWithText("Cabin").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        waitForIdle()

        onNode(hasText("Berlin") and hasContentDescription("Drag to reorder")).performClick()
        onNodeWithText("Custom name").assertIsDisplayed()
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        onNodeWithText("Custom name").assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        assertShows("Japan, UTC+09:00", 2)
    }

    /** The list on the home screen can be older than the favorites. */
    @Test
    fun `a city of the list that is no favorite any more opens on a page of its own`() = uiTest {
        val app = startApp()
        tapWidget(app, WidgetIntents.cityUri(newYork.id))
        onNodeWithText("United States, UTC-04:00").assertIsDisplayed()
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()
        assertShows("Germany, UTC+02:00", 1)

        tapWidget(app, WidgetIntents.cityUri(newYork.id))
        tapWidget(app, WidgetIntents.cityUri(tokyo.id))
        onNodeWithContentDescription("Back").assertDoesNotExist()
        assertShows("Japan, UTC+09:00", 2)
    }
}
