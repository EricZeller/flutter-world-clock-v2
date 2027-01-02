package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.Daylight
import de.ericz.worldclockv2.time.daylightAt
import de.ericz.worldclockv2.time.subsolarPoint
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapGeometryTest {
    private val projection = MapProjection(MapSize(2500.0, 1000.0))
    private val coarse = landMask.levels[0]
    private val fine = landMask.levels[1]
    private val finest = landMask.levels[2]

    @Test
    fun `projection maps the corners and the equator`() {
        assertEquals(MapPoint(0.0, 0.0), projection.project(LatLng(MAP_NORTH, -180.0)))
        assertEquals(MapPoint(2500.0, 1000.0), projection.project(LatLng(MAP_SOUTH, 180.0)))
        val equator = projection.project(LatLng(0.0, 0.0))
        assertEquals(1250.0, equator.x, 0.0)
        assertEquals(1000 * 84 / 144.0, equator.y, 0.001)
    }

    @Test
    fun `projection keeps the proportions of the map`() {
        assertEquals(2.5, MAP_ASPECT_RATIO, 0.0)
    }

    @Test
    fun `land contains continents but not oceans`() {
        assertTrue("Berlin", coarse.isLand(52.5, 13.4))
        assertTrue("Brasília", coarse.isLand(-15.8, -47.9))
        assertTrue("Australia", coarse.isLand(-25.0, 135.0))
        assertFalse("Atlantic", coarse.isLand(30.0, -40.0))
        assertFalse("Pacific", coarse.isLand(0.0, -150.0))
    }

    @Test
    fun `land covers about a third of the map`() {
        assertTrue(coarse.landShare in 0.25..0.4)
    }

    @Test
    fun `a dot is 62 percent of a cell at the zoom level the grid is drawn from`() {
        val projection = MapProjection(MapSize(3000.0, 1200.0))
        assertEquals(3000 / 300 * 0.62, projection.dotDiameter(coarse), 0.001)
        assertEquals(3000 / 900.0 * 0.62, projection.dotDiameter(fine, 3.0), 0.001)
        assertEquals(3000 / 2700.0 * 0.62, projection.dotDiameter(finest, 9.0), 0.001)
    }

    @Test
    fun `a dot shrinks on the map as the zoom grows, growing on screen`() {
        val projection = MapProjection(MapSize(3000.0, 1200.0))
        val at3 = projection.dotDiameter(fine, 3.0)
        val at12 = projection.dotDiameter(fine, 12.0)
        assertEquals("half on the map", at3 / 2, at12, 0.001)
        assertEquals("twice on screen", at3 * 3 * 2, at12 * 12, 0.01)
    }

    @Test
    fun `the grid is coarse for the whole map and finer the further it is zoomed in`() {
        assertEquals(0, landMask.levelAt(1.0, level = 0))
        assertEquals(1, landMask.levelAt(3.0, level = 0))
        assertEquals(2, landMask.levelAt(9.0, level = 1))
        assertEquals("two at once", 2, landMask.levelAt(20.0, level = 0))
        assertEquals("and back", 0, landMask.levelAt(1.0, level = 2))
        for ((coarser, finer) in landMask.levels.zipWithNext()) {
            val onScreen = finer.step * finer.drawnFrom
            assertEquals("the dots are as big when they are drawn first", coarser.step * coarser.drawnFrom, onScreen, 0.001)
        }
    }

    @Test
    fun `does not flicker between the grids when the fingers hold still`() {
        assertEquals("not fine yet", 0, landMask.levelAt(2.9, level = 0))
        assertEquals("still fine", 1, landMask.levelAt(2.9, level = 1))
        assertEquals("coarse again", 0, landMask.levelAt(2.6, level = 1))
        assertEquals("not finest yet", 1, landMask.levelAt(8.9, level = 1))
        assertEquals("still finest", 2, landMask.levelAt(8.9, level = 2))
        assertEquals("fine again", 1, landMask.levelAt(8.0, level = 2))
    }

    @Test
    fun `dots that are too fine for the zoom level are not waited for`() {
        assertEquals(0f, landMask.finestAt(1.0), 0f)
        assertEquals(1f, landMask.finestAt(4.0), 0f)
        assertEquals(2f, landMask.finestAt(20.0), 0f)
        var last = 0f
        for (scale in generateSequence(1.0) { it + 0.01 }.takeWhile { it <= 20 }) {
            val finest = landMask.finestAt(scale)
            assertTrue("never less when zooming in, $scale", finest >= last)
            assertTrue("no jump at $scale", finest - last < 0.05)
            for (level in landMask.levels.indices) {
                assertTrue("no less than what is to be drawn at $scale", finest >= landMask.levelAt(scale, level))
            }
            last = finest
        }
    }

    @Test
    fun `knows the sines and cosines of the cells`() {
        for (grid in landMask.levels) {
            for (row in 0 until grid.rows) {
                assertEquals(sin(grid.latitudes[row] * PI / 180), grid.sinLatitudes[row], 1e-9)
                assertEquals(cos(grid.latitudes[row] * PI / 180), grid.cosLatitudes[row], 1e-9)
            }
            for (column in 0 until grid.columns) {
                assertEquals(sin(grid.longitudes[column] * PI / 180), grid.sinLongitudes[column], 1e-9)
                assertEquals(cos(grid.longitudes[column] * PI / 180), grid.cosLongitudes[column], 1e-9)
            }
        }
    }

    @Test
    fun `a cell splits into three by three of the next grid, the one in the middle at the same place`() {
        assertEquals(listOf(300 to 120, 900 to 360, 2700 to 1080), landMask.levels.map { it.columns to it.rows })
        for ((coarser, finer) in landMask.levels.zipWithNext()) {
            for (row in 0 until coarser.rows) {
                assertEquals(coarser.latitudes[row], finer.latitudes[row * LAND_SPLIT + 1], 1e-9)
            }
            for (column in 0 until coarser.columns) {
                assertEquals(coarser.longitudes[column], finer.longitudes[column * LAND_SPLIT + 1], 1e-9)
            }
        }
    }

    @Test
    fun `knows the coarse cell of every cell of all grids`() {
        assertEquals(0, coarseCellAt(MAP_NORTH, -180.0))
        assertEquals(COARSE_ROWS * COARSE_COLUMNS - 1, coarseCellAt(MAP_SOUTH, 180.0))
        assertEquals("row by row", COARSE_COLUMNS - 1, coarseCellAt(MAP_NORTH, 180.0))
        assertEquals((COARSE_ROWS - 1) * COARSE_COLUMNS, coarseCellAt(MAP_SOUTH, -180.0))
        for (grid in landMask.levels) {
            for (row in 0 until grid.rows) {
                assertEquals(row / grid.perCoarseCell, coarseRowAt(grid.latitudes[row]))
            }
            for (column in 0 until grid.columns) {
                assertEquals(column / grid.perCoarseCell, coarseColumnAt(grid.longitudes[column]))
            }
        }
    }

    @Test
    fun `the fine grid shows the same continents, in more detail`() {
        assertTrue("Berlin", fine.isLand(52.5, 13.4))
        assertTrue("Australia", fine.isLand(-25.0, 135.0))
        assertFalse("Atlantic", fine.isLand(30.0, -40.0))
        assertTrue("Konstanz", fine.isLand(47.66, 9.18))
        assertFalse("the North Sea off Germany, land in the coarse grid", fine.isLand(54.0, 8.0))
        assertTrue(fine.landShare in 0.25..0.4)
        assertTrue(fine.landCells > coarse.landCells * 8)
    }

    @Test
    fun `the finest grid shows islands and bays the others have no room for`() {
        assertTrue("Berlin", finest.isLand(52.5, 13.4))
        assertFalse("Atlantic", finest.isLand(30.0, -40.0))
        assertTrue("Malta", finest.isLand(35.88, 14.45))
        assertFalse("the bay of Tokyo", finest.isLand(35.5, 139.87))
        assertTrue(finest.landShare in 0.25..0.4)
        assertTrue(finest.landCells > fine.landCells * 8)
    }

    @Test
    fun `cityPosition uses coordinates of the city or of its time zone`() {
        assertEquals(LatLng(52.52, 13.40), cityPosition(City.Berlin))
        val custom = city("Home", "Europe/Berlin", latitude = 48.1, longitude = 11.6, isCustom = true)
        assertEquals(LatLng(48.1, 11.6), cityPosition(custom))
    }

    @Test
    fun `the sun is over the tropic of cancer at the June solstice noon`() {
        val sun = subsolarPoint(Instant.parse("2026-06-21T12:00:00Z"))
        assertEquals(23.44, sun.latitude, 0.5)
        assertEquals(0.0, sun.longitude, 1.5)
    }

    @Test
    fun `the sun is over the equator at the March equinox`() {
        val sun = subsolarPoint(Instant.parse("2026-03-20T18:00:00Z"))
        assertEquals(0.0, sun.latitude, 1.5)
        assertEquals(-90.0, sun.longitude, 2.5)
    }

    @Test
    fun `the sun moves 15 degrees west per hour`() {
        val first = subsolarPoint(Instant.parse("2026-10-03T10:00:00Z"))
        val second = subsolarPoint(Instant.parse("2026-10-03T11:00:00Z"))
        assertEquals(15.0, first.longitude - second.longitude, 0.1)
    }

    @Test
    fun `the sun tells day, twilight and night apart`() {
        // Midday in Europe, night in the Pacific.
        val sun = subsolarPoint(Instant.parse("2026-10-03T12:00:00Z"))
        assertEquals(Daylight.Day, daylightAt(LatLng(52.5, 13.4), sun))
        assertEquals("Tokyo at 21:00", Daylight.Night, daylightAt(LatLng(35.7, 139.7), sun))
        // About 3° beyond the terminator along the equator.
        assertEquals(Daylight.Twilight, daylightAt(LatLng(0.0, sun.longitude + 93), sun))
    }
}

/** Whether a point lies in a land cell. */
private fun LandGrid.isLand(latitude: Double, longitude: Double): Boolean =
    isLand(row = ((MAP_NORTH - latitude) / step).toInt(), column = ((longitude + 180) / step).toInt())

private val LandGrid.landCells: Int
    get() = (0 until rows).sumOf { row -> (0 until columns).count { isLand(row, it) } }

private val LandGrid.landShare: Double get() = landCells.toDouble() / (columns * rows)
