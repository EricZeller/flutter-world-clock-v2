package de.ericz.worldclockv2.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import kotlin.math.roundToInt

/** Shrinks [content] until it fits, like Flutter's `FittedBox` with `BoxFit.scaleDown`. */
@Composable
fun FitScaleDown(
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { measurables, constraints ->
    val child = measurables.single().measure(Constraints())
    val scale = minOf(
        1f,
        constraints.maxWidth / child.width.coerceAtLeast(1).toFloat(),
        constraints.maxHeight / child.height.coerceAtLeast(1).toFloat(),
    )
    val size = IntSize((child.width * scale).roundToInt(), (child.height * scale).roundToInt())
    val width = constraints.constrainWidth(size.width)
    val height = constraints.constrainHeight(size.height)
    layout(width, height) {
        val position = alignment.align(size, IntSize(width, height), layoutDirection)
        if (scale == 1f) {
            child.place(position)
        } else {
            child.placeWithLayer(position) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}
