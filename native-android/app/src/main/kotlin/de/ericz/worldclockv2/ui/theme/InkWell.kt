package de.ericz.worldclockv2.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.Dp

/**
 * What a pressed list tile, menu entry or anything else shows that is an `InkWell` in Flutter: the
 * wave of a Material button, but in the clearly visible grey of Flutter's theme.
 * `Modifier.clickable` and its siblings have it by default.
 */
internal data class InkWellIndication(private val isDark: Boolean) : IndicationNodeFactory {
    private val color = if (isDark) Color(0xFFCCCCCC) else Color(0xFFC8C8C8)

    // With a keyboard or a mouse Flutter shows 12 % or 4 % of white or black, which looks like this grey.
    private val alpha =
        if (isDark) {
            RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0.15f, hoveredAlpha = 0.05f, pressedAlpha = 0.25f)
        } else {
            RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0.7f, hoveredAlpha = 0.25f, pressedAlpha = 0.4f)
        }

    override fun create(interactionSource: InteractionSource): DelegatableNode = createRippleModifierNode(
        interactionSource = interactionSource,
        bounded = true,
        radius = Dp.Unspecified,
        color = { color },
        rippleAlpha = { alpha },
    )
}
