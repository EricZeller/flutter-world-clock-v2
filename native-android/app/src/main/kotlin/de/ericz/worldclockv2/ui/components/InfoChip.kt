package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle

/**
 * Small quiet label with an [icon] for extra info on the home screen and in the forecast, or with
 * an emoji as its [symbol] instead. The [tooltip] says what the [label] is; it is shown on tap.
 */
@Composable
fun InfoChip(
    label: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    symbol: String? = null,
    tooltip: String? = null,
) {
    if (tooltip == null) return Chip(label, icon, symbol, modifier)
    Tooltip(tooltip, modifier, TooltipTrigger.Tap) {
        // Screen readers name it along with the label.
        Chip(label, icon, symbol, Modifier.semantics(mergeDescendants = true) { stateDescription = tooltip })
    }
}

@Composable
private fun Chip(label: String, @DrawableRes icon: Int?, symbol: String?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .background(colors.onPrimaryContainer.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (symbol != null) {
            Text(symbol, style = textStyle(TextRole.BodyMedium, height = 1f))
        } else {
            Icon(
                painter = painterResource(checkNotNull(icon)),
                contentDescription = null,
                // Grows with the text.
                modifier = Modifier.size(with(LocalDensity.current) { 18.sp.toDp() }),
                tint = colors.primary,
            )
        }
        Spacer(Modifier.width(8.dp))
        // Wraps long labels, e.g. moon phases with large fonts.
        Text(
            text = label,
            modifier = Modifier.weight(1f, fill = false),
            color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
