package de.ericz.worldclockv2.ui.components

import android.content.Intent
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.roundToIntRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.SectionsReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.assertSamePlaces
import de.ericz.worldclockv2.testing.elements
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoreMenuTest {
    private var aboutShown = 0
    private val failedLinks = mutableListOf<String>()
    private lateinit var view: View

    private fun AndroidComposeUiTest<ComponentActivity>.openMenu(name: String = "Show menu") {
        setAppContent(TestApp(this, preferences = SectionsReference.preferences)) {
            view = LocalView.current
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                MoreMenu(onShowAbout = { aboutShown++ }, onLinkFailed = failedLinks::add)
            }
        }
        onNodeWithContentDescription(name).performClick()
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.choose(label: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitForIdle()
        assertEquals("the menu is closed", 0, onAllNodesWithText(label).fetchSemanticsNodes().size)
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(view).lastHapticFeedbackPerformed())
    }

    private fun AndroidComposeUiTest<ComponentActivity>.assertOpened(url: String) {
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(url, intent.dataString)
        assertTrue("in a custom tab", intent.hasExtra("android.support.customtabs.extra.SESSION"))
    }

    @Test
    fun `opens the page about the app`() = uiTest {
        openMenu()
        choose("About")
        assertEquals(1, aboutShown)
    }

    @Test
    fun `opens the source code`() = uiTest {
        openMenu()
        choose("Source code")
        assertOpened("https://github.com/EricZeller/flutter-world-clock-v2")
    }

    @Test
    fun `opens the reported bugs`() = uiTest(language = "de") {
        openMenu(name = "Menü anzeigen")
        choose("Fehler melden")
        assertOpened("https://github.com/EricZeller/flutter-world-clock-v2/issues")
    }

    @Test
    fun `tells which link no app can open`() = uiTest {
        openMenu()
        shadowOf(activity!!.application).checkActivities(true)
        choose("Source code")
        assertEquals(listOf("https://github.com/EricZeller/flutter-world-clock-v2"), failedLinks)
    }

    @Test
    fun `a long press on the button tells what it is for`() = uiTest {
        setAppContent(TestApp(this)) { MoreMenu(onShowAbout = {}, onLinkFailed = {}) }
        onNodeWithContentDescription("Show menu").performTouchInput { longClick() }
        waitForIdle()
        onAllNodesWithText("Show menu").assertCountEquals(1)
        onAllNodesWithText("About").assertCountEquals(0)
    }

    @Test
    fun `is as large as in the Flutter app`() {
        for (name in listOf("en-light", "de-dark", "en-320-font2", "en-700", "en-land", "en-tablet")) {
            val reference = SectionsReference(name)
            uiTest(reference.screen, reference.language, reference.isDark, reference.fontScale) {
                openMenu(
                    when (reference.language) {
                        "de" -> "Menü anzeigen"
                        "fr" -> "Afficher le menu"
                        else -> "Show menu"
                    },
                )
                val entries = reference.elements("menu")
                // The button is not where it is in the app, so only the size and the inside are compared.
                val menu = onNode(isPopup()).fetchSemanticsNode().boundsInRoot.roundToIntRect()
                val here = elements().map {
                    it.copy(left = it.left - menu.left, right = it.right - menu.left).movedDown(-menu.top)
                }
                val padding = (8 * resourcesDensity).toInt()
                val moved = entries.map {
                    it.copy(left = 0, right = it.right - it.left).movedDown(padding - entries.first().top)
                }
                screenshot("sections/menu-$name", onNode(isPopup()))
                assertSamePlaces(moved, here)
            }
        }
    }

    private val AndroidComposeUiTest<ComponentActivity>.resourcesDensity: Float
        get() = checkNotNull(activity).resources.displayMetrics.density
}
