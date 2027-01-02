package de.ericz.worldclockv2.ui.cities

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.AppFont
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The styles of the texts and the icons, of which the places in [CitiesLayoutTest] tell nothing. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CitiesLooksTest {
    private lateinit var colors: ColorScheme

    /** The page of a user in Germany, who gets Berlin suggested, with Tokyo and [home] as favorites. */
    private fun PageTest.showAll(home: City = custom()) {
        setAppContent(TestApp(this, preferences = customCities(home) + favorites(tokyo, home))) {
            colors = MaterialTheme.colorScheme
            CitiesPage(0, {}, { offsetsOf("Europe/Berlin")(it) }, EmptyCoroutineContext)
        }
        waitForIdle()
    }

    private fun PageTest.layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = onAllNodesWithText(text, useUnmergedTree = true)[0]
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout -> check(getLayout(layouts)) }
        return layouts.single()
    }

    @Test
    fun `the texts have the styles of the Flutter app`() = uiTest(language = "en-rDE") {
        showAll()
        fun assertStyle(text: String, size: Float, weight: FontWeight, color: Color) {
            val style = layoutOf(text).layoutInput.style
            assertEquals("size of $text", size, style.fontSize.value, 0.01f)
            assertEquals("weight of $text", weight, style.fontWeight)
            assertEquals("color of $text", color, style.color)
        }
        assertStyle("Cities", 24f, FontWeight.Normal, colors.onPrimaryContainer)
        assertEquals(AppFont.Pacifico.family, layoutOf("Cities").layoutInput.style.fontFamily)
        for (heading in listOf("Your cities", "All cities")) {
            assertStyle(heading, 14f, FontWeight.Bold, colors.primary)
        }
        for (name in listOf("Berlin", "Tokyo", "Zuhause")) {
            assertStyle(name, 20f, FontWeight.Bold, colors.onSurface)
        }
        for (details in listOf("Your time zone", "Japan, UTC+09:00", "Japan, UTC+09:00 \nAsia/Tokyo")) {
            assertStyle(details, 14f, FontWeight.Normal, colors.onSurfaceVariant)
        }
        onNodeWithContentDescription("Sort by").performClick()
        waitForIdle()
        assertStyle("Sort by", 14f, FontWeight.Medium, colors.onSurface.copy(alpha = 0.38f))
        assertStyle("City", 14f, FontWeight.Medium, colors.onSurface)
    }

    @Test
    fun `a name too long for its line is broken after a hyphen`() = uiTest(Screen.Narrow) {
        val haiti = LogicData.city("Port-au-Prince")
        showCities(TestApp(this, cities = listOf(City.Berlin, haiti), preferences = favorites(haiti)))
        val layout = layoutOf("Port-au-Prince")
        val lines = List(layout.lineCount) { line ->
            layout.layoutInput.text.substring(layout.getLineStart(line), layout.getLineEnd(line))
        }
        assertEquals(listOf("Port-au-", "Prince"), lines.map { it.replace("\u200B", "") })
    }

    // The icons

    private val icons = R.drawable::class.java.fields.filter { it.name.startsWith("ic_") }

    /** Which pixels of the square from [left] and [top] on do not have the color of its corner. */
    private fun Bitmap.shape(left: Int, top: Int, size: Int): List<Boolean> {
        val pixels = IntArray(size * size).also { getPixels(it, 0, size, left, top, size, size) }
        val corner = Color(pixels[0]).luminance()
        val distances = pixels.map { abs(Color(it).luminance() - corner) }
        val half = distances.max() / 2
        return distances.map { it > half }
    }

    /** The icons of the app that fit best to what [picture] shows at this [place]. */
    private fun PageTest.iconsLike(picture: Bitmap, place: Rect): List<String> {
        val size = place.width.roundToInt()
        val shape = picture.shape(place.left.roundToInt(), place.top.roundToInt(), size)
        val scores = icons.associate { icon ->
            val drawable = checkNotNull(checkNotNull(activity).getDrawable(icon.getInt(null)))
            drawable.setTint(Color.Black.toArgb())
            drawable.setBounds(0, 0, size, size)
            val drawn = createBitmap(size, size)
            drawn.eraseColor(Color.White.toArgb())
            drawable.draw(Canvas(drawn))
            icon.name to shape.zip(drawn.shape(0, 0, size)).count { (there, here) -> there == here }
        }
        val best = scores.values.max()
        return scores.filterValues { it == best }.keys.toList()
    }

    private fun PageTest.assertIcons(picture: Bitmap, vararg expected: Pair<String, String>) {
        for ((label, icon) in expected) {
            val node = onAllNodes(hasContentDescription(label), useUnmergedTree = true)[0].fetchSemanticsNode()
            // That in the search has the size of a button.
            val bounds = node.boundsInRoot
            val radius = with(density) { 12.dp.toPx() }
            val similar = iconsLike(picture, if (bounds.width > 2 * radius + 1) Rect(bounds.center, radius) else bounds)
            assertTrue("$label has $similar", "ic_$icon" in similar)
        }
    }

    @Test
    fun `the buttons have the icons of the Flutter app`() = uiTest(language = "en-rDE") {
        showAll()
        val picture = screenshot("cities-icons")
        assertIcons(
            picture,
            "Sort by" to "sort",
            "Add" to "add_circle_outline",
            "Remove" to "remove_circle_outline",
            "Drag to reorder" to "drag_handle",
            "Show menu" to "more_vert",
            "Add custom city" to "add_location_alt_outlined",
        )
        // The pencil of 16 dp, 8 dp behind the name.
        val name = onAllNodesWithText("Tokyo", useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot
        val (gap, pencil) = with(density) { 8.dp.toPx() to 16.dp.toPx() }
        val end = Rect(Offset(name.right + gap, name.center.y - pencil / 2), Size(pencil, pencil))
        assertEquals(listOf("ic_edit_outlined"), iconsLike(picture, end))

        // In the middle of the 48 dp at the start of the field.
        val field = onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val size = with(density) { 24.dp.toPx() }
        val search = Rect(Offset(field.left + size / 2, field.center.y - size / 2), Size(size, size))
        assertEquals(listOf("ic_search"), iconsLike(picture, search))

        onNodeWithContentDescription("Sort by").performClick()
        waitForIdle()
        val entry = onNode(hasText("City") and hasAnyAncestor(isPopup())).fetchSemanticsNode().boundsInRoot
        val mark = Rect(Offset(entry.left + size / 2, entry.center.y - size / 2), Size(size, size))
        assertTrue("ic_done" in iconsLike(screenshot("cities-icons-menu", onNode(isPopup())), mark))
    }

    /** The flag of Berlin in its card, a red stripe between a black and a golden one. */
    @Test
    fun `a flag is 40 dp wide`() = uiTest(language = "en-rDE") {
        showAll()
        val card = onNodeWithText("Your time zone").getUnclippedBoundsInRoot()
        val picture = picture("cities-flag", onRoot())
        val (start, middle) = card.left + 16.dp to (card.top + card.bottom) / 2
        val red = Color(0xFFDD0000)
        for ((x, color) in listOf(
            start - 0.5.dp to colors.surfaceContainerLow,
            start + 0.5.dp to red,
            start + 39.5.dp to red,
            start + 40.5.dp to colors.surfaceContainerLow,
        )) picture.assertColor(color, x, middle)
    }

    @Test
    fun `the flag of a custom city is as high up as any other, and its menu at the top of the row`() = uiTest {
        showAll(custom(flag = "de.webp"))
        val row = cityTile("Zuhause").getUnclippedBoundsInRoot()
        val menu = onNodeWithContentDescription("Show menu").getUnclippedBoundsInRoot()
        assertEquals(row.top.value + 24, (menu.top + menu.bottom).value / 2, 0.5f)
        val middle = menu.right - 48.dp - 20.dp
        val picture = picture("cities-flag-custom", onRoot())
        picture.assertColor(colors.surfaceContainer, middle, row.top + 7.dp)
        picture.assertColor(Color.Black, middle, row.top + 9.dp)
    }

    @Test
    fun `a thin line parts the list from the map`() = uiTest(Screen.Tablet) {
        showAll()
        val picture = picture("cities-line", onRoot())
        val line = colors.outlineVariant.copy(alpha = 0.4f).compositeOver(colors.surfaceContainer)
        for ((x, color) in listOf(379.5.dp to colors.surfaceContainer, 380.dp to line, 380.5.dp to line)) {
            picture.assertColor(color, x, 700.dp)
        }
    }

    @Test
    fun `long French words fit on a narrow phone with large letters`() =
        uiTest(Screen.Narrow, language = "fr", fontScale = 1.3f) {
            setAppContent(TestApp(this, cities = LogicData.cities)) {
                CitiesPage(0, {}, computation = EmptyCoroutineContext)
            }
            waitForIdle()
            search("e")
            screenshot("cities/fr-320-font13-08")
            val room = onNodeWithContentDescription("Trier par").getUnclippedBoundsInRoot().left -
                onNodeWithText("Villes").getUnclippedBoundsInRoot().right
            assertTrue("$room before the buttons", room >= 16.dp)
        }

    @Test
    fun `a city without a flag has a star`() = assertStar(custom())

    @Test
    fun `a city whose flag the app does not have has a star`() = assertStar(custom(flag = "nonexistent.webp"))

    private fun assertStar(home: City) = uiTest(language = "en-rDE") {
        showAll(home)
        val row = onNode(hasText("Zuhause") and hasContentDescription("Drag to reorder"))
            .fetchSemanticsNode().boundsInRoot
        // In the middle of the 40 dp that a flag takes, which start 16 dp from the edge.
        val (left, size) = with(density) { (16 + 8).dp.toPx() to 24.dp.toPx() }
        val place = Rect(Offset(left, row.center.y - size / 2), Size(size, size))
        assertEquals(listOf("ic_star_rounded"), iconsLike(screenshot("cities-star"), place))
    }
}
