package de.ericz.worldclockv2.ui.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.ui.theme.scaledWithText

/** The lines around the buttons are this far inside of what can be touched, also if high texts need that. */
private val margin = 4.dp

/** Flutter's `SegmentedButton`, which has less space around its texts the larger they are. */
@Composable
internal fun LayoutButtons(selected: WidgetLayout, onSelected: (WidgetLayout) -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Row(
        Modifier
            .width(IntrinsicSize.Max)
            .height(IntrinsicSize.Min)
            .heightIn(min = 48.dp)
            .drawWithContent {
                drawContent()
                inset(horizontal = 0f, vertical = margin.toPx()) { drawLines(outline) }
            },
    ) {
        for (layout in WidgetLayout.entries) {
            LayoutButton(
                icon = layout.icon,
                label = stringResource(layout.label),
                shape = layout.shape,
                isSelected = layout == selected,
                onClick = { if (layout != selected) onSelected(layout) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Around both buttons and between them. */
private fun DrawScope.drawLines(color: Color) {
    val width = 1.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius((size.height - width) / 2),
        style = Stroke(width),
    )
    drawRect(color, topLeft = Offset((size.width - width) / 2, 0f), size = Size(width, size.height))
}

@get:DrawableRes
private val WidgetLayout.icon: Int
    get() = when (this) {
        WidgetLayout.Detailed -> R.drawable.ic_view_quilt
        WidgetLayout.Compact -> R.drawable.ic_view_stream
    }

@get:StringRes
private val WidgetLayout.label: Int
    get() = when (this) {
        WidgetLayout.Detailed -> R.string.layout_detailed
        WidgetLayout.Compact -> R.string.layout_compact
    }

/** The first button is round on the left, the last one on the right. */
private val WidgetLayout.shape: Shape
    get() = when (this) {
        WidgetLayout.Detailed -> RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
        WidgetLayout.Compact -> RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    }

@Composable
private fun LayoutButton(
    @DrawableRes icon: Int,
    label: String,
    shape: Shape,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val color by animateColorAsState(
        targetValue = if (isSelected) colors.onSecondaryContainer else colors.onSurface,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        label = "content",
    )
    val pressedColor = if (isSelected) colors.onSecondaryContainer else colors.onSurface
    val interactions = remember { MutableInteractionSource() }
    // 0 for texts in their own size, 1 for those twice as large.
    val growth = (scaledWithText(14f) / 14.dp).coerceIn(1f, 2f) - 1
    Box(
        modifier
            .fillMaxHeight()
            .selectable(isSelected, interactions, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier
                .matchParentSize()
                .padding(vertical = margin)
                .clip(shape)
                .background(if (isSelected) colors.secondaryContainer else Color.Transparent)
                .indication(interactions, ripple(color = pressedColor)),
        )
        Row(
            Modifier
                .padding(vertical = lerp(8.dp, 0.dp, growth))
                .padding(start = lerp(12.dp, 4.dp, growth), end = lerp(16.dp, 4.dp, growth)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(if (isSelected) R.drawable.ic_check else icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = color,
            )
            Spacer(Modifier.width(lerp(8.dp, 4.dp, growth)))
            Text(
                text = label,
                modifier = Modifier.weight(1f, fill = false),
                color = color,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
