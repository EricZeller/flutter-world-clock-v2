package de.ericz.worldclockv2.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.seedColors
import kotlin.math.abs
import kotlin.math.ceil
import org.junit.Assert.assertTrue

/** The colors of the reference screenshots of the Flutter app. */
val teal = Settings(useCustomColor = true, colorIndex = 8, customColor = seedColors[8])

/** The tabs of the app. */
@Composable
fun appTabs() = listOf(
    TabItem(R.drawable.ic_schedule_outlined, R.drawable.ic_schedule, stringResource(R.string.nav_clocks)),
    TabItem(R.drawable.ic_public_outlined, R.drawable.ic_public, stringResource(R.string.nav_cities)),
    TabItem(R.drawable.ic_settings_outlined, R.drawable.ic_settings, stringResource(R.string.nav_settings)),
)

/** What the system covers, in pixels: its bars, a [cutout] at the left and the keyboard. */
fun screenEdges(statusBar: Int = 0, navigationBar: Int = 0, cutout: Int = 0, keyboard: Int = 0): WindowInsetsCompat =
    WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBar, 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBar))
        .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(cutout, 0, 0, 0))
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
        .build()

/** The bars of the devices of the reference screenshots. */
val phoneEdges = screenEdges(statusBar = 128, navigationBar = 63)
val narrowEdges = screenEdges(statusBar = 90, navigationBar = 63)
val tabletEdges = screenEdges(statusBar = 85)

/**
 * Compares what can be touched with bounds in pixels from the Flutter app, to 1 dp: Compose rounds each size
 * and space on the way to whole pixels, Flutter only the result, and the screen here is a pixel smaller.
 */
fun SemanticsNodeInteraction.assertBounds(left: Int, top: Int, right: Int, bottom: Int) {
    val node = fetchSemanticsNode()
    val expected = Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    val actual = node.touchBoundsInRoot
    val difference = listOf(
        actual.left - expected.left,
        actual.top - expected.top,
        actual.right - expected.right,
        actual.bottom - expected.bottom,
    ).maxOf(::abs)
    assertTrue("$actual instead of $expected", difference <= ceil(node.layoutInfo.density.density))
}

fun SemanticsNode.lineCount(): Int {
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(config[SemanticsActions.GetTextLayoutResult].action)(layouts))
    return layouts.single().lineCount
}
