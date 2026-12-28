package de.ericz.worldclockv2.ui.settings

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class SettingsPageTest {
    private lateinit var state: SettingsPageState
    private var widgetSettingsShown = 0

    private fun AndroidComposeUiTest<ComponentActivity>.showPage(app: TestApp = TestApp(this)): TestApp {
        setAppContent(app) {
            state = rememberSettingsPageState()
            SettingsPage(state, onShowWidgetSettings = { widgetSettingsShown++ }, onRestored = {})
        }
        return app
    }

    private val TestApp.settings: Settings get() = container.settings.settings.value

    /** The switch at the end of the tile. */
    private fun SemanticsNodeInteraction.clickSwitch() = performScrollTo()
        .performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }

    private val AndroidComposeUiTest<ComponentActivity>.serverField get() = onNode(hasSetTextAction())

    /** The button in the field, which has no name in the Flutter app either. */
    private fun AndroidComposeUiTest<ComponentActivity>.clickReset() = serverField.performScrollTo()
        .performTouchInput { click(Offset(right - 24.dp.toPx(), centerY)) }

    private val SemanticsNode.label get() = config.getOrNull(SemanticsProperties.Text)?.first()?.text

    private fun AndroidComposeUiTest<ComponentActivity>.chooseInMenu(from: String, item: String) {
        onNodeWithText(from, useUnmergedTree = true).performScrollTo().performClick()
        onNode(hasText(item) and hasAnyAncestor(isPopup())).performScrollTo().performClick()
    }

    @Test
    fun `toggles update the settings immediately`() = uiTest {
        val app = showPage()
        onNodeWithText("Use 24hr format").assertIsOn().clickSwitch()
        onNodeWithText("Use °F").assertIsOff().clickSwitch()

        onNodeWithText("Use 24hr format").assertIsOff()
        onNodeWithText("Use °F").assertIsOn()
        assertFalse(app.settings.use24Hour)
        assertTrue(app.settings.useFahrenheit)
        assertEquals(false, app.stored.values["flutter.use24hr"])
    }

    @Test
    fun `tapping the text of a setting toggles it`() = uiTest {
        val app = showPage()
        onNodeWithText("Use °F").performScrollTo().performClick()
        onNodeWithText("Use °F").assertIsOn()
        assertTrue(app.settings.useFahrenheit)
    }

    @Test
    fun `the clock format reaches the home screen widgets at once`() = uiTest {
        val app = showPage()
        onNodeWithText("Use 24hr format").performClick()
        waitForIdle()
        assertEquals(false, app.widgets.current["use24hr"])
        assertEquals(1, app.widgets.updates)
    }

    @Test
    fun `the seconds of both clocks have a switch each`() = uiTest {
        val app = showPage()
        val switches = onAllNodes(isToggleable() and !hasText("", substring = true))
        switches.assertCountEquals(2)
        switches[0].assertIsOn().performClick()
        switches[1].assertIsOff().performClick()
        waitForIdle()
        assertFalse(app.settings.showSeconds)
        assertTrue(app.settings.showSecondsLocal)
    }

    @Test
    fun `screen readers hear each setting once`() = uiTest {
        showPage()
        onNodeWithText("Use °F")
            .assertTextEquals("Use °F")
            .assertContentDescriptionEquals()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
    }

    @Test
    fun `theme mode can be changed without restart`() = uiTest {
        val app = showPage()
        onNodeWithText("System", useUnmergedTree = true).performClick()
        val modes = onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).fetchSemanticsNodes()
        assertEquals(listOf("System", "Light", "Dark"), modes.map { it.label })
        onNode(hasText("Dark") and hasAnyAncestor(isPopup())).performClick()
        waitForIdle()
        assertEquals(ThemeMode.Dark, app.settings.themeMode)
        assertEquals("Dark", app.stored.values["flutter.${PrefKeys.THEME_MODE}"])
        onNodeWithText("Default theme").assertTextEquals("Default theme", "Dark")
    }

    @Test
    fun `shows the color picker only for custom colors`() = uiTest {
        val app = showPage()
        onNodeWithText("Select color").assertDoesNotExist()
        onNodeWithText("Custom Material color").clickSwitch()
        onNodeWithText("Select color").assertIsDisplayed()
        assertTrue(app.settings.useCustomColor)

        onNodeWithText("Violet Blue", useUnmergedTree = true).performClick()
        val colors = onAllNodes(hasClickAction() and hasAnyAncestor(isPopup())).fetchSemanticsNodes()
        assertEquals(seedColorNames, colors.map { it.label })
        onNode(hasText("Smalt Blue") and hasAnyAncestor(isPopup())).performScrollTo().performClick()
        onNodeWithText("Select color").assertTextEquals("Select color", "Smalt Blue")
        assertEquals(18, app.settings.colorIndex)
        assertEquals(seedColors[18], app.settings.customColor)

        onNodeWithText("Custom Material color").performClick()
        onNodeWithText("Select color").assertDoesNotExist()
    }

    @Test
    fun `the row of the color picker unfolds in 750 ms`() = uiTest {
        showPage()
        val before = onNodeWithText("Widget Settings").getBoundsInRoot().top
        mainClock.autoAdvance = false
        onNodeWithText("Custom Material color").performClick()
        mainClock.advanceTimeBy(375 + 2 * 16)
        val between = onNodeWithText("Widget Settings").getBoundsInRoot().top
        (between - before).assertIsEqualTo(35.dp, "half of the way", tolerance = 6.dp)
        onNodeWithText("Select color").assertExists()

        mainClock.advanceTimeBy(400)
        val after = onNodeWithText("Widget Settings").getBoundsInRoot().top
        (after - before).assertIsEqualTo(70.dp, "height of the row", tolerance = 1.dp)
    }

    @Test
    fun `opens the widget settings`() = uiTest {
        showPage()
        onNodeWithText("Widget Settings").performClick()
        assertEquals(1, widgetSettingsShown)
    }

    @Test
    fun `toggles the extra info and hides the choice when master off`() = uiTest {
        val app = showPage()
        val infos = listOf(
            "Sunrise & sunset", "Moon phase", "Time difference", "Calendar week",
            "Day of year", "UTC offset", "IANA time zone", "Coordinates",
        )
        val tiles = onAllNodes(isToggleable()).fetchSemanticsNodes().mapNotNull { it.label }
        assertEquals("below the switch and in the order of the home page", infos, tiles.takeLast(infos.size))
        assertEquals("Display more info on homescreen", tiles[tiles.size - infos.size - 1])
        for ((index, info) in infos.withIndex()) {
            val tile = onNodeWithText(info).performScrollTo()
            if (index < 4) tile.assertIsOn() else tile.assertIsOff()
            tile.performClick()
            if (index < 4) tile.assertIsOff() else tile.assertIsOn()
        }
        val changed = app.settings
        assertEquals(
            Settings().copy(
                showSunTimes = false, showMoonPhase = false, showTimeDiff = false, showCalendarWeek = false,
                showDayOfYear = true, showUtcOffset = true, showIanaZone = true, showCoordinates = true,
            ),
            changed,
        )

        onNodeWithText("Display more info on homescreen").clickSwitch()
        for (info in infos) onNodeWithText(info).assertDoesNotExist()
        assertEquals("they keep their values", changed.copy(showMoreInfo = false), app.settings)
    }

    @Test
    fun `has no back button and no floating button`() = uiTest {
        showPage()
        onNodeWithText("Settings").assertIsDisplayed()
        onNodeWithContentDescription("Back").assertDoesNotExist()
        onNodeWithContentDescription("OK").assertDoesNotExist()
    }

    @Test
    fun `rejects an invalid wttr_in server`() = uiTest {
        val app = showPage()
        // The last one was allowed in the Flutter app.
        for (server in listOf("not a url", "https://localhost", "https://wttr.in/", "http://example.org")) {
            serverField.performTextReplacement(server)
            onNodeWithText("Invalid URL").assertExists()
            serverField.performImeAction()
            onNodeWithText("URL saved").assertDoesNotExist()
        }
        assertEquals("https://wttr.in", app.settings.wttrServer)

        serverField.performTextReplacement("https://example.org")
        onNodeWithText("Invalid URL").assertDoesNotExist()
    }

    @Test
    fun `saves a valid wttr_in server`() = uiTest {
        val app = showPage()
        serverField.performTextReplacement("https://example.org")
        serverField.performImeAction()
        onNodeWithText("URL saved").assertIsDisplayed()
        onNodeWithText("wttr.in server setted.", substring = true).assertIsDisplayed()
        assertEquals("https://example.org", app.settings.wttrServer)

        onNodeWithText("OK").performClick()
        onNodeWithText("URL saved").assertDoesNotExist()
        onNodeWithContentDescription("URL saved").performScrollTo().performClick()
        onNodeWithText("No changes to save").assertIsDisplayed()
    }

    @Test
    fun `returns to the public server`() = uiTest {
        val app = showPage(TestApp(this, preferences = mapOf(PrefKeys.WTTR_SERVER to "https://example.org")))
        serverField.assertTextContains("https://example.org")
        serverField.performTextReplacement("not a url")
        clickReset()
        onNodeWithText("URL restored and saved").assertIsDisplayed()
        onNodeWithText("Invalid URL").assertDoesNotExist()
        serverField.assertTextContains("https://wttr.in")
        assertEquals("https://wttr.in", app.settings.wttrServer)

        onNodeWithText("OK").performClick()
        clickReset()
        onNodeWithText("URL restored and saved").assertIsDisplayed()
    }

    @Test
    fun `icons say what the Flutter app says about them`() = uiTest {
        showPage()
        for (name in listOf("Default theme", "Show seconds", "Set own wttr.in server", "URL saved")) {
            onNodeWithContentDescription(name).assertExists()
        }
        // As there, the two switches for the seconds and the button to reset the server have no name.
        val nameless = onAllNodes(hasClickAction()).fetchSemanticsNodes().filter {
            it.label == null && it.config.getOrNull(SemanticsProperties.ContentDescription) == null &&
                !it.config.contains(SemanticsActions.SetText)
        }
        assertEquals(3, nameless.size)
    }

    @Test
    fun `vibrates like the Flutter app`() = uiTest {
        val app = TestApp(this, preferences = mapOf(PrefKeys.USE_CUSTOM_COLOR to true))
        lateinit var view: View
        setAppContent(app) {
            view = LocalView.current
            SettingsPage(rememberSettingsPageState(), onShowWidgetSettings = {}, onRestored = {})
        }
        fun assertVibration(expected: Int?, action: () -> Unit) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            action()
            waitForIdle()
            val last = shadowOf(view).lastHapticFeedbackPerformed()
            assertEquals(expected ?: HapticFeedbackConstants.LONG_PRESS, last)
        }
        val light = HapticFeedbackConstants.VIRTUAL_KEY
        assertVibration(light) { onNodeWithText("Use °F").performScrollTo().performClick() }
        assertVibration(light) { onNodeWithText("Moon phase").performScrollTo().performClick() }
        assertVibration(light) { onNodeWithText("Widget Settings").performScrollTo().performClick() }
        assertVibration(light) { chooseInMenu(from = "System", item = "Light") }
        assertVibration(null) { chooseInMenu(from = "Violet Blue", item = "Pear") }
        assertVibration(light) { onNodeWithContentDescription("URL saved").performScrollTo().performClick() }
        assertVibration(null) { onNodeWithText("OK").performClick() }
        assertVibration(HapticFeedbackConstants.KEYBOARD_TAP) { clickReset() }
        onNodeWithText("OK").performClick()
        assertVibration(light) { serverField.performImeAction() }
    }

    @Test
    fun `a stored server without encryption is shown as it is`() = uiTest {
        val stored = mapOf(PrefKeys.WTTR_SERVER to "http://wttr.example.org")
        val app = showPage(TestApp(this, preferences = stored))
        serverField.assertTextContains("http://wttr.example.org")
        onNodeWithText("Invalid URL").assertDoesNotExist()
        assertTrue(state.confirmLeave())

        serverField.performImeAction()
        onNodeWithText("No changes to save").assertIsDisplayed()
        assertEquals("http://wttr.example.org", app.settings.wttrServer)
    }

    @Test
    fun `warns about an unsaved server before leaving`() = uiTest {
        showPage()
        assertTrue(state.confirmLeave())
        serverField.performTextReplacement("https://example.org")
        waitForIdle()
        assertFalse(state.confirmLeave())
        onNodeWithText("Unsaved changes").assertIsDisplayed()

        onNodeWithText("OK").performClick()
        serverField.performImeAction()
        assertTrue(state.confirmLeave())
    }

    @Test
    fun `the server stays in view while the keyboard is open`() = uiTest {
        val app = showPage(TestApp(this).apply { insets = keyboard(height = 0) })
        serverField.performScrollTo().performClick()
        // It slides in.
        for (height in listOf(300, 700, 900, 999, 1000)) {
            app.insets = keyboard(height)
            waitForIdle()
        }
        // The handle of the text cursor is a root of its own.
        val keyboardTop = onAllNodes(isRoot())[0].getBoundsInRoot().bottom - with(density) { 1000.toDp() }
        val field = serverField.getBoundsInRoot()
        assertTrue("$field above $keyboardTop", field.bottom <= keyboardTop)
        assertTrue("$field in full", field.bottom - field.top > 55.dp)
    }
}
