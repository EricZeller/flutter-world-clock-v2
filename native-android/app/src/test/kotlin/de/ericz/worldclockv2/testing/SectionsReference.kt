package de.ericz.worldclockv2.testing

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** An element of a page and where it is on the screen, in pixels. */
data class Element(val label: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun movedDown(distance: Int) = copy(top = top + distance, bottom = bottom + distance)

    fun isWithin(tolerance: Int, of: Element) = abs(left - of.left) <= tolerance && abs(top - of.top) <= tolerance &&
        abs(right - of.right) <= tolerance && abs(bottom - of.bottom) <= tolerance
}

/**
 * The accessibility trees of the Flutter app on an emulator with Android 14, condensed to the weather,
 * the local time, the forecast, the menu and the About page. [name] says language, look and device.
 */
class SectionsReference(name: String) {
    private val values: JsonObject = all.getValue(name).jsonObject
    val screen = Screen.valueOf(values.getValue("screen").jsonPrimitive.content)
    val language = values.getValue("language").jsonPrimitive.content
    val isDark = values["isDark"]?.jsonPrimitive?.boolean == true
    val fontScale = values.getValue("fontScale").jsonPrimitive.float
    val statusBar = values.getValue("top").jsonPrimitive.int
    val isOffline = values["isOffline"]?.jsonPrimitive?.boolean == true

    /** When the picture was taken, on the clocks of Berlin and of the device. */
    val time: Instant =
        Instant.parse("2026-12-28T${values["time"]?.jsonPrimitive?.content ?: "07:33:00"}+01:00")

    fun elements(page: String): List<Element> = values.getValue(page).jsonArray.map { element ->
        val (left, top, right, bottom) = element.jsonArray.take(4).map { it.jsonPrimitive.int }
        Element(element.jsonArray[4].jsonPrimitive.content, left, top, right, bottom)
    }

    companion object {
        private val all = DataReference.load("sections_bounds")
        private val berlinAndReport =
            Json.parseToJsonElement(resourceText("/fixtures/reference_berlin.json")).jsonObject

        val berlin = City.fromJson(berlinAndReport.getValue("city"))

        /** Its time is that of the device, which has to be in Berlin. */
        val report get() = WeatherReport.fromJson(berlinAndReport.getValue("report"))

        /** The settings of the user in the pictures. */
        val preferences = mapOf<String, Any>(
            "useCustomColor" to true,
            "colorIndex" to 8L,
            "customColor" to 0xFF009688L,
            "useFahrenheit" to true,
            "showSecondsLocal" to true,
            "showDayOfYear" to true,
            "showMoonPhase" to false,
        )
    }
}

/** Everything a screen reader finds, labeled as Flutter does: first the texts, then the descriptions. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.elements(): List<Element> =
    onAllNodes(SemanticsMatcher("has a label") { it.label.isNotEmpty() })
        .fetchSemanticsNodes()
        .map { node ->
            val bounds = node.boundsInRoot
            Element(
                node.label,
                bounds.left.roundToInt(),
                bounds.top.roundToInt(),
                bounds.right.roundToInt(),
                bounds.bottom.roundToInt(),
            )
        }

private val SemanticsNode.label: String
    get() {
        val texts = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        return (texts + config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()).joinToString("\n")
    }

/**
 * Fails with a list of all [expected] elements that are missing in [actual] or more pixels away than
 * the [tolerance]; 3 are about one dp on a phone.
 */
fun assertSamePlaces(expected: List<Element>, actual: List<Element>, tolerance: (Element) -> Int = { 3 }) {
    val wrong = expected.mapNotNull { element ->
        val candidates = actual.filter { it.label == element.label }
        when {
            candidates.isEmpty() -> "missing: $element"
            candidates.none { it.isWithin(tolerance(element), element) } ->
                "Flutter: $element\n    here: ${candidates.first()}"
            else -> null
        }
    }
    if (wrong.isNotEmpty()) {
        throw AssertionError("${wrong.size} of ${expected.size} are elsewhere:\n" + wrong.joinToString("\n"))
    }
}
