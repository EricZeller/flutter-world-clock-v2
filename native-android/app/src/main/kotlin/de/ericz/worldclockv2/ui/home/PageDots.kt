package de.ericz.worldclockv2.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R

private val dotSize = 8.dp

/** Width of an inactive dot with its margins, and the extra of the active. */
private val dotExtent = 16.dp
private val activeExtra = 10.dp

/** Which of the [count] pages is shown, the one at [index]. */
@Composable
fun PageDots(count: Int, index: Int, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val position = stringResource(R.string.city_position, "${index + 1}", "$count")
    BoxWithConstraints(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = position },
        contentAlignment = Alignment.Center,
    ) {
        // Too many cities for dots: the position as text instead.
        if (dotExtent * count + activeExtra > maxWidth) {
            Text("${index + 1} / $count", color = color, style = MaterialTheme.typography.labelLarge)
        } else {
            Row { repeat(count) { Dot(isActive = it == index, color) } }
        }
    }
}

@Composable
private fun Dot(isActive: Boolean, color: Color) {
    val share by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        label = "dot",
    )
    Box(Modifier.width(dotExtent + activeExtra * share).height(dotSize), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(width = dotSize + activeExtra * share, height = dotSize)
                .background(color.copy(alpha = 0.35f + 0.65f * share), RoundedCornerShape(4.dp)),
        )
    }
}
