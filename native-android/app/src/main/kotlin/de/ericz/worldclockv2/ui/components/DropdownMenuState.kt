package de.ericz.worldclockv2.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal val dropdownItemHeight = 48.dp

/** Above the first and below the last item. */
internal val dropdownMenuPadding = 8.dp

/**
 * The menu of a [DropdownButton]. It appears in three steps: the selected item fades in, the background
 * grows from there, and the other items fade in from top to bottom. It fades out as a whole.
 */
internal class DropdownMenuState(private val scope: CoroutineScope) {
    var button: LayoutCoordinates? = null

    /** Where the button was in the window when the menu opened; `null` while there is no menu. */
    var anchor by mutableStateOf<IntRect?>(null)
        private set
    var isClosing by mutableStateOf(false)
        private set
    private val appearing = Animatable(0f)
    private val fading = Animatable(1f)

    /** How far the menu has appeared. */
    val progress: Float get() = appearing.value
    val opacity: Float get() = step(0f, 0.25f) * fading.value
    val growth: Float get() = step(0.25f, 0.5f)

    fun itemOpacity(index: Int, count: Int): Float {
        val unit = 0.5f / (count + 1.5f)
        val start = 0.5f + (index + 1) * unit
        return step(start, start + 1.5f * unit)
    }

    private fun step(start: Float, end: Float) = ((progress - start) / (end - start)).coerceIn(0f, 1f)

    fun open() {
        val button = button?.takeIf { it.isAttached } ?: return
        if (anchor == null) anchor = IntRect(button.positionInWindow().round(), button.size)
    }

    suspend fun appear() {
        appearing.animateTo(1f, tween(APPEAR_MILLIS, easing = LinearEasing))
    }

    fun close() {
        if (anchor == null || isClosing) return
        isClosing = true
        scope.launch {
            fading.animateTo(0f, tween(FADE_MILLIS, easing = LinearEasing))
            anchor = null
            isClosing = false
            appearing.snapTo(0f)
            fading.snapTo(1f)
        }
    }

    private companion object {
        const val APPEAR_MILLIS = 300
        const val FADE_MILLIS = 75
    }
}

/** Where the menu is in the window and how far it is scrolled at first, in pixels. */
internal data class DropdownMenuPlace(val top: Int, val height: Int, val scroll: Int)

/**
 * Flutter's `_DropdownRoute.getMenuLimits`: the selected item is over the button, but the menu stays
 * away from the top and bottom of the window by the height of an item. A menu that is too long for that
 * scrolls, and the selected item is over the button as far as scrolling allows it.
 */
internal fun Density.dropdownMenuPlace(
    buttonTop: Int,
    buttonHeight: Int,
    windowHeight: Int,
    itemCount: Int,
    selectedIndex: Int,
): DropdownMenuPlace {
    val item = dropdownItemHeight.roundToPx()
    val padding = dropdownMenuPadding.roundToPx()
    val fullHeight = 2 * padding + itemCount * item
    val height = fullHeight.coerceAtMost(maxOf(windowHeight - 2 * item, 0))
    val selectedTop = padding + selectedIndex * item
    val buttonBottom = minOf(buttonTop + buttonHeight, windowHeight)

    // A button that is closer to the edge than the menu may be takes the menu along.
    val highest = minOf(item, buttonTop)
    val lowest = maxOf(windowHeight - item, buttonBottom) - height
    val overButton = buttonTop - selectedTop - (item - buttonHeight) / 2
    val besideButton = buttonBottom - buttonHeight / 2 + item / 2 - height
    val top = overButton.coerceAtLeast(highest).coerceAtMost(lowest).coerceAtLeast(besideButton)
    return DropdownMenuPlace(top, height, (selectedTop - (buttonTop - top)).coerceIn(0, fullHeight - height))
}
