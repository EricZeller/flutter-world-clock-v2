package de.ericz.worldclockv2.testing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.theme.AppFont
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** How a text is drawn, its [size] in sp. */
data class TextLook(
    val size: Float,
    val color: Color,
    val weight: FontWeight = FontWeight.Normal,
    val font: AppFont = AppFont.RedHatDisplay,
)

/** The layouts of all texts that say [text], also of those that screen readers say in other words. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.layoutsOf(text: String): List<TextLayoutResult> =
    onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().map { node ->
        val layouts = mutableListOf<TextLayoutResult>()
        assertTrue(checkNotNull(node.config[SemanticsActions.GetTextLayoutResult].action)(layouts))
        layouts.single()
    }

/** How all texts that say [text] are drawn. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.looksOf(text: String): List<TextLook> = layoutsOf(text).map { layout ->
    val style = layout.layoutInput.style
    TextLook(
        size = style.fontSize.value,
        color = style.color,
        weight = checkNotNull(style.fontWeight),
        font = AppFont.entries.single { it.family == style.fontFamily },
    )
}

/** Fails unless each of these texts looks as given; of several that say the same, the first one. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.assertLooks(vararg expected: Pair<String, TextLook>) =
    assertEquals(expected.toMap(), expected.associate { (text) -> text to looksOf(text).firstOrNull() })

/** The square of [size] that ends [gap] before these bounds, in the middle of their height. */
fun DpRect.squareBefore(size: Dp, gap: Dp): DpRect = squareAt(left - gap - size, size)

/** The square of [size] that begins [gap] after these bounds, in the middle of their height. */
fun DpRect.squareAfter(size: Dp, gap: Dp): DpRect = squareAt(right + gap, size)

private fun DpRect.squareAt(x: Dp, size: Dp): DpRect {
    val y = (top + bottom - size) / 2
    return DpRect(x, y, x + size, y + size)
}

/** What [node] shows, which has to begin at the upper left corner of its window. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.picture(name: String, node: SemanticsNodeInteraction): Picture =
    Picture(checkNotNull(activity), screenshot(name, node))

/** For what neither the texts nor the bounds of the elements tell. */
class Picture(private val context: Context, private val bitmap: Bitmap) {
    private val density = context.resources.displayMetrics.density

    fun colorAt(x: Dp, y: Dp) = Color(bitmap.getPixel(x.toPixels(), y.toPixels()))

    /** How many pixels are not the same in two areas of the same size. */
    fun differentPixels(one: DpRect, other: DpRect): Int {
        val (dx, dy) = other.left.toPixels() - one.left.toPixels() to other.top.toPixels() - one.top.toPixels()
        return (one.left.toPixels() until one.right.toPixels()).sumOf { x ->
            (one.top.toPixels() until one.bottom.toPixels()).count { y ->
                !isClose(bitmap.getPixel(x, y), bitmap.getPixel(x + dx, y + dy))
            }
        }
    }

    fun assertColor(expected: Color, x: Dp, y: Dp) {
        val (actual, wanted) = colorAt(x, y).toArgb() to expected.toArgb()
        assertTrue("%08x at $x, $y, not %08x".format(actual, wanted), isClose(wanted, actual))
    }

    /** Fails unless a flat card in [color] with corners of this [radius] lies on a [ground] of another color. */
    fun assertCard(bounds: DpRect, radius: Dp, color: Color, ground: Color) {
        val corner = radius.beforeRoundCorner()
        assertColor(ground, bounds.left + corner - 1.dp, bounds.top + corner - 1.dp)
        assertColor(color, bounds.left + corner + 1.dp, bounds.top + corner + 1.dp)
        assertColor(ground, (bounds.left + bounds.right) / 2, bounds.bottom + 1.dp)
    }

    /**
     * Fails unless a line in [color] is in the middle of the [height] between [above] and [below], 2 dp thick
     * and [indent] away from both sides of the picture.
     */
    fun assertDivider(color: Color, above: Dp, below: Dp, height: Dp, indent: Dp) {
        fun shows(x: Int, y: Int) = isClose(color.toArgb(), bitmap.getPixel(x, y))
        val rows = (above.toPixels() until below.toPixels()).filter { shows(bitmap.width / 2, it) }
        assertTrue("no line between $above and $below", rows.isNotEmpty())
        val columns = (0 until bitmap.width).filter { shows(it, rows[rows.size / 2]) }
        val expected = listOf(height, height / 2, 2.dp, indent, indent)
        val actual = listOf(
            below - above,
            ((rows.first() + rows.last() + 1) / 2f / density).dp - above,
            (rows.size / density).dp,
            (columns.first() / density).dp,
            ((bitmap.width - columns.last() - 1) / density).dp,
        )
        assertTrue("$actual, not $expected", expected.zip(actual).all { (one, two) -> abs((one - two).value) <= 0.7f })
    }

    /**
     * Fails unless the square [at] shows [icon] in [color] rather than another icon of these sections or none.
     * The edges of an icon are a bit softer or harder here than Compose draws them.
     */
    fun assertIcon(@DrawableRes icon: Int, color: Color, at: DpRect) {
        val size = at.width.toPixels()
        val left = at.left.toPixels()
        val top = at.top.toPixels()
        val ground = bitmap.getPixel(left - 3, top + size / 2)
        val differences = (icons + icon + null).associateWith { candidate ->
            val expected = pixelsOf(candidate, color, ground, size)
            // It can be a pixel or two away.
            (-2..2).flatMap { x -> (-2..2).map { y -> difference(expected, left + x, top + y, size) } }.min()
        }
        fun nameOf(icon: Int?) = icon?.let(context.resources::getResourceEntryName)
        assertEquals(nameOf(icon), nameOf(differences.minBy { it.value }.key))
        assertTrue(
            "${nameOf(icon)} in another color or size",
            differences.getValue(icon) < differences.getValue(null) / 10,
        )
    }

    private fun pixelsOf(@DrawableRes icon: Int?, color: Color, ground: Int, size: Int): IntArray {
        val square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        square.eraseColor(ground)
        if (icon != null) {
            val drawable = checkNotNull(context.getDrawable(icon)).mutate()
            drawable.setTint(color.toArgb())
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(square))
        }
        return IntArray(size * size).also { square.getPixels(it, 0, size, 0, 0, size, size) }
    }

    private fun difference(expected: IntArray, left: Int, top: Int, size: Int): Int {
        val actual = IntArray(size * size).also { bitmap.getPixels(it, 0, size, left, top, size, size) }
        return expected.indices.sumOf { i -> channels.sumOf { abs(channel(expected[i], it) - channel(actual[i], it)) } }
    }

    private fun Dp.toPixels() = (value * density).roundToInt()

    private companion object {
        val channels = listOf(0, 8, 16)

        val icons = listOf(
            R.drawable.ic_ac_unit_rounded,
            R.drawable.ic_cloud_off_rounded,
            R.drawable.ic_expand_more_rounded,
            R.drawable.ic_more_time_rounded,
            R.drawable.ic_nights_stay_rounded,
            R.drawable.ic_open_in_new,
            R.drawable.ic_umbrella_rounded,
            R.drawable.ic_update_rounded,
            R.drawable.ic_wb_sunny_rounded,
            R.drawable.ic_wb_twilight_rounded,
        )

        fun channel(color: Int, shift: Int) = color shr shift and 0xff

        fun isClose(one: Int, other: Int) = channels.all { abs(channel(one, it) - channel(other, it)) <= 2 }
    }
}

/** How far a corner with this radius is from the corner of the square around it, along both sides. */
fun Dp.beforeRoundCorner(): Dp = this * (1 - sqrt(0.5f))
