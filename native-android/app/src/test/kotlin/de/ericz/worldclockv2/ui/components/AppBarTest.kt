package de.ericz.worldclockv2.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPageInsets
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
    /** The app bars of the pages. */
    private enum class Page { Home, Cities, Settings, About, WidgetSettings }

    private var page by mutableStateOf(Page.Home)
    private var isScrolledUnder by mutableStateOf(false)
    private var clicks = 0
    private lateinit var view: View

    @Composable
    private fun Bar() {
        val colors = MaterialTheme.colorScheme
        when (page) {
            Page.Home -> AppBar(
                title = { AppBarTitle(stringResource(R.string.app_title)) },
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                isScrolledUnder = isScrolledUnder,
                navigationIcon = {
                    AppIconButton(R.drawable.ic_view_agenda_outlined, stringResource(R.string.show_overview), { clicks++ })
                },
                actions = { AppIconButton(R.drawable.ic_more_vert, "Show menu", { clicks++ }) },
            )
            Page.Cities -> AppBar(
                title = { AccentTitle(stringResource(R.string.manage_cities)) },
                containerColor = colors.primaryContainer,
                isScrolledUnder = isScrolledUnder,
                actions = {
                    AppIconButton(
                        R.drawable.ic_sort,
                        stringResource(R.string.sort_list),
                        { clicks++ },
                        tint = colors.onPrimaryContainer,
                    )
                },
            )
            Page.Settings -> AppBar(
                title = { AccentTitle(stringResource(R.string.settings)) },
                containerColor = colors.primaryContainer,
                isScrolledUnder = isScrolledUnder,
            )
            Page.About -> AppBar(
                title = {
                    AppBarTitle(
                        stringResource(R.string.about_this_app),
                        color = colors.onSecondaryContainer,
                        fontSize = 24f,
                        weight = FontWeight.Bold,
                    )
                },
                containerColor = colors.secondaryContainer,
                isScrolledUnder = isScrolledUnder,
                navigationIcon = {
                    AppIconButton(R.drawable.ic_arrow_back, stringResource(R.string.ok), { clicks++ }, tooltip = null)
                },
            )
            Page.WidgetSettings -> AppBar(
                title = { AppBarTitle(stringResource(R.string.widget_settings)) },
                isScrolledUnder = isScrolledUnder,
                navigationIcon = { AppIconButton(R.drawable.ic_arrow_back, "Back", { clicks++ }) },
            )
        }
    }

    @Composable
    private fun AccentTitle(text: String) =
        AppBarTitle(text, color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 24f, font = AppFont.Pacifico)

    private fun AndroidComposeUiTest<ComponentActivity>.show(
        edges: WindowInsetsCompat = phoneEdges,
        hasRail: Boolean = false,
        bar: @Composable () -> Unit = { Bar() },
    ) = setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(edges)) {
            view = LocalView.current
            WorldClockTheme(teal) {
                // The pages above the tabs cover the rail and its divider.
                val start = if (hasRail && page <= Page.Settings) 81.dp else 0.dp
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

    private fun AndroidComposeUiTest<ComponentActivity>.title() =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    private fun AndroidComposeUiTest<ComponentActivity>.show(page: Page) {
        this@AppBarTest.page = page
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.picture(name: String) = screenshot(name, onNodeWithTag("page"))

    @Test
    fun `titles and icons are where they are in the Flutter app`() = uiTest {
        show()
        onNodeWithContentDescription("Show all cities").assertBounds(11, 139, 137, 265)
        title().assertTextEquals("World Clock v2").assertBounds(350, 165, 730, 238)
        onNodeWithContentDescription("Show menu").assertBounds(954, 139, 1080, 265)
        picture("app_bar_home")

        show(Page.Cities)
        title().assertTextEquals("Manage cities").assertBounds(355, 162, 725, 241)
        onNodeWithContentDescription("Sort the list").assertBounds(954, 139, 1080, 265)
        picture("app_bar_cities")

        show(Page.Settings)
        title().assertTextEquals("Settings").assertBounds(434, 162, 646, 241)

        show(Page.About)
        onNodeWithContentDescription("OK").assertBounds(11, 139, 137, 265)
        title().assertTextEquals("About this app").assertBounds(321, 162, 759, 241)
        picture("app_bar_about")

        show(Page.WidgetSettings)
        onNodeWithContentDescription("Back").assertBounds(11, 139, 137, 265)
        title().assertTextEquals("Widget Settings").assertBounds(336, 165, 744, 238)
    }

    @Test
    fun `titles and icons are where they are in the Flutter app on a narrow phone`() = uiTest(Screen.Narrow) {
        show(narrowEdges)
        onNodeWithContentDescription("Show all cities").assertBounds(11, 101, 137, 227)
        title().assertBounds(230, 127, 610, 200)
        onNodeWithContentDescription("Show menu").assertBounds(714, 101, 840, 227)

        show(Page.Cities)
        title().assertBounds(235, 124, 605, 203)
        show(Page.Settings)
        title().assertBounds(314, 124, 526, 203)
        show(Page.About)
        title().assertBounds(201, 124, 639, 203)
        show(Page.WidgetSettings)
        title().assertBounds(216, 127, 624, 200)
    }

    @Test
    fun `titles and icons are where they are in the Flutter app on a tablet`() = uiTest(Screen.Tablet) {
        show(tabletEdges, hasRail = true)
        title().assertBounds(1216, 113, 1506, 169)
        onNodeWithContentDescription("Show menu").assertBounds(2464, 93, 2560, 189)

        show(Page.Cities)
        title().assertBounds(1220, 111, 1502, 171)
        onNodeWithContentDescription("Sort the list").assertBounds(2464, 93, 2560, 189)
        show(Page.Settings)
        title().assertBounds(1280, 111, 1442, 171)
        show(Page.About)
        onNodeWithContentDescription("OK").assertBounds(8, 93, 104, 189)
        title().assertBounds(1113, 111, 1447, 171)
        show(Page.WidgetSettings)
        title().assertBounds(1125, 113, 1435, 169)
    }

    @Test
    fun `a title that is too long ends before the icons`() = uiTest(Screen.Narrow) {
        page = Page.WidgetSettings
        show(screenEdges()) {
            AppBar(
                title = { AppBarTitle("The longest title that anybody could think of") },
                navigationIcon = { AppIconButton(R.drawable.ic_arrow_back, "Back", {}) },
                actions = { repeat(2) { AppIconButton(R.drawable.ic_sort, "Sort $it", {}) } },
            )
        }
        title().assertBounds(left = 189, top = 37, right = 840 - 252 - 42, bottom = 110)
        onNodeWithContentDescription("Sort 0").assertBounds(588, 11, 714, 137)
        picture("app_bar_long")
    }

    @Test
    fun `a title beside many icons moves away from them`() = uiTest(Screen.Narrow) {
        show(screenEdges()) {
            AppBar(
                title = { AppBarTitle("Settings") },
                actions = { repeat(3) { AppIconButton(R.drawable.ic_sort, "Sort $it", {}) } },
            )
        }
        assertEquals(840 - 3 * 126 - 42f, title().fetchSemanticsNode().boundsInRoot.right, 1f)
    }

    @Test
    fun `scrolling content below the bar tints it at once`() = uiTest {
        page = Page.About
        show()
        mainClock.autoAdvance = false
        assertColors("ffcce8e2", "ffbcded8", "app_bar_about_scrolled")
        runOnIdle { page = Page.Settings }
        assertColors("ff9ef2e4", "ff92e7da", "app_bar_settings_scrolled")
        runOnIdle { page = Page.WidgetSettings }
        // surfaceContainer with 8 % of the tint; the Flutter app has no picture of it.
        assertColors("fff4fbf8", "ffd7e5e2", "app_bar_widget_settings_scrolled")
    }

    @Test
    fun `the tint is lighter in the dark`() = uiTest(isDark = true) {
        page = Page.About
        show()
        mainClock.autoAdvance = false
        assertColors("ff334b47", "ff395651", "app_bar_about_dark")
    }

    private fun AndroidComposeUiTest<ComponentActivity>.assertColors(atRest: String, scrolled: String, name: String) {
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
    fun `icons and title have the colors of the Flutter app`() = uiTest {
        val colors = mutableMapOf<String, Color>()
        var foreground by mutableStateOf(Color.Unspecified)
        show {
            AppBar(
                title = { colors["title"] = LocalContentColor.current },
                contentColor = foreground,
                navigationIcon = { colors["navigation"] = LocalContentColor.current },
                actions = { colors["actions"] = LocalContentColor.current },
            )
            colors["onSurface"] = MaterialTheme.colorScheme.onSurface
            colors["onSurfaceVariant"] = MaterialTheme.colorScheme.onSurfaceVariant
        }
        waitForIdle()
        assertEquals(colors["onSurface"], colors["title"])
        assertEquals(colors["onSurface"], colors["navigation"])
        assertEquals(colors["onSurfaceVariant"], colors["actions"])

        foreground = Color.Red
        waitForIdle()
        assertEquals(List(3) { Color.Red }, listOf("title", "navigation", "actions").map(colors::get))
    }

    @Test
    fun `the bar keeps clear of a cutout and grows with what is below the title`() = uiTest(Screen.Landscape) {
        show(screenEdges(statusBar = 63, cutout = 128)) {
            AppBar(
                title = { AppBarTitle("Settings") },
                navigationIcon = { AppIconButton(R.drawable.ic_arrow_back, "Back", {}) },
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
            CompositionLocalProvider(LocalPageInsets provides WindowInsets(left = 0, top = 50, right = 0, bottom = 300)) {
                Bar()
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
        page = Page.About
        show()
        onNodeWithContentDescription("OK").performTouchInput { longClick() }
        onNodeWithText("OK").assertDoesNotExist()
        assertEquals("however long the press is", 1, clicks)
    }

    @Test
    fun `a disabled icon button cannot be clicked`() = uiTest {
        show { AppIconButton(R.drawable.ic_sort, "Sort", { clicks++ }, enabled = false) }
        onNodeWithContentDescription("Sort").assertIsNotEnabled().performClick()
        assertEquals(0, clicks)
    }
}
