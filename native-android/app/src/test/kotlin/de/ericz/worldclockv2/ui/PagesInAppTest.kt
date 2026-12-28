package de.ericz.worldclockv2.ui

import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WidgetRecorder
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.isPlaced
import de.ericz.worldclockv2.ui.shell.openTab
import de.ericz.worldclockv2.ui.shell.tab
import de.ericz.worldclockv2.widget.WidgetIntents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private typealias PagesTest = AndroidComposeUiTest<ComponentActivity>

/** The tabs and the pages above them: which one has the focus, is announced and is shown last. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PagesInAppTest {
    private val widgetOfNewYork by lazy { WidgetRecorder(ApplicationProvider.getApplicationContext()).place() }
    private lateinit var input: InputModeManager

    private val hasPaneTitle = SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)
    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    /** The app with Berlin and Tokyo as favorites and a widget for New York. */
    private fun PagesTest.startApp(
        size: DpSize = DpSize(480.dp, 840.dp),
        hasSlowStorage: Boolean = false,
    ): TestApp {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(City.Berlin, tokyo) +
                (CityRepository.WIDGET_CITIES to JsonObject(mapOf("$widgetOfNewYork" to newYork.toJson())).toString()),
            hasSlowStorage = hasSlowStorage,
        )
        app.size = size
        setContent {
            input = LocalInputModeManager.current
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        waitForIdle()
        return app
    }

    private fun PagesTest.text(@StringRes id: Int) = activity!!.getString(id)

    private fun PagesTest.openWidgetSettings() {
        onNodeWithText(text(R.string.widget_settings)).performScrollTo().performClick()
        waitForIdle()
    }

    private fun PagesTest.goBack() {
        runOnUiThread { activity!!.onBackPressedDispatcher.onBackPressed() }
        waitForIdle()
    }

    @Test
    fun `a page that opens takes the focus and the keyboard from the server field`() = uiTest {
        startApp()
        openTab("Settings")
        val server = onNode(hasSetTextAction())
        val keyboard = shadowOf(activity!!.getSystemService(InputMethodManager::class.java))
        server.requestFocus()
        server.assertIsFocused()
        waitForIdle()
        assertTrue(keyboard.isSoftInputVisible)
        openWidgetSettings()
        server.assertIsNotFocused()
        assertFalse(keyboard.isSoftInputVisible)
        goBack()
        server.assertIsNotFocused()
    }

    @Test
    fun `a screen reader is told the title of a page that opens`() = uiTest {
        val app = startApp()
        fun assertAnnounced() {
            val title = onNode(isHeading and hasAnyAncestor(hasPaneTitle)).fetchSemanticsNode()
            assertEquals(
                title.config[SemanticsProperties.Text].single().text,
                onNode(hasPaneTitle).fetchSemanticsNode().config[SemanticsProperties.PaneTitle],
            )
            goBack()
            onNode(hasPaneTitle).assertDoesNotExist()
        }

        onNodeWithContentDescription(text(R.string.show_menu)).performClick()
        onNodeWithText(text(R.string.about)).performClick()
        waitForIdle()
        assertAnnounced()

        app.taps.value = WidgetIntents.widgetUri(widgetOfNewYork)
        waitForIdle()
        assertAnnounced()

        openTab("Settings")
        openWidgetSettings()
        assertAnnounced()
    }

    @Test
    fun `a tab chosen with the keyboard keeps the focus`() {
        for (size in listOf(DpSize(480.dp, 840.dp), DpSize(1280.dp, 800.dp))) uiTest {
            startApp(size)
            runOnUiThread { input.requestInputMode(InputMode.Keyboard) }
            for (label in listOf("Cities", "Settings", "Clocks")) {
                tab(label).requestFocus()
                tab(label).performKeyInput { pressKey(Key.Enter) }
                waitForIdle()
                tab(label).assertIsSelected().assertIsFocused()
            }
        }
    }

    @Test
    fun `a field loses the focus with its tab`() = uiTest {
        startApp(DpSize(1280.dp, 800.dp))
        openTab("Cities")
        val search = onNode(hasSetTextAction() and isPlaced)
        search.performClick()
        search.assertIsFocused()
        openTab("Clocks")
        openTab("Cities")
        search.assertIsNotFocused()
    }

    @Test
    fun `of two quick taps on widgets the last one counts`() = uiTest {
        val app = startApp(hasSlowStorage = true)
        // The second one comes while the city of the first is still looked up, a step later each time.
        for (steps in 0..20) {
            CoroutineScope(StandardTestDispatcher(mainClock.scheduler)).launch {
                app.taps.value = WidgetIntents.widgetUri(widgetOfNewYork)
                repeat(steps) { yield() }
                app.taps.value = WidgetIntents.favoriteUri(1)
            }
            waitForIdle()
            onNodeWithContentDescription(text(R.string.back)).assertDoesNotExist()
            onNodeWithContentDescription("City 2 of 2").assertIsDisplayed()
        }
    }
}
