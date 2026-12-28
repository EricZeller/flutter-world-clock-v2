package de.ericz.worldclockv2.ui.components

import android.os.Build
import android.view.WindowInsetsController
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import de.ericz.worldclockv2.ui.theme.textStyle

/**
 * Flutter's `DropdownButton`: the [selected] one of the [items] and an arrow above a line, as wide as
 * the widest item. The menu opens over the button with the selected item in its place, as far as the
 * screen has room for that.
 *
 * It has no role or name of its own but is part of the list tile around it, which screen readers read
 * as one button.
 */
@Composable
fun <T> DropdownButton(
    selected: T,
    items: List<T>,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: @Composable (T) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val menu = remember(scope) { DropdownMenuState(scope) }
    val focus = remember { FocusRequester() }
    val open = {
        // Closes the keyboard of a text field. After a touch the button cannot take the focus.
        if (!focus.requestFocus(FocusDirection.Enter)) focusManager.clearFocus()
        menu.open()
    }
    val lineColor = Color(0xFFBDBDBD)
    Box(
        modifier
            .onGloballyPositioned { menu.button = it }
            .semantics { onClick { open(); true } }
            .drawBehind {
                drawRect(lineColor, Offset(0f, size.height - 8.dp.toPx() - 1), Size(size.width, height = 1f))
            },
    ) {
        Row(Modifier.height(dropdownItemHeight), verticalAlignment = Alignment.CenterVertically) {
            DropdownTextStyle { SelectedItem(selected, items, itemContent) }
            Icon(
                painter = painterResource(R.drawable.ic_arrow_drop_down),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (ThemeExtras.isDark) Color.White.copy(alpha = 0.7f) else Color(0xFF616161),
            )
        }
        // Only the choice of an item makes a sound in Flutter.
        SoundEffectOnInteraction(enabled = false) {
            Box(
                Modifier
                    .matchParentSize()
                    // Would be an element of its own for screen readers.
                    .clearAndSetSemantics {}
                    .focusRequester(focus)
                    .clickable(onClick = open),
            )
        }
        // In here it has a place of its own. A list tile lays out only one element, and Compose does not
        // show a popup that is placed nowhere.
        menu.anchor?.let { anchor ->
            TrackModal(menu::close)
            CloseWhenRotated(menu::close)
            Popup(
                popupPositionProvider = WindowOrigin,
                onDismissRequest = menu::close,
                properties = PopupProperties(focusable = true, clippingEnabled = false),
            ) {
                KeepSystemBarIcons()
                ProvideTextScale {
                    DropdownMenu(
                        state = menu,
                        button = anchor,
                        items = items,
                        selectedIndex = items.indexOf(selected).coerceAtLeast(0),
                        onSelected = onSelected,
                        itemContent = itemContent,
                    )
                }
            }
        }
    }
}

/** Shows one of the [items] and is as wide as the widest. */
@Composable
private fun <T> SelectedItem(selected: T, items: List<T>, itemContent: @Composable (T) -> Unit) = Layout(
    content = {
        for (item in items) {
            Box(if (item == selected) Modifier else Modifier.clearAndSetSemantics {}) { itemContent(item) }
        }
    },
) { measurables, constraints ->
    val height = constraints.maxHeight
    val placeables = measurables.map { it.measure(Constraints(maxHeight = height)) }
    layout(placeables.maxOf { it.width }, height) {
        placeables.getOrNull(items.indexOf(selected))?.let {
            it.place(0, Alignment.CenterVertically.align(it.height, height))
        }
    }
}

/**
 * The open menu. As Flutter's route it covers the whole window and closes with a tap beside it. The menu
 * then only is where [dropdownMenuPlace] puts it.
 */
@Composable
private fun <T> DropdownMenu(
    state: DropdownMenuState,
    button: IntRect,
    items: List<T>,
    selectedIndex: Int,
    onSelected: (T) -> Unit,
    itemContent: @Composable (T) -> Unit,
) {
    LaunchedEffect(state) { state.appear() }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Around the window and not the menu, whose shadow it would cut off.
            .graphicsLayer { alpha = state.opacity },
    ) {
        Barrier(state::close)
        val place = with(LocalDensity.current) {
            dropdownMenuPlace(button.top, button.height, constraints.maxHeight, items.size, selectedIndex)
        }
        val scroll = remember { ScrollState(place.scroll) }
        val selectedFocus = remember { FocusRequester() }
        LaunchedEffect(selectedFocus) { selectedFocus.requestFocus() }
        // With a keyboard the item that has the focus is marked instead of the selected one.
        val isTouched = LocalInputModeManager.current.inputMode == InputMode.Touch
        val scrollBarColor = if (ThemeExtras.isDark) Color(0xFFCCCCCC) else Color(0xFFBCBCBC)
        Box(
            Modifier
                .overButton(button, place)
                // A tap beside the items does not close the menu.
                .pointerInput(Unit) { detectTapGestures {} },
        ) {
            GrowingSurface(state, selectedIndex)
            Column(
                Modifier
                    .drawWithContent {
                        drawContent()
                        drawScrollBar(scroll, scrollBarColor.copy(alpha = state.progress))
                    }
                    .verticalScroll(scroll, overscrollEffect = null)
                    .padding(vertical = dropdownMenuPadding),
            ) {
                DropdownTextStyle {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == selectedIndex
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(dropdownItemHeight)
                                .graphicsLayer {
                                    alpha = if (isSelected) 1f else state.itemOpacity(index, items.size)
                                }
                                .background(
                                    if (isSelected && isTouched) ThemeExtras.focusColor else Color.Transparent,
                                )
                                .then(if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier)
                                .clickable(
                                    enabled = !state.isClosing,
                                    role = Role.Button,
                                    onClick = {
                                        state.close()
                                        onSelected(item)
                                    },
                                )
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) { itemContent(item) }
                    }
                }
            }
        }
    }
}

/** Wider than the [button], so that the texts of both are in the same place. */
private fun Modifier.overButton(button: IntRect, place: DropdownMenuPlace): Modifier =
    layout { measurable, constraints ->
        val left = button.left - 16.dp.roundToPx()
        val width = minOf(button.right + 24.dp.roundToPx() - left, constraints.maxWidth)
        val menu = measurable.measure(Constraints.fixed(width, place.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            menu.place(left.coerceIn(0, constraints.maxWidth - width), place.top)
        }
    }

/** The background of the menu, which begins at the selected item and grows up and down. */
@Composable
private fun GrowingSurface(state: DropdownMenuState, selectedIndex: Int) {
    val shape = RoundedCornerShape(2.dp)
    val growing = Modifier.layout { measurable, constraints ->
        val height = constraints.maxHeight
        val item = dropdownItemHeight.roundToPx()
        val firstTop = (dropdownMenuPadding.roundToPx() + selectedIndex * item)
            .coerceAtMost(maxOf(height - item, 0))
        val firstBottom = minOf(firstTop + item, height)
        val top = (firstTop * (1 - state.growth)).toInt()
        val bottom = height - ((height - firstBottom) * (1 - state.growth)).toInt()
        val surface = measurable.measure(Constraints.fixed(constraints.maxWidth, bottom - top))
        layout(constraints.maxWidth, height) { surface.place(0, top) }
    }
    val raised = dropdownShadows.fold(growing) { modifier, shadow -> modifier.dropShadow(shape, shadow) }
    Box(raised.background(MaterialTheme.colorScheme.surface, shape))
}

/** Flutter's `kElevationToShadow[8]`. */
private val dropdownShadows = listOf(
    Shadow(radius = 5.dp, color = Color(0x33000000), spread = (-3).dp, offset = DpOffset(0.dp, 5.dp)),
    Shadow(radius = 10.dp, color = Color(0x24000000), spread = 1.dp, offset = DpOffset(0.dp, 8.dp)),
    Shadow(radius = 14.dp, color = Color(0x1F000000), spread = 2.dp, offset = DpOffset(0.dp, 3.dp)),
)

private fun DrawScope.drawScrollBar(scroll: ScrollState, color: Color) {
    val hidden = scroll.maxValue
    if (hidden == 0 || hidden == Int.MAX_VALUE) return
    val length = maxOf(size.height * size.height / (size.height + hidden), 48.dp.toPx())
    val top = (size.height - length) * scroll.value / hidden
    val width = 4.dp.toPx()
    drawRect(color, Offset(size.width - width, top), Size(width, length))
}

@Composable
private fun DropdownTextStyle(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalTextStyle provides textStyle(TextRole.TitleMedium),
    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
    content = content,
)

@Composable
private fun CloseWhenRotated(onClose: () -> Unit) {
    val orientation = LocalConfiguration.current.orientation
    val first = remember { orientation }
    LaunchedEffect(orientation) { if (orientation != first) onClose() }
}

/** The window of the menu covers the system bars, whose icons Android would make light for it. */
@Composable
private fun KeepSystemBarIcons() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val icons = LocalActivity.current?.window?.insetsController?.systemBarsAppearance ?: return
    val view = LocalView.current
    SideEffect {
        view.windowInsetsController?.setSystemBarsAppearance(
            icons,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
        )
    }
}

private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ) = IntOffset.Zero
}
