package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.shell.appTabs
import de.ericz.worldclockv2.ui.text
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compares tabs and app bars with those of the Flutter app on all kinds of screens, also those without a
 * screenshot, see `tools/reference/navigation_reference_test.dart`. That enlarges all texts alike, as Android
 * did up to version 13.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [30])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavigationReferenceTest {
    private val reference = designReference("navigation")
    private var page by mutableStateOf(BarPage.Home)
    private var isScrolledUnder by mutableStateOf(false)

    @Test
    fun `everything is where it is in the Flutter app on a phone`() = compare(Screen.Phone)

    @Test
    fun `everything is where it is in the Flutter app on a narrow phone`() = compare(Screen.Narrow)

    @Test
    fun `everything is where it is in the Flutter app in landscape`() = compare(Screen.Landscape)

    @Test
    fun `everything is where it is in the Flutter app on a small tablet`() = compare(Screen.Medium)

    @Test
    fun `everything is where it is in the Flutter app on a tablet`() = compare(Screen.Tablet)

    private fun compare(screen: Screen) {
        val cases = reference.getValue("screens").jsonArray.map { it.jsonObject }
            .filter { it.getValue("screen").text == screen.name }
        var case by mutableStateOf(cases.first())
        val found = mutableListOf<String>()
        uiTest(screen) {
            setContent {
                // The insets reset what is around them, and a language counts from the start only.
                key(case) {
                    val device = DeviceConfigurationOverride.WindowInsets(screen.edges) then
                        DeviceConfigurationOverride.Locales(LocaleList(case.getValue("language").text)) then
                        DeviceConfigurationOverride.FontScale(case.getValue("scale").number)
                    DeviceConfigurationOverride(device) {
                        WorldClockTheme(teal) {
                            Shell(hasRail = screen != Screen.Phone && screen != Screen.Narrow)
                        }
                    }
                }
            }
            for (next in cases) {
                case = next
                for (nextPage in BarPage.entries) {
                    page = nextPage
                    waitForIdle()
                    val (language, scale) = listOf("language", "scale").map { case.getValue(it).text }
                    found += differences(case).map { "$screen $language x$scale $page: $it" }
                }
            }
        }
        assertEquals("", found.joinToString("\n"))
    }

    private val Screen.edges
        get() = when (this) {
            Screen.Phone -> phoneEdges
            Screen.Narrow -> narrowEdges
            Screen.Landscape -> landscapeEdges
            Screen.Medium -> mediumEdges
            Screen.Tablet -> tabletEdges
        }

    /** The pages of the app with nothing but their bars. */
    @Composable
    private fun Shell(hasRail: Boolean) = Box(Modifier.fillMaxSize()) {
        val bar = @Composable { AppBarOf(page, Modifier.testTag("bar"), isScrolledUnder) }
        when {
            !page.isTab -> bar()
            hasRail -> Row {
                TabRail(page.ordinal, {}, appTabs(), Modifier.testTag("rail"))
                Spacer(Modifier.width(1.dp))
                CompositionLocalProvider(
                    LocalPageInsets provides WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Vertical + WindowInsetsSides.End,
                    ),
                    content = bar,
                )
            }
            else -> {
                bar()
                LensTabBar(page.ordinal, {}, appTabs(), Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    private fun SemanticsNodeInteractionsProvider.differences(case: JsonObject): List<String> {
        val expected = case.getValue(page.name).jsonObject
        val isInBar = hasAnyAncestor(hasTestTag("bar"))
        val title = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val result = mutableListOf<String?>()
        result += onNodeWithTag("bar").fetchSemanticsNode().differenceTo(expected.getValue("bar").rect, "bar")
        result += onNode(title).fetchSemanticsNode().differenceTo(expected.getValue("title").rect, "title")
        result += differences(onAllNodes(isInBar and hasClickAction()), expected, "buttons")
        // The bounds of the tabs were taken with the first one selected, whose bold text is wider.
        if (page == BarPage.Home) {
            val isText = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
            val labels = onAllNodes(isText and hasAnyAncestor(isSelectable()), useUnmergedTree = true)
            result += differences(onAllNodes(isSelectable()), case, "tabs")
            // The labels in the bar are compared in LensTabBarTest.
            val rail = onAllNodes(hasTestTag("rail")).fetchSemanticsNodes().singleOrNull()
            if (rail != null) {
                result += differences(labels, case, "labels")
                result += rail.differenceTo(case.getValue("area").rect, "rail")
            }
        }
        return result.filterNotNull()
    }

    private fun differences(
        found: SemanticsNodeInteractionCollection,
        expected: JsonObject,
        name: String,
    ): List<String?> {
        val nodes = found.fetchSemanticsNodes()
        val bounds = expected.getValue(name).jsonArray
        if (nodes.size != bounds.size) return listOf("${nodes.size} instead of ${bounds.size} $name")
        // Each tab of the rail can be a pixel higher than in Flutter, which adds up.
        return nodes.zip(bounds).mapIndexed { index, (node, rect) -> node.differenceTo(rect.rect, name, index) }
    }

    private fun SemanticsNode.differenceTo(expected: Rect, name: String, slack: Int = 0) =
        differenceTo(expected, slack)?.let { "$name $it" }

    private val JsonElement.rect: Rect
        get() {
            val (left, top, right, bottom) = jsonArray.map { it.number }
            return Rect(left, top, right, bottom)
        }

    @Test
    fun `the bars have the colors of the Flutter app`() = compareColors(isDark = false)

    @Test
    fun `the bars have the colors of the Flutter app in the dark`() = compareColors(isDark = true)

    private fun compareColors(isDark: Boolean) = uiTest(isDark = isDark) {
        val mode = if (isDark) "dark" else "light"
        val expected = reference.getValue("colors").jsonObject.getValue(mode).jsonObject
        setContent { WorldClockTheme(teal) { Shell(hasRail = false) } }
        // For the clocks see HomeLooksTest; the map does not scroll.
        for (next in BarPage.entries - BarPage.Home - BarPage.Map) {
            val colors = listOf(false, true).map { isScrolled ->
                page = next
                isScrolledUnder = isScrolled
                waitForIdle()
                val picture = onNodeWithTag("bar").captureToImage().asAndroidBitmap()
                picture.getPixel(picture.width / 5, 4).toHexString()
            }
            assertEquals(next.name, expected.getValue(next.name).jsonArray.map { it.text }, colors)
        }
    }
}
