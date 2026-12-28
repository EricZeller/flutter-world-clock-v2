package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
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
class InfoChipTest {
    @Test
    fun `a long label wraps instead of overflowing`() = uiTest(fontScale = 2f) {
        val label = "Gibbeuse décroissante · 98%"
        setContent {
            WorldClockTheme(Settings()) {
                Box(Modifier.width(280.dp)) { InfoChip(label, Modifier.testTag("chip"), symbol = "🌖") }
            }
        }
        val chip = onNodeWithTag("chip").getUnclippedBoundsInRoot()
        assertTrue("$chip", chip.width <= 280.dp)
        val text = onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("$text is not inside $chip", text.right <= chip.right - 12.dp && text.height > 60.dp)
    }

    @Test
    fun `screen readers say what the label is`() = uiTest {
        setContent {
            WorldClockTheme(Settings()) {
                InfoChip("08:17 – 15:59", icon = R.drawable.ic_wb_twilight_rounded, tooltip = "Sunrise")
            }
        }
        onNodeWithText("08:17 – 15:59")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sunrise"))
    }

    @Test
    fun `screen readers do not hear the emoji`() = uiTest {
        setContent {
            WorldClockTheme(Settings()) { InfoChip("Waning gibbous", symbol = "🌖", tooltip = "Moon phase") }
        }
        onNodeWithText("🌖", useUnmergedTree = true).assertExists()
        onNodeWithText("Waning gibbous").assertTextEquals("Waning gibbous")
    }

    @Test
    fun `is laid out as in the Flutter app`() = layoutTest {
        val layouts = componentReference("chips")
        showEach(layouts) { layout ->
            Box(Modifier.widthIn(max = layout.number("width").dp)) {
                InfoChip(layout.text("label"), Modifier.testTag("chip"), R.drawable.ic_more_time_rounded)
            }
        }
        val differences = LayoutDifferences(this)
        layouts.forEachIndexed { index, layout ->
            differences.check(index, layout, hasTestTag("chip"), layout.getValue("chip"))
            differences.check(index, layout, hasText(layout.text("label")), layout.getValue("text"))
        }
        differences.assertNone()
    }
}
