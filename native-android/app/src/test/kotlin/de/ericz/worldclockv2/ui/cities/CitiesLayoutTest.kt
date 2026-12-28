package de.ericz.worldclockv2.ui.cities

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What [CitiesPlacesTest] does not compare: devices without a picture of the present Flutter app, and what
 * is drawn. The numbers are bounds in pixels that a screen reader got from that app on an emulator.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CitiesLayoutTest {
    private fun PageTest.showCities(
        tab: String,
        statusBar: Int,
        navigationBar: Int,
        time: String = "06:33",
    ): TestApp {
        val app = TestApp(
            this,
            cities = LogicData.cities,
            preferences = userOfPictures,
            start = Instant.parse("2026-12-28T$time:00Z"),
        )
        app.insets = keyboard(height = 0, statusBar, navigationBar)
        setContent {
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        onNode(hasText(tab) and hasClickAction()).performClick()
        // They are sorted in the background; until then Berlin stands for the favorites.
        waitUntil(timeoutMillis = 10_000) { favorites().size > 1 }
        waitForIdle()
        return app
    }

    /** By their handles, whose name depends on the language. */
    private fun PageTest.favorites() =
        onAllNodes(hasContentDescription("Drag to reorder") or hasContentDescription("Zum Sortieren ziehen"))
            .fetchSemanticsNodes()

    private fun PageTest.title() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and isPlaced)

    private fun PageTest.picture(name: String) = screenshot(name, onAllNodes(isRoot()).onFirst())

    /**
     * Within 1.5 dp, as this screen is 1.5 pixels narrower and 1 pixel lower than the emulator's.
     * `null` where the node ends elsewhere than in Flutter.
     */
    private fun SemanticsNodeInteraction.assertAt(left: Int?, top: Int?, right: Int?, bottom: Int?) {
        val bounds = fetchSemanticsNode().boundsInRoot
        val expected = listOf(left, top, right, bottom)
        val actual = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)
        val isNear = expected.zip(actual).all { (a, b) -> a == null || abs(a - b) <= 4 }
        assertTrue("expected $expected, was $actual", isNear)
    }

    /**
     * Each row is as high as in Flutter. On Android a line of text is a whole number of pixels high,
     * so a row can be a pixel higher, which adds up further down.
     */
    private fun SemanticsNodeInteraction.assertRowAt(top: Int, bottom: Int) {
        val bounds = fetchSemanticsNode().boundsInRoot
        assertEquals("height of the row", (bottom - top).toFloat(), bounds.height, 2f)
        assertEquals("top of the row", top.toFloat(), bounds.top, 6f)
    }

    private fun PageTest.favorite(name: String, handle: String = "Drag to reorder") =
        onNode(hasText(name) and hasContentDescription(handle))

    @Test
    fun `with large letters`() = uiTest(language = "de", fontScale = 2f) {
        val app = showCities("Städte", statusBar = 128, navigationBar = 63)
        picture("cities-de-font2-07")
        title().assertAt(419, 148, 661, 255)
        onNode(hasSetTextAction()).assertAt(21, 296, 1059, 490)
        onNodeWithText("Deine Städte").assertAt(42, 532, 1038, 629)
        favorite("Berlin", "Zum Sortieren ziehen").assertRowAt(640, 1010)
        favorite("Mama", "Zum Sortieren ziehen").assertRowAt(1010, 1574)
        favorite("Havanna", "Zum Sortieren ziehen").assertRowAt(1574, 1945)

        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 2400 - 1517, statusBar = 128, navigationBar = 63)
        waitForIdle()
        picture("cities-de-font2-08")
        cityTile("Atlanta").assertRowAt(490, 958)
        cityTile("Baltimore").assertRowAt(958, 1425)
    }

    @Test
    fun `on a narrow phone`() = uiTest(Screen.Narrow) {
        val app = showCities("Cities", statusBar = 90, navigationBar = 63)
        picture("cities-en-320-07")
        title().assertAt(346, 124, 494, 203)
        onNode(hasSetTextAction()).assertAt(21, 258, 819, 405)
        // As high as in a test of the Flutter app, of which there is no picture on this device.
        favorite("Berlin").assertRowAt(510, 736)
        favorite("Mama").assertRowAt(736, 1014)
        favorite("Havana").assertRowAt(1014, 1240)
        favorite("Kathmandu").assertRowAt(1240, 1545)
        favorite("Reykjavik").assertAt(0, null, 840, 1680)

        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 1680 - 937, statusBar = 90, navigationBar = 63)
        waitForIdle()
        picture("cities-en-320-08")
        cityTile("Atlanta").assertRowAt(405, 683)
        cityTile("Baltimore").assertAt(0, null, 840, 937)
    }

    /** Whether the blue of the American flag is seen 12 pixels above the middle of its row. */
    private fun Bitmap.showsFlag(middle: Int) = Color.red(getPixel(60, middle - 12)) < 100

    @Test
    fun `a dragged favorite is drawn above everything`() = uiTest {
        showCities("Cities", statusBar = 128, navigationBar = 63)
        val middle = favorite("Mama").fetchSemanticsNode().boundsInRoot.center.y.roundToInt()
        fun dragTo(y: Int, from: Int) = handle(1).performTouchInput {
            if (from == middle) down(center)
            repeat(10) { moveBy(Offset(0f, (y - from) / 10f)) }
        }
        assertTrue(picture("cities-drag-start").showsFlag(middle))

        dragTo(200, from = middle)
        waitForIdle()
        val above = picture("cities-drag-top")
        assertTrue("above the app bar", above.showsFlag(200))
        val gap = favorite("Berlin").fetchSemanticsNode().boundsInRoot.top.roundToInt() - 113
        assertEquals("the others made room", above.getPixel(5, gap), above.getPixel(94, gap))

        dragTo(2220, from = 200)
        waitForIdle()
        assertTrue("above the bar with the tabs", picture("cities-drag-bottom").showsFlag(2220))
    }

    @Test
    fun `the app bar is tinted while cities are scrolled under it`() = uiTest {
        showCities("Cities", statusBar = 128, navigationBar = 63)
        fun color() = picture("cities-scrolled").getPixel(20, 200)
        val before = color()
        // From the middle, as the bar with the tabs is above the end of the list.
        fun scrollDown() = list().performTouchInput { swipeUp(startY = centerY, endY = top + 10) }
        scrollDown()
        waitForIdle()
        val tinted = color()
        assertNotEquals(before, tinted)
        scrollDown()
        list().performTouchInput { repeat(3) { swipeDown() } }
        waitForIdle()
        assertEquals(before, color())
    }
}
