package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.pageInsets

/**
 * Flutter's `ListTile`, which has other measures than the `ListItem` of Compose.
 *
 * Texts and icons in it have the style and color they have in Flutter; for a text of another size
 * take [de.ericz.worldclockv2.ui.theme.textStyle] with the role of its place. A tile is one element
 * for screen readers, except for the buttons and switches in it.
 *
 * @param isThreeLine makes room for a [subtitle] of two lines and moves [leading] and [trailing] to
 * the top
 * @param isCompact Flutter's `VisualDensity.compact`, 8 dp lower
 * @param contentPadding is wider beside a cutout or a system bar. In a sheet or a menu, which is
 * clear of them already, provide empty `LocalPageInsets`.
 * @param textColor replaces the colors of all texts
 * @param titleStyle is `labelLarge` in Flutter's menus
 */
@Composable
fun ListTile(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: @Composable () -> Unit = {},
    leading: @Composable () -> Unit = {},
    trailing: @Composable () -> Unit = {},
    onClick: (() -> Unit)? = null,
    selected: Boolean = false,
    isThreeLine: Boolean = false,
    isCompact: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(start = 16.dp, end = 24.dp),
    textColor: Color = Color.Unspecified,
    titleStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val iconColor = if (selected) colors.primary else colors.onSurfaceVariant
    val ownTextColor = if (selected) colors.primary else textColor
    val quietColor = ownTextColor.takeOrElse { colors.onSurfaceVariant }
    // The color is part of the style, so that icons beside the text keep theirs.
    val sideStyle = typography.labelSmall.copy(color = quietColor)
    var tile = modifier.semantics(mergeDescendants = true) { if (selected) this.selected = true }
    if (onClick != null) tile = tile.clickable(role = Role.Button, onClick = withClickSound(onClick))
    Layout(
        contents = listOf(
            { Slot(sideStyle, iconColor, leading) },
            { Slot(titleStyle, ownTextColor.takeOrElse { colors.onSurface }, title) },
            { Slot(typography.bodyMedium, quietColor, subtitle) },
            { Slot(sideStyle, iconColor, trailing) },
        ),
        modifier = tile.paddingClearOfInsets(contentPadding),
        measurePolicy = ListTileLayout(isThreeLine, isCompact),
    )
}

@Composable
private fun Slot(style: TextStyle, color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalTextStyle provides style,
    LocalContentColor provides color,
    content = content,
)

/** The [padding], or more at the sides where a cutout or a system bar is wider. */
@Composable
private fun Modifier.paddingClearOfInsets(padding: PaddingValues): Modifier {
    val direction = LocalLayoutDirection.current
    val insets = pageInsets()
    return with(LocalDensity.current) {
        absolutePadding(
            left = maxOf(padding.calculateLeftPadding(direction), insets.getLeft(this, direction).toDp()),
            top = padding.calculateTopPadding(),
            right = maxOf(padding.calculateRightPadding(direction), insets.getRight(this, direction).toDp()),
            bottom = padding.calculateBottomPadding(),
        )
    }
}
