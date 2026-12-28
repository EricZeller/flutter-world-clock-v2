package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The sheet moves like the one of Flutter, `BottomSheet` and `ModalBottomSheetRoute` in bottom_sheet.dart. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppSheetTest {
    private var isOpen by mutableStateOf(true)
    private lateinit var app: TestApp
    private lateinit var back: OnBackPressedDispatcher
    private var sheetColor = Color.Unspecified

    /** A sheet with content that is [contentHeight] high and scrolls if there is no room for it. */
    private fun AndroidComposeUiTest<ComponentActivity>.showSheet(contentHeight: Dp) {
        app = TestApp(this)
        app.insets = keyboard(height = 0, statusBar = 128, navigationBar = 63)
        setAppContent(app) {
            sheetColor = MaterialTheme.colorScheme.surfaceContainerLow
            if (isOpen) {
                AppSheet(onDismiss = { isOpen = false }) {
                    back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
                    val scroll = rememberScrollState()
                    Box(Modifier.testTag("content").verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
                        Box(Modifier.testTag("inside").fillMaxWidth().height(contentHeight))
                    }
                }
            }
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.bounds(tag: String) =
        onNodeWithTag(tag).getUnclippedBoundsInRoot()

    /** The upper edge of the sheet. The handle above the content is 48 dp high. */
    private fun AndroidComposeUiTest<ComponentActivity>.top() = bounds("content").top - 48.dp

    private fun AndroidComposeUiTest<ComponentActivity>.touch(gesture: TouchInjectionScope.() -> Unit) {
        onNode(isDialog()).performTouchInput(gesture)
        waitForIdle()
    }

    private companion object {
        const val FRAME = 16L
    }

    private fun assertNear(message: String, expected: Dp, actual: Dp) =
        assertEquals(message, expected.value, actual.value, 1.5f)

    @Test
    fun `is as high as its content and at the bottom of the screen`() = uiTest {
        showSheet(300.dp)
        assertNear("upper edge", 914.dp - 348.dp, top())
        assertNear("width", 411.dp, bounds("content").width)
    }

    @Test
    fun `ends below the status bar`() = uiTest {
        showSheet(2000.dp)
        assertNear("upper edge", 48.8.dp, top())
        assertNear("room for the content", 914.dp - 48.8.dp - 48.dp, bounds("content").height)
    }

    /** The colors at the lower end of the screen, above and behind the navigation bar. */
    private fun AndroidComposeUiTest<ComponentActivity>.colorsAtTheEnd(name: String): Pair<Color, Color> {
        val picture = screenshot("sections/$name", onNode(isDialog()))
        val (above, behind) = listOf(80, 10).map { Color(picture.getPixel(200, picture.height - it)) }
        return above to behind
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `reaches behind the navigation bar`() = uiTest {
        showSheet(300.dp)
        waitForIdle()
        assertEquals(sheetColor to sheetColor, colorsAtTheEnd("sheet-android-15"))
    }

    @Test
    @Config(sdk = [30])
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `leaves the navigation bar black before Android 15`() = uiTest {
        showSheet(300.dp)
        waitForIdle()
        assertEquals(sheetColor to Color.Black, colorsAtTheEnd("sheet-android-11"))
    }

    @Test
    fun `is not wider than 640 dp`() = uiTest(Screen.Tablet) {
        showSheet(300.dp)
        val content = bounds("content")
        assertNear("width", 640.dp, content.width)
        assertNear("left edge", 320.dp, content.left)
    }

    @Test
    fun `slides in within a quarter of a second on Flutter's curve`() = uiTest {
        mainClock.autoAdvance = false
        showSheet(300.dp)
        fun visible() = (914.dp - top()) / 348.dp
        assertEquals("starts below the screen", 0f, visible(), 0.01f)

        while (visible() < 0.01f) mainClock.advanceTimeByFrame()
        // The first frame that shows it is one after the start.
        val start = mainClock.currentTime - FRAME
        while (mainClock.currentTime < start + 250) {
            val passed = (mainClock.currentTime - start) / 250f
            assertEquals("after ${passed * 250} ms", LinearOutSlowInEasing.transform(passed), visible(), 0.02f)
            mainClock.advanceTimeByFrame()
        }
        assertEquals("open", 1f, visible(), 0.01f)
    }

    @Test
    fun `back closes it in a fifth of a second`() = uiTest {
        showSheet(300.dp)
        waitForIdle()
        mainClock.autoAdvance = false
        runOnUiThread { back.onBackPressed() }
        mainClock.advanceTimeBy(150)
        assertTrue("still leaving", isOpen)
        mainClock.advanceTimeBy(100)
        assertFalse(isOpen)
    }

    @Test
    fun `closes sooner when it is not fully open yet`() = uiTest {
        mainClock.autoAdvance = false
        showSheet(300.dp)
        mainClock.advanceTimeBy(125)
        runOnUiThread { back.onBackPressed() }
        mainClock.advanceTimeBy(150)
        assertFalse(isOpen)
    }

    @Test
    fun `a tap beside it closes it, one on it does not`() = uiTest {
        showSheet(300.dp)
        touch { down(Offset(centerX, height - 100f)); up() }
        assertTrue(isOpen)
        touch { down(Offset(centerX, 300f)); up() }
        assertFalse(isOpen)
    }

    @Test
    fun `comes back when it is let go in its upper half`() = uiTest {
        showSheet(300.dp)
        touch { swipe(Offset(centerX, height - 600f), Offset(centerX, height - 250f), durationMillis = 2000) }
        assertTrue(isOpen)
        assertNear("open again", 914.dp - 348.dp, top())
    }

    @Test
    fun `closes when it is let go in its lower half`() = uiTest {
        showSheet(300.dp)
        touch { swipe(Offset(centerX, height - 800f), Offset(centerX, height - 100f), durationMillis = 2000) }
        assertFalse(isOpen)
    }

    @Test
    fun `closes with a fling`() = uiTest {
        showSheet(300.dp)
        val velocity = 900 * 2.625f
        touch { swipeWithVelocity(Offset(centerX, height - 600f), Offset(centerX, height - 350f), velocity, 200) }
        assertFalse(isOpen)
    }

    @Test
    fun `follows the finger`() = uiTest {
        showSheet(300.dp)
        waitForIdle()
        val open = top()
        var untilDragging = 0f
        onNode(isDialog()).performTouchInput {
            untilDragging = viewConfiguration.touchSlop
            down(Offset(centerX, height - 600f))
            moveBy(Offset(0f, 100f))
            moveBy(Offset(0f, 200f))
        }
        waitForIdle()
        assertNear("down with the finger", open + ((300 - untilDragging) / 2.625f).dp, top())
        onNode(isDialog()).performTouchInput { moveBy(Offset(0f, -2000f)) }
        waitForIdle()
        assertNear("not higher than it is open", open, top())
        onNode(isDialog()).performTouchInput { up() }
        waitForIdle()
        assertTrue(isOpen)
    }

    @Test
    fun `content that scrolls does not move it, its handle does`() = uiTest {
        showSheet(2000.dp)
        touch { swipe(Offset(centerX, 600f), Offset(centerX, 2200f), durationMillis = 300) }
        assertTrue("dragged at the start of the content", isOpen)
        assertNear("stays", 48.8.dp, top())

        val inside = bounds("inside").top
        touch { swipe(Offset(centerX, 1500f), Offset(centerX, 1000f), durationMillis = 1000) }
        assertTrue("scrolled", bounds("inside").top < inside - 100.dp)

        val handle = onNodeWithContentDescription("Dismiss")
        handle.performTouchInput { swipe(center, center + Offset(0f, 1600f), durationMillis = 1000) }
        waitForIdle()
        assertFalse(isOpen)
    }

    @Test
    fun `a tapped widget closes it`() = uiTest {
        showSheet(300.dp)
        waitForIdle()
        assertTrue(app.modals.isAnyOpen)
        app.modals.dismissAll()
        waitForIdle()
        assertFalse(isOpen)
        assertFalse(app.modals.isAnyOpen)
    }
}
