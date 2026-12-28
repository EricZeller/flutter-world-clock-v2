package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.ThemeExtras

/** Tells the user something, with a button to close it. */
@Composable
fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) = AppDialog(
    onDismiss = onDismiss,
    title = { Text(title) },
    content = if (text.isEmpty()) null else ({ Text(text) }),
    actions = { ElevatedButton(onClick = withClickSound(onDismiss)) { Text("OK") } },
)

/**
 * Flutter's `AlertDialog`, opened like with `showDialog`: as wide as its content needs, but at
 * least 280 dp wide and 40 dp away from the sides. The [actions] are in a row at the end, or below
 * each other if they are too wide for that.
 */
@Composable
fun AppDialog(
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: (@Composable () -> Unit)? = null,
) {
    TrackModal(onDismiss)
    val isDark = ThemeExtras.isDark
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect {
            window.setDimAmount(SCRIM_OPACITY)
            window.setWindowAnimations(R.style.DialogAnimation)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
        ProvideTextScale {
            CompositionLocalProvider(LocalPageInsets provides WindowInsets(0)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                        .safeDrawingPadding()
                        .padding(horizontal = 40.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { DialogSurface(title, content, actions) }
            }
        }
    }
}

private const val SCRIM_OPACITY = 0.54f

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
        Slot(
            style = typography.headlineSmall,
            modifier = Modifier.padding(side, side, side, if (content == null) 20.dp else 0.dp),
            content = title,
        )
        if (content != null) {
            Slot(
                style = typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false).padding(side, 16.dp, side, 24.dp),
                content = content,
            )
        }
        Actions(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp), actions)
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
private fun scaledPadding(padding: Dp): Dp {
    val textScale = with(LocalDensity.current) { 14.sp.toDp() } / 14.dp
    return padding * (1 - (textScale.coerceIn(1f, 2f) - 1) * 2 / 3)
}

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
