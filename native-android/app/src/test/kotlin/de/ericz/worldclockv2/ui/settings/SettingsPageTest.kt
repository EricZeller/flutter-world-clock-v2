package de.ericz.worldclockv2.ui.settings

import android.os.Looper
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.beforeRoundCorner
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    private lateinit var colors: ColorScheme
    private lateinit var view: View
    private var aboutShown = 0
    private var widgetSettingsShown = 0

    private fun AndroidComposeUiTest<ComponentActivity>.showPage(app: TestApp = TestApp(this)): TestApp {
        setAppContent(app) {
            colors = MaterialTheme.colorScheme
            view = LocalView.current
            state = rememberSettingsPageState()
            SettingsPage(state, onShowAbout = { aboutShown++ }, onShowWidgetSettings = { widgetSettingsShown++ }, onRestored = {})
        }
        return app
    }

    private val TestApp.settings: Settings get() = container.settings.settings.value

    /** The switch at the end of the tile. */
    private fun SemanticsNodeInteraction.clickSwitch() = performScrollTo()
        .performTouchInput { click(Offset(right - 54.dp.toPx(), centerY)) }

    private val AndroidComposeUiTest<ComponentActivity>.serverField get() = onNode(hasSetTextAction())

    private fun AndroidComposeUiTest<ComponentActivity>.clickReset() =
        onNodeWithContentDescription("Reset to wttr.in").performScrollTo().performClick()

    private val SemanticsNode.label get() = config.getOrNull(SemanticsProperties.Text)?.first()?.text

    /** The items of the open menu. */
    private fun AndroidComposeUiTest<ComponentActivity>.menu(): List<String?> =
        onAllNodes(hasText("", substring = true) and hasClickAction() and hasAnyAncestor(isPopup()))
            .fetchSemanticsNodes().map { it.label }

    private fun AndroidComposeUiTest<ComponentActivity>.chooseInMenu(from: String, item: String) {
        onNodeWithText(from, useUnmergedTree = true).performScrollTo().performClick()
        onNode(hasText(item) and hasAnyAncestor(isPopup())).performScrollTo().performClick()
    }

    @Test
    fun `toggles update the settings immediately`() = uiTest {
        val app = showPage()
        onNodeWithText("24-hour clock").assertIsOn().clickSwitch()
        onNodeWithText("Use °F").assertIsOff().clickSwitch()

        onNodeWithText("24-hour clock").assertIsOff()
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
        onNodeWithText("24-hour clock").performClick()
        waitForIdle()
        assertEquals(false, app.widgets.current["use24hr"])
        assertEquals(1, app.widgets.updates)
    }

    @Test
    fun `the seconds of both clocks have a switch each`() = uiTest {
        val app = showPage()
        onNodeWithText("Show seconds for cities").assertIsOn().performClick()
        onNodeWithText("Show seconds for local time").assertIsOff().performClick()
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
        onNodeWithText("Default theme")
            .assertTextEquals("Default theme", "System")
            .assertContentDescriptionEquals()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test
    fun `theme mode can be changed without restart`() = uiTest {
        val app = showPage()
        onNodeWithText("System", useUnmergedTree = true).performClick()
        assertEquals(listOf("System", "Light", "Dark"), menu())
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
        onNodeWithText("Custom color").clickSwitch()
        onNodeWithText("Select color").assertIsDisplayed()
        assertTrue(app.settings.useCustomColor)

        onNodeWithText("Violet Blue", useUnmergedTree = true).performClick()
        assertEquals(seedColorNames, menu())
        onNode(hasText("Smalt Blue") and hasAnyAncestor(isPopup())).performScrollTo().performClick()
        onNodeWithText("Select color").assertTextEquals("Select color", "Smalt Blue")
        assertEquals(18, app.settings.colorIndex)
        assertEquals(seedColors[18], app.settings.customColor)

        onNodeWithText("Custom color").performClick()
        onNodeWithText("Select color").assertDoesNotExist()
    }

    @Test
    fun `the chosen color is on the icon and beside its name`() = uiTest {
        val flamingo = seedColorNames.indexOf("Flamingo")
        val stored = mapOf(PrefKeys.USE_CUSTOM_COLOR to true, PrefKeys.COLOR_INDEX to flamingo.toLong())
        showPage(TestApp(this, preferences = stored))
        val pixels = onRoot().captureToImage().toPixelMap()
        fun colorAt(x: Dp, y: Dp) = with(density) { pixels[x.roundToPx(), y.roundToPx()] }

        val tile = onNodeWithText("Select color").getBoundsInRoot()
        // The row is higher than what is in it, which is at its top.
        val middle = tile.top + 28.dp
        // The paint below the bucket.
        assertEquals(Color(seedColors[flamingo]), colorAt(tile.left + 28.dp, middle + 10.dp))
        val name = onNodeWithText("Flamingo", useUnmergedTree = true).getBoundsInRoot().left
        for (x in listOf(-24.dp, -15.dp, -6.dp)) {
            assertEquals(Color(seedColors[flamingo]), colorAt(name + x, middle))
        }
        assertEquals("the app bar", colors.primaryContainer, colorAt(2.dp, 2.dp))
    }

    @Test
    fun `a card has round corners, also while it is pressed, and no shadow`() = uiTest {
        showPage()
        // The only tile of its card.
        val tile = onNodeWithText("Widget settings")
        val card = tile.getBoundsInRoot()
        val ground = colors.surfaceContainer
        val flat = picture("settings-card", onRoot())
        flat.assertCard(card, radius = 12.dp, color = colors.surfaceContainerLow, ground = ground)

        tile.performTouchInput { down(center) }
        mainClock.advanceTimeBy(1_000)
        // Android itself moves the wave, from when it is drawn first, and not with the clock of the test.
        repeat(30) {
            onRoot().captureToImage()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        }
        val pressed = picture("settings-card-pressed", onRoot())
        val outside = 12.dp.beforeRoundCorner() - 1.dp
        val inside = outside + 2.dp
        pressed.assertColor(ground, card.left + outside, card.top + outside)
        assertNotEquals(
            "the wave reaches the corner",
            flat.colorAt(card.left + inside, card.top + inside),
            pressed.colorAt(card.left + inside, card.top + inside),
        )
    }

    /** Unlike in the Flutter app, where the icon can hardly be seen: a list tile gives it its own color. */
    @Test
    fun `the button to save is round, with an icon in the color for it`() = uiTest {
        showPage()
        val button = onNodeWithContentDescription("Save server").performScrollTo().getBoundsInRoot()
        val pixels = onRoot().captureToImage().toPixelMap()
        fun colorAt(x: Dp, y: Dp) =
            with(density) { pixels[(button.left + x).roundToPx(), (button.top + y).roundToPx()] }
        assertEquals(colors.primary, colorAt(2.dp, 20.dp))
        assertEquals(colors.primary, colorAt(20.dp, 2.dp))
        assertNotEquals(colors.primary, colorAt(4.dp, 4.dp))
        assertEquals("the left edge of the icon", colors.onPrimary, colorAt(12.dp, 20.dp))
    }

    @Test
    fun `the row of the color picker unfolds in 300 ms`() = uiTest {
        showPage()
        val before = onNodeWithText("Widget settings").getBoundsInRoot().top
        mainClock.autoAdvance = false
        onNodeWithText("Custom color").performClick()
        fun height() = onNodeWithText("Widget settings").getBoundsInRoot().top - before
        // Two frames pass until it starts.
        mainClock.advanceTimeBy(300 / 4 + 2 * 16)
        height().assertIsEqualTo(7.dp, "an eighth of it after a quarter of the time", tolerance = 5.dp)
        onNodeWithText("Select color").assertExists()
        mainClock.advanceTimeBy(300 / 4)
        height().assertIsEqualTo(28.dp, "half of it after half of the time", tolerance = 6.dp)
        mainClock.advanceTimeBy(300 / 4)
        height().assertIsEqualTo(49.dp, "slowly at the end", tolerance = 5.dp)
        mainClock.advanceTimeBy(300 / 4 + 16)
        height().assertIsEqualTo(56.dp, "the whole row", tolerance = 1.dp)
    }

    @Test
    fun `opens the widget settings`() = uiTest {
        showPage()
        onNodeWithText("Widget settings").performClick()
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
        val master = "Show more information"
        assertEquals(master, tiles[tiles.size - infos.size - 1])
        fun left(title: String) = onNodeWithText(title, useUnmergedTree = true).getBoundsInRoot().left
        assertEquals("the titles are below each other", left(master), left("Moon phase"))
        val changes = listOf<Settings.() -> Settings>(
            { copy(showSunTimes = false) },
            { copy(showMoonPhase = false) },
            { copy(showTimeDiff = false) },
            { copy(showCalendarWeek = false) },
            { copy(showDayOfYear = true) },
            { copy(showUtcOffset = true) },
            { copy(showIanaZone = true) },
            { copy(showCoordinates = true) },
        )
        var changed = Settings()
        for ((index, info) in infos.withIndex()) {
            val tile = onNodeWithText(info).performScrollTo()
            if (index < 4) tile.assertIsOn() else tile.assertIsOff()
            tile.performClick()
            if (index < 4) tile.assertIsOff() else tile.assertIsOn()
            changed = changes[index](changed)
            assertEquals("$info changes nothing else", changed, app.settings)
        }

        onNodeWithText(master).clickSwitch()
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
    fun `has the menu of the clocks`() = uiTest {
        showPage()
        onNodeWithContentDescription("Show menu").performClick()
        onNodeWithText("Source code").assertIsDisplayed()
        onNodeWithText("About").performClick()
        waitForIdle()
        assertEquals(1, aboutShown)
        onNodeWithText("Source code").assertDoesNotExist()
    }

    @Test
    fun `shows the address of a link that no app can open`() = uiTest {
        showPage()
        shadowOf(activity!!.application).checkActivities(true)
        onNodeWithContentDescription("Show menu").performClick()
        onNodeWithText("Report a bug").performClick()
        waitForIdle()
        onNodeWithText("Could not open https://github.com/EricZeller/flutter-world-clock-v2/issues").assertIsDisplayed()
    }

    @Test
    fun `rejects an invalid wttr_in server`() = uiTest {
        val app = showPage()
        // The last one was allowed in the Flutter app.
        for (server in listOf("not a url", "https://wttr..in", "https://wttr.in/", "http://example.org")) {
            serverField.performTextReplacement(server)
            onNodeWithText("Invalid URL").assertExists()
            serverField.performImeAction()
            onNodeWithText("URL saved").assertDoesNotExist()
        }
        assertEquals("https://wttr.in", app.settings.wttrServer)

        assertEquals("a red line around it", colors.error, fieldLine())
        serverField.performTextReplacement("https://example.org")
        onNodeWithText("Invalid URL").assertDoesNotExist()
        assertNotEquals(colors.error, fieldLine())
    }

    /** The color of the line around the field. */
    private fun AndroidComposeUiTest<ComponentActivity>.fieldLine(): Color {
        val field = serverField.getBoundsInRoot()
        // The handle of the text cursor is a root of its own.
        val page = onAllNodes(isRoot())[0].captureToImage().toPixelMap()
        val middle = (field.top + field.bottom) / 2
        return with(density) { page[field.left.roundToPx() + 1, middle.roundToPx()] }
    }

    @Test
    fun `saves a valid wttr_in server`() = uiTest {
        val app = showPage()
        serverField.performTextReplacement("https://example.org")
        serverField.performImeAction()
        onNodeWithText("URL saved").assertIsDisplayed()
        onNodeWithText("The weather now comes from this server.", substring = true).assertIsDisplayed()
        assertEquals("https://example.org", app.settings.wttrServer)

        onNodeWithText("OK").performClick()
        onNodeWithText("URL saved").assertDoesNotExist()
        onNodeWithContentDescription("Save server").performScrollTo().performClick()
        val texts = onAllNodes(hasText("", substring = true) and hasAnyAncestor(isDialog()))
        assertEquals(listOf("No changes to save", "OK"), texts.fetchSemanticsNodes().map { it.label })
    }

    @Test
    fun `saves a server with a port and a space at the end`() = uiTest {
        val app = showPage()
        serverField.performTextReplacement("https://weather.example.org:8443 ")
        onNodeWithText("Invalid URL").assertDoesNotExist()
        serverField.performImeAction()
        onNodeWithText("URL saved").assertIsDisplayed()
        assertEquals("https://weather.example.org:8443", app.settings.wttrServer)
        assertTrue("nothing is left to save", state.confirmLeave())
    }

    @Test
    fun `the button of a message is translated`() = uiTest(language = "es") {
        showPage()
        serverField.performImeAction()
        onNodeWithText("No hay cambios para guardar").assertIsDisplayed()
        onNodeWithText("Aceptar").performClick()
        onNodeWithText("No hay cambios para guardar").assertDoesNotExist()
    }

    @Test
    fun `the empty field shows the stored server and asks for a keyboard for addresses`() = uiTest {
        val stored = mapOf(PrefKeys.WTTR_SERVER to "https://example.org")
        showPage(TestApp(this, preferences = stored))
        serverField.performScrollTo().performClick()
        serverField.performTextReplacement("")
        val hint = "Custom wttr.in server, https://example.org"
        serverField.assert(SemanticsMatcher.expectValue(SemanticsProperties.HintText, hint))

        val keyboard = EditorInfo()
        runOnUiThread { view.onCreateInputConnection(keyboard) }
        assertEquals(
            InputType.TYPE_TEXT_VARIATION_URI,
            keyboard.inputType and InputType.TYPE_MASK_VARIATION,
        )
        assertEquals(EditorInfo.IME_ACTION_DONE, keyboard.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    @Test
    fun `returns to the public server`() = uiTest {
        val app = showPage(TestApp(this, preferences = mapOf(PrefKeys.WTTR_SERVER to "https://example.org")))
        serverField.assertTextContains("https://example.org")
        serverField.performTextReplacement("not a url")
        clickReset()
        onNodeWithText("URL restored and saved").assertIsDisplayed()
        onNodeWithText("The weather now comes from this server.", substring = true).assertIsDisplayed()
        onNodeWithText("Invalid URL").assertDoesNotExist()
        serverField.assertTextContains("https://wttr.in")
        assertEquals("https://wttr.in", app.settings.wttrServer)

        onNodeWithText("OK").performClick()
        clickReset()
        onNodeWithText("URL restored and saved").assertIsDisplayed()
    }

    @Test
    fun `forgets weather server failures when server changes`() = uiTest {
        val app = showPage(TestApp(this, wttr = FakeWttr(status = 503)))
        val request = WeatherRequest("https://wttr.in", "Berlin")
        val weather = app.container.weather
        weather.current(request)
        assertNotNull(weather.recentServerFailure(request))

        serverField.performImeAction()
        onNodeWithText("No changes to save").assertIsDisplayed()
        assertNotNull("nothing has changed", weather.recentServerFailure(request))
        onNodeWithText("OK").performClick()

        serverField.performTextReplacement("https://example.org")
        serverField.performImeAction()
        onNodeWithText("URL saved").assertIsDisplayed()
        assertNull(weather.recentServerFailure(request))
        onNodeWithText("OK").performClick()

        weather.current(request)
        clickReset()
        onNodeWithText("URL restored and saved").assertIsDisplayed()
        assertNull(weather.recentServerFailure(request))
        onNodeWithText("OK").performClick()

        weather.current(request)
        clickReset()
        assertNull("also if it is the public server already", weather.recentServerFailure(request))
    }

    @Test
    fun `icons say what they are for, as in the Flutter app`() = uiTest {
        showPage()
        val icons = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
        val names = icons.fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.ContentDescription] }
        // The others are beside their text.
        assertEquals(setOf("Show menu", "Save server", "Reset to wttr.in"), names.toSet())
        val nameless = onAllNodes(hasClickAction()).fetchSemanticsNodes().filter {
            it.label == null && it.config.getOrNull(SemanticsProperties.ContentDescription) == null &&
                !it.config.contains(SemanticsActions.SetText)
        }
        assertEquals(0, nameless.size)
    }

    @Test
    fun `vibrates like the Flutter app`() = uiTest {
        showPage(TestApp(this, preferences = mapOf(PrefKeys.USE_CUSTOM_COLOR to true)))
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
        assertVibration(light) { onNodeWithText("Widget settings").performScrollTo().performClick() }
        assertVibration(light) { chooseInMenu(from = "System", item = "Light") }
        assertVibration(null) { chooseInMenu(from = "Violet Blue", item = "Pear") }
        assertVibration(light) {
            onNodeWithContentDescription("Save server").performScrollTo().performClick()
        }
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
