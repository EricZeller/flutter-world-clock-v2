package de.ericz.worldclockv2.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first

/**
 * A text field in an [AppDialog] with a menu below it that lists what matches the text, like Flutter's
 * `DropdownMenu` with `enableFilter`. How it reacts is up to its [state].
 *
 * @param scroll of the dialog's content. When it moves or the window changes its size, the menu
 *   closes, but not when the field only makes way for the keyboard.
 * @param maxMenuHeight read when the menu is laid out, so it can follow the keyboard
 * @param entryIcon before the label of an entry, 28 dp wide
 */
@Composable
fun SearchableDropdown(
    state: SearchableDropdownState,
    label: String,
    scroll: ScrollState,
    maxMenuHeight: () -> Dp,
    leadingIcon: @Composable () -> Unit,
    enabled: Boolean = true,
    helper: String? = null,
    helperMaxLines: Int = 1,
    error: String? = null,
    entryIcon: (@Composable (DropdownEntry) -> Unit)? = null,
) {
    val host = LocalMenuHost.current
    val bounds = remember { DropdownBounds() }
    val keyTarget = remember { KeyTarget() }
    LaunchedEffect(state) { snapshotFlow { state.field.text.toString() }.collect { state.onFieldChange() } }
    CloseWhenMoved(state, scroll)

    Box(
        Modifier
            .onGloballyPositioned { bounds.field = host.boundsOf(it) }
            .onPreviewKeyEvent { state.onKey(it, isInField = !keyTarget.hasFocus) },
    ) {
        Box(Modifier.takeKeys(keyTarget))
        AppTextField(
            state = state.field,
            border = FieldBorder.Underline,
            label = label,
            labelMaxLines = Int.MAX_VALUE,
            helper = helper,
            helperMaxLines = helperMaxLines,
            error = error,
            enabled = enabled,
            verticalPadding = 12.dp,
            leadingIcon = leadingIcon,
            trailingPadding = 4.dp,
            trailingIcon = {
                Arrow(isOpen = state.isOpen, enabled) {
                    state.toggle()
                    if (state.isOpen) keyTarget.requestFocus()
                }
            },
            semantics = {
                val toggle = {
                    if (state.isOpen) state.close() else state.open()
                    true
                }
                if (state.isOpen) collapse(action = toggle) else expand(action = toggle)
            },
            onTap = if (enabled) state::toggle else null,
            onDone = state::submit,
        )
    }
    if (state.isOpen) {
        TrackModal(state::close)
        BackHandler(onBack = state::close)
        ShowMenu(contains = bounds::contain, onPressBeside = state::close) {
            DropdownMenu(state, bounds, maxMenuHeight, entryIcon)
        }
    }
}

@Composable
private fun Arrow(isOpen: Boolean, enabled: Boolean, onClick: () -> Unit) = IconButton(
    onClick = onClick,
    modifier = Modifier.semantics { selected = isOpen },
    enabled = enabled,
) {
    Icon(
        painterResource(if (isOpen) R.drawable.ic_arrow_drop_up else R.drawable.ic_arrow_drop_down),
        contentDescription = null,
    )
}

/**
 * The up and down keys are for the menu even if it is closed, so that they do not leave the field. With
 * shift, ctrl or alt the field selects text or moves the caret. It has no command for them with the meta key.
 */
private fun SearchableDropdownState.onKey(event: KeyEvent, isInField: Boolean): Boolean {
    if (event.key == Key.DirectionDown || event.key == Key.DirectionUp) {
        if (event.isMetaPressed) return true
        if (event.isShiftPressed || event.isCtrlPressed || event.isAltPressed) return !isInField
    }
    val action: () -> Unit = when (event.key) {
        Key.DirectionDown -> ({ move(1) })
        Key.DirectionUp -> ({ move(-1) })
        Key.Escape -> if (isOpen) this::close else return false
        // The field has it as the action of the keyboard.
        Key.Enter, Key.NumPadEnter -> if (isInField) return false else this::submit
        else -> return false
    }
    if (event.type == KeyEventType.KeyDown) action()
    return true
}

/**
 * Takes the focus where nothing on the screen shows it, so that the keys work and no keyboard comes up:
 * after a tap on the arrow and for a page that opens. The tab key passes it by.
 */
internal class KeyTarget {
    val requester = FocusRequester()
    var hasFocus = false
    var isRequested = false

    fun requestFocus() {
        isRequested = true
        requester.requestFocus()
        isRequested = false
    }
}

internal fun Modifier.takeKeys(target: KeyTarget): Modifier = this
    .focusRequester(target.requester)
    .onFocusChanged { target.hasFocus = it.isFocused }
    .focusProperties { canFocus = target.isRequested || target.hasFocus }
    .focusTarget()

@Composable
private fun CloseWhenMoved(state: SearchableDropdownState, scroll: ScrollState) {
    val window = LocalWindowInfo.current
    LaunchedEffect(state, window) { snapshotFlow { window.containerSize }.drop(1).collect { state.close() } }

    // The keyboard makes the dialog lower, whose content then scrolls to the field.
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    var restingKeyboard by remember {
        mutableIntStateOf(Snapshot.withoutReadObservation { keyboard.getBottom(density) })
    }
    LaunchedEffect(keyboard, density, scroll) {
        snapshotFlow { keyboard.getBottom(density) }.collectLatest { height ->
            delay(KEYBOARD_STEP_MILLIS)
            snapshotFlow { scroll.isScrollInProgress }.first { !it }
            restingKeyboard = height
        }
    }
    LaunchedEffect(state, scroll, keyboard, density) {
        snapshotFlow {
            state.isOpen && scroll.isScrollInProgress && keyboard.getBottom(density) == restingKeyboard
        }.collect { if (it) state.close() }
    }
}

/** Longer than from one step of the keyboard to the next, and until the scrolling it leads to begins. */
private const val KEYBOARD_STEP_MILLIS = 200L

/** Where a dropdown and its menu are in the [MenuHost]. */
private class DropdownBounds {
    var field: Rect by mutableStateOf(Rect.Zero)
    var menu: IntRect = IntRect.Zero

    fun contain(position: Offset): Boolean =
        position in field || position.x >= menu.left && position.x < menu.right &&
            position.y >= menu.top && position.y < menu.bottom
}

@Composable
private fun DropdownMenu(
    state: SearchableDropdownState,
    bounds: DropdownBounds,
    maxHeight: () -> Dp,
    entryIcon: (@Composable (DropdownEntry) -> Unit)?,
) {
    val insets = WindowInsets.safeDrawing
    val entriesWidth = entriesWidth(state.shown, hasIcon = entryIcon != null)
    Layout({ MenuPanel(state, entryIcon) }, Modifier.fillMaxSize()) { (panel), constraints ->
        val screen = IntSize(constraints.maxWidth, constraints.maxHeight)
        val field = bounds.field.roundToIntRect()
        val width = max(field.width, entriesWidth).coerceAtMost(screen.width)
        val menu = panel.measure(
            Constraints(minWidth = width, maxWidth = width, maxHeight = maxHeight().roundToPx()),
        )
        val space = IntRect(
            left = insets.getLeft(this, layoutDirection),
            top = insets.getTop(this),
            right = screen.width - insets.getRight(this, layoutDirection),
            bottom = screen.height - insets.getBottom(this),
        )
        val size = IntSize(menu.width, menu.height)
        val position = menuPosition(field, size, space)
        layout(screen.width, screen.height) {
            menu.place(position)
            bounds.menu = IntRect(position, size)
        }
    }
}

/**
 * Below the [field], or above it if there is only room there, or else as far down as it fits into the
 * [space] between the system bars and the keyboard.
 */
internal fun menuPosition(field: IntRect, menu: IntSize, space: IntRect): IntOffset {
    val above = field.top - menu.height
    return IntOffset(
        x = field.left.coerceAtMost(space.right - menu.width).coerceAtLeast(space.left),
        y = when {
            menu.height >= space.height -> space.top
            field.bottom + menu.height <= space.bottom -> field.bottom
            above >= space.top -> above
            else -> space.bottom - menu.height
        },
    )
}

/** The width of the widest entry, in pixels. */
@Composable
private fun entriesWidth(entries: List<DropdownEntry>, hasIcon: Boolean): Int {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val label = MaterialTheme.typography.labelLarge
    val comment = MaterialTheme.typography.bodySmall
    return remember(entries, hasIcon, density, label, comment) {
        fun widthOf(text: String, style: TextStyle) =
            if (text.isEmpty()) 0 else measurer.measure(text, style, softWrap = false).size.width
        val texts = entries.maxOfOrNull { max(widthOf(it.label, label), widthOf(it.comment, comment)) } ?: 0
        val spaces = if (hasIcon) listOf(12.dp, 28.dp, 12.dp, 4.dp, 12.dp) else listOf(48.dp, 4.dp, 12.dp)
        with(density) { texts + spaces.sumOf { it.roundToPx() } }
    }
}

@Composable
private fun MenuPanel(state: SearchableDropdownState, entryIcon: (@Composable (DropdownEntry) -> Unit)?) {
    val list = rememberLazyListState()
    LaunchedEffect(state.shown, state.scrollTarget) { state.scrollTarget?.let { list.scrollToItem(it) } }
    val shape = RoundedCornerShape(4.dp)
    val systemBars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val barColor = if (ThemeExtras.isDark) Color(0xFFCCCCCC) else Color(0xFFBCBCBC)
    val keyboard = WindowInsets.ime
    Box(
        Modifier
            .flutterShadow(3.dp, shape)
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            // A tap between the entries is not one on what is below.
            .pointerInput(Unit) { detectTapGestures {} }
            .semantics { isTraversalGroup = true }
            .padding(vertical = 8.dp),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .scrollbar(list, barColor) {
                    val bottom = systemBars.getBottom(this) - keyboard.getBottom(this)
                    systemBars.getTop(this) to bottom.coerceAtLeast(0)
                },
            state = list,
            overscrollEffect = null,
        ) {
            // Without keys, with which the first entry would stay the same one when others match.
            itemsIndexed(state.shown) { index, entry ->
                MenuEntry(entry, isHighlighted = index == state.highlighted, entryIcon) { state.pick(index) }
            }
        }
    }
}

@Composable
private fun MenuEntry(
    entry: DropdownEntry,
    isHighlighted: Boolean,
    icon: (@Composable (DropdownEntry) -> Unit)?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isHighlighted) colors.onSurface.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(
                interactionSource = null,
                indication = ripple(color = colors.onSurface),
                onClick = onClick,
            )
            .heightIn(min = 48.dp)
            .padding(start = if (icon == null) 48.dp else 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon(entry)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.padding(start = 4.dp)) {
            Text(entry.label, color = colors.onSurface, style = typography.labelLarge)
            if (entry.comment.isNotEmpty()) {
                Text(entry.comment, color = colors.onSurfaceVariant, style = typography.bodySmall)
            }
        }
    }
}

/**
 * Flutter's scroll bar on Android, which is always there if there is something to scroll. It leaves as
 * much [space] above and below as the bars of the system take, although the menu is not behind them.
 */
private fun Modifier.scrollbar(
    list: LazyListState,
    color: Color,
    space: Density.() -> Pair<Int, Int>,
): Modifier = drawWithContent {
    drawContent()
    val scroll = list.scrollIndicatorState ?: return@drawWithContent
    val hidden = scroll.contentSize - scroll.viewportSize
    val (above, below) = space()
    val track = size.height - above - below
    if (hidden <= 0 || track <= 0) return@drawWithContent
    val length = (track * track / (scroll.contentSize - above - below))
        .coerceAtLeast(48.dp.toPx())
        .coerceAtMost(track)
    val offset = above + (track - length) * scroll.scrollOffset / hidden
    val width = 4.dp.toPx()
    drawRect(color, topLeft = Offset(size.width - width, offset), size = Size(width, length))
}
