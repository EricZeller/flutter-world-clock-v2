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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    private fun show() = compose.setContent {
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
            Column(Modifier.fillMaxSize()) {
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
        fun event(progress: Float) = BackEventCompat(0f, 100f, progress, BackEventCompat.EDGE_LEFT)
        compose.runOnUiThread {
            back.dispatchOnBackStarted(event(0f))
            back.dispatchOnBackProgressed(event(0.6f))
        }
        compose.waitForIdle()
        compose.onNodeWithText("base 0").assertIsDisplayed()
        compose.runOnUiThread { back.dispatchOnBackCancelled() }
        compose.onNodeWithText("about").assertIsDisplayed()
        compose.onNodeWithText("base 0").assertIsNotDisplayed()
        assertEquals("about", page)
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
}
