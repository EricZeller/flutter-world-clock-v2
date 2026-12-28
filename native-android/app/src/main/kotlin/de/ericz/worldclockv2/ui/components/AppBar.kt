package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.pageInsets
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle

/**
 * The header of every page: Flutter's `AppBar` in Material 3 with a centered [title], which is drawn smaller
 * if it is too long. Material's own bars in Compose are higher and have their titles and icons elsewhere. It
 * draws behind the status bar and keeps clear of it.
 *
 * @param isScrolledUnder tints the bar, at once as in Flutter. There all vertical scroll areas of the page
 * count that are not inside a pager or another one, and the last that moved decides. So the page changes this
 * only when one scrolls: the bar stays tinted when a scrolled area makes way for another.
 * @param bottom below the title, adds to the height
 */
@Composable
fun PageAppBar(
    title: String,
    modifier: Modifier = Modifier,
    isScrolledUnder: Boolean = false,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottom: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val background =
        if (isScrolledUnder) colors.surfaceTint.copy(alpha = 0.08f).compositeOver(colors.primaryContainer)
        else colors.primaryContainer
    Column(
        modifier
            .background(background)
            .windowInsetsPadding(pageInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.onPrimaryContainer) {
            Toolbar(
                navigationIcon = navigationIcon,
                title = {
                    // Large texts would leave too little room for the icons.
                    ProvideTextScale(maxScale = 1.34f) {
                        Box(Modifier.semantics(mergeDescendants = true) { heading() }) {
                            FitScaleDown {
                                Text(
                                    text = title,
                                    softWrap = false,
                                    maxLines = 1,
                                    style = textStyle(TextRole.TitleLarge, fontSize = 24f, font = AppFont.Pacifico),
                                )
                            }
                        }
                    }
                },
                actions = { Row(verticalAlignment = Alignment.CenterVertically, content = actions) },
            )
        }
        bottom()
    }
}

/** Flutter's `BackButton`, the navigation icon on the pages above the tabs. */
@Composable
fun BackButton(onBack: () -> Unit) =
    AppIconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack)

/** Flutter's `NavigationToolbar`: the title is in the middle of the bar unless an icon is in the way. */
@Composable
private fun Toolbar(
    navigationIcon: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) = Layout(
    contents = listOf(navigationIcon, title, actions),
    modifier = Modifier.fillMaxWidth().height(56.dp).clipToBounds(),
) { (iconSlot, titleSlot, actionSlot), constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val icon = iconSlot.firstOrNull()?.measure(Constraints(maxHeight = height))
    val buttons = actionSlot.single().measure(Constraints(maxWidth = width, maxHeight = height))
    // The icon is in the middle of a square.
    val start = if (icon == null) 0 else height
    val end = width - buttons.width
    val gap = 16.dp.roundToPx()
    val text = titleSlot.single().measure(Constraints(maxWidth = (end - start - 2 * gap).coerceAtLeast(0)))
    val middle = (width - text.width) / 2
    layout(width, height) {
        fun place(part: Placeable, x: Int) = part.placeRelative(x, (height - part.height) / 2)
        if (icon != null) place(icon, (start - icon.width) / 2)
        place(text, if (middle + text.width > end) end - gap - text.width else maxOf(middle, start + gap))
        place(buttons, end)
    }
}

/**
 * Flutter's `IconButton`: 48 dp to touch, with a ripple of 40 dp.
 *
 * @param label for screen readers
 * @param tooltip shown on a long press; `null` for a button that has only a label in Flutter
 */
@Composable
fun AppIconButton(
    @DrawableRes icon: Int,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tooltip: String? = label,
    tint: Color = LocalContentColor.current,
    enabled: Boolean = true,
) {
    val button = @Composable {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(
                contentColor = tint,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            ),
        ) { Icon(painterResource(icon), contentDescription = label) }
    }
    if (tooltip == null) Box(modifier) { button() } else Tooltip(tooltip, modifier, content = button)
}
