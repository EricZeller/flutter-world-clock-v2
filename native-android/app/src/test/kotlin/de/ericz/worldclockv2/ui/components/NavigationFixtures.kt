package de.ericz.worldclockv2.ui.components

import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.ui.theme.AppFont
import kotlin.math.abs
import kotlin.math.ceil
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

@OptIn(ExperimentalTestApi::class)
typealias UiTest = AndroidComposeUiTest<ComponentActivity>

/** The colors of the reference screenshots of the Flutter app. */
val teal = Settings(useCustomColor = true, colorIndex = 8, customColor = seedColors[8])

/** The tabs of the app. */
@Composable
fun appTabs() = listOf(
    TabItem(R.drawable.ic_schedule_outlined, R.drawable.ic_schedule, stringResource(R.string.nav_clocks)),
    TabItem(R.drawable.ic_public_outlined, R.drawable.ic_public, stringResource(R.string.nav_cities)),
    TabItem(R.drawable.ic_settings_outlined, R.drawable.ic_settings, stringResource(R.string.nav_settings)),
)

/** The app bars of the pages, the first three beside or above the tabs. */
enum class BarPage {
    Home, Cities, Settings, About, WidgetSettings;

    val isTab get() = this <= Settings
}

@Composable
fun PageAppBar(
    page: BarPage,
    modifier: Modifier = Modifier,
    isScrolledUnder: Boolean = false,
    onClick: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    when (page) {
        BarPage.Home -> AppBar(
            title = { AppBarTitle(stringResource(R.string.app_title)) },
            modifier = modifier,
            containerColor = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            isScrolledUnder = isScrolledUnder,
            navigationIcon = {
                // The overview is always there on wide screens.
                if (LocalWindowInfo.current.containerDpSize.width < 840.dp) {
                    val label = stringResource(R.string.show_overview)
                    AppIconButton(R.drawable.ic_view_agenda_outlined, label, onClick)
                }
            },
            actions = { AppIconButton(R.drawable.ic_more_vert, stringResource(R.string.show_menu), onClick) },
        )
        BarPage.Cities -> AppBar(
            title = { AccentTitle(stringResource(R.string.manage_cities)) },
            modifier = modifier,
            containerColor = colors.primaryContainer,
            isScrolledUnder = isScrolledUnder,
            actions = {
                AppIconButton(
                    icon = R.drawable.ic_sort,
                    label = stringResource(R.string.sort_list),
                    onClick = onClick,
                    tint = colors.onPrimaryContainer,
                )
            },
        )
        BarPage.Settings -> AppBar(
            title = { AccentTitle(stringResource(R.string.settings)) },
            modifier = modifier,
            containerColor = colors.primaryContainer,
            isScrolledUnder = isScrolledUnder,
        )
        BarPage.About -> AppBar(
            title = {
                AppBarTitle(
                    text = stringResource(R.string.about_this_app),
                    color = colors.onSecondaryContainer,
                    fontSize = 24f,
                    weight = FontWeight.Bold,
                )
            },
            modifier = modifier,
            containerColor = colors.secondaryContainer,
            isScrolledUnder = isScrolledUnder,
            navigationIcon = {
                AppIconButton(R.drawable.ic_arrow_back, stringResource(R.string.ok), onClick, tooltip = null)
            },
        )
        BarPage.WidgetSettings -> AppBar(
            title = { AppBarTitle(stringResource(R.string.widget_settings)) },
            modifier = modifier,
            isScrolledUnder = isScrolledUnder,
            navigationIcon = {
                AppIconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onClick)
            },
        )
    }
}

@Composable
private fun AccentTitle(text: String) = AppBarTitle(
    text = text,
    color = MaterialTheme.colorScheme.onPrimaryContainer,
    fontSize = 24f,
    font = AppFont.Pacifico,
)

/** What the system covers, in pixels: its bars, a [cutout] at the left and the keyboard. */
fun screenEdges(
    statusBar: Int = 0,
    navigationBar: Int = 0,
    cutout: Int = 0,
    keyboard: Int = 0,
): WindowInsetsCompat =
    WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBar, 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBar))
        .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(cutout, 0, 0, 0))
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
        .build()

/** The bars of the devices of the reference screenshots. */
val phoneEdges = screenEdges(statusBar = 128, navigationBar = 63)
val narrowEdges = screenEdges(statusBar = 90, navigationBar = 63)
val landscapeEdges = screenEdges(statusBar = 63, navigationBar = 63, cutout = 128)
val tabletEdges = screenEdges(statusBar = 85)

/**
 * Compares what can be touched with bounds in pixels from the Flutter app, to 1 dp: Compose rounds each size
 * and space on the way to whole pixels, Flutter only the result, and the screen here is a pixel smaller.
 */
fun SemanticsNodeInteraction.assertBounds(left: Int, top: Int, right: Int, bottom: Int) {
    val expected = Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    assertNull(fetchSemanticsNode().differenceTo(expected))
}

fun SemanticsNode.differenceTo(expected: Rect): String? {
    val actual = touchBoundsInRoot
    val difference = listOf(
        actual.left - expected.left,
        actual.top - expected.top,
        actual.right - expected.right,
        actual.bottom - expected.bottom,
    ).maxOf(::abs)
    return if (difference <= ceil(layoutInfo.density.density)) null else "$actual instead of $expected"
}

fun SemanticsNode.lineCount(): Int {
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(config[SemanticsActions.GetTextLayoutResult].action)(layouts))
    return layouts.single().lineCount
}

/** What screen readers get to know about [node]. */
fun View.nodeInfo(node: SemanticsNodeInteraction): AccessibilityNodeInfo =
    checkNotNull(accessibilityNodeProvider.createAccessibilityNodeInfo(node.fetchSemanticsNode().id))
