package de.ericz.worldclockv2.ui.home

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.TextLook
import de.ericz.worldclockv2.testing.assertLooks
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.layoutsOf
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareBefore
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The looks of the home page as far as they can be measured: sizes, colors, fonts and icons. [HomeLayoutTest]
 * compares where everything is with the Flutter app.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeLooksTest : HomePageTesting() {
    private lateinit var colors: ColorScheme
    private var iconColor = Color.Unspecified

    private fun AndroidComposeUiTest<ComponentActivity>.showInColor(
        app: TestApp = TestApp(this),
        content: @Composable () -> Unit,
    ) {
        setAppContent(app) {
            colors = MaterialTheme.colorScheme
            iconColor = ThemeExtras.iconColor
            Box(Modifier.fillMaxSize().background(colors.primaryContainer)) { content() }
        }
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.showPage(app: TestApp) =
        showInColor(app) { HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {}) }

    // The app bar

    @Test
    fun `the app bar has the color of the page and the icons of the Flutter app`() = uiTest {
        showPage(TestApp(this, preferences = favorites(City.Berlin, tokyo)))
        fun iconOf(label: String) =
            onNode(hasContentDescription(label), useUnmergedTree = true).getBoundsInRoot()
        assertLooks("Clocks" to TextLook(24f, colors.onPrimaryContainer, font = AppFont.Pacifico))
        with(picture("home/looks-bar", onRoot())) {
            assertColor(colors.primaryContainer, 2.dp, 2.dp)
            assertColor(colors.primaryContainer, 2.dp, 400.dp)
            assertIcon(R.drawable.ic_view_agenda_outlined, colors.onPrimaryContainer, iconOf("Show all cities"))
            assertIcon(R.drawable.ic_more_vert, colors.onPrimaryContainer, iconOf("Show menu"))
        }
        tap("Show all cities")
        with(picture("home/looks-bar-overview", onRoot())) {
            assertIcon(R.drawable.ic_view_carousel_outlined, colors.onPrimaryContainer, iconOf("Show one city"))
        }
    }

    @Test
    fun `the menu has the icons of the Flutter app`() = uiTest {
        showPage(TestApp(this))
        tap("Show menu")
        val icons = mapOf(
            "About" to R.drawable.ic_info,
            "Source code" to R.drawable.ic_code,
            "Report a bug" to R.drawable.ic_bug_report,
        )
        with(picture("home/looks-menu", onNode(isPopup()))) {
            for ((label, icon) in icons) {
                // It has no name of its own, so the entry is read once.
                onNodeWithText(label).assertContentDescriptionEquals()
                val entry = onNodeWithText(label).getBoundsInRoot()
                val middle = (entry.top + entry.bottom) / 2
                val place = DpRect(entry.left + 12.dp, middle - 12.dp, entry.left + 36.dp, middle + 12.dp)
                assertIcon(icon, colors.onSurfaceVariant, place)
            }
        }
    }

    // The page of a city and the dots below it

    @Test
    fun `the texts of a city have the fonts of the Flutter app`() = uiTest {
        showPage(TestApp(this))
        assertLooks(
            "Berlin" to TextLook(55f, colors.onPrimaryContainer, font = AppFont.Pacifico),
            "Germany, UTC+02:00" to TextLook(18f, colors.onPrimaryContainer),
            "12:20:30" to TextLook(80f, colors.onPrimaryContainer),
        )
        val details = layoutsOf("Germany, UTC+02:00").single().layoutInput.style
        assertEquals("between its letters", 1f, details.letterSpacing.value, 0.01f)
    }

    @Test
    fun `AM and PM are small`() = uiTest {
        showPage(TestApp(this, preferences = mapOf("use24hr" to false)))
        screenshot("home/looks-12h")
        assertLooks(
            "12:20:30" to TextLook(80f, colors.onPrimaryContainer),
            "PM" to TextLook(28f, colors.onPrimaryContainer),
        )
    }

    @Test
    fun `the name is smaller in a low window`() {
        val windows = listOf(DpSize(411.dp, 480.dp) to 55f, DpSize(411.dp, 479.dp) to 40f, DpSize(800.dp, 360.dp) to 40f)
        for ((window, size) in windows) uiTest {
            val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
            app.size = window
            showPage(app)
            screenshot("home/looks-low-${window.height.value.toInt()}")
            assertLooks("Berlin" to TextLook(size, colors.onPrimaryContainer, font = AppFont.Pacifico))
        }
    }

    @Test
    fun `the dots have the size and color of the Flutter app and change within 200 ms`() = uiTest {
        var index by mutableIntStateOf(0)
        showInColor { PageDots(count = 3, index = index, onSelected = {}) }
        assertEquals("height", 40f, onNode(positionOfCity).getBoundsInRoot().height.value, 0.5f)
        val pixel = density.density
        fun assertDots(active: Int) {
            val shown = screenshot("home/looks-dots")
            val dots = shown.marks(20.dp, pixel)
            assertEquals("$dots", 3, dots.size)
            dots.forEachIndexed { number, dot ->
                val isActive = number == active
                assertEquals("width of dot $number", if (isActive) 18f else 8f, dot.count() / pixel, 0.5f)
                val color = colors.primary.copy(alpha = if (isActive) 1f else 0.5f)
                val middle = Color(shown.getPixel((dot.first + dot.last) / 2, (20 * pixel).toInt()))
                assertTrue("dot $number is $middle", isSame(color.compositeOver(colors.primaryContainer), middle))
            }
            // With a radius of 4 dp both ends are about 2.5 dp shorter in the first row of pixels.
            for ((dot, top) in dots.zip(shown.marks(16.2.dp, pixel))) {
                assertEquals("round ends", dot.count() / pixel - 2 * 2.5f, top.count() / pixel, 0.8f)
            }
            assertEquals("above and below", 0, shown.marks(15.dp, pixel).size + shown.marks(25.dp, pixel).size)
            for ((dot, next) in dots.zipWithNext()) {
                assertEquals("between the dots", 8f, (next.first - dot.last - 1) / pixel, 0.5f)
            }
            assertEquals("in the middle", shown.width / 2f, (dots.first().first + dots.last().last) / 2f, 1.5f)
        }
        assertDots(active = 0)

        mainClock.autoAdvance = false
        runOnIdle {
            index = 1
            Snapshot.sendApplyNotifications()
        }
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(100)
        val (before, after) = screenshot("home/looks-dots-halfway").marks(20.dp, pixel).map { it.count() / pixel }
        assertTrue("$before and $after dp halfway", before in 10f..16f && after in 10f..16f)
        mainClock.advanceTimeBy(130)
        assertDots(active = 1)
    }

    @Test
    fun `the position in place of the dots is a label in the middle`() = uiTest {
        showInColor { PageDots(count = 40, index = 2, onSelected = {}) }
        assertLooks("3 / 40" to TextLook(14f, colors.primary, FontWeight.Medium))
        val text = onNodeWithText("3 / 40", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(onRoot().getBoundsInRoot().right.value, (text.left + text.right).value, 1f)
        val strip = onNode(positionOfCity).getBoundsInRoot()
        assertEquals("above it", 12f, (text.top - strip.top).value, 0.5f)
        assertEquals("below it", 12f, (strip.bottom - text.bottom).value, 0.5f)
    }

    // The overview

    @Test
    fun `a row of the overview has the sizes and fonts of the Flutter app`() = uiTest {
        val noon = Instant.parse("2026-10-03T12:00:00Z")
        val somewhere = City("Somewhere", "", "Asia/Tokyo", "", "+09:00", "Somewhere", isCustom = true)
        showInColor {
            FavoritesOverview(
                cities = listOf(City.Berlin, somewhere),
                onSelected = {},
                clock = { noon },
                deviceOffset = { Duration.ZERO },
            )
        }
        assertLooks(
            "Berlin" to TextLook(20f, colors.onPrimaryContainer, FontWeight.Bold),
            "Today · +02:00" to TextLook(14f, colors.onPrimaryContainer),
            "14:00" to TextLook(24f, colors.onPrimaryContainer),
        )
        val name = layoutsOf("Berlin").single().layoutInput
        assertEquals("in one line", 1 to TextOverflow.Ellipsis, name.maxLines to name.overflow)

        fun bounds(text: String) = onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()
        fun rowOf(city: String) = onNode(hasText(city) and hasClickAction()).getBoundsInRoot()
        assertEquals("16 dp, the flag and 16 dp", 16f + 40 + 16, bounds("Berlin").left.value, 0.5f)
        val pixel = density.density
        val row = rowOf("Berlin")
        assertEquals("above the name", 10f, (bounds("Berlin").top - row.top).value, 0.5f)
        assertEquals("beside the time", 16f, (row.right - bounds("14:00").right).value, 0.5f)
        val flag = screenshot("home/looks-row").marks((row.top + row.bottom) / 2, pixel).first()
        assertEquals("left of the flag", 16f, flag.first / pixel, 0.5f)
        assertEquals("width of the flag", 40f, flag.count() / pixel, 0.5f)
        with(picture("home/looks-row", onRoot())) {
            val sun = bounds("14:00").squareBefore(20.dp, gap = 8.dp)
            assertIcon(R.drawable.ic_light_mode_outlined, colors.onPrimaryContainer, sun)
            // In the middle of the 40 dp for the flag.
            assertIcon(R.drawable.ic_star_rounded, iconColor, rowOf("Somewhere").squareAt(24.dp, size = 24.dp))
        }
    }

    // The list beside the city

    @Test
    fun `the list is beside the city from 840 dp`() {
        for ((width, rows) in listOf(839 to 0, 840 to 2)) uiTest {
            val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
            app.size = DpSize(width.dp, 800.dp)
            showPage(app)
            assertEquals("$width dp", rows, onAllNodes(isSelectable()).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun `the list beside the city looks like in the Flutter app`() = uiTest(Screen.Tablet) {
        showPage(TestApp(this, preferences = favorites(City.Berlin, tokyo)))
        assertLooks(
            "Berlin" to TextLook(20f, colors.onPrimary, FontWeight.Bold),
            "Tokyo" to TextLook(20f, colors.onPrimaryContainer, FontWeight.Bold),
        )
        val (shown, other) = listOf("Berlin", "Tokyo").map { city ->
            onNode(hasText(city) and isSelectable()).getBoundsInRoot()
        }
        assertEquals("8 dp beside it", listOf(8f, 392f), listOf(shown.left.value, shown.right.value))
        assertEquals("twice 2 dp between the rows", 4f, (other.top - shown.bottom).value, 0.5f)
        val (name, time) = listOf("Tokyo", "19:20").map { text ->
            onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()
        }
        assertEquals("12 dp, the flag and 16 dp", 12f + 40 + 16, (name.left - other.left).value, 0.5f)
        assertEquals("beside the time", 12f, (other.right - time.right).value, 0.5f)
        assertEquals("above the name", 10f, (name.top - other.top).value, 0.5f)
        with(picture("home/looks-beside", onRoot())) {
            assertCard(shown, radius = 16.dp, colors.primary, ground = colors.primaryContainer)
            assertColor(colors.primaryContainer, other.left + 6.dp, other.top + 6.dp)
            val line = colors.outlineVariant.copy(alpha = 0.4f).compositeOver(colors.primaryContainer)
            assertColor(colors.primaryContainer, 399.5.dp, 500.dp)
            assertColor(line, 400.5.dp, 500.dp)
            assertColor(colors.primaryContainer, 401.5.dp, 500.dp)
        }
        assertPageHas600Dp(center = (401f + 1280f) / 2)
    }

    @Test
    fun `the page for a widget is not wider than 600 dp`() = uiTest(Screen.Tablet) {
        showInColor { WidgetCityPage(tokyo, onBack = {}) }
        assertPageHas600Dp(center = 640f)
    }

    /** The line above the facts leaves 30 dp on both sides of the page, so it tells how wide that is. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertPageHas600Dp(center: Float) {
        val shown = screenshot("home/looks-page")
        val pixel = density.density
        val middle = (center * pixel).toInt()
        val points = listOf(-200, 0, 200).map { middle + (it * pixel).toInt() }
        val y = (0 until shown.height).first { y ->
            points.all { isSame(colors.primary, Color(shown.getPixel(it, y))) }
        }
        val line = shown.marks((y / pixel).dp, pixel).single { middle in it }
        assertEquals("width", 600f - 2 * 30, line.count() / pixel, 1f)
        assertEquals("center", center, (line.first + line.last) / 2 / pixel, 1f)
    }

    /** Where something else than the background is at the height [y], in pixels. Soft edges do not count. */
    private fun Bitmap.marks(y: Dp, pixel: Float): List<IntRange> {
        val marks = mutableListOf<IntRange>()
        for (x in 0 until width) {
            if (difference(colors.primaryContainer, Color(getPixel(x, (y.value * pixel).toInt()))) < 40) continue
            val last = marks.lastOrNull()
            if (last?.last == x - 1) marks[marks.lastIndex] = last.first..x else marks += x..x
        }
        return marks
    }

    private fun isSame(one: Color, other: Color) = difference(one, other) <= 4

    private fun difference(one: Color, other: Color) = listOf(0, 8, 16).sumOf { channel ->
        abs((one.toArgb() shr channel and 0xff) - (other.toArgb() shr channel and 0xff))
    }

    private fun DpRect.squareAt(x: Dp, size: Dp): DpRect {
        val y = (top + bottom - size) / 2
        return DpRect(x, y, x + size, y + size)
    }
}
