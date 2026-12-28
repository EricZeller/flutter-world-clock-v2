package de.ericz.worldclockv2.ui.components

import android.icu.text.BreakIterator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.maxTextLength
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.scaledWithText
import de.ericz.worldclockv2.ui.theme.textStyle
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.dropWhile

/** Where an [AppTextField] has its line. */
enum class FieldBorder { Outline, Underline }

/**
 * Flutter's `TextField` with a single line, laid out, colored and animated like its
 * `InputDecoration`, which Material's fields for Compose differ from.
 *
 * The [label] is in the place of the text until there is one or the field is used, then above it.
 * The [hint] is shown in an empty field once the label is above. Below the field is the [helper]
 * text, the [error] instead if there is one, and how much of the [maxLength] is used.
 *
 * What is typed is in [state]: read `state.text`, or collect it with `snapshotFlow`. "Done" on the
 * keyboard leaves the field and calls [onDone].
 *
 * @param leadingIconName read by screen readers on its own, not as a part of the field
 * @param labelMaxLines a label of more than one line is not cut off with an ellipsis
 * @param verticalPadding above and below the text of a field with [FieldBorder.Underline]
 * @param trailingPadding around the [trailingIcon], which is a button of 48 dp
 * @param focusedErrorWidth of the line while the field is used and has an [error]
 * @param semantics what screen readers get to know besides the texts
 * @param onTap called for each tap on the field, but not for one on the [trailingIcon]
 */
@Composable
fun AppTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    border: FieldBorder = FieldBorder.Outline,
    label: String? = null,
    hint: String? = null,
    helper: String? = null,
    error: String? = null,
    maxLength: Int? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    leadingIconName: String? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    labelMaxLines: Int = 1,
    helperMaxLines: Int = 1,
    verticalPadding: Dp = 8.dp,
    trailingPadding: Dp = 0.dp,
    focusedErrorWidth: Dp = 2.dp,
    semantics: SemanticsPropertyReceiver.() -> Unit = {},
    onTap: (() -> Unit)? = null,
    onDone: () -> Unit = {},
) {
    val interactions = remember { MutableInteractionSource() }
    val isFocused by interactions.collectIsFocusedAsState()
    val isHovered by interactions.collectIsHoveredAsState()
    // A name from a backup can be longer than one that is typed.
    val isTooLong = maxLength != null && countCharacters(state.text) > maxLength
    val shownError = error ?: "".takeIf { isTooLong }
    val look = fieldLook(enabled, isFocused, isHovered, isError = shownError != null, focusedErrorWidth)
    val focusManager = LocalFocusManager.current
    val keyboard = rememberKeyboardUse(isFocused)
    val description = listOfNotNull(label, hint.takeIf { label == null || isFocused }).joinToString(", ")

    val field = @Composable {
        BasicTextField(
            state = state,
            modifier = Modifier
                .then(if (onTap == null) Modifier else Modifier.observeTaps(onTap))
                .then(CaretMargin)
                .semantics {
                    if (description.isNotEmpty()) hintText = description
                    if (error != null) error(error)
                    semantics()
                },
            enabled = enabled,
            readOnly = keyboard.isReadOnly,
            inputTransformation = remember(maxLength) {
                if (maxLength == null) NoLineBreaks else NoLineBreaks.then(MaxLength(maxLength))
            },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = look.text),
            keyboardOptions = doneAction.merge(keyboardOptions).copy(showKeyboardOnFocus = keyboard.opensWithFocus),
            onKeyboardAction = {
                focusManager.clearFocus()
                onDone()
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            interactionSource = interactions,
            cursorBrush = SolidColor(look.caret),
            decorator = { input ->
                FieldDecoration(
                    isLabelAbove = isFocused || state.text.isNotEmpty(),
                    look = look,
                    border = border,
                    trailingWidth = if (trailingIcon == null) 0.dp else 48.dp + trailingPadding * 2,
                    verticalPadding = verticalPadding,
                    leading = leadingIcon?.let { { LeadingIcon(leadingIconName, look.leadingIcon, it) } },
                    label = label?.let {
                        {
                            val isAbove = isFocused || state.text.isNotEmpty()
                            Label(it, labelMaxLines, look.label, isAbove, shownError)
                        }
                    },
                    hint = hint?.let {
                        { Hint(it, look.helper, state.text.isEmpty() && (label == null || isFocused)) }
                    },
                    below = { TextBelow(helper, helperMaxLines, look.helper, shownError) },
                    counter = maxLength?.let {
                        { Counter(countCharacters(state.text), it, isFocused, look.counter) }
                    },
                    input = { Input(isFocused, input) },
                )
            },
        )
    }
    // Beside the field and not in it, so that a tap on the icon is no tap on the field.
    val icon = @Composable {
        if (trailingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides look.trailingIcon, content = trailingIcon)
        }
    }
    Layout(contents = listOf(field, icon), modifier = modifier) { (fieldSlot, iconSlot), constraints ->
        val placedField = fieldSlot.single().measure(
            if (constraints.hasBoundedWidth) constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
            else constraints,
        )
        val placedIcon = iconSlot.firstOrNull()?.measure(Constraints())
        layout(placedField.width, placedField.height) {
            placedField.place(0, 0)
            placedIcon?.place(
                x = placedField.width - placedIcon.width - trailingPadding.roundToPx(),
                y = (placedField[FieldBoxBottom] - placedIcon.height) / 2,
            )
        }
    }
}

private val doneAction = KeyboardOptions(imeAction = ImeAction.Done)

/** When a field may open the keyboard. */
private class KeyboardUse {
    var isReadOnly by mutableStateOf(false)
    var opensWithFocus by mutableStateOf(true)
}

/**
 * Whoever returns to the app finds the field still in use, but the keyboard closed until a tap, as in
 * Flutter. Compose opens it again, even if it was closed before. So the field gives it up when the window is
 * left, and does not ask for it again as long as it [isFocused].
 *
 * It is read-only just until Compose has noticed: the menu of a right click is a window of its own as well,
 * and can only cut what can be changed.
 */
@Composable
private fun rememberKeyboardUse(isFocused: Boolean): KeyboardUse {
    val use = remember { KeyboardUse() }
    val window = LocalWindowInfo.current
    val currentIsFocused by rememberUpdatedState(isFocused)
    LaunchedEffect(window) {
        // The window of a new dialog gets the focus after its field.
        snapshotFlow { window.isWindowFocused }.dropWhile { !it }.collect { isWindowFocused ->
            if (isWindowFocused || !currentIsFocused) return@collect
            use.opensWithFocus = false
            use.isReadOnly = true
            repeat(2) { withFrameNanos {} }
            use.isReadOnly = false
        }
    }
    LaunchedEffect(isFocused) { if (!isFocused) use.opensWithFocus = true }
    return use
}

private const val CHANGE_MILLIS = 167

private fun <T> changeAnimation(): AnimationSpec<T> = tween(CHANGE_MILLIS, easing = FastOutSlowInEasing)

private class FieldLook(
    val text: Color,
    val caret: Color,
    val label: Color,
    val leadingIcon: Color,
    val trailingIcon: Color,
    val helper: Color,
    val counter: Color,
    val line: Color,
    val lineWidth: Dp,
)

@Composable
private fun fieldLook(
    isEnabled: Boolean,
    isFocused: Boolean,
    isHovered: Boolean,
    isError: Boolean,
    focusedErrorWidth: Dp,
): FieldLook {
    val colors = MaterialTheme.colorScheme
    val disabled = colors.onSurface.copy(alpha = 0.38f)
    fun ifEnabled(color: Color) = if (isEnabled) color else disabled
    val error = if (isHovered && !isFocused) colors.onErrorContainer else colors.error
    return FieldLook(
        text = ifEnabled(colors.onSurface),
        caret = if (isError) colors.error else colors.primary,
        label = ifEnabled(if (isError) error else if (isFocused) colors.primary else colors.onSurfaceVariant),
        leadingIcon = ifEnabled(colors.onSurfaceVariant),
        trailingIcon = ifEnabled(if (isError) error else colors.onSurfaceVariant),
        helper = ifEnabled(colors.onSurfaceVariant),
        counter = if (isError) colors.error else ifEnabled(colors.onSurfaceVariant),
        line = when {
            !isEnabled -> colors.onSurface.copy(alpha = 0.12f)
            isError -> error
            isFocused -> colors.primary
            isHovered -> colors.onSurface
            else -> colors.outline
        },
        lineWidth = if (!isEnabled || !isFocused) 1.dp else if (isError) focusedErrorWidth else 2.dp,
    )
}

/** Arranges what is around the text itself, the [input]. */
@Composable
private fun FieldDecoration(
    isLabelAbove: Boolean,
    look: FieldLook,
    border: FieldBorder,
    trailingWidth: Dp,
    verticalPadding: Dp,
    leading: (@Composable () -> Unit)?,
    label: (@Composable () -> Unit)?,
    hint: (@Composable () -> Unit)?,
    below: @Composable () -> Unit,
    counter: (@Composable () -> Unit)?,
    input: @Composable () -> Unit,
) {
    val labelShare = animateFloatAsState(if (isLabelAbove) 1f else 0f, changeAnimation(), label = "label")
    val labelWidth = remember { mutableIntStateOf(0) }
    val lineColor by animateColorAsState(look.line, changeAnimation(), label = "line")
    val lineWidth by animateDpAsState(look.lineWidth, changeAnimation(), label = "line width")
    val nothing = @Composable {}
    val line = @Composable {
        Box(
            Modifier.drawBehind {
                // Whole pixels, as Flutter draws it.
                val width = lineWidth.roundToPx().coerceAtLeast(1).toFloat()
                when (border) {
                    FieldBorder.Underline -> drawUnderline(lineColor, width)
                    FieldBorder.Outline ->
                        drawOutline(lineColor, width, labelWidth.intValue, labelShare.value)
                }
            },
        )
    }
    Layout(
        // In the order of FieldSlot.
        contents = listOf(
            line, leading ?: nothing, label ?: nothing, hint ?: nothing, input, below, counter ?: nothing,
        ),
        measurePolicy = TextFieldLayout(
            border = border,
            verticalPadding = verticalPadding,
            labelHeight = scaledWithText(16f),
            trailingWidth = trailingWidth,
            lineWidth = look.lineWidth,
            labelShare = labelShare,
            labelWidth = labelWidth,
        ),
    )
}

private fun DrawScope.drawUnderline(color: Color, width: Float) =
    drawRect(color, topLeft = Offset(0f, size.height - width), size = Size(size.width, width))

/** Leaves a gap for the label once that is on the line. */
private fun DrawScope.drawOutline(color: Color, width: Float, labelWidth: Int, labelShare: Float) {
    val gapStart = 12.dp.toPx()
    val gap = if (labelWidth == 0) 0f else (labelWidth * LABEL_SCALE + 8.dp.toPx()) * labelShare
    clipRect(gapStart, 0f, gapStart + gap, 2 * width, ClipOp.Difference) {
        drawRoundRect(
            color = color,
            topLeft = Offset(width / 2, width / 2),
            size = Size(size.width - width, size.height - width),
            cornerRadius = CornerRadius(4.dp.toPx() - width / 2),
            style = Stroke(width),
        )
    }
}

@Composable
private fun LeadingIcon(name: String?, color: Color, icon: @Composable () -> Unit) = Box(
    modifier = Modifier
        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .then(
            if (name == null) Modifier
            else Modifier.semantics(mergeDescendants = true) {
                contentDescription = name
                role = Role.Image
            },
        ),
    contentAlignment = Alignment.Center,
) { CompositionLocalProvider(LocalContentColor provides color, content = icon) }

@Composable
private fun Label(text: String, maxLines: Int, color: Color, isAbove: Boolean, error: String?) {
    val shownColor by animateColorAsState(color, changeAnimation(), label = "label color")
    val shake = remember { Animatable(1f) }
    var lastError by remember { mutableStateOf(error) }
    LaunchedEffect(error) {
        val isNew = error != null && error != lastError
        lastError = error
        if (!isNew || !isAbove) return@LaunchedEffect
        shake.snapTo(0f)
        shake.animateTo(1f, tween(CHANGE_MILLIS, easing = LinearEasing))
    }
    Text(
        text = text,
        modifier = Modifier
            .graphicsLayer { translationX = shakeOffset(shake.value) * 4.dp.toPx() }
            // Screen readers get it as the hint of the field.
            .semantics { hideFromAccessibility() },
        color = shownColor,
        overflow = if (maxLines == 1) TextOverflow.Ellipsis else TextOverflow.Clip,
        maxLines = maxLines,
        style = textStyle(TextRole.BodyLarge, height = 1f),
    )
}

/** Where the label is on its way to the left, to the right and back when an error appears. */
private fun shakeOffset(share: Float): Float = when {
    share <= 0.25f -> -share
    share < 0.75f -> share - 0.5f
    else -> (1 - share) * 4
}

/** Measured even if it is not shown: it makes a dialog as wide as it needs. */
@Composable
private fun Hint(text: String, color: Color, isShown: Boolean) = Text(
    text = text,
    modifier =
        if (isShown) Modifier.semantics { hideFromAccessibility() }
        else Modifier.alpha(0f).clearAndSetSemantics {},
    color = color,
    overflow = TextOverflow.Ellipsis,
    maxLines = 1,
    style = MaterialTheme.typography.bodyLarge,
)

/** Stays in view when the field is entered and while the keyboard opens. */
@Composable
private fun Input(isFocused: Boolean, input: @Composable () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(isFocused, keyboard, density) {
        if (!isFocused) return@LaunchedEffect
        snapshotFlow { keyboard.getBottom(density) }.collectLatest {
            requester.bringIntoView()
            // Once more when what is around has made way for the keyboard, which can come in one step.
            repeat(2) { withFrameNanos {} }
            requester.bringIntoView()
        }
    }
    Box(Modifier.bringIntoViewRequester(requester), propagateMinConstraints = true) { input() }
}

/** The [error] slides in over the [helper] text and fades out when that returns. */
@Composable
private fun TextBelow(helper: String?, helperMaxLines: Int, helperColor: Color, error: String?) {
    val errorShare by animateFloatAsState(
        targetValue = if (error == null) 0f else 1f,
        animationSpec = tween(CHANGE_MILLIS, easing = LinearEasing),
        label = "error",
    )
    val lastError = remember { mutableStateOf("") }
    if (error != null) lastError.value = error
    val isErrorShown = error != null || helper != null && errorShare > 0f
    if (helper == null && !isErrorShown) return
    Box(
        Modifier
            // Where a dialog has too little room, its last line is cut off instead of left out.
            .clipToBounds()
            .wrapContentHeight(Alignment.Top, unbounded = true)
            // Read on its own, not as a part of the field.
            .semantics(mergeDescendants = true) {
                if (error != null) liveRegion = LiveRegionMode.Polite
            },
    ) {
        if (helper != null && errorShare < 1f) {
            Text(
                text = helper,
                modifier = Modifier.alpha(1 - errorShare),
                color = helperColor,
                overflow = TextOverflow.Ellipsis,
                maxLines = helperMaxLines,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (isErrorShown) {
            Text(
                text = lastError.value,
                modifier = Modifier.graphicsLayer {
                    alpha = errorShare
                    translationY = (errorShare - 1) * size.height / 4
                },
                color = MaterialTheme.colorScheme.error,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun Counter(length: Int, maxLength: Int, isFocused: Boolean, color: Color) {
    val remaining = (maxLength - length).coerceAtLeast(0)
    val description =
        if (remaining == 0) stringResource(R.string.no_characters_remaining)
        else pluralStringResource(R.plurals.characters_remaining, remaining, "$remaining")
    Text(
        text = "$length/$maxLength",
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            if (isFocused) liveRegion = LiveRegionMode.Polite
        },
        color = color,
        maxLines = 1,
        style = MaterialTheme.typography.bodySmall,
    )
}

/**
 * Tells about taps, which the field itself uses up. The second of two quick ones, which selects a
 * word, does not count, nor does a right click.
 */
@Composable
private fun Modifier.observeTaps(onTap: () -> Unit): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        var lastTap: Long? = null
        awaitEachGesture {
            awaitFirstDown(pass = PointerEventPass.Initial)
            if (currentEvent.buttons.isSecondaryPressed) return@awaitEachGesture
            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                waitForUpOrCancellation(PointerEventPass.Initial)
            } ?: return@awaitEachGesture
            val isDoubleTap = lastTap?.let { up.uptimeMillis - it < viewConfiguration.doubleTapTimeoutMillis }
            lastTap = up.uptimeMillis
            if (isDoubleTap != true) currentOnTap()
        }
    }
}

/**
 * Keeps a bit above the caret and its handle below it in view as well. When the field gets the focus,
 * Compose asks for all of it, but Flutter only for the text, which [Input] does.
 */
private data object CaretMargin : ModifierNodeElement<CaretMarginNode>() {
    override fun create() = CaretMarginNode()
    override fun update(node: CaretMarginNode) = Unit
    override fun InspectorInfo.inspectableProperties() {
        name = "caretMargin"
    }
}

private class CaretMarginNode : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(childCoordinates: LayoutCoordinates, boundsProvider: () -> Rect?) =
        bringIntoView {
            val caret = boundsProvider()
            if (caret == null || !isAttached || !childCoordinates.isAttached) return@bringIntoView null
            val field = requireLayoutCoordinates()
            if (caret.size == field.size.toSize()) return@bringIntoView null
            val child = field.localBoundingBoxOf(childCoordinates, clipBounds = false)
            val density = requireDensity().density
            val bounds = caret.translate(child.topLeft)
            bounds.copy(top = bounds.top - 20 * density, bottom = bounds.bottom + 39 * density)
        }
}

/** Drops the line breaks of a pasted text. A field with a single line would only hide them. */
private object NoLineBreaks : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        for (index in length - 1 downTo 0) if (charAt(index) == '\n') delete(index, index + 1)
    }
}

/**
 * Takes no more characters, as people see them, than [max]. A full field stays as it is, and what is
 * too much of a pasted text is cut off.
 */
private data class MaxLength(private val max: Int) : InputTransformation {
    override fun SemanticsPropertyReceiver.applySemantics() {
        maxTextLength = max
    }

    override fun TextFieldBuffer.transformInput() {
        val text = asCharSequence().toString()
        if (countCharacters(text) <= max) return
        if (originalSelection.collapsed && countCharacters(originalText) == max) {
            revertAllChanges()
        } else {
            replace(endOfCharacters(text, max), length, "")
        }
    }
}

private fun countCharacters(text: CharSequence): Int {
    val breaks = characterBreaks(text)
    var count = 0
    while (breaks.next() != BreakIterator.DONE) count++
    return count
}

private fun endOfCharacters(text: CharSequence, count: Int): Int {
    val breaks = characterBreaks(text)
    repeat(count) { breaks.next() }
    return breaks.current()
}

private fun characterBreaks(text: CharSequence): BreakIterator =
    BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(text.toString()) }
