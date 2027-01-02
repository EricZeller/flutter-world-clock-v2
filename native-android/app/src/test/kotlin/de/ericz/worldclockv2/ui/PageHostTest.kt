package de.ericz.worldclockv2.ui

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PageHostTest {
    @get:Rule
    val compose = createComposeRule()

    private var page by mutableStateOf<String?>(null)
    private var isCovered = false
    private lateinit var back: OnBackPressedDispatcher
    private lateinit var focus: FocusManager
    private lateinit var input: InputModeManager

    private fun show() = compose.setContent {
        focus = LocalFocusManager.current
        input = LocalInputModeManager.current
        back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
        PageHost(
            page = page,
            onBack = { page = null },
            base = { covered ->
                isCovered = covered
                var count by remember { mutableIntStateOf(0) }
                Text("base $count", Modifier.fillMaxWidth().clickable { count++ })
            },
        ) { title ->
            var count by remember { mutableIntStateOf(0) }
            Column(Modifier.fillMaxSize().testTag("page")) {
                Text(title)
                Text("$title $count", Modifier.clickable { count++ })
            }
        }
    }

    @Test
    fun `the page below keeps its state while it is covered`() {
        show()
        compose.onNodeWithText("base 0").performClick()
        compose.onNodeWithText("base 1").assertIsDisplayed()

        page = "about"
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.onNodeWithText("base 1").assertIsNotDisplayed()
        assertEquals(true, isCovered)

        page = null
        compose.onNodeWithText("base 1").assertIsDisplayed()
        compose.onNodeWithText("about").assertDoesNotExist()
        assertEquals(false, isCovered)
    }

    @Test
    fun `back closes the page`() {
        show()
        page = "about"
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.runOnUiThread { back.onBackPressed() }
        compose.onNodeWithText("base 0").assertIsDisplayed()
        assertNull(page)
    }

    @Test
    fun `the page stays when the back gesture is taken back`() {
        show()
        page = "about"
        compose.onNodeWithText("about").assertIsDisplayed()
        val full = boundsOfPage()
        compose.runOnUiThread {
            back.dispatchOnBackStarted(event(0f))
            back.dispatchOnBackProgressed(event(0.6f))
        }
        compose.waitForIdle()
        compose.onNodeWithText("base 0").assertIsDisplayed()
        compose.runOnUiThread { back.dispatchOnBackCancelled() }
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.onNodeWithText("base 0").assertIsNotDisplayed()
        assertEquals(full, boundsOfPage())
        assertEquals("about", page)
    }

    private fun event(progress: Float, y: Float = 100f) =
        BackEventCompat(touchX = 5f, touchY = y, progress = progress, swipeEdge = BackEventCompat.EDGE_LEFT)

    private fun boundsOfPage() = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot

    @Test
    fun `the page follows the finger of a back gesture and shows what is below at its edges`() {
        show()
        page = "about"
        val full = boundsOfPage()
        val below = compose.onNodeWithText("base 0").fetchSemanticsNode().size
        compose.runOnUiThread {
            back.dispatchOnBackStarted(event(0f))
            back.dispatchOnBackProgressed(event(0.1f))
            back.dispatchOnBackProgressed(event(1f, y = 60f))
        }
        val moved = boundsOfPage()
        assertEquals(full.width * 0.9f, moved.width, 1f)
        assertTrue("to the right", moved.center.x > full.center.x)
        assertTrue("up with the finger", moved.center.y < full.center.y)
        val base = compose.onNodeWithText("base 0").assertIsDisplayed().fetchSemanticsNode()
        assertEquals(Rect(Offset.Zero, below.toSize()), base.boundsInRoot)
        assertEquals(true, isCovered)

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { back.onBackPressed() }
        compose.mainClock.advanceTimeBy(200)
        assertNull(page)
        assertEquals(false, isCovered)
        val leaving = boundsOfPage()
        assertTrue("$leaving", leaving.center.x > moved.center.x && leaving.width > moved.width)
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("about").assertDoesNotExist()
        compose.onNodeWithText("base 0").assertIsDisplayed()

        // The next one opens as usual.
        compose.mainClock.autoAdvance = true
        page = "about"
        assertEquals(full, boundsOfPage())
        compose.onNodeWithText("base 0").assertIsNotDisplayed()
    }

    @Test
    fun `the back button moves nothing under a finger`() {
        show()
        page = "about"
        val full = boundsOfPage()
        for (nowhere in listOf(Float.NaN, 0f)) {
            page = "about"
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            compose.runOnUiThread {
                val event = BackEventCompat(nowhere, nowhere, 0f, BackEventCompat.EDGE_LEFT)
                back.dispatchOnBackStarted(event)
                back.dispatchOnBackProgressed(event)
                back.onBackPressed()
            }
            compose.mainClock.advanceTimeBy(200)
            // As with an arrow in the app bar.
            assertEquals(full.size, boundsOfPage().size)
            assertTrue(boundsOfPage().left > full.width / 8)
            compose.mainClock.autoAdvance = true
            compose.onNodeWithText("about").assertDoesNotExist()
        }
    }

    @Test
    fun `taps reach the page, but not what is below it`() {
        show()
        page = "about"
        compose.onNodeWithText("about 0").performClick()
        compose.onNodeWithText("about 1").performTouchInput {
            // A finger is never still.
            down(center)
            moveBy(Offset(1f, 1f))
            up()
        }
        compose.onNodeWithText("about 2").assertIsDisplayed()

        // While it closes, both are drawn.
        compose.mainClock.autoAdvance = false
        page = null
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("base 0").assertIsDisplayed().performClick()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("base 0").assertIsDisplayed()
    }

    @Test
    fun `another page replaces the shown one`() {
        show()
        page = "Tokyo"
        compose.onNodeWithText("Tokyo").assertIsDisplayed()
        page = "Berlin"
        compose.onNodeWithText("Berlin").assertIsDisplayed()
        compose.onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test
    fun `the keys of a keyboard reach the page, but not what is below it`() {
        show()
        compose.runOnUiThread { input.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText("base 0").requestFocus()
        compose.onNodeWithText("base 0").assertIsFocused()

        page = "about"
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.onRoot().performKeyInput { pressKey(Key.Enter) }
        for (direction in listOf(FocusDirection.Next, FocusDirection.Next, FocusDirection.Previous)) {
            compose.runOnUiThread { focus.moveFocus(direction) }
            compose.onNode(isFocused() and hasText("about 0")).assertExists("after $direction")
        }
        compose.onRoot().performKeyInput { pressKey(Key.Enter) }
        compose.onNodeWithText("about 1").assertIsDisplayed()

        page = null
        compose.onNodeWithText("base 0").assertIsDisplayed()
    }
}
