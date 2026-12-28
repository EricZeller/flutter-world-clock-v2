package de.ericz.worldclockv2.ui.cities

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.components.assertBounds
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
 * The page has its rows, buttons and messages where the Flutter app has them. The numbers are the
 * bounds in pixels that a screen reader got from the Flutter app on an emulator, with these cities.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CitiesLayoutTest {
    private val bergdorf = City(
        name = "Bergdorf",
        country = "Australia",
        timeZone = "Australia/Eucla",
        flag = "au.webp",
        utc = "+08:45",
        weatherZone = "Bergdorf, Australia",
        latitude = -31.7167,
        longitude = 128.8667,
        isCustom = true,
    )
    private val stored = favorites(
        LogicData.city("Berlin"),
        LogicData.city("Honolulu").withLabel("Mama"),
        LogicData.city("Havana"),
        LogicData.city("Kathmandu"),
        LogicData.city("Reykjavik"),
        bergdorf,
    ) + customCities(bergdorf) + mapOf(
        PrefKeys.USE_CUSTOM_COLOR to true,
        PrefKeys.COLOR_INDEX to 8L,
        PrefKeys.CUSTOM_COLOR to (seedColors[8].toLong() and 0xffffffffL),
    )

    private fun PageTest.showCities(
        tab: String,
        statusBar: Int,
        navigationBar: Int,
        time: String = "06:33",
    ): TestApp {
        val app = TestApp(
            this,
            cities = LogicData.cities,
            preferences = stored,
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
    fun `on a phone`() = uiTest {
        showCities("Cities", statusBar = 128, navigationBar = 63)
        val picture = picture("cities-en-light-07")
        title().assertTextEquals("Cities").assertAt(466, 162, 614, 241)
        onNodeWithContentDescription("Sort by").assertBounds(828, 139, 954, 265)
        onNodeWithContentDescription("Add custom city").assertBounds(954, 139, 1080, 265)
        onAllNodesWithContentDescription("Back").assertCountEquals(0)
        // The red of the German flag, which is 40 dp wide.
        val red = listOf(40, 43, 145, 149).map { picture.getPixel(it, 643) == 0xFFDD0000.toInt() }
        assertEquals(listOf(false, true, true, false), red)
        onNode(hasSetTextAction()).assertAt(21, 296, 1059, 443)
        onNodeWithText("Your cities").assertAt(42, 485, 1038, 538)
        favorite("Berlin").assertRowAt(548, 737)
        favorite("Mama").assertRowAt(737, 963)
        favorite("Havana").assertRowAt(963, 1152)
        favorite("Kathmandu").assertRowAt(1152, 1341)
        favorite("Reykjavik").assertRowAt(1341, 1530)
        favorite("Bergdorf").assertRowAt(1530, 1719)
        onNodeWithText("All cities").assertAt(42, 1761, 1038, 1813)
        cityTile("Bergdorf").assertRowAt(1824, 2050)
        cityTile("Aba").assertRowAt(2050, 2275)
    }

    @Test
    fun `while searching on a phone`() = uiTest {
        val app = showCities("Cities", statusBar = 128, navigationBar = 63)
        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 2400 - 1517, statusBar = 128, navigationBar = 63)
        waitForIdle()
        picture("cities-en-light-08")
        onNode(hasSetTextAction()).assert(hasStateDescription("11 results")).assertAt(21, 296, 1059, 443)
        cityTile("Atlanta").assertRowAt(443, 669)
        cityTile("Baltimore").assertRowAt(669, 895)
        cityTile("Boston").assertRowAt(895, 1120)
        cityTile("Charlotte").assertRowAt(1120, 1346)
        cityTile("Columbus").assertAt(0, null, 1080, 1517)
    }

    @Test
    fun `in the dark in German`() = uiTest(language = "de", isDark = true) {
        showCities("Städte", statusBar = 128, navigationBar = 63)
        picture("cities-de-dark-07")
        title().assertTextEquals("Städte").assertAt(450, 162, 630, 241)
        favorite("Mama", "Zum Sortieren ziehen").assertRowAt(737, 963)
        favorite("Havanna", "Zum Sortieren ziehen").assertRowAt(963, 1152)
        cityTile("Bergdorf").assertRowAt(1824, 2050)
    }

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
        favorite("Berlin").assertRowAt(510, 736)
        favorite("Mama").assertRowAt(736, 962)
        favorite("Havana").assertRowAt(962, 1151)
        favorite("Kathmandu").assertRowAt(1151, 1455)
        favorite("Reykjavik").assertAt(0, null, 840, 1680)

        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 1680 - 937, statusBar = 90, navigationBar = 63)
        waitForIdle()
        picture("cities-en-320-08")
        cityTile("Atlanta").assertRowAt(405, 683)
        cityTile("Baltimore").assertAt(0, null, 840, 937)
    }

    @Test
    fun `beside the map on a tablet`() = uiTest(Screen.Tablet) {
        showCities("Cities", statusBar = 85, navigationBar = 120)
        val picture = picture("cities-en-tablet-07")
        // The line between the list and the map.
        for ((x, red) in listOf(921 to 0xE9, 922 to 0xD8, 923 to 0xD8, 924 to 0xE9)) {
            assertEquals("at $x", red.toFloat(), Color.red(picture.getPixel(x, 700)).toFloat(), 1f)
        }
        title().assertAt(1305, 111, 1417, 171)
        onNodeWithContentDescription("Sort by").assertBounds(2368, 93, 2464, 189)
        onNodeWithContentDescription("Add custom city").assertBounds(2464, 93, 2560, 189)
        onNode(hasSetTextAction()).assertAt(178, 213, 906, 325)
        onNodeWithText("Your cities").assertAt(194, 357, 890, 397)
        favorite("Berlin").assertRowAt(405, 549)
        favorite("Mama").assertRowAt(549, 721)
        favorite("Bergdorf").assertRowAt(1153, 1297)
        onNodeWithText("All cities").assertAt(194, 1329, 890, 1369)
        cityTile("Bergdorf").assertRowAt(1377, 1549)
    }

    /** What is in the open menu, which is a window of its own. */
    private fun PageTest.assertEntry(label: String, left: Int, top: Int, right: Int, bottom: Int) {
        val node = onNode(hasText(label) and hasAnyAncestor(isPopup())).fetchSemanticsNode()
        assertEquals("height of $label", (bottom - top).toFloat(), node.boundsInRoot.height, 2f)
        assertEquals("top of $label", top.toFloat(), node.positionOnScreen.y, 4f)
        assertEquals("left of $label", left.toFloat(), node.positionOnScreen.x, 4f)
        assertEquals("width of $label", (right - left).toFloat(), node.boundsInRoot.width, 2f)
    }

    @Test
    fun `the menu with the orders`() = uiTest {
        showCities("Cities", statusBar = 128, navigationBar = 63)
        onNodeWithContentDescription("Sort by").performClick()
        waitForIdle()
        screenshot("cities-en-light-09", onNode(isPopup()))
        assertEntry("Sort by", 513, 170, 954, 296)
        assertEntry("City", 513, 296, 954, 443)
        assertEntry("Country", 513, 443, 954, 590)
        assertEntry("UTC offset", 513, 590, 954, 737)
        assertEntry("Continent", 513, 737, 954, 884)
    }

    @Test
    fun `the menu with the orders in large letters`() = uiTest(Screen.Narrow, fontScale = 2f) {
        showCities("Cities", statusBar = 90, navigationBar = 63)
        onNodeWithContentDescription("Sort by").performClick()
        waitForIdle()
        screenshot("cities-en-320-font2-09", onNode(isPopup()))
        assertEntry("Sort by", 126, 132, 714, 258)
        assertEntry("City", 126, 258, 714, 405)
        assertEntry("Country", 126, 405, 714, 552)
        assertEntry("UTC offset", 126, 552, 714, 699)
        assertEntry("Continent", 126, 699, 714, 846)
    }

    /** There is no picture of the Flutter app in this position. */
    @Test
    fun `beside the map on a phone in landscape`() = uiTest(Screen.Landscape) {
        val app = showCities("Cities", statusBar = 63, navigationBar = 63)
        picture("cities-en-land-07")
        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 560, statusBar = 63, navigationBar = 63)
        waitForIdle()
        picture("cities-en-land-08")
        cityTile("Atlanta").assertExists()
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
