package de.ericz.worldclockv2.ui.components

import android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
import android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.testing.readingOrder
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.pressBack
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppMenuTest {
    private val chosen = mutableListOf<String>()
    private val teal = Settings(useCustomColor = true, colorIndex = 8, customColor = seedColors[8])

    private fun item(label: String, icon: Int? = null) = MenuItem(label, icon) { chosen += label }

    private fun AndroidComposeUiTest<ComponentActivity>.showButton(vararg items: MenuItem) = setContent {
        WorldClockTheme(teal) {
            Box(Modifier.fillMaxSize()) {
                MenuButton(
                    R.drawable.ic_more_vert,
                    "Show menu",
                    items.toList(),
                    Modifier.offset(x = 363.43.dp, y = 52.95.dp),
                )
            }
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.menuTop() = onNode(isPopup()).getBoundsInRoot().top

    private fun assertNear(expected: Dp, actual: Dp) = assertEquals(expected.value, actual.value, 0.5f)

    @Test
    fun `a choice runs at once and closes the menu`() = uiTest {
        showButton(item("Edit"), item("Delete"))
        onAllNodesWithText("Edit").assertCountEquals(0)

        onNodeWithContentDescription("Show menu").performClick()
        waitForIdle()
        mainClock.autoAdvance = false
        onNode(hasText("Edit") and hasClickAction()).performClick()
        mainClock.advanceTimeByFrame()
        assertEquals("before the menu is gone", listOf("Edit"), chosen)

        onNode(hasText("Delete")).performClick()
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals("a closing menu ignores taps", listOf("Edit"), chosen)
        onAllNodesWithText("Edit").assertCountEquals(0)
    }

    /** A back gesture begins with a touch beside the menu, which must still be there when it ends. */
    @Test
    fun `only a finished tap beside the menu closes it, or back`() = uiTest {
        showButton(item("Edit"), item("Delete"))
        fun open() {
            onNodeWithContentDescription("Show menu").performClick()
            waitForIdle()
        }
        fun window() = onNode(isRoot() and hasAnyDescendant(isPopup()))
        open()
        window().performTouchInput { down(centerLeft) }
        waitForIdle()
        onNodeWithText("Edit").assertIsDisplayed()
        window().performTouchInput { cancel() }
        waitForIdle()
        onNodeWithText("Edit").assertIsDisplayed()
        window().performTouchInput { click(centerLeft) }
        waitForIdle()
        onAllNodesWithText("Edit").assertCountEquals(0)

        open()
        pressBack()
        waitForIdle()
        onAllNodesWithText("Edit").assertCountEquals(0)
        assertEquals(false, activity!!.isFinishing)
        assertEquals(emptyList<String>(), chosen)
    }

    /** Meanwhile taps on its window reach the page below, which tests that click entries do not notice. */
    @Test
    fun `a menu that is opened again while it fades out can be used`() = uiTest {
        showButton(item("Edit"), item("Delete"))
        onNodeWithContentDescription("Show menu").performClick()
        waitForIdle()
        val window = checkNotNull(ShadowDialog.getLatestDialog().window)
        val untouchable = FLAG_NOT_TOUCHABLE or FLAG_NOT_FOCUSABLE
        assertEquals(0, window.attributes.flags and untouchable)

        mainClock.autoAdvance = false
        onNode(hasText("Edit") and hasClickAction()).performClick()
        mainClock.advanceTimeBy(150)
        assertEquals("fading out", untouchable, window.attributes.flags and untouchable)
        onNodeWithContentDescription("Show menu").performClick()
        mainClock.autoAdvance = true
        waitForIdle()
        onNodeWithText("Edit").assertIsDisplayed()
        val reopened = checkNotNull(ShadowDialog.getLatestDialog().window)
        assertEquals("opened again", 0, reopened.attributes.flags and untouchable)
    }

    @Test
    fun `the way out comes after the entries in the order that Compose tells screen readers`() = uiTest {
        showButton(item("About"), item("Source Code"), item("Report a bug"))
        val order = readingOrder(
            window = { onNode(isRoot() and hasAnyDescendant(isPopup())) },
            opens = { onNodeWithContentDescription("Show menu").performClick() },
        )
        assertEquals(listOf("About", "Source Code", "Report a bug", "Dismiss"), order)
    }

    @Test
    fun `is as wide as in Flutter, in steps of 56 dp`() = uiTest {
        showButton(
            item("About", R.drawable.ic_info),
            item("Source code", R.drawable.ic_code),
            item("Report a bug", R.drawable.ic_bug_report),
        )
        onNodeWithContentDescription("Show menu").performClick()

        val entries = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) and hasText("Source code")
        val bounds = onNode(entries).getBoundsInRoot()
        assertNear(168.dp, bounds.width)
        assertNear(56.dp, bounds.height)
        assertNear(64.dp, bounds.top - menuTop())
        screenshot("sections/menu", onNode(isPopup()))
    }

    @Test
    fun `entries without an icon are lower`() = uiTest {
        showButton(item("Edit"), item("Delete"))
        onNodeWithContentDescription("Show menu").performClick()

        val bounds = onNode(hasText("Delete") and hasClickAction()).getBoundsInRoot()
        assertNear(112.dp, bounds.width)
        assertNear(48.dp, bounds.height)
        assertNear(56.dp, bounds.top - menuTop())
    }

    @Test
    fun `one of the entries below a title can be checked`() = uiTest {
        val sizes = listOf("Small" to true, "Large" to false).map { (label, isChecked) ->
            MenuItem(label, isChecked = isChecked) { chosen += label }
        }
        showButton(MenuItem("Size", isEnabled = false), *sizes.toTypedArray())
        onNodeWithContentDescription("Show menu").performClick()
        onNodeWithText("Size").assertIsNotEnabled().performClick()
        assertEquals(emptyList<String>(), chosen)
        val title = onNodeWithText("Size").getBoundsInRoot()
        assertNear(48.dp, title.height)
        onNodeWithText("Small").assertIsOn()
        val large = onNodeWithText("Large").assertIsOff()
        assertNear(56.dp, large.getBoundsInRoot().height)
        // Both have the same room for a mark in front.
        for (label in listOf("Small", "Large")) {
            val text = onNodeWithText(label, useUnmergedTree = true).getBoundsInRoot()
            assertNear(52.dp, text.left - title.left)
        }
        large.performClick()
        assertEquals(listOf("Large"), chosen)
    }

    /** The bounds are those of the Flutter app in pixels, on a phone, a narrow phone and a tablet. */
    @Test
    fun `opens over its button, 8 dp inside of the safe area`() {
        fun position(button: IntRect, screen: IntSize, space: IntRect, menu: IntSize) =
            menuPosition(button, screen, space, menu)

        assertEquals(
            IntOffset(618, 149),
            position(
                IntRect(954, 139, 1080, 265), IntSize(1080, 2400), IntRect(21, 149, 1059, 2316), IntSize(441, 483),
            ),
        )
        assertEquals(
            IntOffset(378, 111),
            position(IntRect(714, 101, 840, 227), IntSize(840, 1680), IntRect(21, 111, 819, 1596), IntSize(441, 483)),
        )
        assertEquals(
            IntOffset(1938, 84),
            position(IntRect(2274, 74, 2400, 200), IntSize(2400, 1080), IntRect(21, 84, 2379, 996), IntSize(441, 483)),
        )
        assertEquals(
            IntOffset(2208, 101),
            position(
                IntRect(2464, 93, 2560, 189), IntSize(2560, 1600), IntRect(16, 101, 2544, 1536), IntSize(336, 368),
            ),
        )
    }

    @Test
    fun `opens towards the middle and stays above the lower edge`() {
        val space = IntRect(20, 20, 980, 1980)
        fun position(button: IntRect) = menuPosition(button, IntSize(1000, 2000), space, IntSize(300, 400))

        assertEquals("from the left", IntOffset(100, 500), position(IntRect(100, 500, 200, 600)))
        assertEquals("from the right", IntOffset(500, 500), position(IntRect(700, 500, 800, 600)))
        assertEquals("in the middle", IntOffset(450, 500), position(IntRect(450, 500, 550, 600)))
        assertEquals("at the bottom", IntOffset(500, 1580), position(IntRect(700, 1900, 800, 2000)))
    }
}
