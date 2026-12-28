package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.shell.appTabs
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabRailTest {
    private var selected by mutableIntStateOf(0)
    private val taps = mutableListOf<Int>()
    private lateinit var view: View
    private lateinit var colors: ColorScheme

    private fun UiTest.show(edges: WindowInsetsCompat = tabletEdges) = setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges)) {
            view = LocalView.current
            WorldClockTheme(teal) {
                colors = MaterialTheme.colorScheme
                Row(Modifier.testTag("page").fillMaxSize().background(colors.primaryContainer)) {
                    TabRail(selected, { taps += it; selected = it }, appTabs(), Modifier.testTag("rail"))
                }
            }
        }
    }

    private fun UiTest.boundsOf(label: String) =
        onNodeWithText(label).fetchSemanticsNode().boundsInRoot

    private fun UiTest.picture(name: String) = screenshot(name, onNodeWithTag("page"))

    @Test
    fun `is where it is in the Flutter app`() = uiTest(Screen.Tablet) {
        show()
        onNodeWithText("Clocks").assertBounds(0, 101, 160, 229)
        onNodeWithText("Map").assertBounds(0, 229, 160, 357)
        onNodeWithText("Cities").assertBounds(0, 357, 160, 485)
        onNodeWithText("Settings").assertBounds(0, 485, 160, 613)
        onNodeWithTag("rail").assertBounds(0, 0, 160, 1600)
        val picture = picture("tab_rail")
        assertEquals("ffcce8e2", picture.getPixel(40, 133).toHexString())
        assertEquals("ffeff5f2", picture.getPixel(4, 40).toHexString())
    }

    /**
     * Compose rounds the heights within a tab one by one, so at 2.625 pixels per dp each is one higher than
     * its 168 pixels in the Flutter app.
     */
    @Test
    fun `is where it is in the Flutter app in smaller windows as well`() {
        val devices = listOf(Triple(Screen.Medium, mediumEdges, 147), Triple(Screen.Landscape, uprightEdges, 84))
        for ((screen, edges, top) in devices) uiTest(screen) {
            show(edges)
            listOf("Clocks", "Map", "Cities", "Settings").forEachIndexed { index, label ->
                val expected = Rect(Offset(0f, top + 168f * index), Size(210f, 168f))
                assertNull(label, onNodeWithText(label).fetchSemanticsNode().differenceTo(expected, slack = 1))
            }
        }
    }

    /** Of a phone on its side without a cutout. */
    private val uprightEdges = screenEdges(statusBar = 63, navigationBar = 63)

    @Test
    fun `is as wide as the longest label with large texts`() =
        uiTest(Screen.Tablet, language = "de", isDark = true, fontScale = 2f) {
            selected = 3
            show()
            val settings = boundsOf("Einstellungen")
            assertTrue("$settings", settings.width > 160)
            assertEquals(settings.width, onNodeWithTag("rail").fetchSemanticsNode().boundsInRoot.width, 0f)
            assertEquals("in the middle", settings.center.x, boundsOf("Uhren").center.x, 1f)
            assertEquals("a line of 32 dp instead of 16", (32 + 4 + 32 + 12) * 2f, settings.height, 1f)
            picture("tab_rail_font2")
        }

    @Test
    fun `fits above the keyboard of a landscape phone`() = uiTest(Screen.Landscape) {
        // 63 + 21 px above the tabs, 4 x 168 px for them, but only 1079 - 63 - 21 - 700 px left.
        show(screenEdges(statusBar = 63, navigationBar = 63, keyboard = 700))
        val keyboard = view.height - 700
        val settings = onNodeWithText("Settings")
        assertTrue(boundsOf("Settings").bottom <= keyboard)
        settings.performScrollTo()
        assertEquals(168f, boundsOf("Settings").height, 1f)
        assertTrue(boundsOf("Settings").bottom <= keyboard)
        settings.performClick()
        assertEquals(listOf(3), taps)
        picture("tab_rail_keyboard")
    }

    @Test
    fun `fits on a phone in landscape`() = uiTest(Screen.Landscape) {
        show(screenEdges(statusBar = 63, navigationBar = 63))
        val settings = boundsOf("Settings")
        assertTrue("$settings", settings.bottom <= view.height - 63)
        assertEquals(168f, settings.height, 1f)
    }

    @Test
    fun `keeps clear of a cutout on its side`() = uiTest(Screen.Landscape) {
        show(screenEdges(statusBar = 63, cutout = 128))
        assertEquals(128f, boundsOf("Clocks").left, 0f)
        assertEquals(63 + 21f, boundsOf("Clocks").top, 1f)
        assertEquals(128 + 210f, onNodeWithTag("rail").fetchSemanticsNode().boundsInRoot.right, 1f)
        picture("tab_rail_landscape")
    }

    @Test
    fun `every tap is felt and reported`() = uiTest(Screen.Tablet) {
        show()
        repeat(2) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onNodeWithText("Cities").performClick()
            assertEquals(HapticFeedbackConstants.CLOCK_TICK, shadowOf(view).lastHapticFeedbackPerformed())
        }
        assertEquals(listOf(2, 2), taps)
    }

    @Test
    fun `screen readers hear each tab once and whether it is selected`() = uiTest(Screen.Tablet) {
        selected = 1
        show()
        onAllNodes(isSelectable()).assertCountEquals(4)
        for (label in listOf("Clocks", "Map", "Cities", "Settings")) {
            onNodeWithText(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        }
        onNodeWithText("Clocks").assertIsNotSelected()
        onNodeWithText("Map").assertIsSelected()
        val map = view.nodeInfo(onNodeWithText("Map"))
        assertTrue(map.isSelected)
        assertEquals("the second of the tabs", 1, map.collectionItemInfo.rowIndex)
    }

    @Test
    fun `the indicator changes frame by frame as in the Flutter app`() = uiTest(Screen.Tablet) {
        show()
        assertFrames("rail", change = { selected = 1 }) {
            onNodeWithTag("page").colorsAt(indicator("Map") + indicator("Clocks"))
        }
    }

    /** In its middle above the icon, and near its end. */
    private fun UiTest.indicator(label: String): List<Offset> {
        val top = boundsOf(label).topCenter
        return listOf(Offset(0f, 2f), Offset(-22f, 16f)).map { top + it * density.density }
    }

    @Test
    fun `only the label of the selected tab is bold and dark`() = uiTest(Screen.Tablet) {
        selected = 1
        show()
        assertText("Map", FontWeight.Bold, colors.onSurface)
        assertText("Clocks", FontWeight.Medium, colors.onSurfaceVariant)
        assertText("Settings", FontWeight.Medium, colors.onSurfaceVariant)
    }

    @Test
    fun `a pressed tab is grey with a touch of the primary color where the indicator would be`() =
        uiTest(Screen.Tablet) {
            show()
            val beside = boundsOf("Cities").topLeft + Offset(4f, 32f)
            // From Android 12 on the wave glitters, so one pixel says little.
            val spots = List(6) { indicator("Cities").last() + Offset(2f * it, 0f) }
            val pressed = pressedColors(onNodeWithText("Cities"), onNodeWithTag("page"), spots + beside)
            fun channels(color: String) = color.chunked(2).map { it.hexToInt() }
            val inside = pressed.dropLast(1).map(::channels).reduce { sum, color -> sum.zip(color, Int::plus) }
                .map { it / spots.size }
            // In the Flutter app it is ffc9d4d2 with the wave at the start, and the grey alone is what lasts.
            val lasting = designReference("navigation").getValue("pressed").jsonObject.getValue("rail").text
            val ranges = channels("ffc9d4d2").zip(channels(lasting)) { darkest, lightest -> darkest..lightest + 8 }
            assertTrue("$inside, not in $ranges", inside.zip(ranges).all { (channel, range) -> channel in range })
            val outside = pressed.last()
            assertEquals("ffeff5f2", outside)
        }
}
