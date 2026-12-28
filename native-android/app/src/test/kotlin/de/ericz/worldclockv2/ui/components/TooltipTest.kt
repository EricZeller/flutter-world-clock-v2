package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TooltipTest {
    private var taps = 0

    private fun AndroidComposeUiTest<ComponentActivity>.show(trigger: TooltipTrigger) {
        setContent {
            WorldClockTheme(Settings()) {
                Tooltip("Sort the list", trigger = trigger) {
                    when (trigger) {
                        TooltipTrigger.Tap -> Text("Sort")
                        TooltipTrigger.LongPress -> ListTile({ Text("Sort") }, onClick = { taps++ })
                    }
                }
            }
        }
        mainClock.autoAdvance = false
    }

    @Test
    fun `a tap shows it for a moment`() = uiTest(Screen.Tablet) {
        show(TooltipTrigger.Tap)
        onNodeWithText("Sort the list").assertDoesNotExist()
        onNodeWithText("Sort").performTouchInput { click() }
        mainClock.advanceTimeBy(400)
        onNodeWithText("Sort the list").assertIsDisplayed()
            .assertLeftPositionInRootIsEqualTo(16.dp).assertTopPositionInRootIsEqualTo(6.dp)
        mainClock.advanceTimeBy(900)
        onNodeWithText("Sort the list").assertIsDisplayed()
        mainClock.advanceTimeBy(500)
        onNodeWithText("Sort the list").assertDoesNotExist()
    }

    @Test
    fun `a long press shows it as long as the finger stays and is no tap`() = uiTest {
        show(TooltipTrigger.LongPress)
        onNodeWithText("Sort").performTouchInput { down(center) }
        mainClock.advanceTimeBy(700)
        onNodeWithText("Sort the list").assertIsDisplayed()
        mainClock.advanceTimeBy(3000)
        onNodeWithText("Sort the list").assertIsDisplayed()
        onNodeWithText("Sort").performTouchInput { up() }
        mainClock.advanceTimeBy(1700)
        onNodeWithText("Sort the list").assertDoesNotExist()
        assertEquals(0, taps)

        onNodeWithText("Sort").performTouchInput { click() }
        mainClock.advanceTimeBy(100)
        assertEquals(1, taps)
        onNodeWithText("Sort the list").assertDoesNotExist()
    }

    @Test
    fun `is where Flutter puts it`() {
        for (tooltip in componentReference("tooltips")) {
            fun pair(key: String) = tooltip.getValue(key).jsonArray.map { it.number.toInt() }
            val (x, y) = pair("target")
            val (width, height) = pair("size")
            val (left, top) = pair("at")
            val position = BelowCenter(Density(1f)).calculatePosition(
                anchorBounds = IntRect(x - 20, y - 10, x + 20, y + 10),
                windowSize = IntSize(411, 914),
                layoutDirection = LayoutDirection.Ltr,
                popupContentSize = IntSize(width, height),
            )
            assertEquals("$tooltip", IntOffset(left, top), position)
        }
    }
}
