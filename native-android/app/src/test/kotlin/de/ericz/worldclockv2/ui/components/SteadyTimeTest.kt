package de.ericz.worldclockv2.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.map.objects
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.ui.theme.bodyText
import kotlin.math.abs
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SteadyTimeTest {
    private var text by mutableStateOf("")
    private var fontSize by mutableStateOf(30f)

    /** Of the page in dp, without one the text is as wide as it needs. */
    private var width by mutableStateOf<Float?>(null)
    private var isSteady by mutableStateOf(true)

    private fun UiTest.show() = setContent { WorldClockTheme(teal) { Page() } }

    @Composable
    private fun Page() {
        val align = if (width == null) null else TextAlign.Center
        Box(Modifier.testTag("time").background(Color.White)) {
            val size = width?.let { Modifier.width(it.dp) } ?: Modifier
            if (isSteady) {
                SteadyTime(text, bodyText(fontSize), Color.Black, size, align)
            } else {
                Text(text, size, Color.Black, textAlign = align, style = bodyText(fontSize))
            }
        }
    }

    private fun UiTest.picture(shown: String, isSteady: Boolean = true): Bitmap {
        text = shown
        this@SteadyTimeTest.isSteady = isSteady
        waitForIdle()
        return screenshot("steady_time", onNodeWithTag("time"))
    }

    /** The columns of the pictures that are not the same in both. */
    private fun differentColumns(a: Bitmap, b: Bitmap): List<Int> {
        assertEquals("size", a.width to a.height, b.width to b.height)
        return (0 until a.width).filter { x ->
            (0 until a.height).any { y -> a.getPixel(x, y) != b.getPixel(x, y) }
        }
    }

    /** The middle of all that is written. */
    private fun Bitmap.center(): Offset {
        var ink = 0.0
        var x = 0.0
        var y = 0.0
        for (row in 0 until height) for (column in 0 until width) {
            val dark = 255.0 - (getPixel(column, row) and 255)
            ink += dark
            x += dark * column
            y += dark * row
        }
        return Offset((x / ink).toFloat(), (y / ink).toFloat())
    }

    @Test
    fun `the widest seconds are where they are without it`() = uiTest { compareWithPlainText() }

    /** On a wide screen, so that the lines have room for the time. */
    @Test
    fun `the widest seconds are where they are without it with large letters as well`() =
        uiTest(Screen.Tablet, fontScale = 2f) { compareWithPlainText(scale = 2) }

    private fun UiTest.compareWithPlainText(scale: Int = 1) {
        show()
        for ((time, narrow, size) in listOf(
            Triple("21:11:00", null, 80f),
            Triple("Local time: 09:34:00 PM", 379f, 30f),
            Triple("Local time: 09:34:00 PM", 288f, 30f),
            Triple("Local time: 21:34:00", 200f, 30f),
        )) {
            val space = narrow?.times(scale)
            width = space
            fontSize = size
            val steady = picture(time)
            val plain = picture(time, isSteady = false)
            // From Android 15 on a text begins with its first letter instead of half of the space between two.
            val difference = steady.center() - plain.center()
            assertEquals("$time in $space, across", 0f, difference.x, 0.35f)
            assertEquals("$time in $space, down", 0f, difference.y, 0.05f)
            val changed = differentColumns(steady, plain)
            assertTrue("$time in $space: $changed", changed.size <= widthOfTime(space) * scale)
        }
    }

    /** In pixels; alone nothing is different. */
    private fun UiTest.widthOfTime(space: Float?) = if (space == null) 0f else 132 * density.density

    @Test
    fun `nothing but the seconds changes`() = uiTest {
        width = 379f
        show()
        val before = picture("Local time: 09:34:09 PM")
        val changed = differentColumns(before, picture("Local time: 09:34:11 PM"))
        // The two digits of the seconds are 40 dp wide, and the PM behind them stays.
        assertTrue("$changed", changed.isNotEmpty() && changed.last() - changed.first() < 42 * density.density)

        val plain = picture("Local time: 09:34:09 PM", isSteady = false)
        val moved = differentColumns(plain, picture("Local time: 09:34:11 PM", isSteady = false))
        assertTrue("without it all of it moves", moved.last() - moved.first() > 200 * density.density)
    }

    @Test
    fun `it takes the same room in every second and that of the widest one`() = uiTest {
        fontSize = 80f
        show()
        fun size(shown: String, isSteady: Boolean): IntSize {
            text = shown
            this@SteadyTimeTest.isSteady = isSteady
            waitForIdle()
            return onNodeWithTag("time").fetchSemanticsNode().size
        }
        val reserved = size("21:11:00", isSteady = true)
        for (seconds in 0..59) {
            val time = "21:11:%02d".format(seconds)
            assertEquals(time, reserved, size(time, isSteady = true))
            assertTrue(time, size(time, isSteady = false).width <= reserved.width)
        }
        assertNotEquals("the minutes still count", reserved, size("20:00:11", isSteady = true))
    }

    @Test
    fun `a time without seconds is a plain text`() = uiTest {
        width = 379f
        show()
        val time = "Local time: 09:41 PM"
        assertEquals(emptyList<Int>(), differentColumns(picture(time), picture(time, isSteady = false)))
        onNodeWithText(time).assertExists()
    }

    @Test
    fun `screen readers hear the time once and not the reserved one`() = uiTest {
        width = 288f
        text = "Local time: 09:34:11 PM"
        show()
        onNodeWithText("Local time: 09:34:11 PM").assertExists()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .assertCountEquals(1)
        text = "Local time: 09:34:12 PM"
        waitForIdle()
        onNodeWithText("Local time: 09:34:12 PM").assertExists()
    }

    @Test
    fun `lines and the place of the time are those of the Flutter app`() {
        val cases = designReference("calmer_design").getValue("times").objects
        for ((scale, times) in cases.groupBy { it.number("scale") }) {
            layoutTest(fontScale = scale) {
                val layouts = mutableListOf<TextLayoutResult>()
                setContent {
                    WorldClockTheme(teal) {
                        val measurer = rememberTextMeasurer()
                        val pixels = LocalDensity.current.density
                        for (case in times) {
                            val space = case.number("width")
                            val style = bodyText(case.number("fontSize"))
                            val widest = Regex("(?<=:..:)..").replace(case.text("text"), "00")
                            layouts += if (space > 0) {
                                val constraints = Constraints.fixedWidth((space * pixels).toInt())
                                measurer.measure(
                                    text = widest,
                                    style = style.copy(textAlign = TextAlign.Center),
                                    constraints = constraints,
                                )
                            } else {
                                measurer.measure(widest, style)
                            }
                        }
                    }
                }
                waitForIdle()
                val wrong = times.zip(layouts).mapNotNull { (case, layout) ->
                    val start = Regex("..:..:..").find(layout.layoutInput.text)!!.range.first
                    val line = layout.getLineForOffset(start)
                    val actual = listOf(
                        layout.getHorizontalPosition(start, true),
                        layout.getLineTop(line),
                        layout.getLineBottom(line),
                        layout.size.height.toFloat(),
                    ).map { it / density.density }
                    val (left, top, _, bottom) = case.getValue("time").jsonArray.map { it.number }
                    val height = case.getValue("bounds").jsonArray[3].number
                    val difference = actual.zip(listOf(left, top, bottom, height)) { a, b -> abs(a - b) }.max()
                    "x$scale: $actual instead of $case".takeIf { difference > 1.5f }
                }
                assertEquals("", wrong.joinToString("\n"))
            }
        }
    }
}
