package de.ericz.worldclockv2.ui.cities

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class RenameCityDialogTest {
    private fun PageTest.showDialog(city: City = tokyo): DialogResult<String> {
        val result = DialogResult<String>()
        setAppContent(TestApp(this)) {
            if (!result.isClosed) RenameCityDialog(city, result::close, onDismiss = { result.close() })
        }
        waitForIdle()
        return result
    }

    @Test
    fun `starts at the end of the current name`() = uiTest {
        val result = showDialog(tokyo.withLabel("Mama"))
        onNodeWithText("Your own name").assertExists()
        onNodeWithText("Leave empty to show Tokyo.").assertExists()
        field(DialogField.Name).assertIsFocused().assert(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(4)),
        )
        field(DialogField.Name).performTextInput("s")
        onNodeWithText("OK").performClick()
        waitForIdle()
        assertEquals("Mamas", result.value)
    }

    @Test
    fun `returns the name without spaces around it`() = uiTest {
        val result = showDialog()
        type(DialogField.Name, " Mama ")
        onNodeWithText("OK").performClick()
        waitForIdle()
        assertEquals("Mama", result.value)
    }

    @Test
    fun `returns an empty name to show the one of the city`() = uiTest {
        val result = showDialog(tokyo.withLabel("Mama"))
        type(DialogField.Name, "  ")
        onNodeWithText("OK").performClick()
        waitForIdle()
        assertEquals("", result.value)
    }

    @Test
    fun `done on the keyboard saves the name`() = uiTest {
        val result = showDialog()
        type(DialogField.Name, "Mama")
        field(DialogField.Name).performImeAction()
        waitForIdle()
        assertEquals("Mama", result.value)
    }

    @Test
    fun `enter on a hardware keyboard saves the name`() = uiTest {
        val result = showDialog()
        type(DialogField.Name, "Mama")
        press(KeyEvent.KEYCODE_ENTER)
        assertEquals("Mama", result.value)
    }

    @Test
    fun `cancel, back and a tap beside the dialog return nothing`() {
        val ways = listOf<PageTest.() -> Unit>(
            { onNodeWithText("Cancel").performClick() },
            { pressBack() },
            { tapBesideDialog() },
        )
        for (close in ways) uiTest {
            val result = showDialog(tokyo.withLabel("Mama"))
            type(DialogField.Name, "Papa")
            close()
            waitForIdle()
            assertTrue(result.isClosed)
            assertNull(result.value)
        }
    }

    @Test
    fun `takes at most 40 characters`() = uiTest {
        val result = showDialog()
        onNodeWithText("0/40").assertExists()
        type(DialogField.Name, "x".repeat(50))
        onNodeWithText("40/40").assertExists()
        onNodeWithContentDescription("No characters remaining").assertExists()
        onNodeWithText("OK").performClick()
        waitForIdle()
        assertEquals("x".repeat(40), result.value)
    }

    @Test
    fun `the keyboard starts with a capital letter and has a button for done`() = uiTest {
        showDialog()
        focusDialog()
        val editor = EditorInfo()
        val root = field(DialogField.Name).fetchSemanticsNode().root as ViewRootForTest
        runOnUiThread { checkNotNull(root.view.onCreateInputConnection(editor)) }
        assertTrue(editor.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0)
        assertEquals(EditorInfo.IME_ACTION_DONE, editor.imeOptions and EditorInfo.IME_MASK_ACTION)
    }

    @Test
    fun `an empty field shows the name of the city in the app's language`() = uiTest(language = "de") {
        showDialog(LogicData.city("Beijing"))
        onNodeWithText("Eigener Name").assertExists()
        field(DialogField.Name).assert(SemanticsMatcher.expectValue(SemanticsProperties.HintText, "Peking"))
        onNodeWithText("Leer lassen, um Peking anzuzeigen.").assertExists()
    }
}
