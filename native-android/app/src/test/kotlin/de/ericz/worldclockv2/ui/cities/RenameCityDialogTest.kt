package de.ericz.worldclockv2.ui.cities

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.screenshot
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
    private lateinit var colors: ColorScheme

    private fun PageTest.showDialog(city: City = tokyo): DialogResult<String> {
        val result = DialogResult<String>()
        setAppContent(TestApp(this)) {
            colors = MaterialTheme.colorScheme
            if (!result.isClosed) RenameCityDialog(city, result::close, onDismiss = { result.close() })
        }
        waitForIdle()
        return result
    }

    @Test
    fun `starts at the end of the current name`() = uiTest {
        val result = showDialog(tokyo.withLabel("Mama"))
        onNodeWithText("Custom name").assertExists()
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
    fun `takes at most 40 characters, without counting them`() = uiTest {
        val result = showDialog()
        type(DialogField.Name, "x".repeat(50))
        onAllNodesWithText("40", substring = true).assertCountEquals(0)
        onNodeWithText("OK").performClick()
        waitForIdle()
        assertEquals("x".repeat(40), result.value)
    }

    @Test
    fun `only the caret tells that a name from a backup is longer`() {
        val red = listOf("Mama", "Mama ".repeat(9)).map { name ->
            var pixels = 0
            uiTest {
                showDialog(tokyo.withLabel(name))
                focusDialog()
                onNodeWithText("Leave empty to show Tokyo.").assertExists()
                val picture = screenshot("dialogs/name_${name.length}", onNode(isDialog()))
                val all = IntArray(picture.width * picture.height)
                picture.getPixels(all, 0, picture.width, 0, 0, picture.width, picture.height)
                pixels = all.count { it == colors.error.toArgb() }
            }
            pixels
        }
        assertEquals(0, red[0])
        // 2 dp wide and as high as the text, not the line around the field.
        assertTrue("$red", red[1] in 200..500)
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
