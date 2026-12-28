package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.ui.theme.color.onAndroid
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals

/** What the shared widgets of the Flutter app look like and where their parts are. */
fun componentReference(key: String): List<JsonObject> =
    designReference("components").getValue(key).jsonArray.map { it.jsonObject }

fun JsonObject.number(key: String): Float = getValue(key).number

fun JsonObject.text(key: String): String = getValue(key).text

/** A test on a version of Android that scales big fonts like the tests of Flutter. */
@OptIn(ExperimentalTestApi::class)
fun layoutTest(
    screen: Screen = Screen.Tablet,
    fontScale: Float = 1f,
    test: suspend AndroidComposeUiTest<ComponentActivity>.() -> Unit,
) = onAndroid(33) { uiTest(screen, fontScale = fontScale, test = test) }

/** Shows [content] for each of the [layouts] with its font size, below each other. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.showEach(
    layouts: List<JsonObject>,
    content: @Composable (JsonObject) -> Unit,
) = setContent {
    WorldClockTheme(Settings()) {
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
            layouts.forEachIndexed { index, layout ->
                val density = Density(LocalDensity.current.density, layout.number("scale"))
                CompositionLocalProvider(LocalDensity provides density) {
                    ProvideTextScale { Box(Modifier.testTag("$index")) { content(layout) } }
                }
            }
        }
    }
}

/** Collects what is not where it is in the Flutter app. */
@OptIn(ExperimentalTestApi::class)
class LayoutDifferences(private val test: AndroidComposeUiTest<ComponentActivity>) {
    private val found = mutableListOf<String>()

    /** The [part] of what [showEach] shows for the layout at [index]. */
    fun check(index: Int, layout: JsonObject, part: SemanticsMatcher, expected: JsonElement) {
        val origin = test.onNodeWithTag("$index").getUnclippedBoundsInRoot()
        val node = test.onNode(part and hasAnyAncestor(hasTestTag("$index")), useUnmergedTree = true)
        val case = "${part.description} at ${layout["width"]} x ${layout["scale"]}"
        check(case, node, expected, left = origin.left.value, top = origin.top.value)
    }

    /**
     * Compose makes the box of a text up to two pixels wider than its letters, whose width differs
     * by up to a hundredth.
     *
     * It also gives every line whole pixels, up to half of one more or less than in Flutter. Below
     * several [lines] that adds up, but only half of it in the middle of the screen.
     */
    fun check(
        case: String,
        node: SemanticsNodeInteraction,
        expected: JsonElement,
        left: Float = 0f,
        top: Float = 0f,
        lines: Int = 0,
    ) {
        val pixel = 1 / test.density.density
        val actual = node.getUnclippedBoundsInRoot()
        val edges = listOf(actual.left, actual.right, actual.top, actual.bottom).map { it.value }
        val (expectedLeft, expectedTop, expectedRight, expectedBottom) = expected.jsonArray.map { it.number }
        val across = maxOf(abs(edges[0] - left - expectedLeft), abs(edges[1] - left - expectedRight))
        val down = maxOf(abs(edges[2] - top - expectedTop), abs(edges[3] - top - expectedBottom))
        if (across > 2 * pixel + actual.width / 100.dp || down > 1.5f * pixel + lines * pixel / 4) {
            found += "$case is $across across and $down down from $expected"
        }
    }

    fun assertNone() = assertEquals("", found.joinToString("\n"))
}
