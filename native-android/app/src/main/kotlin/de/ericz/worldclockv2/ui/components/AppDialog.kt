package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import de.ericz.worldclockv2.ui.theme.keepFocusFromFields
import de.ericz.worldclockv2.ui.theme.scaledWithText
import de.ericz.worldclockv2.ui.theme.setSystemBarIcons

/** Tells the user something, with a button to close it. */
@Composable
fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) = AppDialog(
    onDismiss = onDismiss,
    title = { Text(title) },
    actions = {
        Button(onClick = onDismiss, contentPadding = buttonPadding()) { Text(stringResource(R.string.ok)) }
    },
    content = if (text.isEmpty()) null else ({ Text(text, Modifier.verticalScroll(rememberScrollState())) }),
    name = title,
)

/**
 * Flutter's `AlertDialog`, opened like with `showDialog`: as wide as its content needs, but at
 * least 280 dp wide and 40 dp away from the sides. The [actions] are in a row at the end, or below
 * each other if they are too wide for that. Screen readers announce the [name] when it opens. For
 * [isEntry] see [TrackModal].
 */
@Composable
fun AppDialog(
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: (@Composable () -> Unit)? = null,
    name: String = "",
    isEntry: Boolean = false,
) {
    TrackModal(onDismiss, isEntry)
    val isDark = ThemeExtras.isDark
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            windowTitle = name,
            scrimAlpha = SCRIM_ALPHA,
        ),
    ) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect {
            window.setWindowAnimations(R.style.DialogAnimation)
            window.setSystemBarIcons(isDark)
            window.keepFocusFromFields()
        }
        CompositionLocalProvider(LocalPageInsets provides WindowInsets(0)) {
            MenuHost {
                Barrier(onDismiss)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(horizontal = 40.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { DialogSurface(title, content, actions) }
            }
        }
    }
}

/** What is beside a dialog or menu. A tap there closes it, which screen readers offer last. */
@Composable
internal fun Barrier(onDismiss: () -> Unit) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val description = stringResource(R.string.dismiss)
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { currentOnDismiss() } }
            .semantics {
                contentDescription = description
                traversalIndex = 1f
                onClick {
                    currentOnDismiss()
                    true
                }
            },
    )
}

private const val SCRIM_ALPHA = 0.54f

@Composable
private fun DialogSurface(
    title: @Composable () -> Unit,
    content: (@Composable () -> Unit)?,
    actions: @Composable () -> Unit,
) {
    val typography = MaterialTheme.typography
    val side = scaledPadding(24.dp)
    Column(
        Modifier
            .widthIn(min = 280.dp)
            .width(IntrinsicSize.Max)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(28.dp))
            // A tap beside the texts does not close the dialog.
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        // Title and buttons keep their height where there is too little, and stick out below then.
        val fullHeight = Modifier.wrapContentHeight(Alignment.Top, unbounded = true)
        Slot(
            style = typography.headlineSmall,
            modifier = fullHeight.padding(side, side, side, if (content == null) 20.dp else 0.dp),
            content = title,
        )
        if (content != null) {
            Slot(
                style = typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false).padding(side, 16.dp, side, 24.dp),
                content = content,
            )
        }
        Actions(fullHeight.padding(start = 24.dp, end = 24.dp, bottom = 24.dp), actions)
    }
}

@Composable
private fun Slot(style: TextStyle, modifier: Modifier, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTextStyle provides style,
        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
    ) {
        Box(modifier.fillMaxWidth(), propagateMinConstraints = true) { content() }
    }
}

/** The [padding], down to a third of it with large fonts. */
@Composable
@ReadOnlyComposable
private fun scaledPadding(padding: Dp): Dp = padding * (1 - (textScale().coerceIn(1f, 2f) - 1) * 2 / 3)

/**
 * The space beside the text of Flutter's elevated and filled buttons, which is less with large
 * fonts.
 */
@Composable
@ReadOnlyComposable
fun buttonPadding(): PaddingValues {
    val scale = textScale()
    return PaddingValues(
        horizontal = when {
            scale <= 1 -> 24.dp
            scale < 2 -> lerp(24.dp, 12.dp, scale - 1)
            else -> lerp(12.dp, 6.dp, (scale - 2).coerceAtMost(1f))
        },
    )
}

/** The space beside the text of Flutter's text buttons, see [buttonPadding]. */
@Composable
@ReadOnlyComposable
fun textButtonPadding(): PaddingValues {
    val scale = textScale()
    return PaddingValues(
        horizontal = when {
            scale <= 1 -> 12.dp
            scale < 2 -> lerp(12.dp, 8.dp, scale - 1)
            else -> lerp(8.dp, 4.dp, (scale - 2).coerceAtMost(1f))
        },
    )
}

@Composable
@ReadOnlyComposable
private fun textScale(): Float = scaledWithText(14f) / 14.dp

/** Flutter's `OverflowBar`. */
@Composable
private fun Actions(modifier: Modifier, actions: @Composable () -> Unit) =
    Layout(actions, modifier.fillMaxWidth()) { measurables, constraints ->
        val buttons = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val spacing = 8.dp.roundToPx()
        val rowWidth = buttons.sumOf { it.width } + spacing * (buttons.size - 1)
        val isRow = rowWidth <= constraints.maxWidth
        val width = constraints.constrainWidth(rowWidth)
        val height = if (isRow) buttons.maxOf { it.height } else buttons.sumOf { it.height }
        layout(width, height) {
            var x = width - rowWidth
            var y = 0
            for (button in buttons) {
                if (isRow) {
                    button.placeRelative(x, (height - button.height) / 2)
                    x += button.width + spacing
                } else {
                    button.placeRelative(width - button.width, y)
                    y += button.height
                }
            }
        }
    }
