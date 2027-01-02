package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SnackBarTest {
    private lateinit var bars: SnackBars

    /** A page with a bar of 100 px at the bottom. The clock only moves when it is told to. */
    private fun AndroidComposeUiTest<ComponentActivity>.showPage() {
        setContent {
            WorldClockTheme(Settings()) {
                CompositionLocalProvider(LocalPageInsets provides WindowInsets(bottom = 100)) {
                    bars = rememberSnackBars()
                    Box(Modifier.fillMaxSize()) { SnackBarHost(bars, Modifier.align(Alignment.BottomCenter)) }
                }
            }
        }
        mainClock.autoAdvance = false
    }

    /** Without the inset of the page. */
    private val AndroidComposeUiTest<ComponentActivity>.contentHeight get() = with(density) { (bars.height - 100).toDp() }
    private val tolerance = 1.dp

    /** Some frames more, as an animation begins with the one after it was started. */
    private fun AndroidComposeUiTest<ComponentActivity>.pass(millis: Long) =
        mainClock.advanceTimeBy(millis + 3 * 16)

    @Test
    fun `a message goes after four seconds`() = uiTest {
        showPage()
        runOnUiThread { bars.show("Backup exported") }
        pass(250)
        onNodeWithText("Backup exported").assertIsDisplayed()
        pass(3800)
        onNodeWithText("Backup exported").assertIsDisplayed()
        pass(500)
        onNodeWithText("Backup exported").assertDoesNotExist()
        assertEquals(0, bars.height)
    }

    @Test
    fun `its height grows from the edge of the screen and includes the inset`() = uiTest {
        showPage()
        assertEquals(0, bars.height)
        runOnUiThread { bars.show("Backup exported") }
        mainClock.advanceTimeBy(100)
        assertTrue("${bars.height} px", bars.height in 1..150)
        pass(250)
        contentHeight.assertIsEqualTo(48.dp, "height above the inset", tolerance)
        val text = onNodeWithText("Backup exported").getBoundsInRoot()
        val page = onRoot().getBoundsInRoot()
        val end = page.bottom - with(density) { 100.toDp() }
        (end - text.bottom).assertIsEqualTo(14.dp, "space below the text", tolerance)
    }

    @Test
    fun `the next message waits until the one before it has left`() = uiTest {
        showPage()
        runOnUiThread {
            bars.show("first")
            bars.show("second")
        }
        pass(250)
        onNodeWithText("first").assertIsDisplayed()
        onNodeWithText("second").assertDoesNotExist()

        runOnUiThread { bars.hideCurrent() }
        mainClock.advanceTimeBy(150)
        onNodeWithText("first").assertIsDisplayed()
        pass(250)
        onNodeWithText("first").assertDoesNotExist()
        onNodeWithText("second").assertIsDisplayed()
    }

    @Test
    fun `one with a button stays until that is used`() = uiTest {
        showPage()
        val used = mutableListOf<String>()
        runOnUiThread { bars.show("Tokyo", "Add") { used += "Tokyo" } }
        pass(60_000)
        onNodeWithText("Tokyo").assertIsDisplayed()

        onNodeWithText("Add").performClick()
        onNodeWithText("Add").performClick()
        pass(250)
        assertEquals("a second tap does nothing", listOf("Tokyo"), used)
        onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test
    fun `a message that the button shows survives it`() = uiTest {
        showPage()
        runOnUiThread {
            bars.show("Tokyo", "Add") {
                bars.hideCurrent()
                bars.show("Tokyo added")
            }
        }
        pass(250)
        onNodeWithText("Add").performClick()
        pass(550)
        onNodeWithText("Tokyo").assertDoesNotExist()
        onNodeWithText("Tokyo added").assertIsDisplayed()
        pass(3000)
        onNodeWithText("Tokyo added").assertIsDisplayed()
    }

    @Test
    fun `a message can be closed before and after it was shown`() = uiTest {
        showPage()
        lateinit var first: SnackBar
        lateinit var waiting: SnackBar
        runOnUiThread {
            first = bars.show("first", "Add")
            waiting = bars.show("waiting")
            bars.show("last", "Add")
        }
        pass(250)
        runOnUiThread {
            bars.close(waiting)
            bars.close(first)
        }
        pass(550)
        onNodeWithText("last").assertIsDisplayed()

        runOnUiThread {
            bars.close(first)
            bars.close(waiting)
        }
        pass(550)
        onNodeWithText("last").assertIsDisplayed()
    }

    @Test
    fun `swiping it down takes it away`() = uiTest {
        showPage()
        runOnUiThread { bars.show("Tokyo", "Add") }
        pass(250)
        onNodeWithText("Tokyo").performTouchInput { swipe(center, center + Offset(0f, 300f), durationMillis = 100) }
        pass(300)
        onNodeWithText("Tokyo").assertDoesNotExist()
        assertEquals(0, bars.height)
    }

    @Test
    fun `a long button has a line of its own`() = uiTest(Screen.Narrow) {
        showPage()
        runOnUiThread { bars.show("Tokyo", "Add") }
        pass(250)
        contentHeight.assertIsEqualTo(48.dp, "height in one line", tolerance)
        runOnUiThread {
            bars.hideCurrent()
            bars.show("Tokyo", "Remove from favorites")
        }
        pass(550)
        val label = onNodeWithText("Remove from favorites").getBoundsInRoot()
        val text = onNodeWithText("Tokyo").getBoundsInRoot()
        assertTrue("$label below $text", label.top >= text.bottom)
        contentHeight.assertIsEqualTo(48.dp + 48.dp + 14.dp, "height in two lines", tolerance)
    }
}
