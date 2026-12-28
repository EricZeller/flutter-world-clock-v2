package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.map.objects
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageAppBarTest {
    private var title by mutableStateOf("")
    private var hasBack by mutableStateOf(false)
    private var actions by mutableStateOf(0)
    private var isScrolledUnder by mutableStateOf(false)
    private var backs = 0

    private fun UiTest.show(edges: WindowInsetsCompat = screenEdges()) = setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges)) {
            WorldClockTheme(teal) {
                Box(
                    Modifier
                        .testTag("page")
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    PageAppBar(
                        title = title,
                        isScrolledUnder = isScrolledUnder,
                        navigationIcon = { if (hasBack) BackButton { backs++ } },
                        actions = { repeat(actions) { AppIconButton(R.drawable.ic_sort, "Sort $it", {}) } },
                        bottom = { Spacer(Modifier.testTag("bottom").fillMaxWidth().height(4.dp)) },
                    )
                }
            }
        }
    }

    private fun UiTest.titleNode() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    @Test
    fun `titles in all languages are where they are in the Flutter app`() {
        val cases = designReference("calmer_design").getValue("titles").objects
        for ((device, titles) in cases.groupBy { it.text("screen") to it.number("scale") }) {
            val (screen, scale) = device
            layoutTest(Screen.valueOf(screen), fontScale = scale) {
                show()
                val differences = LayoutDifferences(this)
                for (case in titles) {
                    title = case.text("title")
                    hasBack = case.number("leading") > 0
                    actions = case.number("actions").toInt()
                    waitForIdle()
                    titleNode().assertTextEquals(title)
                    differences.check("$title on $screen x$scale", titleNode(), case.getValue("bounds"))
                }
                differences.assertNone()
            }
        }
    }

    @Test
    fun `has the color of the pages with an app bar so far, also behind the status bar`() = uiTest {
        title = "Widget settings"
        hasBack = true
        show(phoneEdges)
        for ((isScrolled, color) in listOf(false to "ff9ef2e4", true to "ff92e7da")) {
            isScrolledUnder = isScrolled
            waitForIdle()
            val picture = screenshot("page_app_bar", onNodeWithTag("page"))
            assertEquals(color, picture.getPixel(540, 20).toHexString())
            assertEquals(color, picture.getPixel(20, 270).toHexString())
        }
        onNodeWithTag("bottom").assertBounds(0, 275, 1078, 286)
    }

    @Test
    fun `the back button has the name that Flutter gives it`() = uiTest(language = "de") {
        hasBack = true
        show()
        onNodeWithContentDescription("Zurück").performClick()
        assertEquals(1, backs)
    }
}
