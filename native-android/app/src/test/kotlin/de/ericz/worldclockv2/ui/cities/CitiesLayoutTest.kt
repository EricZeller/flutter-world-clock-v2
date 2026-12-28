package de.ericz.worldclockv2.ui.cities

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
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
        // They are sorted in the background.
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasText("853", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        waitForIdle()
        return app
    }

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

    /** The node is as large as the button looks, 4 dp smaller at each side than what can be touched. */
    private fun PageTest.assertSmallButtonAt(label: String, left: Int, top: Int, right: Int, bottom: Int) =
        onNodeWithContentDescription(label).assertAt(left + 10, top + 10, right - 10, bottom - 10)

    @Test
    fun `on a phone`() = uiTest {
        showCities("Cities", statusBar = 128, navigationBar = 63)
        val picture = picture("cities-en-light-07")
        onNodeWithText("Manage cities").assertAt(355, 162, 725, 241)
        assertSmallButtonAt("Sort the list", 954, 139, 1080, 265)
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
        assertSmallButtonAt("Add custom city", 912, 1812, 1038, 1938)
        assertSmallButtonAt("Show map", 912, 1970, 1038, 2096)
    }

    @Test
    fun `while searching on a phone`() = uiTest {
        val app = showCities("Cities", statusBar = 128, navigationBar = 63)
        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 2400 - 1517, statusBar = 128, navigationBar = 63)
        waitForIdle()
        picture("cities-en-light-08")
        onNodeWithText("Search city or country (11 found)").assertExists()
        onNode(hasSetTextAction()).assertAt(21, 296, 1059, 443)
        cityTile("Atlanta").assertRowAt(443, 669)
        cityTile("Baltimore").assertRowAt(669, 895)
        cityTile("Boston").assertRowAt(895, 1120)
        cityTile("Charlotte").assertRowAt(1120, 1346)
        cityTile("Columbus").assertAt(0, null, 1080, 1517)
        assertSmallButtonAt("Add custom city", 912, 1192, 1038, 1318)
        assertSmallButtonAt("Show map", 912, 1349, 1038, 1475)
    }

    @Test
    fun `in the dark in German`() = uiTest(language = "de", isDark = true) {
        showCities("Städte", statusBar = 128, navigationBar = 63)
        picture("cities-de-dark-07")
        onNodeWithText("Städte verwalten").assertAt(312, 162, 768, 241)
        favorite("Mama", "Zum Sortieren ziehen").assertRowAt(737, 963)
        favorite("Havanna", "Zum Sortieren ziehen").assertRowAt(963, 1152)
        cityTile("Bergdorf").assertRowAt(1824, 2050)
    }

    @Test
    fun `with large letters`() = uiTest(language = "de", fontScale = 2f) {
        val app = showCities("Städte", statusBar = 128, navigationBar = 63)
        picture("cities-de-font2-07")
        onNodeWithText("Städte verwalten").assertAt(235, 148, 845, 255)
        onNode(hasSetTextAction()).assertAt(21, 296, 1059, 490)
        onNodeWithText("Deine Städte").assertAt(42, 532, 1038, 629)
        favorite("Berlin", "Zum Sortieren ziehen").assertRowAt(640, 1010)
        favorite("Mama", "Zum Sortieren ziehen").assertRowAt(1010, 1574)
        favorite("Havanna", "Zum Sortieren ziehen").assertRowAt(1574, 1945)
        assertSmallButtonAt("Eigene Stadt hinzufügen", 912, 1799, 1038, 1925)
        assertSmallButtonAt("Karte anzeigen", 912, 1956, 1038, 2082)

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
        onNodeWithText("Manage cities").assertAt(235, 124, 605, 203)
        onNode(hasSetTextAction()).assertAt(21, 258, 819, 405)
        favorite("Berlin").assertRowAt(510, 736)
        favorite("Mama").assertRowAt(736, 962)
        favorite("Havana").assertRowAt(962, 1151)
        favorite("Kathmandu").assertRowAt(1151, 1455)
        favorite("Reykjavik").assertAt(0, null, 840, 1680)
        assertSmallButtonAt("Add custom city", 672, 1092, 798, 1218)

        onNode(hasSetTextAction()).performClick()
        onNode(hasSetTextAction()).performTextInput("york")
        app.insets = keyboard(height = 1680 - 937, statusBar = 90, navigationBar = 63)
        waitForIdle()
        picture("cities-en-320-08")
        cityTile("Atlanta").assertRowAt(405, 683)
        cityTile("Baltimore").assertAt(0, null, 840, 937)
    }

    @Test
    fun `with the message of a tapped city`() = uiTest(Screen.Narrow) {
        showCities("Cities", statusBar = 90, navigationBar = 63, time = "06:35")
        onNodeWithContentDescription("Show map").performClick()
        waitForIdle()
        val before = picture("cities-en-320-12")
        val marker = tapOnMap(LogicData.city("Copenhagen"), center = LogicData.city("Berlin"))
        val after = picture("cities-en-320-12b")
        val (x, y) = marker.x.roundToInt() to marker.y.roundToInt()
        assertNotEquals("the city is highlighted", before.getPixel(x, y), after.getPixel(x, y))
        onNodeWithText("Copenhagen · 07:35").assertAt(63, 1292 + 37, null, 1418 - 37)
        onNode(hasText("Add") and hasClickAction()).assertAt(612, 1292 + 10, 809, 1418 - 10)
        assertSmallButtonAt("Add custom city", 672, 966, 798, 1092)
        assertSmallButtonAt("Show list", 672, 1124, 798, 1250)
    }

    @Test
    fun `with a message in large letters`() = uiTest(language = "de", fontScale = 2f) {
        showCities("Städte", statusBar = 128, navigationBar = 63, time = "06:35")
        onNodeWithContentDescription("Karte anzeigen").performClick()
        tapOnMap(LogicData.city("Berlin"), center = LogicData.city("Berlin"), sortLabel = "Liste sortieren")
        picture("cities-de-font2-12b")
        onNode(hasText("Entfernen") and hasClickAction()).assertAt(606, 1976 + 10, 1049, 2102 - 10)
        assertSmallButtonAt("Eigene Stadt hinzufügen", 912, 1628, 1038, 1754)
        assertSmallButtonAt("Liste anzeigen", 912, 1786, 1038, 1912)
    }

    @Test
    fun `beside the map on a tablet`() = uiTest(Screen.Tablet) {
        showCities("Cities", statusBar = 85, navigationBar = 120)
        val picture = picture("cities-en-tablet-07")
        // The line between the list and the map.
        for ((x, red) in listOf(921 to 0xE9, 922 to 0xD8, 923 to 0xD8, 924 to 0xE9)) {
            assertEquals("at $x", red.toFloat(), Color.red(picture.getPixel(x, 700)).toFloat(), 1f)
        }
        onNodeWithText("Manage cities").assertAt(1220, 111, 1502, 171)
        onNode(hasSetTextAction()).assertAt(178, 213, 906, 325)
        onNodeWithText("Your cities").assertAt(194, 357, 890, 397)
        favorite("Berlin").assertRowAt(405, 549)
        favorite("Mama").assertRowAt(549, 721)
        favorite("Bergdorf").assertRowAt(1153, 1297)
        onNodeWithText("All cities").assertAt(194, 1329, 890, 1369)
        cityTile("Bergdorf").assertRowAt(1377, 1549)
        onNodeWithContentDescription("Add custom city").assertAt(2416, 1336, 2528, 1448)
    }

    /** A choice of the open menu, which is a window of its own. */
    private fun PageTest.assertChoice(label: String, top: Int, bottom: Int) {
        val node = onNode(hasText(label) and hasClickAction()).fetchSemanticsNode()
        assertEquals("height of $label", (bottom - top).toFloat(), node.boundsInRoot.height, 2f)
        assertEquals("top of $label", top.toFloat(), node.positionOnScreen.y, 4f)
        assertEquals("left of $label", 324f, node.positionOnScreen.x, 4f)
        assertEquals("width of $label", 1059f - 324f, node.boundsInRoot.width, 2f)
    }

    @Test
    fun `the menu with the orders`() = uiTest {
        showCities("Cities", statusBar = 128, navigationBar = 63)
        onNodeWithContentDescription("Sort the list").performClick()
        waitForIdle()
        screenshot("cities-en-light-09", onNode(isPopup()))
        assertChoice("Sort by city", 170, 317)
        assertChoice("Sort by country", 317, 464)
        assertChoice("Sort by UTC timezone", 464, 611)
        assertChoice("Sort by continent/region", 611, 758)
    }

    @Test
    fun `the menu with the orders in large letters`() = uiTest(language = "de", fontScale = 2f) {
        showCities("Städte", statusBar = 128, navigationBar = 63)
        onNodeWithContentDescription("Liste sortieren").performClick()
        waitForIdle()
        screenshot("cities-de-font2-09", onNode(isPopup()))
        assertChoice("Nach Stadt sortieren", 170, 406)
        assertChoice("Nach Land sortieren", 406, 643)
        assertChoice("Nach UTC-Zeitzone sortieren", 643, 976)
        assertChoice("Nach Kontinent/Region sortieren", 976, 1212)
    }

    /** There is no picture of the Flutter app in this position. */
    @Test
    fun `beside the map on a phone in landscape`() = uiTest(Screen.Landscape) {
        val app = showCities("Cities", statusBar = 63, navigationBar = 63)
        picture("cities-en-land-07")
        val map = onNodeWithContentDescription("Add custom city").fetchSemanticsNode().boundsInRoot
        assertTrue("the button is on the map", map.left > list().fetchSemanticsNode().boundsInRoot.right)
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
        // As in the Flutter app, which only looks when the list is scrolled.
        onNodeWithContentDescription("Show map").performClick()
        waitForIdle()
        assertEquals(tinted, color())
        onNodeWithContentDescription("Show list").performClick()
        waitForIdle()
        scrollDown()
        list().performTouchInput { repeat(3) { swipeDown() } }
        waitForIdle()
        assertEquals(before, color())
    }
}
