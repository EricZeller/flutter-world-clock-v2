package de.ericz.worldclockv2.ui.components

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The rail with the tab of the map. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FourTabRailTest {
    private var selected by mutableIntStateOf(0)
    private lateinit var view: View

    private fun UiTest.show(edges: WindowInsetsCompat = tabletEdges) = setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges)) {
            view = LocalView.current
            WorldClockTheme(teal) {
                val background = MaterialTheme.colorScheme.primaryContainer
                Row(Modifier.testTag("page").fillMaxSize().background(background)) {
                    TabRail(selected, { selected = it }, fourTabs())
                }
            }
        }
    }

    @Test
    fun `the tabs are below each other`() = uiTest(Screen.Tablet) {
        show()
        onNodeWithText("Clocks").assertBounds(0, 101, 160, 229)
        onNodeWithText("Map").assertBounds(0, 229, 160, 357)
        onNodeWithText("Cities").assertBounds(0, 357, 160, 485)
        onNodeWithText("Settings").assertBounds(0, 485, 160, 613)
        onNodeWithText("Map").performClick()
        assertEquals(1, selected)
        screenshot("four_tab_rail", onNodeWithTag("page"))
    }

    @Test
    fun `they fit on a phone in landscape`() = uiTest(Screen.Landscape) {
        show(screenEdges(statusBar = 63, navigationBar = 63))
        val settings = onNodeWithText("Settings").fetchSemanticsNode().boundsInRoot
        assertTrue("$settings", settings.bottom <= view.height - 63)
        assertEquals(168f, settings.height, 1f)
    }

    @Test
    fun `they scroll above the keyboard of a phone in landscape`() = uiTest(Screen.Landscape) {
        show(screenEdges(statusBar = 63, navigationBar = 63, keyboard = 500))
        onNodeWithText("Settings").performScrollTo().performClick()
        assertEquals(3, selected)
    }

    @Test
    fun `screen readers can count them`() = uiTest(Screen.Tablet) {
        show()
        onAllNodes(isSelectable()).assertCountEquals(4)
        assertEquals("the last of them", 3, view.nodeInfo(onNodeWithText("Settings")).collectionItemInfo.rowIndex)
    }
}
