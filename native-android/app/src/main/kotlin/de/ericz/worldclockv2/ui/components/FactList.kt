package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Labels on the left and their values on the right, one pair per line. A pair too long for one line
 * has its value below the label.
 */
@Composable
fun FactList(
    facts: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    val style = MaterialTheme.typography.bodyLarge
    // Wider lines only move the value away from its label.
    Column(modifier.widthIn(max = 352.dp).fillMaxWidth()) {
        for ((label, value) in facts) {
            LabelAndValue(Modifier.semantics(mergeDescendants = true) {}.padding(vertical = 6.dp)) {
                Text(label, color = color, style = style)
                Text(value, color = color, fontWeight = FontWeight.SemiBold, style = style)
            }
        }
    }
}

@Composable
private fun LabelAndValue(modifier: Modifier, content: @Composable () -> Unit) =
    Layout(content, modifier) { measurables, constraints ->
        val (label, value) = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val fits = label.width + 16.dp.roundToPx() + value.width <= width
        layout(width, if (fits) maxOf(label.height, value.height) else label.height + value.height) {
            label.placeRelative(0, 0)
            if (fits) value.placeRelative(width - value.width, 0) else value.placeRelative(0, label.height)
        }
    }
