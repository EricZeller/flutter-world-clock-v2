package de.ericz.worldclockv2.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Labels of 40 x 10 pixels that begin 8 pixels from the middle of markers with a radius of 3. */
class LabelPlacesTest {
    private fun places(vararg markers: Pair<Float, Float>) =
        LabelPlaces(start = 8f, gap = 2f, mapWidth = 1000f, size = markers.size).apply {
            for ((x, y) in markers) addMarker(x, y, radius = 3f)
        }

    private fun LabelPlaces.place(marker: Int, isNeeded: Boolean = false) = place(marker, 40f, 10f, isNeeded)

    @Test
    fun `a label is right of its marker if there is room`() {
        val places = places(500f to 100f, 500f to 200f)
        assertEquals(LabelSide.Right, places.place(0))
        assertEquals(LabelSide.Right, places.place(1))
    }

    @Test
    fun `a label does not go beyond the edges of the map`() {
        assertEquals(LabelSide.Left, places(960f to 100f).place(0))
        assertEquals(LabelSide.Right, places(5f to 100f).place(0))
    }

    @Test
    fun `a label goes around the marker of a more important city`() {
        assertEquals(LabelSide.Left, places(530f to 100f, 500f to 100f).place(1))
        assertEquals(LabelSide.Below, places(530f to 100f, 470f to 100f, 500f to 100f).place(2))
        assertEquals(LabelSide.Above, places(530f to 100f, 470f to 100f, 500f to 113f, 500f to 100f).place(3))
    }

    @Test
    fun `a label without a free side is left out`() {
        val places = places(530f to 100f, 470f to 100f, 500f to 113f, 500f to 87f, 500f to 100f)
        assertNull(places.place(4))
        assertEquals("but not that of a selected city", LabelSide.Right, places.place(4, isNeeded = true))
    }

    @Test
    fun `a label covers as few less important markers as it can`() {
        assertEquals("none", LabelSide.Left, places(500f to 100f, 530f to 100f).place(0))
        val around = arrayOf(520f to 100f, 530f to 100f, 480f to 100f, 470f to 100f, 500f to 113f, 490f to 87f, 510f to 87f)
        assertEquals("one below it", LabelSide.Below, places(500f to 100f, *around).place(0))
    }

    @Test
    fun `labels do not cover each other`() {
        val places = places(500f to 100f, 515f to 109f)
        assertEquals(LabelSide.Right, places.place(0))
        assertEquals("below the other one, with a gap", LabelSide.Below, places.place(1))
    }

    @Test
    fun `tells whose label is at a place`() {
        val places = places(500f to 100f, 500f to 200f)
        places.place(1)
        places.place(0)
        assertEquals(1, places.labelAt(508f, 195f, reach = 0f))
        assertEquals(0, places.labelAt(548f, 105f, reach = 0f))
        assertEquals("the marker itself is no label", -1, places.labelAt(500f, 100f, reach = 0f))
        assertEquals(-1, places.labelAt(555f, 100f, reach = 5f))
        assertEquals(0, places.labelAt(555f, 100f, reach = 8f))
    }
}
