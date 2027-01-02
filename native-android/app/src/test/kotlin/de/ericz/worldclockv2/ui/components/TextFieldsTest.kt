package de.ericz.worldclockv2.ui.components

import android.content.ClipboardManager
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.testing.isSilentStop
import de.ericz.worldclockv2.testing.layoutsOf
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowViewRootImpl

/** The positions are those in the reference screenshots of the Flutter app. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TextFieldsTest {
    private val teal = Settings(useCustomColor = true, colorIndex = 8, customColor = seedColors[8])
    private val state = TextFieldState()

    private fun AndroidComposeUiTest<ComponentActivity>.showField(
        width: Dp,
        field: @Composable (Modifier) -> Unit,
    ) = setContent {
        WorldClockTheme(teal) {
            Box(Modifier.background(MaterialTheme.colorScheme.surface).padding(top = 20.dp)) {
                field(Modifier.width(width).testTag("field"))
            }
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.input() = onNode(hasSetTextAction())

    /** Relative to the field. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertAt(
        node: SemanticsNodeInteraction,
        left: Dp? = null,
        top: Dp? = null,
        right: Dp? = null,
        bottom: Dp? = null,
    ) {
        val field = onNodeWithTag("field").getBoundsInRoot()
        val bounds = node.getBoundsInRoot()
        fun check(side: String, expected: Dp?, actual: Dp) {
            if (expected != null) assertEquals(side, expected.value, actual.value, 0.5f)
        }
        check("left", left, bounds.left - field.left)
        check("top", top, bounds.top - field.top)
        check("right", right, bounds.right - field.left)
        check("bottom", bottom, bounds.bottom - field.top)
    }

    private fun AndroidComposeUiTest<ComponentActivity>.part(text: String) =
        onNodeWithText(text, useUnmergedTree = true)

    /** Where a picture of the Flutter app has it, in pixels. */
    @Test
    fun `the number of results is at the end of the line and read after the field`() = uiTest {
        var results by mutableIntStateOf(11)
        setContent {
            WorldClockTheme(Settings()) { Box(Modifier.testTag("field")) { SearchField(state, results) } }
        }
        input().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        onAllNodesWithContentDescription("Search", substring = true).assertCountEquals(0)

        input().performTextInput("york")
        onNodeWithText("11 results").assert(hasSetTextAction().not())
        onAllNodes(isSilentStop).assertCountEquals(0)
        val picture = screenshot("dialogs/field_results", onNodeWithTag("field"))
        val dark = (picture.width / 2 until picture.width - 30).filter { x ->
            (60 until 120).any { y -> Color(picture.getPixel(x, y)).luminance() < 0.4f }
        }
        // The text ends 16 dp before the field does.
        assertEquals(849f, dark.first().toFloat(), 8f)
        assertEquals(1017f, dark.last().toFloat(), 8f)

        results = 1
        onNodeWithText("1 result").assertExists()
        results = 0
        onNodeWithText("0 results").assertExists()
    }

    @Test
    fun `no results are more than one in every language`() {
        val texts = mapOf("fr" to "0 résultats", "pt" to "0 resultados", "de" to "0 Treffer")
        state.setTextAndPlaceCursorAtEnd("nowhere")
        for ((language, text) in texts) uiTest(language = language) {
            setContent { WorldClockTheme(Settings()) { SearchField(state, results = 0) } }
            onNodeWithText(text).assertExists()
        }
    }

    /** Android would choose the form by the language of the device, not by that of the text. */
    @Test
    fun `one result is one on a device in a language without a singular`() = uiTest(language = "ja") {
        state.setTextAndPlaceCursorAtEnd("york")
        setContent { WorldClockTheme(Settings()) { SearchField(state, results = 1) } }
        onNodeWithText("1 result").assertExists()
    }

    @Test
    fun `the label moves from the place of the text onto the outline`() = uiTest {
        showField(395.4.dp) { modifier ->
            AppTextField(
                state,
                modifier,
                label = "Search city",
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                leadingIconName = "Search city or country",
            )
        }
        assertAt(input(), 0.dp, 0.dp, 395.4.dp, 56.dp)
        assertAt(part("Search city"), left = 52.dp, top = 20.dp, bottom = 36.dp)
        assertAt(onNodeWithContentDescription("Search city or country"), 0.dp, 4.dp, 48.dp, 52.dp)
        screenshot("dialogs/field_search")

        input().performClick()
        input().performTextInput("york")
        assertAt(part("Search city"), left = 16.dp, top = (-5).dp, bottom = 7.dp)
        screenshot("dialogs/field_search_typed")
        input().performImeAction()
        input().assertIsNotFocused()
        assertAt(part("Search city"), left = 16.dp, top = (-5.5).dp)
        assertEquals("york", state.text.toString())
    }

    @Test
    fun `the text below an outlined field has its width`() = uiTest {
        state.edit { append("Mama") }
        showField(232.dp) { modifier ->
            AppTextField(
                state,
                modifier,
                hint = "Honolulu",
                helper = "Leave empty to show Honolulu.",
                helperMaxLines = 3,
                maxLength = 40,
            )
        }
        input().performClick()
        assertAt(input(), 0.dp, 0.dp, 232.dp, 76.dp)
        assertAt(onNodeWithText("Leave empty to show Honolulu."), left = 16.dp, top = 60.dp, bottom = 76.dp)
        input().assert(SemanticsMatcher.expectValue(SemanticsProperties.HintText, "Honolulu"))
        input().assert(SemanticsMatcher.expectValue(SemanticsProperties.MaxTextLength, 40))
        screenshot("dialogs/field_name")
    }

    @Test
    fun `an underlined field has its label above the text`() = uiTest {
        showField(283.4.dp) { modifier ->
            Column(modifier) {
                AppTextField(
                    state,
                    border = FieldBorder.Underline,
                    label = "City name",
                    leadingIcon = { Icon(painterResource(R.drawable.ic_location_city_rounded), null) },
                )
            }
        }
        assertAt(input(), 0.dp, 0.dp, 283.4.dp, 56.dp)
        assertAt(part("City name"), left = 52.dp, top = 20.dp)
        input().assert(SemanticsMatcher.expectValue(SemanticsProperties.HintText, "City name"))

        input().performTextInput("Testdorf")
        waitForIdle()
        assertAt(part("City name"), left = 52.dp, top = 8.dp, bottom = 20.dp)
        screenshot("dialogs/field_city")
    }

    @Test
    fun `an error takes the place of the helper text`() = uiTest {
        var error by mutableStateOf<String?>(null)
        showField(283.4.dp) { modifier ->
            AppTextField(
                state,
                modifier,
                border = FieldBorder.Underline,
                label = "IANA time zone",
                helper = "Spain (mainland)",
                error = error,
                verticalPadding = 12.dp,
                trailingPadding = 4.dp,
                trailingIcon = {
                    IconButton(onClick = {}, Modifier.testTag("arrow")) {
                        Icon(painterResource(R.drawable.ic_arrow_drop_down), null)
                    }
                },
            )
        }
        assertAt(input(), 0.dp, 0.dp, 283.4.dp, 84.dp)
        // The button is 40 dp large, with 4 dp around it for fingers.
        assertAt(onNodeWithTag("arrow"), left = 235.4.dp, top = 12.dp, right = 275.4.dp, bottom = 52.dp)
        assertAt(onNodeWithText("Spain (mainland)"), left = 0.dp, top = 68.dp, bottom = 84.dp)

        error = "Not a time zone of this country"
        waitForIdle()
        onNodeWithText("Spain (mainland)").assertDoesNotExist()
        assertAt(onNodeWithText("Not a time zone of this country"), left = 0.dp, top = 68.dp, bottom = 84.dp)
        input().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Error, "Not a time zone of this country"),
        )
        screenshot("dialogs/field_error")
        error = null
        waitForIdle()
        onNodeWithText("Spain (mainland)").assertExists()
        onNodeWithText("Not a time zone of this country").assertDoesNotExist()
    }

    @Test
    fun `an icon is read on its own if it has a name, and else no stop for screen readers`() = uiTest {
        var name by mutableStateOf<String?>(null)
        showField(232.dp) { modifier ->
            val icon = @Composable { Icon(painterResource(R.drawable.ic_search), null) }
            AppTextField(state, modifier, label = "City", leadingIcon = icon, leadingIconName = name)
        }
        onAllNodes(isSilentStop).assertCountEquals(0)

        name = "Search"
        onNodeWithContentDescription("Search").assert(hasSetTextAction().not())
        onAllNodes(isSilentStop).assertCountEquals(0)
    }

    /** As in a dialog for which the keyboard leaves too little room. */
    @Test
    fun `the helper text keeps its lines where not all of them fit`() = uiTest {
        val helper = "Shown in place of the name in all lists and on the home screen"
        var room by mutableStateOf(Dp.Unspecified)
        showField(232.dp) { modifier ->
            Box(Modifier.heightIn(max = room)) { AppTextField(state, modifier, helper = helper, helperMaxLines = 3) }
        }
        fun lines() = layoutsOf(helper).single().lineCount
        assertEquals(2, lines())

        room = 24.dp
        waitForIdle()
        assertEquals(room.value, onNodeWithTag("field").getBoundsInRoot().height.value, 0.5f)
        assertEquals(2, lines())
    }

    @Test
    fun `takes no more characters than allowed`() = uiTest {
        showField(232.dp) { AppTextField(state, it, maxLength = 5) }
        input().performTextInput("Mama🏝️")
        assertEquals("an emoji is one character", "Mama🏝️", state.text.toString())

        input().performTextInput("x")
        assertEquals("a full field stays", "Mama🏝️", state.text.toString())
        input().performTextReplacement("")
        input().performTextReplacement("Honolulu")
        assertEquals("a longer text is cut off", "Honol", state.text.toString())
    }

    @Test
    fun `drops the line breaks of a pasted text, which would not be seen`() = uiTest {
        showField(232.dp) { AppTextField(state, it) }
        input().performTextInput("\nPort\n of Spain\n")
        assertEquals("Port of Spain", state.text.toString())
        input().performTextInput("!")
        assertEquals("Port of Spain!", state.text.toString())
    }

    @Test
    fun `line breaks do not count as characters`() = uiTest {
        showField(232.dp) { AppTextField(state, it, maxLength = 4) }
        input().performTextInput("\nMama\n")
        assertEquals("Mama", state.text.toString())
    }

    @Test
    fun `a text that is too long already stays until it is changed`() = uiTest {
        state.edit { append("Honolulu") }
        showField(232.dp) { AppTextField(state, it, helper = "Leave empty", maxLength = 5) }
        assertEquals("Honolulu", state.text.toString())
        onNodeWithText("Leave empty").assertExists()

        input().performTextInput("x")
        assertEquals("Honol", state.text.toString())
    }

    @Test
    fun `done on the keyboard leaves the field`() = uiTest {
        var done = 0
        showField(232.dp) { AppTextField(state, it, onDone = { done++ }) }
        input().performClick()
        input().assertIsFocused()

        input().performImeAction()
        input().assertIsNotFocused()
        assertEquals(1, done)
    }

    private fun AndroidComposeUiTest<ComponentActivity>.focusWindow(isFocused: Boolean) = runOnUiThread {
        val window = checkNotNull(activity).window.decorView
        Shadow.extract<ShadowViewRootImpl>(window.parent).callWindowFocusChanged(isFocused)
    }

    /** Flutter does not open it again either, although the field is still the one in use. */
    @Test
    @Config(sdk = [28])
    fun `the keyboard stays closed when the app is opened again, until the field is tapped`() = uiTest {
        showField(232.dp) { AppTextField(state, it) }
        val keyboard = checkNotNull(activity).getSystemService(InputMethodManager::class.java)
        fun isKeyboardShown(): Boolean {
            waitForIdle()
            return shadowOf(keyboard).isSoftInputVisible
        }
        /** Android opens the keyboard by itself for a window whose focus is on something that takes text. */
        fun takesText() = checkNotNull(activity).window.decorView.findFocus()?.onCheckIsTextEditor() == true
        focusWindow(true)
        input().performClick()
        assertEquals("tapped", true, isKeyboardShown())
        assertEquals("tapped", true, takesText())

        focusWindow(false)
        assertEquals("left", false, isKeyboardShown())
        assertEquals("left", false, takesText())
        focusWindow(true)
        assertEquals("opened again", false, isKeyboardShown())
        assertEquals("opened again", false, takesText())
        input().assertIsFocused()

        // Not the second tap of a double tap.
        mainClock.advanceTimeBy(1000)
        input().performClick()
        assertEquals("tapped again", true, isKeyboardShown())
        assertEquals("tapped again", true, takesText())
        input().performTextInput("a")
        assertEquals("a", state.text.toString())
        input().performImeAction()
        assertEquals("done", false, isKeyboardShown())

        // A dialog gives the focus to its field without a tap.
        input().requestFocus()
        assertEquals("focused", true, isKeyboardShown())
    }

    /** The menu has a window of its own, which takes the focus from the one of the field. */
    @Test
    @Config(sdk = [28])
    fun `the menu of a right click can cut the selected text`() = uiTest {
        state.edit { append("Honolulu") }
        showField(232.dp) { AppTextField(state, it) }
        focusWindow(true)
        fun MouseInjectionScope.word() = centerLeft + Offset(90f, 0f)
        input().performMouseInput { doubleClick(word()) }
        input().performMouseInput { rightClick(word()) }
        val cut = checkNotNull(activity).getString(android.R.string.cut)
        // Compose does not have the menu ready at once.
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(cut).fetchSemanticsNodes().isNotEmpty() }
        focusWindow(false)
        waitForIdle()

        onNodeWithText(cut).performClick()
        waitForIdle()
        assertEquals("", state.text.toString())
        val clipboard = checkNotNull(activity).getSystemService(ClipboardManager::class.java)
        assertEquals("Honolulu", clipboard.primaryClip?.getItemAt(0)?.text.toString())
    }

    @Test
    fun `a right click on the field is no tap`() = uiTest {
        var taps = 0
        showField(232.dp) { AppTextField(state, it, onTap = { taps++ }) }
        input().performMouseInput { rightClick(center) }
        waitForIdle()
        assertEquals(0, taps)

        mainClock.advanceTimeBy(1000)
        input().performMouseInput { click(center) }
        assertEquals(1, taps)
    }

    @Test
    fun `tells about taps on the field, but not on its icon`() = uiTest {
        var taps = 0
        showField(232.dp) { modifier ->
            AppTextField(
                state,
                modifier,
                helper = "Below",
                trailingIcon = { IconButton(onClick = {}, Modifier.testTag("icon")) {} },
                onTap = { taps++ },
            )
        }
        onNodeWithTag("icon").performClick()
        assertEquals(0, taps)
        input().assertIsNotFocused()

        input().performTouchInput { click(centerLeft) }
        assertEquals(1, taps)
        input().performTouchInput { click(centerLeft) }
        assertEquals("the second tap of a double tap", 1, taps)

        mainClock.advanceTimeBy(1000)
        input().performTouchInput { click(bottomLeft.copy(y = bottom - 2)) }
        assertEquals("the texts below belong to the field", 2, taps)

        mainClock.advanceTimeBy(1000)
        input().performTouchInput {
            down(centerLeft)
            advanceEventTime(1000)
            up()
        }
        assertEquals("a long press", 2, taps)
    }

    @Test
    fun `is as wide as its texts need where that is asked for`() = uiTest {
        state.edit { append("Mama") }
        setContent {
            WorldClockTheme(teal) {
                Box(Modifier.width(IntrinsicSize.Max).testTag("around")) {
                    val hint = "Petropavlovsk-Kamchatsky"
                    AppTextField(state, label = "A label that does not count", hint = hint)
                }
            }
        }
        val hint = part("Petropavlovsk-Kamchatsky")
        val width = onNodeWithTag("around").getBoundsInRoot().width
        input().performClick()
        input().performTextReplacement("")
        waitForIdle()
        assertEquals((hint.getBoundsInRoot().width + 32.dp).value, width.value, 1f)
        assertEquals(56f, onNodeWithTag("around").getBoundsInRoot().height.value, 0.5f)
    }
}
