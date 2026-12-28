package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle
import kotlin.math.ceil
import kotlin.math.roundToInt

/** An entry of an [AppMenu]. One with an [icon] is as high as a list tile, one without is lower. */
class MenuItem(val label: String, @DrawableRes val icon: Int? = null, val onClick: () -> Unit)

/**
 * A button that opens a menu with [items], like Flutter's `PopupMenuButton`. [description] tells what
 * the button is for.
 */
@Composable
fun MenuButton(
    @DrawableRes icon: Int,
    description: String?,
    items: List<MenuItem>,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    labelWeight: FontWeight = TextRole.LabelLarge.weight,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { isOpen = true }) {
            Icon(painterResource(icon), description, tint = tint)
        }
        AppMenu(isOpen, onDismiss = { isOpen = false }, items, labelWeight)
    }
}

/**
 * A menu that opens over the element it is placed in, towards the middle of the screen. Material's own
 * for Compose opens below it, is only as wide as its texts and grows in another way.
 */
@Composable
fun AppMenu(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    items: List<MenuItem>,
    labelWeight: FontWeight = TextRole.LabelLarge.weight,
) {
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

    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val space = remember(density, screen, insets) { menuSpace(screen, insets, density) }
    Popup(
        popupPositionProvider = remember(screen, space) { MenuPosition(screen, space) },
        onDismissRequest = onDismiss,
        // The page can be used again while the menu fades.
        properties = PopupProperties(focusable = isOpen),
    ) {
        ProvideTextScale {
            MenuSurface(
                progress = { progress.value },
                itemCount = items.size,
                modifier = Modifier.heightIn(max = with(density) { space.height.toDp() }),
            ) {
                items.forEachIndexed { index, item ->
                    MenuEntry(
                        item = item,
                        labelWeight = labelWeight,
                        modifier = Modifier
                            .graphicsLayer { alpha = itemAlpha(progress.value, index, items.size) }
                            .clickable(enabled = isOpen, role = Role.Button) {
                                onDismiss()
                                item.onClick()
                            },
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

/**
 * Over the button, aligned to the side of it that is nearer to the edge of the [screen], but within
 * [space].
 */
internal class MenuPosition(private val screen: IntSize, private val space: IntRect) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val isNearRight = anchorBounds.left > screen.width - anchorBounds.right
        val left = if (isNearRight) anchorBounds.right - popupContentSize.width else anchorBounds.left
        return IntOffset(
            x = left.coerceAtMost(space.right - popupContentSize.width).coerceAtLeast(space.left),
            y = anchorBounds.top.coerceAtMost(space.bottom - popupContentSize.height).coerceAtLeast(space.top),
        )
    }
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
                    .shadow(3.dp, shape)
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
private fun MenuEntry(item: MenuItem, labelWeight: FontWeight, modifier: Modifier = Modifier) {
    val hasIcon = item.icon != null
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (hasIcon) 56.dp else 48.dp)
            .padding(horizontal = 12.dp, vertical = if (hasIcon) 8.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(
                painterResource(item.icon),
                contentDescription = item.label,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            item.label,
            color = MaterialTheme.colorScheme.onSurface,
            style = textStyle(TextRole.LabelLarge, weight = labelWeight),
        )
    }
}
