package de.ericz.worldclockv2.ui.components

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runAndroidComposeUiTest
import androidx.compose.ui.test.then
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.red
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.map.objects
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.shell.appTabs
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.ui.theme.mix
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LensTabBarTest {
    private val reference = designReference("calmer_design")
    private var selected by mutableIntStateOf(0)
    private var names by mutableStateOf(listOf("Clocks", "Map", "Cities", "Settings"))
    private var device by mutableStateOf(DeviceConfigurationOverride { it() })
    private var isShown by mutableStateOf(true)
    private var isRefused = false
    private val chosen = mutableListOf<Int>()
    private var tapsBehind = 0
    private lateinit var lens: Lens
    private lateinit var view: View
    private lateinit var colors: ColorScheme

    private fun UiTest.show(edges: WindowInsetsCompat = phoneEdges) {
        lens = Lens(selected, 3)
        setContent {
            // The insets reset what is around them.
            key(device) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges) then device) {
                    view = LocalView.current
                    val pixels = LocalDensity.current.density
                    CompositionLocalProvider(
                        // Android's touch slop, which is 16 pixels in Robolectric.
                        LocalViewConfiguration provides
                            object : ViewConfiguration by LocalViewConfiguration.current {
                                override val touchSlop = 8 * pixels
                            },
                    ) { WorldClockTheme(teal) { Page() } }
                }
            }
        }
    }

    @Composable
    private fun Page() {
        colors = MaterialTheme.colorScheme
        Box(Modifier.testTag("page").fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Spacer(
                Modifier
                    .fillMaxSize()
                    .background(colors.primaryContainer)
                    .pointerInput(Unit) { detectTapGestures { tapsBehind++ } },
            )
            if (isShown) {
                LensTabBar(
                    selectedIndex = selected,
                    onSelected = {
                        chosen += it
                        if (!isRefused) selected = it
                    },
                    items = appTabs().zip(names) { tab, name -> tab.copy(label = name) },
                    lens = lens,
                )
            }
        }
    }

    private fun UiTest.tab(index: Int) = onNodeWithText(names[index]).fetchSemanticsNode().boundsInRoot

    private fun UiTest.touch(gesture: TouchInjectionScope.() -> Unit) =
        onNodeWithTag("page").performTouchInput(gesture)

    private fun UiTest.picture(name: String) = screenshot(name, onNodeWithTag("page"))

    private fun wasFelt() = shadowOf(view).lastHapticFeedbackPerformed() == HapticFeedbackConstants.CLOCK_TICK

    @Test
    fun `tabs and names are where they are in the Flutter app`() {
        val cases = reference.getValue("tabs").objects.filter { it.text("screen") != "Wide" }
        for ((shape, layouts) in cases.groupBy { it.text("screen") to it.number("scale") }) {
            val (screen, scale) = shape
            selected = 1
            layoutTest(Screen.valueOf(screen), fontScale = scale) {
                show(screenEdges())
                val differences = mutableListOf<String>()
                for (case in layouts) {
                    names = case.getValue("labels").texts
                    waitForIdle()
                    val tabs = case.getValue("tabs").jsonArray
                    val texts = case.getValue("texts").jsonArray
                    names.forEachIndexed { index, name ->
                        val (tab, text) = onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes()
                        for ((node, bounds) in listOf(tab to tabs[index], text to texts[index])) {
                            val (left, top, right, bottom) = bounds.jsonArray.map { it.number * density.density }
                            val difference = node.differenceTo(Rect(left, top, right, bottom)) ?: continue
                            differences += "$name on $screen x$scale: $difference"
                        }
                    }
                }
                assertEquals("", differences.joinToString("\n"))
            }
        }
    }

    @Test
    fun `it is at most 440 dp wide and in the middle`() = uiTest(Screen.Tablet) {
        val wide = reference.getValue("tabs").objects.first { it.text("screen") == "Wide" }
        device = DeviceConfigurationOverride.ForcedSize(DpSize(wide.number("width").dp, 800.dp))
        show(screenEdges())
        wide.getValue("tabs").jsonArray.forEachIndexed { index, bounds ->
            val (left, _, right) = bounds.jsonArray.map { it.number * density.density }
            assertEquals(left, tab(index).left, 2f)
            assertEquals(right, tab(index).right, 2f)
        }
    }

    @Test
    fun `the lens moves as in the Flutter app`() {
        val plays = reference.getValue("lens").jsonObject
        assertEquals(21, plays.size)
        val differences = plays.flatMap { (name, play) -> differences(name, play.jsonObject) }
        assertEquals("", differences.joinToString("\n"))
    }

    /** Plays what a finger does, one step and one frame after another, and compares where the lens is then. */
    private fun differences(name: String, play: JsonObject): List<String> {
        selected = play.getValue("selected").jsonPrimitive.int
        isRefused = play.getValue("isRefused").jsonPrimitive.boolean
        chosen.clear()
        val steps = play.getValue("steps").texts
        val expected = play.getValue("frames").jsonArray.map { frame -> frame.jsonArray.map { it.number } }
        val felt = mutableListOf<Int>()
        val selections = mutableListOf<List<Int>>()
        val found = mutableListOf<String>()
        uiTest {
            show(screenEdges())
            waitForIdle()
            mainClock.autoAdvance = false
            val first = tab(0)
            val width = tab(3).right - first.left
            fun at(x: Float, y: Float) =
                Offset(first.left + x * width / 4, first.center.y + y * density.density)
            steps.forEachIndexed { step, text ->
                val what = text.substringBefore(' ')
                val (x, y) = text.split(' ').drop(1).map { it.toFloat() } + listOf(0f, 0f)
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                when (what) {
                    "down" -> touch { down(at(x, y)) }
                    "move" -> touch { moveTo(at(x, y), delayMillis = 0) }
                    "up" -> touch { up() }
                    "cancel" -> touch { cancel(delayMillis = 0) }
                    "tap" -> touch { down(at(x + 0.5f, 0f)); up() }
                    "select" -> runOnUiThread { selected = x.toInt() }
                }
                waitForIdle()
                if (wasFelt()) felt += step
                if (chosen.size > selections.size) selections += listOf(step, chosen.last())
                mainClock.advanceTimeByFrame()

                // What a changed selection starts begins one frame later than in Flutter.
                val isFollowing = what == "move"
                val frames = expected.subList(maxOf(step - 1, 0), step + 1)
                val allowed = if (isFollowing) frames.takeLast(1) else frames
                val position = allowed.minOf { abs(it[0] - lens.position) }
                val lift = frames.minOf { abs(it[1] - lens.lift) }
                // The last one starts anew on its way, a frame later and so from another place.
                if (name != "taps" && (position > 0.01f || lift > 0.02f)) {
                    found += "$name, step $step ($text): ${lens.position} and ${lens.lift} instead of $allowed"
                }
                play["colors"]?.takeIf { isFollowing }?.let { colorsOfPlay ->
                    val icons = colorsOfPlay.jsonArray[step].texts
                    val actual = icons.indices.map {
                        mix(colors.onSurfaceVariant, colors.onSecondaryContainer, lens.coverOf(it)).toArgb()
                    }
                    if (icons.zip(actual).any { (a, b) -> isOtherColor(a.toLong(16).toInt(), b) }) {
                        found += "$name, step $step: $icons instead of ${actual.map { it.toHexString() }}"
                    }
                }
            }
            mainClock.advanceTimeBy(1000)
            assertEquals("$name ends on the selected tab", selected.toFloat(), lens.position, 0.001f)
            assertEquals("$name ends on the bar", 0f, lens.lift, 0f)
            onNodeWithText(names[selected]).assertIsSelected()
        }
        val expectedFelt = play.getValue("felt").ints
        if (felt != expectedFelt) found += "$name: felt at $felt instead of $expectedFelt"
        val expectedChoice = play.getValue("chosen").jsonArray.map { it.ints }
        if (selections != expectedChoice) found += "$name: chose $selections instead of $expectedChoice"
        return found
    }

    private val JsonElement.ints get() = jsonArray.map { it.jsonPrimitive.int }

    private fun isOtherColor(a: Int, b: Int) =
        listOf(0, 8, 16, 24).any { abs((a shr it and 255) - (b shr it and 255)) > 1 }

    @Test
    fun `an icon is the selected one while the lens covers half of its tab`() = uiTest {
        show()
        mainClock.autoAdvance = false
        val center = tab(0).center
        val step = tab(0).width / 10
        touch { down(center); moveTo(center + Offset(step, 0f), 0) }
        for (tenths in 1..10) {
            touch { moveTo(center + Offset(step * (1 + tenths), 0f), 0) }
            mainClock.advanceTimeByFrame()
            assertEquals(tenths / 10f, lens.position, 0.001f)
            assertEquals(1 - tenths / 10f, lens.coverOf(0), 0.001f)
            assertEquals(tenths / 10f, lens.coverOf(1), 0.001f)
            assertEquals(0f, lens.coverOf(2), 0f)
            for (index in 0..1) assertFace(index, lens.coverOf(index))
        }
        touch { up() }
    }

    /** Checks the weight of the name and, in a picture, the icon of one of the first two tabs, which are round. */
    private fun UiTest.assertFace(index: Int, cover: Float) {
        val name = onAllNodesWithText(names[index], useUnmergedTree = true).fetchSemanticsNodes().last()
        val isSelected = cover >= 0.5f
        val weight = if (isSelected) FontWeight.Bold else FontWeight.Medium
        assertEquals("${names[index]} at $cover", weight, name.textLayout().layoutInput.style.fontWeight)

        // On the ring of the icon, and within it, where only the selected one is filled.
        val icon = tab(index).topCenter + Offset(0f, 17 * density.density)
        val (ring, inside) = onNodeWithTag("page").colorsAt(
            listOf(8.4f, 5f).map { icon - Offset(it * density.density, 0f) },
        )
        val color = mix(colors.onSurfaceVariant, colors.onSecondaryContainer, cover).toArgb().toHexString()
        assertTrue("${names[index]} at $cover: $ring instead of $color", colorDifference(ring, color) <= 2)
        assertEquals("${names[index]} at $cover: $inside", isSelected, colorDifference(inside, color) <= 2)
    }

    @Test
    fun `a drag is no tap and a tap no drag`() = uiTest {
        show()
        touch {
            down(tab(0).center)
            repeat(20) { moveBy(Offset(tab(0).width / 10, 0f)) }
            advanceEventTime(100)
            // Back to where it began, where a tap would select the first tab.
            repeat(20) { moveBy(Offset(-tab(0).width / 10, 0f)) }
            advanceEventTime(100)
            up()
        }
        waitForIdle()
        assertEquals(emptyList<Int>(), chosen)

        onNodeWithText("Cities").performTouchInput { click() }
        waitForIdle()
        assertEquals(listOf(2), chosen)
        assertEquals("only the drag has let it go", 1, lens.releases)
        assertEquals(2f, lens.position, 0f)
        assertEquals("the page behind notices nothing", 0, tapsBehind)
    }

    /** It takes a few frames to notice, but not the 220 ms of the way down. */
    @Test
    fun `without animations the lens is down at once when it is let go`() {
        val still = object : MotionDurationScale {
            override val scaleFactor = 0f
        }
        runAndroidComposeUiTest<ComponentActivity>(effectContext = still) {
            show()
            mainClock.autoAdvance = false
            touch { down(tab(0).center); moveTo(tab(1).center) }
            waitForIdle()
            repeat(4) { mainClock.advanceTimeByFrame() }
            assertEquals(1f, lens.lift, 0f)
            touch { up() }
            waitForIdle()
            repeat(4) { mainClock.advanceTimeByFrame() }
            assertEquals(0f, lens.lift, 0f)
            assertEquals(listOf(1), chosen)
            assertEquals(1f, lens.position, 0f)
        }
    }

    @Test
    fun `a bar that goes away during a drag selects nothing`() = uiTest {
        show()
        touch { down(tab(0).center); moveBy(Offset(2 * tab(0).width, 0f)) }
        waitForIdle()
        assertTrue(lens.isHeld)
        assertEquals(2, lens.nearestIndex)

        isShown = false
        waitForIdle()
        assertEquals(emptyList<Int>(), chosen)
        assertFalse(lens.isHeld)
        touch { up() }

        isShown = true
        waitForIdle()
        assertEquals("back at the selected tab", 0f, lens.position, 0f)
    }

    @Test
    fun `only touches beside the bar reach the page`() = uiTest {
        show()
        val tab = tab(0)
        fun tap(x: Float, y: Float) = touch { click(Offset(x, y)) }
        tap(tab.left - 8, tab.center.y)
        tap(tab.center.x, tab.bottom + 8)
        assertEquals("between the tab and the edge of the bar", 0, tapsBehind)
        tap(20f, tab.center.y)
        tap(tab.center.x, tab.bottom + 32)
        assertEquals(2, tapsBehind)
        assertEquals(emptyList<Int>(), chosen)
        tap(tab(1).left + 2, tab(1).top + 2)
        assertEquals("a tab can be tapped at its corner", listOf(1), chosen)
    }

    @Test
    fun `keeps clear of the system bar and of cutouts`() = uiTest {
        show(screenEdges(navigationBar = 126, cutout = 100))
        assertEquals(100 + 26 * density.density, tab(0).left, 1f)
        assertEquals(view.height - 126 - 18 * density.density, tab(0).bottom, 1f)
    }

    @Test
    fun `screen readers hear each tab once and whether it is selected`() = uiTest {
        selected = 1
        show()
        onAllNodes(isSelectable()).assertCountEquals(4)
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(4)
        for (name in names) {
            onNodeWithText(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
        onNodeWithText("Clocks").assertIsNotSelected()
        onNodeWithText("Map").assertIsSelected()
        val cities = view.nodeInfo(onNodeWithText("Cities"))
        assertEquals("the third of the tabs", 2, cities.collectionItemInfo.columnIndex)
        assertEquals("Cities", cities.text.toString())

        // While a finger is on its way the selection is still the old one.
        touch { down(tab(1).center); moveBy(Offset(tab(0).width, 0f)) }
        waitForIdle()
        assertEquals(2, lens.nearestIndex)
        onNodeWithText("Map").assertIsSelected()
        touch { up() }
    }

    @Test
    fun `looks like in the Flutter app`() = compareLook(isDark = false)

    @Test
    fun `looks like in the Flutter app in the dark`() = compareLook(isDark = true)

    /**
     * The colors, the size and the border of the lens at rest and lifted, worked out from the colors of the
     * theme and the numbers in the code of the Flutter app.
     */
    private fun compareLook(isDark: Boolean) = uiTest(isDark = isDark) {
        selected = 1
        show(screenEdges())
        val mode = if (isDark) "dark" else "light"
        val differences = mutableListOf<String>()
        fun compare(part: String, picture: Bitmap, place: Offset, expected: Color, tolerance: Int = 2) {
            val actual = picture.getPixel(place.x.toInt(), place.y.toInt()).toHexString()
            val isRight = colorDifference(actual, expected.toArgb().toHexString()) <= tolerance
            if (!isRight) differences += "$part: $actual instead of ${expected.toArgb().toHexString()}"
        }
        fun widthOfName() =
            onAllNodesWithText(names[1], useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot.width

        val atRest = picture("lens_$mode")
        val rest = tab(1)
        val nameAtRest = widthOfName()
        mainClock.autoAdvance = false
        touch { down(rest.center) }
        // Until the sides of the lens are between the icons of the tabs.
        val step = Offset(3 * density.density, 0f)
        repeat(12) {
            touch { moveBy(step, 0) }
            mainClock.advanceTimeByFrame()
        }
        mainClock.advanceTimeBy(400)
        val lifted = picture("lens_${mode}_lifted")
        val center = rest.center + Offset((lens.position - 1) * rest.width, 0f)
        val growthOfName = widthOfName() / nameAtRest - 1
        val coverOfName = lens.coverOf(1)
        touch { up() }

        val surface = colors.surfaceContainerHigh
        val color = colors.secondaryContainer
        val rim = if (isDark) Color.White else colors.onSecondaryContainer
        compare("the bar", atRest, tab(0).centerLeft + Offset(20f, 0f), surface)
        compare("at rest", atRest, rest.centerLeft + Offset(20f, 0f), color)
        // The second row of pixels, as the first one may be shared with what is around.
        val row = Offset(0f, 1f)
        compare("border at rest", atRest, rest.topCenter + row, rim.copy(alpha = 0.06f).compositeOver(color))

        // The shadow is also below the lens itself, less so at its edges.
        val shaded = Color.Black.copy(alpha = 0.14f).compositeOver(surface)
        val glass = color.copy(alpha = 1 - 0.12f).compositeOver(shaded)
        compare("lifted", lifted, Offset(tab(2).left, center.y), glass)
        val border = rim.copy(alpha = 0.06f + 0.16f).compositeOver(glass)
        val top = center - Offset(0f, 1.08f * rest.height / 2)
        compare("border at the top", lifted, top + row, border, tolerance = 4)
        val left = center - Offset(1.05f * rest.width / 2, 0f)
        compare("border at the left", lifted, left + Offset(1f, 0f), border, tolerance = 4)
        assertEquals("", differences.joinToString("\n"))
        assertEquals("the name grows", 0.08f * coverOfName, growthOfName, 0.005f)

        // Between the lens and the edge of the bar.
        val below = Offset(center.x, rest.bottom + 3.5f * density.density)
        compare("no shadow at rest", atRest, below, surface, tolerance = 0)
        assertEquals("", differences.joinToString("\n"))
        val shadow = lifted.getPixel(below.x.toInt(), below.y.toInt()).toHexString()
        assertTrue("a shadow once lifted: $shadow", colorDifference(shadow, surface.toArgb().toHexString()) > 2)
    }

    /** The numbers are from a picture of the Flutter app, in pixels from the first tab. */
    @Test
    fun `shapes, border and shadow are those of the Flutter app`() = uiTest {
        show()
        val picture = picture("lens_shapes")
        val tab = tab(0)
        val (top, bottom) = listOf(tab.top.toInt(), tab.bottom.toInt())
        fun firstX(y: Int, isPart: (String) -> Boolean) =
            (0 until picture.width).first { isPart(picture.getPixel(it, y).toHexString()) }.toFloat()

        // The page is green, the bar and its border are nearly grey.
        fun isGrey(color: String): Boolean {
            val channels = color.drop(2).chunked(2).map { it.hexToInt() }
            return channels.max() - channels.min() < 16
        }
        for ((row, x) in listOf(-12 to 111, -6 to 97, 0 to 87, 20 to 68, 40 to 57, 68 to 52)) {
            assertEquals("the round end of the bar, row $row", x.toFloat(), firstX(top + row, ::isGrey), 2f)
        }
        val surface = "ffe3eae7"
        for ((row, x) in listOf(4 to 113, 8 to 104, 16 to 92, 28 to 81, 44 to 73, 63 to 69)) {
            // Within the border of the bar.
            val inside = firstX(top + row) { colorDifference(it, surface) <= 2 }.toInt()
            val start = (inside until picture.width)
                .first { colorDifference(picture.getPixel(it, top + row).toHexString(), surface) > 12 }
            assertEquals("the round corner of the lens, row $row", x.toFloat(), start.toFloat(), 3f)
        }
        val downwards = mapOf(
            8 to surface, 14 to "ffd1d9d7",
            17 to "ff95e5d7", 20 to "ff96e6d9", 23 to "ff98e8db", 26 to "ff99ebdd",
            29 to "ff9beddf", 32 to "ff9cefe1", 35 to "ff9df0e3", 38 to "ff9ef1e3",
        )
        for ((row, color) in downwards) {
            val actual = picture.getPixel(560, bottom + row).toHexString()
            assertTrue("bar, border and shadow, row $row: $actual", colorDifference(actual, color) <= 2)
        }
        val icon = (tab.left.toInt() until tab.right.toInt()).filter { picture.getPixel(it, top + 45).red < 0x90 }
        assertEquals("the left of the clock", 162f, icon.first().toFloat(), 2f)
        assertEquals("the right of the clock", 209f, icon.last().toFloat(), 2f)
    }

    @Test
    fun `a pressed tab is grey between its round ends, but not below the lens`() = uiTest {
        show()
        val pressed = designReference("navigation").getValue("pressed").jsonObject
        fun press(index: Int): List<String> {
            val besideTheText = tab(index).centerLeft + Offset(14 * density.density, 0f)
            val inside = List(8) { besideTheText + Offset(it % 4 * 4f, it / 4 * 4f) }
            val corner = tab(index).topLeft + Offset(5f, 5f)
            val colors = pressedColors(onNodeWithText(names[index]), onNodeWithTag("page"), inside + corner)
            return listOf(averageColor(colors.dropLast(1)), colors.last())
        }
        val (map, corner) = press(1)
        val surface = "ffe3eae7"
        val expected = pressed.getValue("bar").text
        // The wave is strongest for a few frames only, which the pictures can miss. InkWellTest looks at that.
        val visible = 5..colorDifference(surface, expected)
        assertTrue("$map instead of $expected", colorDifference(map, surface) in visible)
        assertEquals(surface, corner)
        assertEquals(pressed.getValue("selected in the bar").text, press(0).first())
    }
}
