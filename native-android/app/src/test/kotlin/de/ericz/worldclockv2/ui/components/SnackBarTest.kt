package de.ericz.worldclockv2.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.map.objects
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SnackBarTest {
    private val reference = designReference("calmer_design")
    private lateinit var bars: SnackBars
    private var page = 0
    private var card = 0

    /** A page that keeps [inset] pixels clear at the bottom. The clock only moves when it is told to. */
    private fun UiTest.showPage(inset: Int = 0) {
        setContent {
            WorldClockTheme(teal) {
                val colors = MaterialTheme.colorScheme
                page = colors.primaryContainer.toArgb()
                card = colors.inverseSurface.toArgb()
                CompositionLocalProvider(LocalPageInsets provides WindowInsets(bottom = inset)) {
                    bars = rememberSnackBars()
                    Box(Modifier.testTag("page").fillMaxSize().background(colors.primaryContainer)) {
                        SnackBarHost(bars, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        mainClock.autoAdvance = false
    }

    private fun UiTest.show(text: String, label: String? = null, onAction: () -> Unit = {}) {
        runOnUiThread { bars.show(text, label, onAction) }
    }

    /** Some frames more, as an animation begins with the one after it was started. */
    private fun UiTest.pass(millis: Long) = mainClock.advanceTimeBy(millis + 3 * 16)

    private fun UiTest.picture(name: String): Bitmap = screenshot(name, onNodeWithTag("page"))

    @Test
    fun `texts and buttons are where they are in the Flutter app`() {
        val cases = reference.getValue("messages").objects
        for ((device, messages) in cases.groupBy { it.text("screen") to it.number("scale") }) {
            val (screen, scale) = device
            layoutTest(Screen.valueOf(screen), fontScale = scale) {
                showPage()
                val differences = LayoutDifferences(this)
                for (message in messages) {
                    val text = message.text("text")
                    val label = message.text("label").ifEmpty { null }
                    show(text, label)
                    pass(250)
                    val case = "$text on $screen x$scale"
                    val shown = onNodeWithText(text, useUnmergedTree = true)
                    differences.check(case, shown, message.getValue("textBounds"), lines = 4)
                    if (label != null) {
                        val button = onNode(hasText(label) and hasClickAction())
                        differences.check("$label, $case", button, message.getValue("button"))
                        val name = onNodeWithText(label, useUnmergedTree = true)
                        differences.check("the name of $label, $case", name, message.getValue("labelBounds"))
                    }
                    runOnUiThread { bars.hideCurrent() }
                    pass(250)
                }
                differences.assertNone()
            }
        }
    }

    @Test
    fun `the card floats above the inset of the page`() = uiTest {
        showPage(inset = 263)
        show("Tokyo · 21:00", "Add")
        pass(250)
        val picture = picture("message")
        val pixels = density.density
        val bottom = picture.height - 263
        val middle = bottom - (10 + 24) * pixels
        fun colorAt(x: Float, y: Float) = picture.getPixel(x.toInt(), y.toInt())
        assertEquals("inside", card, colorAt(17 * pixels, middle))
        assertEquals("inside", card, colorAt(picture.width - 17 * pixels, middle))
        assertEquals("its upper edge", card, colorAt(100 * pixels, bottom - 57 * pixels))
        assertEquals("its lower edge", card, colorAt(100 * pixels, bottom - 11 * pixels))
        assertEquals("nothing below the margin", page, colorAt(100 * pixels, bottom + 1f))
        assertEquals("nothing at the edge of the screen", page, colorAt(1f, middle))
        assertTrue("a shadow around it", colorAt(100 * pixels, bottom - 8 * pixels) != page)
    }

    @Test
    fun `it comes and goes as fast as in the Flutter app`() {
        val frames = reference.getValue("messageFrames").jsonObject
        for ((way, values) in frames) {
            // An early one had come 140 of 250 milliseconds.
            val start = if (way == "early") 140 else 250
            for (frame in values.jsonArray) {
                val (time, opacity, height) = frame.jsonArray.map { it.number }
                val arrival = (if (way == "in") time else start - time) / 250
                assertEquals("$way after $time ms", opacity, snackBarOpacity(arrival), 0.02f)
                val share = if (way == "out") 1f else snackBarShare(arrival)
                assertEquals("$way after $time ms", height, share, 0.01f)
            }
        }
    }

    @Test
    fun `it appears from its lower edge up and does not slide`() = uiTest {
        showPage()
        show("Tokyo", "Add")
        pass(110)
        val half = picture("message_half")
        val place = onNodeWithText("Tokyo").getUnclippedBoundsInRoot()
        val pixels = density.density
        fun Bitmap.at(aboveBottom: Float) =
            getPixel((100 * pixels).toInt(), (height - aboveBottom * pixels).toInt())
        assertTrue("its lower part, still pale", half.at(15f) != page && half.at(15f) != card)
        assertEquals("not yet its upper one", page, half.at(56f))
        pass(250)
        assertEquals(place, onNodeWithText("Tokyo").getUnclippedBoundsInRoot())
        assertEquals(card, picture("message_whole").at(56f))
    }

    @Test
    fun `it fades where it is when it leaves`() = uiTest {
        showPage()
        show("Tokyo", "Add")
        pass(250)
        val whole = picture("message_whole")
        runOnUiThread { bars.hideCurrent() }
        mainClock.advanceTimeBy(80)
        val pixels = density.density
        fun Bitmap.top() = getPixel((100 * pixels).toInt(), (height - 57 * pixels).toInt())
        assertEquals("nothing happens for a while", whole.top(), picture("message_leaving").top())
        mainClock.advanceTimeBy(48)
        val leaving = picture("message_leaving")
        assertTrue("pale up to its upper edge", leaving.top() != page && leaving.top() != card)
        mainClock.advanceTimeBy(48)
        assertEquals(page, picture("message_leaving").top())
        pass(150)
        onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test
    fun `the button works once and the next message waits for the last one`() = uiTest {
        showPage()
        val used = mutableListOf<String>()
        show("Tokyo", "Add") {
            used += "Tokyo"
            bars.show("Tokyo added")
        }
        pass(250)
        onNodeWithText("Add").performClick()
        onNodeWithText("Add").performClick()
        onNodeWithText("Tokyo").assertIsDisplayed()
        onNodeWithText("Tokyo added").assertDoesNotExist()
        pass(550)
        assertEquals(listOf("Tokyo"), used)
        onNodeWithText("Tokyo").assertDoesNotExist()
        onNodeWithText("Tokyo added").assertIsDisplayed()
        pass(4300)
        onNodeWithText("Tokyo added").assertDoesNotExist()
    }

    @Test
    fun `swiping it down takes it away`() = uiTest {
        showPage()
        show("Tokyo", "Add")
        pass(250)
        onNodeWithText("Tokyo").performTouchInput {
            swipe(center, center + Offset(0f, 200f), durationMillis = 100)
        }
        pass(300)
        onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test
    fun `screen readers are told about it`() = uiTest {
        showPage()
        show("Tokyo", "Add")
        pass(250)
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)).assertExists()
    }

    // Flutter gives a button that takes more than half of the message a line of its own.
    @Test
    fun `no button of the app is too long to stay beside the text`() = uiTest(Screen.Narrow) {
        showPage()
        for (label in listOf(
            "Add", "Remove", "Hinzufügen", "Entfernen", "Añadir", "Quitar", "Ajouter", "Retirer", "Adicionar",
            "Remover",
        )) {
            show("Tokyo", label)
            pass(250)
            val name = onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("$label $name", name.right - name.left + 8.dp <= (320.dp - 30.dp) / 2)
            runOnUiThread { bars.hideCurrent() }
            pass(250)
        }
    }

    @Test
    fun `a message goes after four seconds`() = uiTest {
        showPage()
        show("Backup exported")
        pass(250)
        onNodeWithText("Backup exported").assertIsDisplayed()
        pass(3800)
        onNodeWithText("Backup exported").assertIsDisplayed()
        pass(500)
        onNodeWithText("Backup exported").assertDoesNotExist()
    }

    @Test
    fun `the next message waits until the one before it has left`() = uiTest {
        showPage()
        runOnUiThread {
            bars.show("first")
            bars.show("second")
        }
        pass(250)
        onNodeWithText("first").assertIsDisplayed()
        onNodeWithText("second").assertDoesNotExist()

        runOnUiThread { bars.hideCurrent() }
        mainClock.advanceTimeBy(150)
        onNodeWithText("first").assertIsDisplayed()
        pass(250)
        onNodeWithText("first").assertDoesNotExist()
        onNodeWithText("second").assertIsDisplayed()
    }

    @Test
    fun `one with a button goes after four seconds as well`() = uiTest {
        showPage()
        show("Tokyo", "Add")
        pass(4050)
        onNodeWithText("Tokyo").assertIsDisplayed()
        pass(500)
        onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test
    fun `one with a button goes once that is used`() = uiTest {
        showPage()
        val used = mutableListOf<String>()
        show("Tokyo", "Add") { used += "Tokyo" }
        pass(250)
        onNodeWithText("Tokyo").assertIsDisplayed()

        onNodeWithText("Add").performClick()
        onNodeWithText("Add").performClick()
        pass(250)
        assertEquals("a second tap does nothing", listOf("Tokyo"), used)
        onNodeWithText("Tokyo").assertDoesNotExist()
    }

    @Test
    fun `a message that the button shows survives it`() = uiTest {
        showPage()
        runOnUiThread {
            bars.show("Tokyo", "Add") {
                bars.hideCurrent()
                bars.show("Tokyo added")
            }
        }
        pass(250)
        onNodeWithText("Add").performClick()
        pass(550)
        onNodeWithText("Tokyo").assertDoesNotExist()
        onNodeWithText("Tokyo added").assertIsDisplayed()
        pass(3000)
        onNodeWithText("Tokyo added").assertIsDisplayed()
    }

    @Test
    fun `a message can be closed before and after it was shown`() = uiTest {
        showPage()
        lateinit var first: SnackBar
        lateinit var waiting: SnackBar
        runOnUiThread {
            first = bars.show("first", "Add")
            waiting = bars.show("waiting")
            bars.show("last", "Add")
        }
        pass(250)
        runOnUiThread {
            bars.close(waiting)
            bars.close(first)
        }
        pass(550)
        onNodeWithText("last").assertIsDisplayed()

        runOnUiThread {
            bars.close(first)
            bars.close(waiting)
        }
        pass(550)
        onNodeWithText("last").assertIsDisplayed()
    }
}
