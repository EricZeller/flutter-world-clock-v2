package de.ericz.worldclockv2.ui.components

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The parts of an [AppTextField] in the order [TextFieldLayout] gets them. */
internal enum class FieldSlot { Line, Leading, Label, Hint, Input, Below, Counter }

private typealias FieldSlots<T> = List<List<T>>

/** Where the box of a text field ends, above the texts below it. */
internal val FieldBoxBottom = HorizontalAlignmentLine(::max)

/** The size of a label above the text compared to one in its place. */
internal const val LABEL_SCALE = 0.75f

/**
 * The layout of Flutter's `_RenderDecoration`, of whose slots only [FieldSlot.Line] and [FieldSlot.Input]
 * must have content. As there, only the text, the hint and the icons decide how wide a field wants to be.
 */
internal data class TextFieldLayout(
    private val border: FieldBorder,
    /** Above the label and below the text of an underlined field. */
    private val verticalPadding: Dp,
    /** What an underlined field keeps free for the label above its text. */
    private val labelHeight: Dp,
    /** The width a trailing icon takes, which is placed by others. */
    private val trailingWidth: Dp,
    private val lineWidth: Dp,
    /** How far the label is on its way from the place of the text (0) to above it (1). */
    private val labelShare: State<Float>,
    /** Receives the width of the label, which interrupts an outline. */
    private val labelWidth: MutableIntState,
) : MultiContentMeasurePolicy {
    private val isOutlined = border == FieldBorder.Outline

    /** Beside the text where there is no icon; the last [textGap] of it only beside the text. */
    private val side = if (isOutlined) 16.dp else 0.dp
    private val textGap = if (isOutlined) 4.dp else 0.dp
    private val top = if (isOutlined) 20.dp else verticalPadding
    private val bottom = if (isOutlined) 12.dp else verticalPadding

    override fun MeasureScope.measure(
        measurables: FieldSlots<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        fun slot(slot: FieldSlot) = measurables[slot.ordinal].firstOrNull()
        // A dialog that is as wide as its content first asks for the height without a limit.
        val width =
            if (constraints.hasBoundedWidth) constraints.maxWidth
            else intrinsicWidth(measurables) { maxIntrinsicWidth(Constraints.Infinity) }
        val share = labelShare.value

        fun upTo(maxWidth: Float) =
            Constraints(maxWidth = maxWidth.toWidth(), maxHeight = constraints.maxHeight)

        val leading = slot(FieldSlot.Leading)?.measure(Constraints(maxWidth = width))
        val trailing = trailingWidth.toPx()
        val start = if (leading == null) side.toPx() else leading.width + iconGap.toPx()
        val end = if (trailing == 0f) side.toPx() else trailing + iconGap.toPx()
        val textConstraints = Constraints.fixedWidth((width - start - end).toWidth())
        val input = checkNotNull(slot(FieldSlot.Input)).measure(textConstraints)
        val hint = slot(FieldSlot.Hint)?.measure(textConstraints.copy(maxHeight = constraints.maxHeight))
        val label = slot(FieldSlot.Label)?.measure(upTo(labelSpace(width, leading, share)))
        labelWidth.intValue = label?.width ?: 0

        val counter = slot(FieldSlot.Counter)?.measure(upTo(width.toFloat()))
        val belowSpace = width - 2 * side.toPx() - (counter?.let { it.width + counterGap.toPx() } ?: 0f)
        val below = slot(FieldSlot.Below)?.measure(upTo(belowSpace))
        val belowHeight = max(below?.height ?: 0, counter?.height ?: 0)
        val belowTotal = if (belowHeight == 0) 0f else belowGap.toPx() + belowHeight

        val labelLine = if (label == null || isOutlined) 0f else labelHeight.toPx()
        val around = top.toPx() + labelLine + bottom.toPx()
        val space =
            if (constraints.hasBoundedHeight) max(0f, constraints.maxHeight - belowTotal) else Float.MAX_VALUE
        // In a dialog between a low screen and the keyboard there can be no room at all. The box is only a
        // line then, and the text is above it, by a quarter of what is missing.
        val inputHeight = input.height.toFloat().coerceAtMost(max(0f, space - around))
        val textHeight = max(inputHeight, hint?.height?.toFloat() ?: 0f)
        val content = around + max(textHeight, input[FirstBaseline].toFloat())
        val wanted = maxOf(content, leading?.height?.toFloat() ?: 0f, trailing, minHeight.toPx())
        val boxHeight = min(wanted, space)
        val inputY =
            if (isOutlined) (boxHeight - textHeight) / 2 - max(0f, content - space) / 4
            else top.toPx() + labelLine + (boxHeight - content) / 2
        val line =
            checkNotNull(slot(FieldSlot.Line)).measure(Constraints.fixed(width, boxHeight.roundToInt()))

        val height = constraints.constrainHeight((boxHeight + belowTotal).roundToInt())
        return layout(width, height, mapOf(FieldBoxBottom to boxHeight.roundToInt())) {
            line.place(0, 0)
            leading?.place(0, ((boxHeight - leading.height) / 2).roundToInt())
            if (label != null) placeLabel(label, start, boxHeight, share)
            hint?.place(start.roundToInt(), inputY.roundToInt())
            input.place(start.roundToInt(), inputY.roundToInt())
            val belowY = (boxHeight + belowGap.toPx()).roundToInt()
            below?.place(side.roundToPx(), belowY)
            counter?.place((width - side.toPx() - counter.width).roundToInt(), belowY)
        }
    }

    /** From the middle of the field up to the line of an outline or to above the text. */
    private fun Placeable.PlacementScope.placeLabel(
        label: Placeable,
        start: Float,
        boxHeight: Float,
        share: Float,
    ) {
        val middle = (boxHeight - label.height) / 2
        val above = if (isOutlined) (lineWidth.toPx() - label.height * LABEL_SCALE) / 2 else top.toPx()
        label.placeWithLayer(0, 0) {
            translationX = lerp(start, if (isOutlined) side.toPx() else start, share)
            translationY = lerp(middle, above, share)
            scaleX = lerp(1f, LABEL_SCALE, share)
            scaleY = scaleX
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }

    /** The label above the text has more room, as its letters are smaller. */
    private fun Density.labelSpace(width: Int, leading: Placeable?, share: Float): Float {
        val lineSide = (side - textGap).toPx()
        val trailing = trailingWidth.toPx()
        val end = when {
            trailing == 0f -> lineSide
            // It ends above the icon then.
            isOutlined -> lerp(trailing, lineSide, share)
            else -> trailing
        }
        val space = width - 2 * textGap.toPx() - (leading?.width?.toFloat() ?: lineSide) - end
        return space * lerp(1f, 1 / LABEL_SCALE, share)
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: FieldSlots<IntrinsicMeasurable>,
        height: Int,
    ) = intrinsicWidth(measurables) { minIntrinsicWidth(height) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: FieldSlots<IntrinsicMeasurable>,
        height: Int,
    ) = intrinsicWidth(measurables) { maxIntrinsicWidth(height) }

    private fun Density.intrinsicWidth(
        measurables: FieldSlots<IntrinsicMeasurable>,
        widthOf: IntrinsicMeasurable.() -> Int,
    ): Int {
        fun slot(slot: FieldSlot) = measurables[slot.ordinal].firstOrNull()?.widthOf()
        val start = slot(FieldSlot.Leading)?.let { it + iconGap.toPx() } ?: side.toPx()
        val end = if (trailingWidth == 0.dp) side else trailingWidth + iconGap
        val text = (slot(FieldSlot.Input) ?: 0) + caretSpace.toPx()
        val hint = (slot(FieldSlot.Hint) ?: 0).toFloat()
        return (start + max(text, hint) + end.toPx()).roundToInt()
    }
}

private fun Float.toWidth(): Int = roundToInt().coerceAtLeast(0)

private val iconGap = 4.dp

/** The least height of a field, for fingers. */
private val minHeight = 48.dp
private val belowGap = 4.dp
private val counterGap = 16.dp

/** Behind the last letter, for the caret. */
private val caretSpace = 3.dp
