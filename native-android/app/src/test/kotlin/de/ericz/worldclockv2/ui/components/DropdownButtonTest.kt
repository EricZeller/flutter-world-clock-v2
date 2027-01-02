package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoundEffect
import androidx.compose.ui.platform.SoundEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.pressBack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DropdownButtonTest {
    private var selected by mutableStateOf("System")
    private val chosen = mutableListOf<String>()
    private var sounds = 0
    private var hasButtonFocus = false
    private lateinit var focusManager: FocusManager
    private lateinit var inputModeManager: InputModeManager
    private val sound = object : SoundEffect {
        override fun playClickSound() {
            sounds++
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.showTile(
        app: TestApp = TestApp(this),
        before: @Composable () -> Unit = {},
    ): TestApp {
        setAppContent(app) {
            focusManager = LocalFocusManager.current
            inputModeManager = LocalInputModeManager.current
            before()
            CompositionLocalProvider(LocalSoundEffect provides sound) {
                ListTile(
                    modifier = Modifier.padding(top = 300.dp),
                    title = { Text("Default theme") },
                    trailing = {
                        DropdownButton(
                            selected = selected,
                            items = listOf("System", "Light", "Dark"),
                            onSelected = { chosen += it; selected = it },
                            modifier = Modifier.onFocusChanged { hasButtonFocus = it.hasFocus },
                        ) { Text(it) }
                    },
                )
            }
        }
        return app
    }

    private fun AndroidComposeUiTest<ComponentActivity>.button(text: String) =
        onNode(hasText(text) and !hasAnyAncestor(isPopup()), useUnmergedTree = true)

    private fun AndroidComposeUiTest<ComponentActivity>.item(text: String): SemanticsNodeInteraction =
        onNode(hasText(text) and hasAnyAncestor(isPopup()))

    private fun AndroidComposeUiTest<ComponentActivity>.assertClosed() =
        onAllNodes(isRoot()).assertCountEquals(1)

    @Test
    fun `a choice is told and closes the menu`() = uiTest {
        showTile()
        onNodeWithText("Light").assertDoesNotExist()
        button("System").performClick()
        item("Light").assertExists()
        assertEquals("it opens without a sound", 0, sounds)

        item("Dark").performClick()
        assertClosed()
        assertEquals(1, sounds)
        assertEquals(listOf("Dark"), chosen)
        onNodeWithText("Default theme").assertTextEquals("Default theme", "Dark")
    }

    @Test
    fun `the menu can be seen in a list tile`() = uiTest {
        showTile()
        val page = screenshot("dropdown_closed")
        button("System").performClick()
        waitForIdle()
        // A window can be transparent although tests can use it.
        val menu = screenshot("dropdown_open", onNode(isDialog()))
        val selected = item("System").fetchSemanticsNode().boundsInRoot
        val x = selected.right.toInt() - 9
        val y = selected.center.y.toInt()
        assertNotEquals(page.getPixel(x, y), menu.getPixel(x, y))
    }

    @Test
    fun `the menu shows the selected item where the button has it`() = uiTest {
        selected = "Light"
        showTile()
        val before = button("Light").getBoundsInRoot()
        button("Light").performClick()
        val inMenu = onNode(hasText("Light") and hasAnyAncestor(isPopup()), useUnmergedTree = true)
        // The window of the menu begins where that of the app does.
        assertEquals(before, inMenu.getBoundsInRoot())
    }

    @Test
    fun `the button is as wide as its widest item`() = uiTest {
        showTile()
        val end = button("System").getBoundsInRoot().left
        selected = "Dark"
        assertEquals(end, button("Dark").getBoundsInRoot().left)
    }

    @Test
    fun `a tap beside the menu closes it without a choice`() = uiTest {
        showTile()
        button("System").performClick()
        // Between the first item and the edge of the menu.
        item("System").performTouchInput { click(Offset(centerX, -4f)) }
        item("System").assertExists()

        onNode(isRoot() and hasAnyDescendant(isPopup()))
            .performTouchInput { click(bottomLeft + Offset(1f, -1f)) }
        assertClosed()
        assertEquals(emptyList<String>(), chosen)
    }

    @Test
    fun `the beginning of a back gesture does not close the menu`() = uiTest {
        showTile()
        button("System").performClick()
        val window = onNode(isRoot() and hasAnyDescendant(isPopup()))
        // Android takes the touch over once it is a gesture.
        window.performTouchInput {
            down(centerLeft)
            cancel()
        }
        waitForIdle()
        item("System").assertExists()
        pressBack()
        assertClosed()
        assertEquals(emptyList<String>(), chosen)
    }

    /** For the windows that open afterwards. */
    private fun setInTouchMode(isInTouchMode: Boolean) =
        InstrumentationRegistry.getInstrumentation().setInTouchMode(isInTouchMode)

    @Test
    fun `a keyboard starts at the selected item and returns to the button`() = uiTest {
        setInTouchMode(false)
        selected = "Light"
        // Android would give a focus that is lost to the first element.
        showTile { Box(Modifier.size(1.dp).focusable()) }
        val window = onNode(isRoot() and hasAnyDescendant(isPopup()))
        inputModeManager.requestInputMode(InputMode.Keyboard)
        repeat(3) { if (!hasButtonFocus) focusManager.moveFocus(FocusDirection.Next) }
        assertTrue(hasButtonFocus)

        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        item("Light").assertIsFocused()
        window.performKeyInput { pressKey(Key.Enter) }
        assertClosed()
        assertEquals("the same one again", listOf("Light"), chosen)
        assertTrue(hasButtonFocus)

        onRoot().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        window.performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.Enter)
        }
        assertClosed()
        assertEquals("the next one", listOf("Light", "Dark"), chosen)
        assertTrue(hasButtonFocus)
    }

    @Test
    fun `the selected item looks the same with a keyboard`() {
        val colors = listOf(true, false).map { isInTouchMode ->
            var color = Color.Unspecified
            uiTest {
                setInTouchMode(isInTouchMode)
                showTile()
                button("System").performClick()
                waitForIdle()
                val item = item("System").fetchSemanticsNode().boundsInRoot
                val window = onNode(isRoot() and hasAnyDescendant(isPopup()))
                val menu = screenshot("dropdown_touch_$isInTouchMode", window)
                color = Color(menu.getPixel(item.right.toInt() - 9, item.center.y.toInt()))
            }
            color
        }
        assertEquals("${colors[0]} and ${colors[1]}", colors[0].red, colors[1].red, 0.04f)
    }

    @Test
    fun `the menu takes the focus from a text field`() = uiTest {
        setAppContent(TestApp(this)) {
            Column {
                AppTextField(rememberTextFieldState())
                DropdownButton("Light", listOf("Light", "Dark"), onSelected = {}) { Text(it) }
            }
        }
        val field = onNode(hasSetTextAction())
        field.performClick()
        field.assertIsFocused()
        button("Light").performClick()
        item("Dark").assertExists()
        field.assertIsNotFocused()
    }

    @Test
    fun `screen readers read the tile as one and open the menu with it`() = uiTest {
        showTile()
        onNodeWithText("Default theme").assertTextEquals("Default theme", "System")
            .performSemanticsAction(SemanticsActions.OnClick)
        item("Dark").assertExists()

        // Everything beside the menu is a button that closes it.
        onNodeWithContentDescription("Dismiss").performSemanticsAction(SemanticsActions.OnClick)
        assertClosed()
        assertEquals(emptyList<String>(), chosen)
    }

    @Test
    fun `a tap on a home screen widget can close the menu`() = uiTest {
        val app = showTile()
        assertFalse(app.modals.isAnyOpen)
        button("System").performClick()
        waitForIdle()
        assertTrue(app.modals.isAnyOpen)
        runOnUiThread { app.modals.dismissAll() }
        assertClosed()
        assertFalse(app.modals.isAnyOpen)
    }

    /** The places of the menus on the reference screenshots of the Flutter app. */
    @Test
    fun `the menu is where Flutter has it`() = with(Density(2.625f)) {
        assertEquals(DropdownMenuPlace(307, 420, 0), dropdownMenuPlace(328, 126, 2400, 3, 0))
        // Scrolled to the end, on a small phone and with large texts.
        assertEquals(DropdownMenuPlace(126, 2148, 288), dropdownMenuPlace(621, 126, 2400, 19, 8))
        assertEquals(DropdownMenuPlace(126, 1428, 511), dropdownMenuPlace(644, 126, 1680, 19, 8))
        assertEquals(DropdownMenuPlace(126, 2148, 263), dropdownMenuPlace(892, 126, 2400, 19, 8))
        // On a small phone with large texts, where the row of the button reaches up behind the app bar.
        assertEquals(DropdownMenuPlace(126, 1428, 921), dropdownMenuPlace(234, 126, 1680, 19, 8))
        // Beside the rail.
        assertEquals(DropdownMenuPlace(126, 2110, 326), dropdownMenuPlace(609, 126, 2362, 19, 8))
    }

    @Test
    fun `a button at the edge of the window takes the menu along`() = with(Density(1f)) {
        assertEquals(DropdownMenuPlace(10, 160, 0), dropdownMenuPlace(10, 48, 800, 3, 2))
        assertEquals(DropdownMenuPlace(640, 160, 0), dropdownMenuPlace(760, 48, 800, 3, 0))
    }
}
