package de.ericz.worldclockv2.ui.cities

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.Element
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.assertSamePlaces
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A device of the reference pictures and where the Flutter app has everything there, in pixels. */
private class Reference(val name: String) {
    private val values: JsonObject = all.getValue(name).jsonObject
    val screen = Screen.valueOf(text("screen"))
    val language = text("language")
    val isDark = "isDark" in values
    val fontScale = values.getValue("fontScale").jsonPrimitive.float

    fun insets(withKeyboard: Boolean = false) =
        keyboard(if (withKeyboard) number("keyboard") else 0, number("top"), number("bottom"))

    fun elements(page: String): List<Element> = values.getValue(page).jsonArray.map { element ->
        val (left, top, right, bottom) = element.jsonArray.take(4).map { it.jsonPrimitive.int }
        Element(element.jsonArray[4].jsonPrimitive.content, left, top, right, bottom)
    }

    private fun text(key: String) = values.getValue(key).jsonPrimitive.content

    private fun number(key: String) = values.getValue(key).jsonPrimitive.int

    private companion object {
        val all = DataReference.load("cities_bounds")
    }
}

/**
 * On the pages with lists of cities everything is where the Flutter app has it. The bounds are those that a
 * screen reader got from it on an emulator, with the same user.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CitiesPlacesTest {
    private fun onDevices(vararg names: String, test: PageTest.(Reference, TestApp) -> Unit) {
        for (name in names) {
            val reference = Reference(name)
            uiTest(reference.screen, reference.language, reference.isDark, reference.fontScale) {
                val app = TestApp(
                    this,
                    cities = LogicData.cities,
                    preferences = userOfPictures,
                    start = Instant.parse("2026-12-28T06:34:00Z"),
                )
                app.insets = reference.insets()
                test(reference, app)
            }
        }
    }

    private fun PageTest.show(app: TestApp, configuredWidgetId: Int? = null) = setContent {
        WithDevice(app) {
            WorldClockApp(app.container, app.taps, configuredWidgetId, onWidgetConfigured = {})
        }
    }

    /** They are sorted in the background; until then Berlin stands for the favorites. */
    private fun PageTest.waitForCities() {
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasText("Mama") and isPlaced).fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()
    }

    private fun PageTest.showCities(reference: Reference, app: TestApp) {
        show(app)
        val tab = reference.elements("cities").first().label
        onNode(hasText(tab) and hasClickAction()).performClick()
        waitForCities()
    }

    private val SemanticsNode.label: String
        get() = if (SemanticsProperties.EditableText in config) "field" else {
            val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            (texts + config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()).joinToString("\n")
        }

    /** What a screen reader finds, small buttons as large as they can be touched. */
    private fun PageTest.found(): List<Element> {
        val smallest = with(density) { 48.dp.toPx() }
        return onAllNodes(isPlaced and SemanticsMatcher("has a label") { it.label.isNotEmpty() })
            .fetchSemanticsNodes()
            .map { node ->
                val isSmall = SemanticsActions.OnClick in node.config && node.size.height < smallest
                val bounds =
                    if (isSmall) node.touchBoundsInRoot else Rect(node.positionOnScreen, node.size.toSize())
                Element(
                    node.label,
                    bounds.left.roundToInt(),
                    bounds.top.roundToInt(),
                    bounds.right.roundToInt(),
                    bounds.bottom.roundToInt(),
                )
            }
    }

    /**
     * Within 4 pixels, which are 1.5 dp, as this screen is up to 2 pixels smaller. On Android a line of text is
     * a whole number of pixels high, so a row can be a pixel higher, which adds up further down.
     */
    private fun PageTest.assertPlaces(expected: List<Element>) =
        assertSamePlaces(expected, found()) { element ->
            4 + expected.count { "UTC" in it.label && it.top < element.top } / 2
        }

    private fun PageTest.picture(name: String) = screenshot("cities/$name", onAllNodes(isRoot()).onFirst())

    @Test
    fun `the cities`() =
        onDevices("en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet") { reference, app ->
            showCities(reference, app)
            picture("${reference.name}-07")
            val expected = reference.elements("cities")
            // In a favorite with letters twice as large, words are longer than their line there, which Android
            // breaks in other places.
            assertPlaces(
                if (reference.fontScale == 1f) expected
                else expected.takeWhile { "UTC" !in it.label },
            )
        }

    @Test
    fun `a search with the keyboard`() =
        onDevices("en-light", "de-dark", "en-700", "en-land", "en-tablet") { reference, app ->
            showCities(reference, app)
            onNode(hasSetTextAction()).performClick()
            onNode(hasSetTextAction()).performTextInput("york")
            app.insets = reference.insets(withKeyboard = true)
            waitForIdle()
            picture("${reference.name}-08")
            assertPlaces(reference.elements("search"))
            val results = if (reference.language == "de") "11 Treffer" else "11 results"
            onNode(hasSetTextAction()).assert(hasStateDescription(results))
        }

    @Test
    fun `the menu with the orders`() =
        onDevices("en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet") { reference, app ->
            showCities(reference, app)
            onNodeWithContentDescription(reference.elements("sort").first().label).performClick()
            waitForIdle()
            screenshot("cities/${reference.name}-09", onNode(isDialog()))
            assertPlaces(reference.elements("sort"))
        }

    @Test
    fun `the cities to choose for a widget`() =
        onDevices("en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet") { reference, app ->
            // The widget of the pictures has a city that is in none of the lists, so none is marked.
            app.store { saveWidgetCity(4, custom()) }
            show(app, configuredWidgetId = 4)
            waitForCities()
            picture("${reference.name}-17")
            assertPlaces(reference.elements("picker"))
        }
}
