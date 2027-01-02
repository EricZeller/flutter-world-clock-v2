package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.ui.theme.textStyle
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ListTileTest {
    @Test
    fun `is laid out as in the Flutter app`() = layoutTest {
        val tiles = componentReference("tiles")
        val layouts = componentReference("tileLayouts")
        showEach(layouts) { layout ->
            Box(Modifier.width(layout.number("width").dp)) { Tile(tiles[layout.number("of").toInt()]) }
        }
        val differences = LayoutDifferences(this)
        layouts.forEachIndexed { index, layout ->
            if (breaksWord(tiles[layout.number("of").toInt()], layout)) return@forEachIndexed
            for (part in listOf("tile", "leading", "title", "subtitle", "trailing")) {
                val expected = layout[part] ?: continue
                differences.check(index, layout, hasTestTag(part), expected)
            }
        }
        differences.assertNone()
    }

    /**
     * Here "homescreen" is longer than a line. Flutter starts it behind the word before, Android
     * below, so the tile is one line higher.
     */
    private fun breaksWord(tile: JsonObject, layout: JsonObject) =
        tile.text("title") == "Display more info on homescreen" &&
            layout.number("width") == 296f && layout.number("scale") == 2f

    @Composable
    private fun Tile(tile: JsonObject) {
        fun box(part: String): @Composable () -> Unit = {
            tile[part]?.jsonArray?.let { (width, height) ->
                Box(Modifier.testTag(part).size(width.number.dp, height.number.dp))
            }
        }
        val titleSize = tile.number("titleSize")
        val titleWeight = if (titleSize == 16f) FontWeight.Normal else FontWeight.Bold
        val (start, end) = tile.getValue("padding").jsonArray
        ListTile(
            title = {
                Text(
                    text = tile.text("title"),
                    modifier = Modifier.testTag("title"),
                    style = textStyle(TextRole.BodyLarge, titleSize, titleWeight),
                )
            },
            modifier = Modifier.testTag("tile"),
            subtitle = {
                if ("subtitle" in tile) Text(tile.text("subtitle"), Modifier.testTag("subtitle"))
                if ("subtitleHeight" in tile) {
                    Box(Modifier.testTag("subtitle").height(tile.number("subtitleHeight").dp))
                }
            },
            leading = box("leading"),
            trailing = box("trailing"),
            isThreeLine = tile.text("isThreeLine").toBoolean(),
            isCompact = tile.text("isCompact").toBoolean(),
            contentPadding = PaddingValues(start = start.number.dp, end = end.number.dp),
        )
    }

    @Test
    fun `is one button for screen readers`() = uiTest {
        var clicks = 0
        setContent {
            WorldClockTheme(Settings()) {
                ListTile(
                    title = { Text("Export backup") },
                    subtitle = { Text("Save as a file") },
                    onClick = { clicks++ },
                    selected = true,
                )
            }
        }
        onNodeWithText("Export backup")
            .assertTextEquals("Export backup", "Save as a file")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertIsSelected()
            .performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun `keeps clear of cutouts that are wider than its padding`() = uiTest(Screen.Tablet) {
        setContent {
            val insets = WindowInsets(left = 48.dp, right = 10.dp)
            WorldClockTheme(Settings()) {
                CompositionLocalProvider(LocalPageInsets provides insets) {
                    ListTile(
                        title = { Text("Title") },
                        modifier = Modifier.width(300.dp),
                        leading = { Box(Modifier.testTag("leading").size(24.dp)) },
                        trailing = { Box(Modifier.testTag("trailing").size(24.dp)) },
                    )
                }
            }
        }
        onNodeWithTag("leading", useUnmergedTree = true).assertLeftPositionInRootIsEqualTo(48.dp)
        val trailing = onNodeWithTag("trailing", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(276.dp, trailing.right)
    }

    @Test
    fun `is as wide as its content in a menu`() = uiTest(Screen.Tablet) {
        setContent {
            WorldClockTheme(Settings()) {
                Box(Modifier.testTag("menu").width(IntrinsicSize.Max)) {
                    ListTile(
                        title = { Box(Modifier.size(100.dp, 20.dp)) },
                        leading = { Box(Modifier.size(24.dp)) },
                    )
                }
            }
        }
        onNodeWithTag("menu").assertWidthIsEqualTo((16 + 24 + 16 + 100 + 24).dp).assertHeightIsEqualTo(56.dp)
    }
}
