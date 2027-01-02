package de.ericz.worldclockv2.ui.shell

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.components.UiTest
import de.ericz.worldclockv2.ui.components.colorDifference
import de.ericz.worldclockv2.ui.components.colorsAt
import de.ericz.worldclockv2.ui.components.screenEdges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What is beside the rail in the whole app on a tablet. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RailInAppTest {
    private fun UiTest.start(cutout: Int = 0) {
        val teal = mapOf("useCustomColor" to true, "customColor" to 0xFF009688, "colorIndex" to 8L)
        val app = TestApp(this, preferences = teal)
        app.insets = screenEdges(statusBar = 85, cutout = cutout)
        setContent {
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        waitForIdle()
    }

    private fun UiTest.tabBounds() = tab("Clocks").fetchSemanticsNode().boundsInRoot

    @Test
    fun `a cutout moves the pages beside the rail only once`() = uiTest(Screen.Tablet) {
        start(cutout = 80)
        val rail = tabBounds()
        assertEquals(80f, rail.left, 0f)
        // The title is in the middle of the page.
        val title = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val page = 2 * title.fetchSemanticsNode().boundsInRoot.center.x - 2560
        assertEquals("only the line is between them", rail.right + 2, page, 2f)
    }

    @Test
    fun `a line separates the rail from the page`() = uiTest(Screen.Tablet) {
        start()
        val end = tabBounds().right
        val colors = onAllNodes(isRoot()).onLast().colorsAt(List(4) { Offset(end - 1 + it, 1000f) })
        // Rail, line, line, page in the screenshot of the Flutter app.
        for ((expected, color) in listOf("ffeff5f2", "ffe4ece9", "ffe4ece9", "ff9ef2e4").zip(colors)) {
            assertTrue("$colors", colorDifference(expected, color) <= 1)
        }
    }
}
