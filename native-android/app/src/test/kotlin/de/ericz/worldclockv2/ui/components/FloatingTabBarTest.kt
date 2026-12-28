package de.ericz.worldclockv2.ui.components

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class FloatingTabBarTest {
    private var selected by mutableIntStateOf(0)
    private var device by mutableStateOf(DeviceConfigurationOverride { it() })
    private var labels = emptyList<String>()
    private val taps = mutableListOf<Int>()
    private var tapsBehind = 0
    private lateinit var view: View

    private fun UiTest.show(edges: WindowInsetsCompat = phoneEdges) = setContent {
        // The insets reset what is around them, and a language counts from the start only.
        key(device) {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges) then device) {
                view = LocalView.current
                WorldClockTheme(teal) {
                    val items = appTabs()
                    labels = items.map { it.label }
                    Box(Modifier.testTag("page").fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        Spacer(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .pointerInput(Unit) { detectTapGestures { tapsBehind++ } },
                        )
                        FloatingTabBar(selected, { taps += it; selected = it }, items)
                    }
                }
            }
        }
    }

    private fun UiTest.boundsOf(label: String) =
        onNodeWithText(label).fetchSemanticsNode().boundsInRoot

    private fun UiTest.picture(name: String) = screenshot(name, onNodeWithTag("page"))

    @Test
    fun `is where it is in the Flutter app`() = uiTest {
        show()
        onNodeWithText("Clocks").assertBounds(74, 2153, 385, 2290)
        onNodeWithText("Cities").assertBounds(385, 2153, 696, 2290)
        onNodeWithText("Settings").assertBounds(696, 2153, 1007, 2290)
        picture("tab_bar")
    }

    @Test
    fun `is where it is in the Flutter app on a narrow phone`() = uiTest(Screen.Narrow) {
        selected = 1
        show(narrowEdges)
        onNodeWithText("Clocks").assertBounds(74, 1433, 305, 1570)
        onNodeWithText("Cities").assertBounds(305, 1433, 536, 1570)
        onNodeWithText("Settings").assertBounds(536, 1433, 767, 1570)
        picture("tab_bar_narrow")
    }

    @Test
    fun `is where it is in the Flutter app with large texts`() = uiTest(language = "de", fontScale = 2f) {
        show()
        onNodeWithText("Uhren").assertBounds(74, 2140, 385, 2290)
        onNodeWithText("Städte").assertBounds(385, 2140, 696, 2290)
        onNodeWithText("Einstellungen").assertBounds(696, 2140, 1007, 2290)
        picture("tab_bar_font2")
    }

    @Test
    fun `looks like in the Flutter app in the dark`() = uiTest(isDark = true) {
        selected = 2
        show()
        picture("tab_bar_dark")
    }

    @Test
    fun `is at most 420 dp wide and in the middle`() = uiTest(Screen.Tablet) {
        device = DeviceConfigurationOverride.ForcedSize(DpSize(560.dp, 800.dp))
        show(screenEdges())
        val left = boundsOf("Clocks").left
        val right = boundsOf("Settings").right
        assertEquals((420 - 2 * 8) * 2f, right - left, 1f)
        assertEquals(560f, (left + right) / 2, 1f)
    }

    @Test
    fun `labels fit on a narrow phone in every language and size`() = uiTest {
        val seen = mutableSetOf<String>()
        show(screenEdges())
        for (language in listOf("en", "de", "es", "fr", "pt")) {
            for (width in listOf(320.dp, 360.dp)) {
                for (scale in listOf(1f, 1.3f, 2f)) {
                    device = DeviceConfigurationOverride.Locales(LocaleList(language)) then
                        DeviceConfigurationOverride.FontScale(scale) then
                        DeviceConfigurationOverride.ForcedSize(DpSize(width, 780.dp))
                    waitForIdle()
                    seen += labels
                    for (label in labels) {
                        val tab = boundsOf(label)
                        val text = onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
                        val space = 4 * density.density
                        val message = "$language, $width, x$scale: $label at ${text.boundsInRoot} in $tab"
                        assertTrue(message, text.boundsInRoot.isWithin(tab.deflate(space - 1)))
                        assertEquals(message, 1, text.lineCount())
                    }
                }
            }
        }
        val settings = setOf("Settings", "Einstellungen", "Ajustes", "Paramètres", "Configurações")
        assertEquals("the longest label of each language", settings, settings intersect seen)
    }

    private fun Rect.isWithin(other: Rect) =
        left >= other.left && top >= other.top && right <= other.right && bottom <= other.bottom

    @Test
    fun `keeps clear of the system bar and of cutouts`() = uiTest {
        show(screenEdges(navigationBar = 126, cutout = 100))
        val clocks = boundsOf("Clocks")
        assertEquals(100 + 73.5f, clocks.left, 1f)
        assertEquals(view.height - 126 - 47.25f, clocks.bottom, 1f)
    }

    @Test
    fun `every tap is felt and reported`() = uiTest {
        show()
        onNodeWithText("Cities").performClick()
        assertEquals(listOf(1), taps)
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, shadowOf(view).lastHapticFeedbackPerformed())

        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onNodeWithText("Cities").performClick()
        assertEquals("also one on the selected tab", listOf(1, 1), taps)
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, shadowOf(view).lastHapticFeedbackPerformed())
    }

    @Test
    fun `only touches beside the bar reach the page`() = uiTest {
        show()
        val tab = boundsOf("Clocks")
        fun tap(x: Float, y: Float) = onNodeWithTag("page").performTouchInput { click(Offset(x, y)) }
        tap(tab.left - 8, tab.center.y)
        tap(tab.center.x, tab.bottom + 8)
        assertEquals("between the tab and the edge of the bar", 0, tapsBehind)
        tap(20f, tab.center.y)
        tap(tab.center.x, tab.bottom + 32)
        tap(tab.left - 16, tab.top - 12)
        assertEquals("also in the corners the round bar leaves", 3, tapsBehind)
        assertEquals(emptyList<Int>(), taps)
    }

    @Test
    fun `screen readers hear each tab once and whether it is selected`() = uiTest {
        selected = 1
        show()
        onAllNodes(isSelectable()).assertCountEquals(3)
        for (label in labels) {
            onNodeWithText(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
        }
        onNodeWithText("Clocks").assertIsNotSelected()
        onNodeWithText("Cities").assertIsSelected()

        val cities = view.nodeInfo(onNodeWithText("Cities"))
        assertTrue(cities.isSelected)
        assertFalse(view.nodeInfo(onNodeWithText("Clocks")).isSelected)
        assertFalse("a tab is no check box", cities.isCheckable)
        assertEquals("the second of the tabs", 1, cities.collectionItemInfo.columnIndex)
    }

    @Test
    fun `the color of a tab fades and its icon and text change at once`() = uiTest {
        show()
        mainClock.autoAdvance = false
        runOnIdle {
            selected = 1
            Snapshot.sendApplyNotifications()
        }
        mainClock.advanceTimeBy(100)
        val between = picture("tab_bar_change")
        mainClock.advanceTimeBy(200)
        val end = picture("tab_bar_changed")
        assertEquals("ffcce8e2", end.colorOf("Cities"))
        assertEquals("ffe3eae7", end.colorOf("Clocks"))
        for (label in listOf("Cities", "Clocks")) {
            assertTrue(between.colorOf(label), between.colorOf(label) !in setOf("ffcce8e2", "ffe3eae7"))
        }
    }

    /** The color of a tab, left of its text. */
    private fun Bitmap.colorOf(label: String): String {
        val left = if (label == "Clocks") 74 else 385
        return getPixel(left + 40, 2221).toHexString()
    }
}
