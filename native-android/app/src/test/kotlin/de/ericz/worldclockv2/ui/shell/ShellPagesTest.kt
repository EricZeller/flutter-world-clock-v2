package de.ericz.worldclockv2.ui.shell

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.list
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The tests of test/pages/app_shell_test.dart that came with the review findings. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ShellPagesTest {
    private lateinit var shell: ShellState
    private lateinit var focus: FocusManager
    private lateinit var inputMode: InputModeManager

    private fun AndroidComposeUiTest<ComponentActivity>.startShell(app: TestApp) {
        setAppContent(app) {
            focus = LocalFocusManager.current
            inputMode = LocalInputModeManager.current
            val settings = rememberSettingsPageState()
            shell = remember { ShellState(settings::confirmLeave) }
            AppShell(shell, settings, app.taps, onShowAbout = {}, onShowWidgetSettings = {}, onShowWidgetCity = {})
        }
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.open(tab: Tab) {
        runOnUiThread { shell.select(tab) }
        waitForIdle()
    }

    private fun TestApp.widgetTemperature(): String? {
        val parts = StrictJson.parseToJsonElement(widgets.current["weather"] as String).jsonArray
        return parts.first().jsonObject["temperature"].string
    }

    @Test
    fun `leaving the app from the settings updates the widgets`() = uiTest {
        val app = TestApp(this)
        startShell(app)
        open(Tab.Settings)
        app.container.settings.setUseFahrenheit(true)
        waitForIdle()
        assertEquals("20°", app.widgetTemperature())
        runOnUiThread { app.leave() }
        waitForIdle()
        assertEquals("68°", app.widgetTemperature())
    }

    @Test
    fun `a favorite saved after the tab was changed is shown`() = uiTest {
        val app = TestApp(this)
        startShell(app)
        open(Tab.Cities)
        open(Tab.Clocks)
        onNodeWithContentDescription("City 1 of 2").assertDoesNotExist()
        app.store { saveFavorites(listOf(City.Berlin, tokyo)) }
        runOnUiThread { shell.onFavoritesChanged(Tab.Cities) }
        waitForIdle()
        onNodeWithContentDescription("City 1 of 2").assertIsDisplayed()
    }

    @Test
    fun `the keyboard takes its space only once beside the rail`() {
        for ((size, keyboardHeight) in listOf(
            DpSize(1280.dp, 800.dp) to 380.dp,
            DpSize(800.dp, 1280.dp) to 380.dp,
            DpSize(480.dp, 840.dp) to 300.dp,
        )) uiTest {
            val app = TestApp(this, cities = listOf(City.Berlin) + (1..40).map { place("City $it") })
            app.size = size
            app.insets = keyboard(0)
            startShell(app)
            open(Tab.Cities)
            waitUntil(timeoutMillis = 10_000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
            fun listHeight() = list().getUnclippedBoundsInRoot().height
            val before = listHeight()
            // A window larger than the screen has a density of its own.
            val density = list().fetchSemanticsNode().layoutInfo.density
            app.insets = keyboard(height = with(density) { keyboardHeight.roundToPx() })
            waitForIdle()
            assertEquals("$size", (before - keyboardHeight).value, listHeight().value, 1f)
        }
    }

    private fun place(name: String) = City(name, "Germany", "Europe/Berlin", "", "+02:00", name)

    /**
     * Android moves the focus itself when this key is pressed, which it does
     * not do in a test. The order comes from the app.
     */
    @Test
    fun `the Tab key goes through the rail, then through the page`() = uiTest {
        val app = TestApp(this)
        app.size = DpSize(1280.dp, 800.dp)
        startShell(app)
        // Every key ends the touch mode, in which buttons do not take the focus.
        runOnUiThread { inputMode.requestInputMode(InputMode.Keyboard) }
        val railEnd = onNode(hasText("Clocks") and hasClickAction()).fetchSemanticsNode().boundsInRoot.right
        val hasFocus = SemanticsMatcher("has the focus") {
            it.config.getOrNull(SemanticsProperties.Focused) == true
        }
        val presses = (1..8).map {
            runOnUiThread { focus.moveFocus(FocusDirection.Next) }
            waitForIdle()
            onAllNodes(hasFocus).fetchSemanticsNodes().singleOrNull()?.let { it.boundsInRoot.right <= railEnd }
        }
        // Behind the end of the page nothing in the app has the focus.
        val inRail = presses.filterNotNull()
        assertTrue("$presses", true in inRail && false in inRail)
        assertTrue("$presses", inRail.zipWithNext().count { (before, after) -> before != after } <= 2)
    }
}
