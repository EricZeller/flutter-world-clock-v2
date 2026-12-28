package de.ericz.worldclockv2.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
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

    @Test
    fun `the preview label is readable in light mode`() = uiTest {
        showPage()
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText("Preview").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(colors.onSurfaceVariant, layouts.single().layoutInput.style.color)
    }

    @Test
    fun `the preview shows the date in the app language`() = uiTest(language = "de") {
        showPage()
        onNodeWithText("Vorschau").assertIsDisplayed()
        onNodeWithText("Sa., 3. Okt.").assertIsDisplayed()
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
        onNodeWithText("Sat, 3. Oct").assertDoesNotExist()
        val clock = onNodeWithText("07:20 PM").assertIsDisplayed().getBoundsInRoot()
        val name = onNodeWithText("The city with the longest name of them all").getBoundsInRoot()
        assertTrue("$name beside $clock", name.right <= clock.left)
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

        onNodeWithText("Compact").assertIsNotSelected().performClick()
        onNodeWithText("Compact").assertIsSelected()
        onNodeWithText("Sat, 3. Oct").assertDoesNotExist()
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
