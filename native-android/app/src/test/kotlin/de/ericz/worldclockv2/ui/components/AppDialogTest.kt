package de.ericz.worldclockv2.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.view.WindowCompat
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.shell.LocalModals
import de.ericz.worldclockv2.ui.shell.Modals
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
class AppDialogTest {
    private val modals = Modals()
    private var dismissals = 0

    private fun AndroidComposeUiTest<ComponentActivity>.show(title: String, text: String) = setContent {
        WorldClockTheme(Settings()) {
            CompositionLocalProvider(LocalModals provides modals) {
                InfoDialog(title, text, onDismiss = { dismissals++ })
            }
        }
    }

    @Test
    fun `the button and a tap outside close the dialog`() = uiTest {
        show("URL saved", "API will update")
        onNodeWithText("API will update").performTouchInput { click() }
        assertEquals(0, dismissals)
        onNode(isDialog()).performTouchInput { click(Offset(centerX, top + 100)) }
        assertEquals(1, dismissals)
        onNodeWithText("OK").performClick()
        assertEquals(2, dismissals)
    }

    @Test
    fun `the app can close the dialog`() = uiTest {
        show("URL saved", "API will update")
        assertTrue(modals.isAnyOpen)
        modals.dismissAll()
        assertEquals(1, dismissals)
    }

    @Test
    fun `the page behind is as dark as in the Flutter app`() = uiTest(isDark = true) {
        show("URL saved", "API will update")
        waitForIdle()
        val window = checkNotNull(ShadowDialog.getLatestDialog().window)
        assertEquals(0.54f, window.attributes.dimAmount)
        assertEquals(R.style.DialogAnimation, window.attributes.windowAnimations)
        assertFalse(WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
    }

    @Test
    fun `a text that is too long scrolls`() = uiTest(Screen.Landscape) {
        show("URL saved", "API will update. ".repeat(200))
        val text = onNodeWithText("API will update", substring = true)
        text.performTouchInput { swipeUp() }
        waitForIdle()
        val scrolled = text.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("$scrolled", scrolled > 0)
    }

    @Test
    fun `without a text there is only the title`() = uiTest {
        show("No changes to save", "")
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(2)
        onNodeWithText("No changes to save").assertExists()
    }

    @Test
    fun `the button is in the language of the app`() = uiTest(language = "es") {
        show("URL guardada", "")
        onNodeWithText("Aceptar").performClick()
        assertEquals(1, dismissals)
    }

    @Test
    fun `is laid out as in the Flutter app`() {
        val screens = mapOf(320f to Screen.Narrow, 411f to Screen.Phone, 1280f to Screen.Tablet)
        for (dialog in componentReference("dialogs")) {
            val title = dialog.text("title")
            val text = dialog.text("text")
            val screen = screens.getValue(dialog.getValue("screen").jsonArray.first().number)
            layoutTest(screen, dialog.number("scale")) {
                show(title, text)
                val differences = LayoutDifferences(this)
                fun check(part: String, key: String) = dialog[key]?.let {
                    val node = onNodeWithText(part, useUnmergedTree = true)
                    differences.check("$part on $screen x ${dialog["scale"]}", node, it, lines = 8)
                }
                check(title, "titleAt")
                check(text, "textAt")
                check("OK", "buttonAt")
                differences.assertNone()
            }
        }
    }
}
