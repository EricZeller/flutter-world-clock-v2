package de.ericz.worldclockv2.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.about.AboutPage
import de.ericz.worldclockv2.ui.cities.CustomCityDialog
import de.ericz.worldclockv2.ui.cities.RenameCityDialog
import de.ericz.worldclockv2.ui.components.SnackBarHost
import de.ericz.worldclockv2.ui.components.Tooltip
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import de.ericz.worldclockv2.ui.home.WidgetCityPage
import de.ericz.worldclockv2.ui.settings.SettingsPage
import de.ericz.worldclockv2.ui.settings.WidgetSettingsPage
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.shell.AppShell
import de.ericz.worldclockv2.ui.shell.ShellState
import de.ericz.worldclockv2.ui.shell.Tab
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.widgetcity.WidgetCityPickerPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The colors and fonts that every page of the Flutter app sets for itself. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PageStyleTest {
    private lateinit var colors: ColorScheme
    private val tabs = ShellState(confirmLeaveSettings = { true })

    private fun AndroidComposeUiTest<ComponentActivity>.show(
        preferences: Map<String, Any> = emptyMap(),
        page: @Composable (TestApp) -> Unit,
    ) {
        val app = TestApp(this, preferences = preferences + ("useCustomColor" to true))
        setAppContent(app) {
            colors = MaterialTheme.colorScheme
            Box(Modifier.testTag("page")) { page(app) }
        }
        waitForIdle()
    }

    @Composable
    private fun Tabs(app: TestApp) = AppShell(tabs, rememberSettingsPageState(), app.taps, {}, {}, {})

    private fun AndroidComposeUiTest<ComponentActivity>.select(tab: Tab) {
        runOnIdle { tabs.select(tab) }
        waitForIdle()
    }

    /** The [bar] is 147 pixels high. The color of the [page] is taken just below, or from its last line. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertBackground(
        bar: Color,
        page: Color,
        isPageTakenBelow: Boolean = false,
    ) {
        val picture = onNodeWithTag("page").captureToImage().asAndroidBitmap()
        val actual = listOf(
            picture.getPixel(picture.width / 5, 4),
            picture.getPixel(3, if (isPageTakenBelow) picture.height - 4 else 150),
        )
        assertEquals(listOf(bar, page).map { "%08x".format(it.toArgb()) }, actual.map { "%08x".format(it) })
    }

    private fun AndroidComposeUiTest<ComponentActivity>.assertClockColor(city: String, details: String) {
        val time = Regex("""\d\d:\d\d:\d\d""")
        val clock = texts().filter { it.text.text in listOf(city, details) || it.text.text.matches(time) }
        assertEquals(List(3) { colors.onPrimaryContainer }, clock.map { it.style.color })
    }

    @Test
    fun `the tabs have the backgrounds of the Flutter app`() = uiTest {
        show { Tabs(it) }
        assertBackground(bar = colors.primaryContainer, page = colors.primaryContainer)
        assertClockColor("Berlin", "Germany, UTC+02:00")

        select(Tab.Map)
        assertBackground(bar = colors.primaryContainer, page = colors.surfaceContainer)
        select(Tab.Cities)
        assertBackground(bar = colors.primaryContainer, page = colors.surfaceContainer)
        select(Tab.Settings)
        assertBackground(bar = colors.primaryContainer, page = colors.surfaceContainer)
    }

    @Test
    fun `the other pages have the backgrounds of the Flutter app`() {
        uiTest {
            show { WidgetCityPage(tokyo, onBack = {}) }
            assertBackground(bar = colors.primaryContainer, page = colors.primaryContainer)
            assertClockColor("Tokyo", "Japan, UTC+09:00")
        }
        uiTest {
            show { WidgetCityPickerPage(widgetId = 5, onDone = {}) }
            assertBackground(bar = colors.primaryContainer, page = colors.surfaceContainer)
        }
        uiTest {
            show { AboutPage(onBack = {}) }
            assertBackground(bar = colors.primaryContainer, page = colors.surfaceContainer)
        }
        uiTest {
            // The preview below the bar has a background of its own.
            show { WidgetSettingsPage(onBack = {}) }
            assertBackground(bar = colors.primaryContainer, page = colors.surface, isPageTakenBelow = true)
        }
    }

    /**
     * In the Flutter app the bar notices it by itself, here every page has to tell it. For the clocks, the
     * cities and the page about the app see their own tests.
     */
    @Test
    fun `the bars of the other pages are tinted while something is scrolled`() {
        assertTintedBar { SettingsPage(rememberSettingsPageState(), onShowAbout = {}, onShowWidgetSettings = {}, onRestored = {}) }
        assertTintedBar { WidgetCityPage(tokyo, onBack = {}) }
        assertTintedBar { WidgetCityPickerPage(widgetId = 5, onDone = {}) }
        assertTintedBar { WidgetSettingsPage(onBack = {}) }
    }

    /** Scrolled, the bar of the [page] has the tint over its color. */
    private fun assertTintedBar(page: @Composable (TestApp) -> Unit) = uiTest(Screen.Landscape) {
        show(page = page)
        fun scrollBy(distance: Float) {
            onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, distance) }
            waitForIdle()
        }
        fun assertBar(color: Color) {
            val picture = onNodeWithTag("page").captureToImage().asAndroidBitmap()
            assertEquals(Color(color.toArgb()), Color(picture.getPixel(picture.width / 5, 4)))
        }
        assertBar(colors.primaryContainer)
        scrollBy(60f)
        assertBar(colors.surfaceTint.copy(alpha = 0.08f).compositeOver(colors.primaryContainer))
        scrollBy(-60f)
        assertBar(colors.primaryContainer)
    }

    private fun AndroidComposeUiTest<ComponentActivity>.texts(): List<TextLayoutInput> {
        val hasLayout = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        val nodes = onAllNodes(hasLayout, useUnmergedTree = true).fetchSemanticsNodes()
        // Not those of the tabs behind.
        return nodes.filter { it.layoutInfo.isPlaced }.map { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.single().layoutInput
        }
    }

    /** [accents] are in Pacifico and everything else is in Red Hat Display. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertFonts(vararg accents: Pair<String, Float>) {
        val texts = texts()
        assertTrue("$texts", texts.size > accents.size)
        val actual = texts.filter { input ->
            val font = AppFont.entries.find { it.family == input.style.fontFamily }
            assertNotNull("${input.text} is in ${input.style.fontFamily}", font)
            font == AppFont.Pacifico
        }
        assertEquals(accents.toList(), actual.map { it.text.text to it.style.fontSize.value })
    }

    @Test
    fun `on the tabs only the city and the titles are in Pacifico`() {
        uiTest {
            show { Tabs(it) }
            assertFonts("Clocks" to 24f, "Berlin" to 55f)
            select(Tab.Map)
            assertFonts("Map" to 24f)
            select(Tab.Cities)
            assertFonts("Cities" to 24f)
            select(Tab.Settings)
            assertFonts("Settings" to 24f)
            select(Tab.Clocks)
            onNodeWithText("☁️ Cloudy +20°C").performClick()
            waitForIdle()
            assertFonts("Clocks" to 24f, "Berlin" to 55f, "Berlin" to 28f)
        }
        uiTest {
            show(mapOf("homeOverview" to true)) { Tabs(it) }
            assertFonts("Clocks" to 24f)
        }
    }

    @Test
    fun `on the other pages only cities, titles and headings are in Pacifico`() {
        uiTest {
            show { WidgetCityPage(tokyo, onBack = {}) }
            assertFonts("Clocks" to 24f, "Tokyo" to 55f)
        }
        uiTest {
            show { WidgetCityPickerPage(widgetId = 5, onDone = {}) }
            assertFonts("City for this widget" to 24f)
        }
        uiTest {
            show { AboutPage(onBack = {}) }
            assertFonts(
                "About" to 24f,
                "World Clock v2" to 24f,
                "License" to 24f,
                "Data sources" to 24f,
                "Contact" to 24f,
            )
        }
        for ((layout, size) in listOf("detailed" to 28f, "compact" to 20f)) uiTest {
            show(mapOf("widgetLayout" to layout)) { WidgetSettingsPage(onBack = {}) }
            assertFonts("Widget settings" to 24f, "Berlin" to size)
        }
    }

    @Test
    fun `menus and messages are in Red Hat Display`() {
        uiTest {
            show { Tabs(it) }
            onNodeWithContentDescription("Show menu").performClick()
            assertPlain("Source code", "Clocks" to 24f, "Berlin" to 55f)
        }
        uiTest {
            show { Tabs(it) }
            select(Tab.Cities)
            onNodeWithContentDescription("Sort by").performClick()
            assertPlain("Country", "Cities" to 24f)
        }
        uiTest {
            show { Tabs(it) }
            select(Tab.Settings)
            onNodeWithText("System", useUnmergedTree = true).performClick()
            assertPlain("Dark", "Settings" to 24f)
        }
        uiTest {
            show {
                val snackBars = rememberSnackBars()
                LaunchedEffect(snackBars) { snackBars.show("Tokyo removed", actionLabel = "Undo") }
                SnackBarHost(snackBars)
            }
            assertPlain("Undo")
        }
        uiTest {
            show { Tooltip("Sort by") { Text("Sort") } }
            onNodeWithText("Sort").performTouchInput { down(center) }
            mainClock.advanceTimeBy(1000)
            assertPlain("Sort by")
        }
    }

    /** [text] is on screen in Red Hat Display, and only the [accents] are not. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertPlain(
        text: String,
        vararg accents: Pair<String, Float>,
    ) {
        waitForIdle()
        assertTrue(text, texts().any { it.text.text == text })
        assertFonts(*accents)
    }

    @Test
    fun `dialogs are all in Red Hat Display`() {
        uiTest {
            show { RenameCityDialog(City.Berlin, onSave = {}, onDismiss = {}) }
            assertFonts()
        }
        uiTest {
            val cities = listOf(City.Berlin, tokyo)
            show { CustomCityDialog(cities, emptyMap(), editing = tokyo, onSave = {}, onDismiss = {}) }
            assertFonts()
        }
    }
}
