package de.ericz.worldclockv2.ui.components

import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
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
import kotlin.math.max
import kotlin.math.roundToInt

private typealias Slots<T> = List<List<T>>

/**
 * The layout of Flutter's `_RenderListTile` for the slots leading, title, subtitle and trailing, of
 * which only the title must have content.
 *
 * The baselines of title and subtitle are at fixed heights. If the texts do not fit then, they are
 * below each other with 8 dp above and below, and the tile is as high as that needs.
 */
internal data class ListTileLayout(
    private val isThreeLine: Boolean,
    private val isCompact: Boolean,
) : MultiContentMeasurePolicy {
    /** Flutter's visual density: steps of 4 dp in height and 2 dp between the slots. */
    private val visualDensity = if (isCompact) -2 else 0
    private val gap = 16.dp + 2.dp * visualDensity

    private fun minHeight(hasSubtitle: Boolean): Dp {
        val height = if (isThreeLine) 88.dp else if (hasSubtitle) 72.dp else 56.dp
        return height + 4.dp * visualDensity
    }

    override fun MeasureScope.measure(
        measurables: Slots<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val width = constraints.maxWidth
        val sideHeight = (56.dp + 4.dp * visualDensity).roundToPx().coerceAtMost(constraints.maxHeight)
        val sideConstraints = Constraints(maxWidth = width, maxHeight = sideHeight)
        val (leadingSlot, titleSlot, subtitleSlot, trailingSlot) = measurables.map { it.firstOrNull() }
        val leading = leadingSlot?.measure(sideConstraints)
        val trailing = trailingSlot?.measure(sideConstraints)
        val start = leading?.let { max(it.width, minLeadingWidth.roundToPx()) + gap.roundToPx() } ?: 0
        val end = trailing?.let { max(it.width + gap.roundToPx(), 32.dp.roundToPx()) } ?: 0
        val textWidth = (width - start - end).coerceAtLeast(0)
        val textConstraints = Constraints(textWidth, textWidth, maxHeight = constraints.maxHeight)
        val title = checkNotNull(titleSlot).measure(textConstraints)
        val subtitle = subtitleSlot?.measure(textConstraints)

        val texts = if (subtitle == null) placed(title) else placed(title, subtitle)
        val sidePadding = verticalPadding.roundToPx()
        fun sideY(side: Placeable) = if (isThreeLine) sidePadding else (texts.height - side.height) / 2
        return layout(width, constraints.constrainHeight(texts.height)) {
            leading?.placeRelative(0, sideY(leading))
            title.placeRelative(start, texts.titleY)
            subtitle?.placeRelative(start, texts.subtitleY)
            trailing?.placeRelative(width - trailing.width, sideY(trailing))
        }
    }

    private class Texts(val height: Int, val titleY: Int, val subtitleY: Int = 0)

    private fun Density.placed(title: Placeable): Texts {
        val minHeight = minHeight(hasSubtitle = false).roundToPx()
        val height = max(minHeight, title.height + 2 * verticalPadding.roundToPx())
        return Texts(height, titleY = (height - title.height) / 2)
    }

    private fun Density.placed(title: Placeable, subtitle: Placeable): Texts {
        fun baselineOf(text: Placeable) =
            text[FirstBaseline].let { if (it == AlignmentLine.Unspecified) text.height else it }
        val padding = verticalPadding.roundToPx()
        val minHeight = minHeight(hasSubtitle = true).roundToPx()
        val titleY = (if (isThreeLine) 28.dp else 32.dp).toPx() - baselineOf(title)
        val subtitleBaseline = (if (isThreeLine) 48.dp else 52.dp) + 2.dp * visualDensity
        val subtitleY = subtitleBaseline.toPx() - baselineOf(subtitle)
        // Texts that would overlap move apart.
        val shift = max(titleY + title.height - subtitleY, 0f) / 2
        val fits = titleY - shift >= padding && subtitleY + shift + subtitle.height + padding <= minHeight
        return if (fits) {
            Texts(minHeight, (titleY - shift).roundToInt(), (subtitleY + shift).roundToInt())
        } else {
            Texts(title.height + subtitle.height + 2 * padding, padding, padding + title.height)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: Slots<IntrinsicMeasurable>, height: Int) =
        intrinsicWidth(measurables, height) { minIntrinsicWidth(it) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: Slots<IntrinsicMeasurable>, height: Int) =
        intrinsicWidth(measurables, height) { maxIntrinsicWidth(it) }

    /** Without the gap before the trailing slot, as in Flutter. */
    private fun Density.intrinsicWidth(
        measurables: Slots<IntrinsicMeasurable>,
        height: Int,
        widthAt: IntrinsicMeasurable.(Int) -> Int,
    ): Int {
        val (leading, title, subtitle, trailing) = measurables.map { it.firstOrNull() }
        val start = leading?.let { max(it.widthAt(height), minLeadingWidth.roundToPx()) + gap.roundToPx() } ?: 0
        val texts = max(title?.widthAt(height) ?: 0, subtitle?.widthAt(height) ?: 0)
        return start + texts + (trailing?.maxIntrinsicWidth(height) ?: 0)
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: Slots<IntrinsicMeasurable>, width: Int) =
        intrinsicHeight(measurables, width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: Slots<IntrinsicMeasurable>, width: Int) =
        intrinsicHeight(measurables, width)

    private fun Density.intrinsicHeight(measurables: Slots<IntrinsicMeasurable>, width: Int): Int {
        val (_, title, subtitle, _) = measurables.map { it.firstOrNull() }
        val texts = (title?.minIntrinsicHeight(width) ?: 0) + (subtitle?.minIntrinsicHeight(width) ?: 0)
        return max(minHeight(subtitle != null).roundToPx(), texts + 2 * verticalPadding.roundToPx())
    }
}

private val verticalPadding = 8.dp
private val minLeadingWidth = 24.dp
