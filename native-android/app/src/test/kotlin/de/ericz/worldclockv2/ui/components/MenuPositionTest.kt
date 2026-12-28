package de.ericz.worldclockv2.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where the menu of a [SearchableDropdown] is placed on a phone of 540 x 780 with a status bar of 32. */
class MenuPositionTest {
    private val withKeyboard = IntRect(0, 32, 540, 460)
    private val withoutKeyboard = IntRect(0, 32, 540, 780)

    @Test
    fun `below its field if there is room`() {
        val field = IntRect(64, 200, 476, 264)
        assertEquals(IntOffset(64, 264), menuPosition(field, IntSize(412, 138), withKeyboard))
        val high = IntSize(412, 196)
        assertEquals("up to the last pixel", IntOffset(64, 264), menuPosition(field, high, withKeyboard))
    }

    @Test
    fun `above its field if there is room only there`() {
        val field = IntRect(64, 300, 476, 364)
        val menu = IntSize(412, 138)
        assertEquals(IntOffset(64, 162), menuPosition(field, menu, withKeyboard))
        val below = menuPosition(field, menu, withoutKeyboard)
        assertEquals("not without the keyboard", IntOffset(64, 364), below)
    }

    @Test
    fun `over its field if there is no room for it on either side`() {
        val field = IntRect(64, 150, 476, 350)
        val low = menuPosition(field, IntSize(412, 138), withKeyboard)
        assertEquals("ends above the keyboard", IntOffset(64, 322), low)
        val high = menuPosition(field, IntSize(412, 500), withKeyboard)
        assertEquals("starts below the status bar", IntOffset(64, 32), high)
    }

    @Test
    fun `further left if it is wider than its field`() {
        val field = IntRect(300, 200, 476, 264)
        fun position(width: Int, space: IntRect = withKeyboard) =
            menuPosition(field, IntSize(width, 138), space)
        assertEquals(IntOffset(300, 264), position(240))
        assertEquals("at the right edge", IntOffset(240, 264), position(300))
        assertEquals("as wide as the screen", IntOffset(0, 264), position(540))
        assertEquals("beside a cutout", IntOffset(48, 264), position(500, IntRect(48, 32, 500, 460)))
    }
}
