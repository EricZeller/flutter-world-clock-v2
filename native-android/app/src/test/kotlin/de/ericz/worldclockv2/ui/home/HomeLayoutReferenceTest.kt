package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.runAndroidComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.layoutsOf
import de.ericz.worldclockv2.testing.patience
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.components.number
import de.ericz.worldclockv2.ui.components.text
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.map.objects
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.color.onAndroid
import java.time.Instant
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ErrorCollector
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compares the clock of a city, the dots below its page and the rows of the overview with the Flutter app, in
 * windows and with settings of which there are no pictures. For those with pictures see [HomeLayoutTest]. The
 * values come from `tools/reference/home_layout_reference_test.dart`.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeLayoutReferenceTest {
    @get:Rule
    val errors = ErrorCollector()

    /** Shows the page as in the [case] and calls [compare] with what it is compared with. */
    private fun check(
        case: JsonObject,
        compare: AndroidComposeUiTest<ComponentActivity>.(Differences) -> Unit,
    ) = withDeviceZone("Europe/Berlin") {
        // Android 14 and newer enlarge big texts less than the tests of Flutter.
        onAndroid(33) {
            val (width, height) = case.getValue("window").jsonArray.map { it.jsonPrimitive.int }
            val size = "w${width}dp-h${height}dp-${if (width > height) "land" else "port"}"
            RuntimeEnvironment.setQualifiers("${case.text("language")}-$size-notnight-420dpi")
            RuntimeEnvironment.setFontScale(case.number("scale"))
            runAndroidComposeUiTest<ComponentActivity>(testTimeout = patience) {
                val cities = case.getValue("cities").jsonArray.map { it.texts }.map { names ->
                    LogicData.city(names.first()).withLabel(names.getOrNull(1))
                }
                val settings = case.getValue("settings").jsonObject.mapValues { it.value.jsonPrimitive.boolean }
                val app = TestApp(
                    this,
                    cities = LogicData.cities,
                    wttr = FakeWttr(offline = true),
                    preferences = favorites(*cities.toTypedArray(), index = case.number("index").toInt()) + settings,
                    start = Instant.parse("2026-12-28T06:34:11.100Z"),
                )
                setAppContent(app) {
                    CompositionLocalProvider(LocalPageInsets provides WindowInsets(0)) {
                        HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {})
                    }
                }
                waitForIdle()
                errors.checkSucceeds {
                    val found = Differences(density.density).also { compare(it) }.found
                    assertEquals(case.description, "", found.joinToString("\n"))
                }
            }
        }
    }

    private val JsonObject.description
        get() = listOf("window", "scale", "language", "cities", "settings").joinToString(" ") { "${getValue(it)}" }

    /** Collects what is not where it is in the Flutter app, also of what is drawn smaller than it is. */
    private class Differences(private val density: Float) {
        val found = mutableListOf<String>()

        /**
         * Only what is in sight counts, which is above [end]. As for the shared parts of the pages Compose rounds
         * the width of a text and the height of each of the [lines] above it to pixels.
         */
        fun check(what: String, node: SemanticsNodeInteraction, place: JsonElement, end: Float, lines: Int = 0) {
            val actual = node.fetchSemanticsNode().boundsInRoot
            val (left, top, right, bottom) = place.jsonArray.map { it.number * density }
            val across = maxOf(abs(actual.left - left), abs(actual.right - right))
            val down = maxOf(abs(actual.top - top), abs(actual.bottom - minOf(bottom, end * density)))
            if (across > 2 + actual.width / (100 * density) || down > 1.5f + lines / 4f) {
                found += "$what is $across px across and $down down from $place"
            }
        }
    }

    @Test
    fun `the clock and the dots are where they are in the Flutter app`() {
        for (case in designReference("home_layout").getValue("pages").objects) check(case) { differences ->
            val end = case["dots"]?.let { it.jsonArray[1].number } ?: case.height
            fun compare(text: String, place: JsonElement, lines: Int = 0) = differences.check(
                text,
                // The list beside the page has the name as well.
                onNode(hasText(text) and !hasAnyAncestor(isSelectable()), useUnmergedTree = true),
                place,
                end,
                lines,
            )
            val (name, nameBounds) = case.getValue("name").jsonArray
            compare(name.text, nameBounds)
            var lines = 0
            case["details"]?.jsonArray?.let { (expected, bounds) ->
                val details = expected.texts.joinToString(" ").replace("- ", "-")
                compare(details, bounds)
                assertEquals(expected.texts, linesOf(details))
                lines = expected.texts.size
            }
            val (time, timeBounds) = case.getValue("time").jsonArray
            compare(time.text, timeBounds, lines)
            case["half"]?.jsonArray?.let { (half, bounds) -> compare(half.text, bounds, lines) }
            case["dots"]?.let { differences.check("dots", onNode(position), it, case.height) }
        }
    }

    @Test
    fun `the rows of the overview are where they are in the Flutter app`() {
        for (case in designReference("home_layout").getValue("overviews").objects) check(case) { differences ->
            case.getValue("rows").objects.forEachIndexed { index, row ->
                val bounds = row.getValue("bounds")
                if (bounds.jsonArray[1].number > case.height - 1) return@forEachIndexed
                val texts = row.getValue("texts").jsonArray.map { it.jsonArray }
                val name = texts.first().first().text
                // Each row above consists of two lines and two spaces.
                val lines = 4 * index
                differences.check(
                    "row of $name", onNode(hasText(name) and hasClickAction()), bounds, case.height, lines,
                )
                for ((text, place) in texts) if (place.jsonArray[1].number < case.height - 1) differences.check(
                    text.text,
                    onNode(hasText(text.text) and hasAnyAncestor(hasClickAction()), useUnmergedTree = true),
                    place,
                    case.height,
                    lines,
                )
            }
        }
    }

    private val JsonObject.height get() = getValue("window").jsonArray.last().number

    /** The dots are one text for screen readers, like `City 1 of 4`. */
    private val position = SemanticsMatcher("position of the city") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            .any { it.matches(Regex("""\D+ \d+ \D+ \d+""")) }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.linesOf(text: String): List<String> {
        val layout = layoutsOf(text).first()
        val shown = layout.layoutInput.text.text
        return List(layout.lineCount) { line ->
            shown.substring(layout.getLineStart(line), layout.getLineEnd(line)).trim().replace("\u200B", "")
        }
    }
}
