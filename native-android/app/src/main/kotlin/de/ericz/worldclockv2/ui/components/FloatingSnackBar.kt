package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.pageInsets
import de.ericz.worldclockv2.ui.theme.easeInCirc
import de.ericz.worldclockv2.ui.theme.easeInOutQuart
import kotlin.math.roundToInt

/**
 * Flutter's `SnackBar` with floating behavior for the messages in [snackBars]: a card above the bottom
 * inset of the page. It appears from its lower edge up, and fades where it is when it leaves.
 */
@Composable
fun FloatingSnackBarHost(snackBars: SnackBars, modifier: Modifier = Modifier) {
    val bar = snackBars.current ?: return
    key(bar) {
        val seen = remember { Seen() }
        val sides = WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
        Box(
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(pageInsets().only(sides))
                .clipToBounds()
                .layout { measurable, constraints ->
                    val card = measurable.measure(constraints)
                    seen.height = card.height
                    if (snackBars.arrival == 1f) seen.isAll = true
                    val share = if (seen.isAll) 1f else snackBarShare(snackBars.arrival)
                    val height = (card.height * share).roundToInt()
                    layout(card.width, height) { card.place(0, height - card.height) }
                }
                .graphicsLayer { alpha = snackBarOpacity(snackBars.arrival) }
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    dismiss { snackBars.remove(bar); true }
                }
                .swipedAway(seen::height) { snackBars.remove(bar) },
        ) {
            SnackBarCard(bar) {
                bar.onAction()
                snackBars.close(bar)
            }
        }
    }
}

/** What is known about a message from its layout. */
private class Seen {
    var height = 0

    /** It was there once. One that is replaced before that shrinks again the way it grew. */
    var isAll = false
}

/** How much of the height of a message is shown on its way in, after this share of the time. */
internal fun snackBarShare(arrival: Float): Float = easeInOutQuart.transform(arrival)

/** On the way in and, with the time running backwards, on the way out. */
internal fun snackBarOpacity(arrival: Float): Float =
    easeInCirc.transform(((arrival - 0.4f) / 0.2f).coerceIn(0f, 1f))

/**
 * The button stays beside the text. Flutter gives one that takes more than half of the width a line of its
 * own, which none in the app does.
 */
@Composable
private fun SnackBarCard(bar: SnackBar, onAction: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(4.dp)
    val label = bar.actionLabel
    Row(
        Modifier
            .padding(start = 15.dp, top = 5.dp, end = 15.dp, bottom = 10.dp)
            .fillMaxWidth()
            .flutterShadow(6.dp, shape)
            .background(colors.inverseSurface, shape)
            .padding(start = 16.dp, end = if (label == null) 16.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = bar.text,
            modifier = Modifier.weight(1f).padding(vertical = 14.dp),
            color = colors.inverseOnSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (label != null) {
            var isUsed by remember { mutableStateOf(false) }
            TextButton(
                onClick = {
                    if (!isUsed) {
                        isUsed = true
                        onAction()
                    }
                },
                modifier = Modifier.padding(horizontal = 8.dp).defaultMinSize(minWidth = 64.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.inversePrimary),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) { Text(label) }
        }
    }
}
