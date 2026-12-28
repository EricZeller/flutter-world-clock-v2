package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.looksOf
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FactListTest {
    @Test
    fun `a short pair shares a line, a long one is stacked`() = showFacts(352.dp, 1f) { bounds ->
        assertEquals(bounds("Week").top, bounds("52").top)
        assertEquals(bounds("list").right, bounds("52").right)
        assertTrue(bounds("America/Argentina/Buenos_Aires").top >= bounds("IANA time zone").bottom)
    }

    @Test
    fun `long values with large fonts wrap instead of overflowing`() = showFacts(280.dp, 2f) { bounds ->
        val value = bounds("America/Argentina/Buenos_Aires")
        assertTrue("$value", value.right <= bounds("list").right && value.bottom <= bounds("list").bottom)
    }

    private fun showFacts(width: Dp, fontScale: Float, test: (bounds: (String) -> DpRect) -> Unit) =
        uiTest(fontScale = fontScale) {
            val facts = listOf("Week" to "52", "IANA time zone" to "America/Argentina/Buenos_Aires")
            setContent {
                WorldClockTheme(Settings()) { FactList(facts, Modifier.testTag("list").width(width)) }
            }
            // One element for screen readers.
            onNodeWithText("Week").assertTextEquals("Week", "52")
            test { name ->
                val part = if (name == "list") hasTestTag(name) else hasText(name)
                onNode(part, useUnmergedTree = true).getUnclippedBoundsInRoot()
            }
        }

    @Test
    fun `the texts can have another color`() = uiTest {
        lateinit var colors: ColorScheme
        setContent {
            WorldClockTheme(Settings()) {
                colors = MaterialTheme.colorScheme
                Column {
                    FactList(listOf("Week" to "52"))
                    FactList(listOf("Wind" to "13 mph"), color = colors.onSurface)
                }
            }
        }
        for (text in listOf("Week", "52")) assertEquals(colors.onPrimaryContainer, looksOf(text).single().color)
        for (text in listOf("Wind", "13 mph")) assertEquals(colors.onSurface, looksOf(text).single().color)
    }

    @Test
    fun `is laid out as in the Flutter app`() = layoutTest {
        val facts = designReference("components").getValue("facts").jsonArray
            .map { it.jsonArray }.map { (label, value) -> label.text to value.text }
        val layouts = componentReference("factLayouts")
        showEach(layouts) { layout -> Box(Modifier.width(layout.number("width").dp)) { FactList(facts) } }
        val differences = LayoutDifferences(this)
        layouts.forEachIndexed { index, layout ->
            val texts = facts.flatMap { it.toList() }.zip(layout.getValue("texts").jsonArray)
            for ((text, expected) in texts) differences.check(index, layout, hasText(text), expected)
        }
        differences.assertNone()
    }
}
