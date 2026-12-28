package de.ericz.worldclockv2.ui.components

import android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
import android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.popup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import de.ericz.worldclockv2.ui.theme.setSystemBarIcons
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * An entry of an [AppMenu]. One with an [icon] or a place for a check mark is as high as a list tile, others
 * are lower.
 *
 * @param isChecked whether it has a check mark, `null` for an entry that never gets one
 * @param isEnabled `false` for a title above the entries
 */
class MenuItem(
    val label: String,
    @DrawableRes val icon: Int? = null,
    val isChecked: Boolean? = null,
    val isEnabled: Boolean = true,
    val onClick: () -> Unit = {},
)

/**
 * A button that opens a menu with [items], like Flutter's `PopupMenuButton`. Its [description] is for
 * screen readers and, after a long press, for everyone.
 */
@Composable
fun MenuButton(
    @DrawableRes icon: Int,
    description: String,
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    var isOpen by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf(IntRect.Zero) }
    Box(modifier.onGloballyPositioned { place = it.boundsInWindow().roundToIntRect() }) {
        AppIconButton(icon, description, onClick = { isOpen = true }, tint = tint)
        AppMenu(isOpen, onDismiss = { isOpen = false }, button = place, items)
    }
}

/**
 * A menu that opens over its [button], towards the middle of the screen. Material's own for Compose
 * opens below it, is only as wide as its texts and grows in another way.
 *
 * It has the whole window, as in Flutter, so that only a finished tap beside it closes it. A popup of
 * its own size closes with the first touch, and thereby also with the beginning of a back gesture,
 * which then goes back in the page.
 */
@Composable
private fun AppMenu(isOpen: Boolean, onDismiss: () -> Unit, button: IntRect, items: List<MenuItem>) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(isOpen) {
        if (isOpen) {
            progress.animateTo(1f, tween(OPENING_MILLIS, easing = LinearEasing))
        } else {
            progress.animateTo(0f, tween(CLOSING_MILLIS, STILL_OPEN_MILLIS, LinearEasing))
        }
    }
    if (!isOpen && progress.value == 0f) return
    if (isOpen) TrackModal(onDismiss)

    val isDark = ThemeExtras.isDark
    val screen = LocalWindowInfo.current.containerSize
    // Of the page, as in AppSheet.
    val space = menuSpace(screen, WindowInsets.systemBars.union(WindowInsets.displayCutout), LocalDensity.current)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, scrimAlpha = 0f),
    ) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect {
            window.setWindowAnimations(0)
            window.setSystemBarIcons(isDark)
            // The page can be used again while the menu fades.
            if (!isOpen) window.addFlags(FLAG_NOT_TOUCHABLE or FLAG_NOT_FOCUSABLE)
        }
        CompositionLocalProvider(LocalPageInsets provides WindowInsets(0)) {
            Barrier(onDismiss)
            MenuSurface(
                progress = { progress.value },
                itemCount = items.size,
                modifier = Modifier.placedOver(button, screen, space).semantics {
                    popup()
                    // Read as a whole, before the way out beside it.
                    isTraversalGroup = true
                },
            ) {
                items.forEachIndexed { index, item ->
                    MenuEntry(
                        item = item,
                        onClick = {
                            onDismiss()
                            item.onClick()
                        }.takeIf { isOpen && item.isEnabled },
                        modifier = Modifier.graphicsLayer { alpha = itemAlpha(progress.value, index, items.size) },
                    )
                }
            }
        }
    }
}

private const val OPENING_MILLIS = 300

/** Flutter leaves a menu as it is for the first third of the time it takes to close it. */
private const val STILL_OPEN_MILLIS = 100
private const val CLOSING_MILLIS = 200

private val screenMargin = 8.dp

/** The part of the [screen] a menu may cover. */
private fun menuSpace(screen: IntSize, insets: WindowInsets, density: Density): IntRect = with(density) {
    val margin = screenMargin.roundToPx()
    IntRect(
        left = insets.getLeft(density, LayoutDirection.Ltr) + margin,
        top = insets.getTop(density) + margin,
        right = screen.width - insets.getRight(density, LayoutDirection.Ltr) - margin,
        bottom = screen.height - insets.getBottom(density) - margin,
    )
}

private fun Modifier.placedOver(button: IntRect, screen: IntSize, space: IntRect) =
    layout { measurable, constraints ->
        val menu = measurable.measure(Constraints(maxWidth = space.width, maxHeight = space.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            menu.place(menuPosition(button, screen, space, IntSize(menu.width, menu.height)))
        }
    }

/**
 * Over the [button], aligned to the side of it that is nearer to the edge of the [screen], but within
 * [space].
 */
internal fun menuPosition(button: IntRect, screen: IntSize, space: IntRect, menu: IntSize): IntOffset {
    val isNearRight = button.left > screen.width - button.right
    val left = if (isNearRight) button.right - menu.width else button.left
    return IntOffset(
        x = left.coerceAtMost(space.right - menu.width).coerceAtLeast(space.left),
        y = button.top.coerceAtMost(space.bottom - menu.height).coerceAtLeast(space.top),
    )
}

/**
 * The card behind the entries. It grows from the upper right corner, first in width, then one entry
 * after another, and each fades in once it is there.
 */
@Composable
private fun MenuSurface(
    progress: () -> Float,
    itemCount: Int,
    modifier: Modifier = Modifier,
    items: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(4.dp)
    Layout(
        content = {
            Box(
                Modifier
                    .flutterShadow(3.dp, shape)
                    .background(MaterialTheme.colorScheme.surfaceContainer, shape),
            )
            Column(
                Modifier
                    .menuWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
            ) { items() }
        },
        modifier = modifier.graphicsLayer { alpha = progress().within(0f, 1f / 3) },
    ) { (card, entries), constraints ->
        val placedEntries = entries.measure(constraints)
        val width = (placedEntries.width * progress().within(0f, share(itemCount))).roundToInt()
        val height = (placedEntries.height * progress().within(0f, share(itemCount) * itemCount)).roundToInt()
        val placedCard = card.measure(Constraints.fixed(width, height))
        layout(placedEntries.width, placedEntries.height) {
            placedCard.place(placedEntries.width - width, 0)
            placedEntries.place(0, 0)
        }
    }
}

/** The share of the time that the width and each entry take; the last one fades half as long again. */
private fun share(itemCount: Int): Float = 1 / (itemCount + 1.5f)

private fun itemAlpha(progress: Float, index: Int, itemCount: Int): Float {
    val start = (index + 1) * share(itemCount)
    return progress.within(start, (start + 1.5f * share(itemCount)).coerceAtMost(1f))
}

/** How far this has come from [start] to [end]. */
private fun Float.within(start: Float, end: Float): Float = ((this - start) / (end - start)).coerceIn(0f, 1f)

/** As wide as the widest entry, rounded up to steps of 56 dp. */
private fun Modifier.menuWidth(): Modifier = layout { measurable, constraints ->
    val step = 56.dp.toPx()
    val steps = ceil(measurable.maxIntrinsicWidth(Constraints.Infinity) / step).toInt().coerceIn(2, 5)
    val width = constraints.constrainWidth((steps * step).roundToInt())
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
private fun MenuEntry(item: MenuItem, onClick: (() -> Unit)?, modifier: Modifier) {
    val labelStyle = MaterialTheme.typography.labelLarge
    if (item.icon != null || item.isChecked != null) {
        ListTile(
            title = { Text(item.label) },
            modifier = modifier.semantics {
                if (item.isChecked != null) {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(item.isChecked)
                }
            },
            leading = {
                val icon = item.icon ?: R.drawable.ic_done.takeIf { item.isChecked == true }
                if (icon == null) Spacer(Modifier.size(24.dp))
                else Icon(painterResource(icon), contentDescription = null)
            },
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 12.dp),
            titleStyle = labelStyle,
        )
    } else {
        val alpha = if (item.isEnabled) 1f else 0.38f
        Box(
            modifier
                .fillMaxWidth()
                .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() }
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(item.label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), style = labelStyle)
        }
    }
}
