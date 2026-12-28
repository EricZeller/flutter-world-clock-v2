package de.ericz.worldclockv2.ui.settings

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The clock of the tests starts at 10:20:30 UTC on 3 October 2026, a Saturday. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetSettingsPageTest {
    private lateinit var colors: ColorScheme
    private var backs = 0

    private fun AndroidComposeUiTest<ComponentActivity>.showPage(
        preferences: Map<String, Any> = emptyMap(),
    ): TestApp {
        val app = TestApp(this, preferences = preferences)
        setAppContent(app) {
            colors = MaterialTheme.colorScheme
            WidgetSettingsPage(onBack = { backs++ })
        }
        return app
    }

    private val AndroidComposeUiTest<ComponentActivity>.slider
        get() = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))

    private val TestApp.opacity get() = container.settings.settings.value.widgetOpacity

    private val AndroidComposeUiTest<ComponentActivity>.labelColor: Color
        get() {
            val texts = mutableListOf<TextLayoutResult>()
            onNodeWithText("Preview")
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(texts) }
            return texts.single().layoutInput.style.color
        }

    @Test
    fun `the preview label is readable in light mode`() = uiTest {
        showPage()
        assertEquals(colors.onSurfaceVariant, labelColor)
        assertWallpaper(
            from = colors.primary.copy(alpha = 0.2f).compositeOver(colors.surface),
            to = colors.primary.copy(alpha = 0.1f).compositeOver(colors.surface),
        )
    }

    @Test
    fun `in dark mode the preview has a dark wallpaper`() = uiTest(isDark = true) {
        showPage()
        assertEquals(Color(0xB3FFFFFF), labelColor)
        assertWallpaper(from = Color(0xFF263238), to = Color(0xFF455A64))
    }

    /** The colors at the top left and the bottom right of what is behind the preview. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertWallpaper(from: Color, to: Color) {
        val page = onRoot().captureToImage().toPixelMap()
        // It is between the app bar and the text below, which keeps 16 dp away.
        val top = with(density) { 56.dp.roundToPx() }
        val textBelow = onNodeWithText("Background opacity").getBoundsInRoot()
        val bottom = with(density) { (textBelow.top - 16.dp).roundToPx() }
        assertNear(from, page[1, top + 1])
        assertNear(to, page[page.width - 2, bottom - 2])
    }

    @Test
    fun `the preview has the chosen opacity`() = uiTest {
        val app = showPage(mapOf(PrefKeys.WIDGET_OPACITY to FlutterPreferences.DOUBLE_PREFIX + "1.0"))
        // The name is 16 dp away from the edges of the widget, whose corners have a radius of 24 dp.
        val name = onNodeWithText("Berlin").getBoundsInRoot()
        fun inCorner(distance: Dp) = with(density) {
            val fromName = distance - 16.dp
            onRoot().captureToImage().toPixelMap()[
                (name.left + fromName).roundToPx(), (name.top + fromName).roundToPx(),
            ]
        }
        val wallpaper = colors.primary.copy(alpha = 0.15f).compositeOver(colors.surface)
        assertNear(wallpaper, inCorner(5.dp), 0.04f)
        assertNear(colors.primaryContainer, inCorner(10.dp))

        app.container.settings.setWidgetOpacity(0.1)
        waitForIdle()
        val translucent = colors.primaryContainer.copy(alpha = 0.1f).compositeOver(wallpaper)
        assertNear(translucent, inCorner(10.dp), 0.04f)
    }

    @Test
    fun `slider and layout do not vibrate, as in the Flutter app`() = uiTest {
        lateinit var view: View
        setAppContent(TestApp(this)) {
            view = LocalView.current
            WidgetSettingsPage(onBack = {})
        }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        slider.performTouchInput { down(center); moveTo(centerLeft); up() }
        onNodeWithText("Compact").performClick()
        waitForIdle()
        assertEquals(HapticFeedbackConstants.LONG_PRESS, shadowOf(view).lastHapticFeedbackPerformed())
    }

    private fun assertNear(expected: Color, actual: Color, tolerance: Float = 0.02f) {
        val difference = maxOf(
            abs(expected.red - actual.red),
            abs(expected.green - actual.green),
            abs(expected.blue - actual.blue),
        )
        assertTrue("$actual, not $expected", difference < tolerance)
    }

    @Test
    fun `the preview respects Fahrenheit`() = uiTest {
        val app = showPage(mapOf(PrefKeys.USE_FAHRENHEIT to true))
        onNodeWithText("☀️ 64°").assertIsDisplayed()
        app.container.settings.setUseFahrenheit(false)
        onNodeWithText("☀️ 18°").assertIsDisplayed()
    }

    @Test
    fun `the page keeps clear of a cutout and the system bars`() = uiTest(Screen.Landscape) {
        val app = TestApp(this)
        app.insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(80, 0, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 100, 60))
            .build()
        setAppContent(app) { WidgetSettingsPage(onBack = {}) }
        waitForIdle()
        val window = checkNotNull(activity).window.decorView
        val page = onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
        assertEquals(80f, page.left, 0f)
        assertEquals(window.width - 100f, page.right, 0f)
        assertEquals(window.height - 60f, page.bottom, 0f)
        // The settings are 680 dp wide in the middle of that.
        val width = with(density) { 680.dp.toPx() }
        val space = with(density) { 16.dp.toPx() }
        val left = page.center.x - width / 2 + space
        assertEquals(left, onNodeWithText("Layout").fetchSemanticsNode().positionInRoot.x, 1f)
    }

    @Test
    fun `the preview shows the date in the app language`() = uiTest(language = "de") {
        showPage()
        onNodeWithText("Vorschau").assertIsDisplayed()
        onNodeWithText("Sa., 3. Okt.").assertIsDisplayed()
    }

    @Test
    fun `the date is in the order of the language`() = uiTest {
        showPage()
        onNodeWithText("Sat, Oct 3").assertIsDisplayed()
    }

    @Test
    fun `the preview shows the selected city in its time zone`() = uiTest {
        showPage(mapOf(CityRepository.SELECTED_CITY to tokyo.toJson().toString()))
        onNodeWithText("Tokyo").assertIsDisplayed()
        onNodeWithText("Berlin").assertDoesNotExist()
        onNodeWithText("19:20").assertIsDisplayed()
    }

    @Test
    fun `the preview shows the name the user gave the city`() = uiTest {
        showPage(favorites(tokyo.withLabel("Mama")))
        onNodeWithText("Mama").assertIsDisplayed()
    }

    @Test
    fun `the preview follows the 12-hour setting`() = uiTest {
        showPage(mapOf(PrefKeys.USE_24_HOUR to false))
        onNodeWithText("12:20 PM").assertIsDisplayed()
    }

    @Test
    fun `the compact preview fits a 12-hour time`() = uiTest {
        showPage(
            mapOf(PrefKeys.USE_24_HOUR to false, PrefKeys.WIDGET_LAYOUT to "compact") +
                favorites(tokyo.withLabel("The city with the longest name of them all")),
        )
        onNodeWithText("Sat, Oct 3").assertDoesNotExist()
        val clock = onNodeWithText("07:20 PM").assertIsDisplayed().getBoundsInRoot()
        val name = onNodeWithText("The city with the longest name of them all").getBoundsInRoot()
        assertTrue("$name beside $clock", name.right <= clock.left)
    }

    @Test
    fun `a long name shrinks beside the weather`() = uiTest {
        showPage(favorites(tokyo.withLabel("The city with the longest name of them all")))
        val name = onNodeWithText("The city with the longest name of them all").getBoundsInRoot()
        val weather = onNodeWithText("☀️ 18°").assertIsDisplayed().getBoundsInRoot()
        assertTrue("$name beside $weather", name.right <= weather.left)
    }

    @Test
    fun `the preview goes on with the time`() = uiTest {
        showPage()
        onNodeWithText("12:20").assertIsDisplayed()
        mainClock.advanceTimeBy(30_000)
        onNodeWithText("12:21").assertIsDisplayed()
    }

    @Test
    fun `the home screen widget is updated once the slider is released`() = uiTest {
        val app = showPage()
        slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "78%"))
        slider.performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(-20f, 0f)) }
        }
        waitForIdle()
        assertTrue("the preview follows the slider while dragging: ${app.opacity}", app.opacity < 0.5)
        assertEquals(null, app.widgets.current["widgetOpacity"])

        slider.performTouchInput { up() }
        waitForIdle()
        assertEquals("${app.opacity}", app.widgets.current["widgetOpacity"])
        assertEquals(1, app.widgets.updates)
    }

    @Test
    fun `the slider comes to a resting finger, but not to one that scrolls the page`() = uiTest {
        val app = showPage()
        slider.performTouchInput { down(Offset(width * 0.25f, centerY)) }
        mainClock.advanceTimeBy(50)
        assertEquals(0.8, app.opacity, 0.0)
        mainClock.advanceTimeBy(100)
        val resting = app.opacity
        assertTrue("$resting", resting in 0.25..0.35)
        assertEquals(0, app.widgets.updates)
        slider.performTouchInput { up() }
        waitForIdle()
        assertEquals("the same place", resting, app.opacity, 0.001)
        assertEquals(1, app.widgets.updates)

        slider.performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -40f)) }
            up()
        }
        waitForIdle()
        assertEquals(resting, app.opacity, 0.001)
    }

    @Test
    fun `the widgets are also updated if a resting finger goes on to scroll the page`() =
        uiTest(Screen.Landscape) {
            val app = showPage()
            onNodeWithText("Layout").performScrollTo()
            val before = slider.getBoundsInRoot().top
            slider.performTouchInput { down(Offset(width * 0.25f, centerY)) }
            mainClock.advanceTimeBy(150)
            assertEquals(0, app.widgets.updates)
            slider.performTouchInput {
                repeat(5) { moveBy(Offset(0f, 40f)) }
                up()
            }
            waitForIdle()
            assertTrue("the page has scrolled", slider.getBoundsInRoot().top > before)
            assertTrue("${app.opacity}", app.opacity < 0.4)
            assertEquals("${app.opacity}", app.widgets.current["widgetOpacity"])
            assertEquals(1, app.widgets.updates)
        }

    @Test
    fun `the widgets are updated once if a resting finger goes on to move the slider`() = uiTest {
        val app = showPage()
        slider.performTouchInput { down(Offset(width * 0.25f, centerY)) }
        mainClock.advanceTimeBy(150)
        val resting = app.opacity
        slider.performTouchInput { repeat(5) { moveBy(Offset(40f, 0f)) } }
        waitForIdle()
        assertTrue("$resting to ${app.opacity}", app.opacity > resting + 0.1)
        assertEquals(0, app.widgets.updates)
        slider.performTouchInput { up() }
        waitForIdle()
        assertEquals("${app.opacity}", app.widgets.current["widgetOpacity"])
        assertEquals(1, app.widgets.updates)
    }

    @Test
    fun `the arrow keys move the slider by 5 percent`() = uiTest {
        val app = showPage(mapOf(PrefKeys.WIDGET_OPACITY to FlutterPreferences.DOUBLE_PREFIX + "0.55"))
        slider.requestFocus()
        fun press(key: Key) {
            slider.performKeyInput { pressKey(key) }
            waitForIdle()
        }
        for ((presses, key) in listOf(Key.DirectionRight, Key.DirectionUp).withIndex()) {
            press(key)
            assertEquals("$key", 0.55 + 0.045 * (presses + 1), app.opacity, 0.001)
            assertEquals("${app.opacity}", app.widgets.current["widgetOpacity"])
            assertEquals(presses + 1, app.widgets.updates)
        }
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        assertEquals(0.55, app.opacity, 0.001)

        // The widgets wait until a key that is held is let go.
        val updates = app.widgets.updates
        slider.performKeyInput {
            keyDown(Key.DirectionRight)
            advanceEventTime(3000)
        }
        waitForIdle()
        assertEquals("not beyond the end", 1.0, app.opacity, 0.0)
        assertEquals(updates, app.widgets.updates)
        slider.performKeyInput { keyUp(Key.DirectionRight) }
        waitForIdle()
        assertEquals(updates + 1, app.widgets.updates)
    }

    @Test
    fun `the slider shows that the keyboard moves it`() = uiTest {
        lateinit var focus: FocusManager
        lateinit var input: InputModeManager
        val middle = mapOf(PrefKeys.WIDGET_OPACITY to FlutterPreferences.DOUBLE_PREFIX + "0.55")
        setAppContent(TestApp(this, preferences = middle)) {
            focus = LocalFocusManager.current
            input = LocalInputModeManager.current
            colors = MaterialTheme.colorScheme
            WidgetSettingsPage(onBack = {})
        }
        // The thumb is in the middle, with a radius of 10 dp and that of the halo of 24 dp.
        fun besideThumb() = with(density) {
            val picture = slider.captureToImage().toPixelMap()
            picture[picture.width / 2, picture.height / 2 - 18.dp.roundToPx()]
        }
        val before = besideThumb()
        slider.requestFocus()
        waitForIdle()
        assertEquals("a finger needs no such hint", before, besideThumb())
        runOnUiThread { input.requestInputMode(InputMode.Keyboard) }
        waitForIdle()
        assertNear(colors.primary.copy(alpha = 0.1f).compositeOver(before), besideThumb())
        assertTrue("$before", before != besideThumb())

        runOnUiThread { focus.clearFocus() }
        waitForIdle()
        assertEquals(before, besideThumb())
    }

    @Test
    fun `the slider goes from 10 to 100 percent and takes over what screen readers set`() = uiTest {
        val app = showPage(mapOf(PrefKeys.WIDGET_LAYOUT to "compact"))
        slider.performTouchInput { down(center); moveTo(centerLeft); up() }
        waitForIdle()
        assertEquals(0.1, app.opacity, 0.0)
        slider.performTouchInput { down(center); moveTo(centerRight); up() }
        waitForIdle()
        assertEquals(1.0, app.opacity, 0.0)

        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        waitForIdle()
        assertEquals(0.55, app.opacity, 1e-6)
        slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "50%"))
        assertEquals("${app.opacity}", app.widgets.current["widgetOpacity"])
        assertEquals("compact", app.widgets.current["widgetLayout"])
    }

    @Test
    fun `the layout is stored and reaches the widgets at once`() = uiTest {
        val app = showPage()
        onNodeWithText("Detailed").assertIsSelected().performClick()
        waitForIdle()
        assertEquals("the chosen one changes nothing", 0, app.widgets.updates)

        // The buttons react a bit above and below what is drawn, like those of Flutter.
        onNodeWithText("Compact").assertIsNotSelected()
            .performTouchInput { click(Offset(centerX, 1f)) }
        onNodeWithText("Compact").assertIsSelected()
        onNodeWithText("Sat, Oct 3").assertDoesNotExist()
        assertEquals(WidgetLayout.Compact, app.container.settings.settings.value.widgetLayout)
        assertEquals("compact", app.widgets.current["widgetLayout"])
        assertEquals("0.8", app.widgets.current["widgetOpacity"])
        assertEquals(1, app.widgets.updates)
    }

    @Test
    fun `has a back button`() = uiTest {
        showPage()
        onNodeWithContentDescription("Back").performClick()
        assertEquals(1, backs)
    }
}
