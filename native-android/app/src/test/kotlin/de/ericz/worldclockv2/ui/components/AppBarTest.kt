package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.map.objects
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppBarTest {
    private var page by mutableStateOf(BarPage.Home)
    private var isScrolledUnder by mutableStateOf(false)
    private var clicks = 0
    private lateinit var view: View

    private fun UiTest.show(
        edges: WindowInsetsCompat = phoneEdges,
        hasRail: Boolean = false,
        bar: @Composable () -> Unit = { AppBarOf(page, isScrolledUnder = isScrolledUnder) { clicks++ } },
    ) = setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges)) {
            view = LocalView.current
            WorldClockTheme(teal) {
                // The pages above the tabs cover the rail and its divider.
                val start = if (hasRail && page.isTab) 81.dp else 0.dp
                Box(
                    Modifier
                        .testTag("page")
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(start = start),
                ) { bar() }
            }
        }
    }

    private fun UiTest.title() =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    private fun UiTest.show(page: BarPage) {
        this@AppBarTest.page = page
        waitForIdle()
    }

    private fun UiTest.picture(name: String) = screenshot(name, onNodeWithTag("page"))

    @Test
    fun `titles and icons are where they are in the Flutter app`() = uiTest {
        show()
        onNodeWithContentDescription("Show all cities").assertBounds(11, 139, 137, 265)
        title().assertTextEquals("Clocks").assertBounds(453, 162, 627, 241)
        onNodeWithContentDescription("Show menu").assertBounds(954, 139, 1080, 265)
        picture("app_bar_home")

        show(BarPage.Map)
        title().assertTextEquals("Map").assertBounds(472, 162, 608, 241)
        onNodeWithContentDescription("Reset map view").assertBounds(828, 139, 954, 265)
        onNodeWithContentDescription("Add custom city").assertBounds(954, 139, 1080, 265)

        show(BarPage.Cities)
        title().assertTextEquals("Cities").assertBounds(466, 162, 614, 241)
        onNodeWithContentDescription("Sort by").assertBounds(828, 139, 954, 265)
        onNodeWithContentDescription("Add custom city").assertBounds(954, 139, 1080, 265)
        picture("app_bar_cities")

        show(BarPage.Settings)
        title().assertTextEquals("Settings").assertBounds(434, 162, 646, 241)

        show(BarPage.About)
        onNodeWithContentDescription("Back").assertBounds(11, 139, 137, 265)
        title().assertTextEquals("About").assertBounds(459, 162, 621, 241)

        show(BarPage.WidgetSettings)
        onNodeWithContentDescription("Back").assertBounds(11, 139, 137, 265)
        title().assertTextEquals("Widget settings").assertBounds(331, 162, 749, 241)
        picture("app_bar_widget_settings")
    }

    @Test
    fun `large texts grow by a third and give way to the icons`() = uiTest(Screen.Narrow, fontScale = 2f) {
        show(narrowEdges)
        onNodeWithContentDescription("Show all cities").assertBounds(11, 101, 137, 227)
        title().assertBounds(304, 110, 536, 217)
        onNodeWithContentDescription("Show menu").assertBounds(714, 101, 840, 227)
        show(BarPage.Map)
        title().assertBounds(329, 110, 511, 217)
        show(BarPage.Cities)
        title().assertBounds(320, 110, 520, 217)
        show(BarPage.Settings)
        title().assertBounds(278, 110, 562, 217)
        show(BarPage.About)
        title().assertBounds(311, 110, 529, 217)
    }

    @Test
    fun `titles in all languages are where they are in the Flutter app`() {
        val cases = designReference("calmer_design").getValue("titles").objects
        for ((device, titles) in cases.groupBy { it.text("screen") to it.number("scale") }) {
            val (screen, scale) = device
            var case by mutableStateOf(titles.first())
            layoutTest(Screen.valueOf(screen), fontScale = scale) {
                show(screenEdges()) {
                    PageAppBar(
                        title = case.text("title"),
                        navigationIcon = { if (case.number("leading") > 0) BackButton {} },
                        actions = {
                            repeat(case.number("actions").toInt()) {
                                AppIconButton(R.drawable.ic_sort, "Sort $it", {})
                            }
                        },
                    )
                }
                val differences = LayoutDifferences(this)
                for (next in titles) {
                    case = next
                    waitForIdle()
                    val title = case.text("title")
                    title().assertTextEquals(title)
                    differences.check("$title on $screen x$scale", title(), case.getValue("bounds"))
                }
                differences.assertNone()
            }
        }
    }

    @Test
    fun `a title beside many icons moves away from them`() = uiTest(Screen.Narrow) {
        show(screenEdges()) {
            PageAppBar(
                title = "Settings",
                actions = { repeat(3) { AppIconButton(R.drawable.ic_sort, "Sort $it", {}) } },
            )
        }
        assertEquals(840 - 3 * 126 - 42f, title().fetchSemanticsNode().boundsInRoot.right, 1f)
    }

    @Test
    fun `scrolling content below the bar tints it at once`() = uiTest {
        show()
        mainClock.autoAdvance = false
        for (next in listOf(BarPage.Settings, BarPage.About)) {
            runOnIdle { page = next }
            assertColors("ff9ef2e4", "ff92e7da", "app_bar_${next.name}_scrolled")
        }
    }

    private fun UiTest.assertColors(atRest: String, scrolled: String, name: String) {
        for ((isScrolled, color) in listOf(false to atRest, true to scrolled)) {
            runOnIdle {
                isScrolledUnder = isScrolled
                Snapshot.sendApplyNotifications()
            }
            mainClock.advanceTimeByFrame()
            val picture = picture(name)
            assertEquals("the bar", color, picture.getPixel(540, 150).toHexString())
            assertEquals("behind the status bar", color, picture.getPixel(540, 20).toHexString())
            assertEquals("its lower edge", color, picture.getPixel(20, 273).toHexString())
        }
    }

    @Test
    fun `icons and title have the color for the background`() = uiTest {
        val found = mutableSetOf<Color>()
        lateinit var colors: ColorScheme
        show {
            colors = MaterialTheme.colorScheme
            PageAppBar(
                title = "Settings",
                navigationIcon = { found += LocalContentColor.current },
                actions = { found += LocalContentColor.current },
            )
        }
        val title = onNodeWithText("Settings", useUnmergedTree = true).fetchSemanticsNode()
        val style = title.textLayout().layoutInput.style
        assertEquals(setOf(colors.onPrimaryContainer), found + style.color)
        assertEquals(AppFont.Pacifico.family, style.fontFamily)
    }

    @Test
    fun `the bar keeps clear of a cutout and has room below the title`() = uiTest(Screen.Landscape) {
        show(screenEdges(statusBar = 63, cutout = 128)) {
            PageAppBar(
                title = "Settings",
                navigationIcon = { BackButton {} },
                bottom = { Spacer(Modifier.testTag("bottom").fillMaxWidth().height(4.dp)) },
            )
        }
        onNodeWithContentDescription("Back").assertBounds(139, 74, 265, 200)
        onNodeWithTag("bottom").assertBounds(128, 210, view.width, 221)
        assertEquals((128 + view.width) / 2f, title().fetchSemanticsNode().boundsInRoot.center.x, 1f)
        picture("app_bar_landscape")
    }

    @Test
    fun `the bar goes by what its page has to keep clear of`() = uiTest {
        show {
            CompositionLocalProvider(LocalPageInsets provides WindowInsets(top = 50, bottom = 300)) {
                AppBarOf(BarPage.Home)
            }
        }
        onNodeWithContentDescription("Show menu").assertBounds(954, 61, 1080, 187)
    }

    @Test
    fun `an icon button names itself and shows its tooltip on a long press`() = uiTest {
        show()
        val button = onNodeWithContentDescription("Show all cities")
        button.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        button.performClick()
        assertEquals(1, clicks)
        onNodeWithText("Show all cities").assertDoesNotExist()

        button.performTouchInput { longClick() }
        onNodeWithText("Show all cities").assertIsDisplayed()
        assertEquals(HapticFeedbackConstants.LONG_PRESS, shadowOf(view).lastHapticFeedbackPerformed())
        assertEquals("a long press is no click", 1, clicks)
    }

    @Test
    fun `an icon button without a tooltip only has its label`() = uiTest {
        show { AppIconButton(R.drawable.ic_sort, "Sort", { clicks++ }, tooltip = null) }
        onNodeWithContentDescription("Sort").performTouchInput { longClick() }
        onNodeWithText("Sort").assertDoesNotExist()
        assertEquals("however long the press is", 1, clicks)
    }

    @Test
    fun `the back button has the name that Flutter gives it`() = uiTest(language = "de") {
        page = BarPage.About
        show()
        onNodeWithContentDescription("Zurück").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `a disabled icon button cannot be clicked`() = uiTest {
        show { AppIconButton(R.drawable.ic_sort, "Sort", { clicks++ }, enabled = false) }
        onNodeWithContentDescription("Sort").assertIsNotEnabled().performClick()
        assertEquals(0, clicks)
    }
}
