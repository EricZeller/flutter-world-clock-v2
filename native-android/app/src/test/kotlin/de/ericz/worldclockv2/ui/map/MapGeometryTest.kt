package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.Daylight
import de.ericz.worldclockv2.time.daylightAt
import de.ericz.worldclockv2.time.subsolarPoint
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapGeometryTest {
    private val projection = MapProjection(MapSize(2500.0, 1000.0))
    private val coarse = landMask.coarse
    private val fine = landMask.fine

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
        assertEquals(3000 / 900.0 * 0.62, projection.dotDiameter(fine, FINE_LAND_FROM), 0.001)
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
    fun `the grid is coarse for the whole map and fine when zoomed in`() {
        assertEquals(0.0, fineLandShare(1.0), 0.0)
        assertEquals(0.5, fineLandShare(FINE_LAND_FROM), 0.001)
        assertEquals(1.0, fineLandShare(20.0), 0.0)
        assertEquals(
            "the fine dots are as big at 3x as the coarse ones at 1x",
            coarse.step,
            fine.step * 3,
            0.001,
        )
    }

    @Test
    fun `changes from coarse to fine without a jump`() {
        val shares = (20..100).map { fineLandShare(it * 0.05) }
        for ((last, share) in shares.zipWithNext()) assertTrue("$last to $share", share - last in 0.0..0.05)
        assertEquals(0.0, shares.first(), 0.0)
        assertEquals(1.0, shares.last(), 0.0)
    }

    @Test
    fun `decodes the cells with their sines and cosines, in bands`() {
        for (grid in listOf(coarse, fine)) {
            for (row in 0 until grid.rows) {
                assertEquals(sin(grid.latitudes[row] * PI / 180), grid.sinLatitudes[row], 1e-9)
                assertEquals(cos(grid.latitudes[row] * PI / 180), grid.cosLatitudes[row], 1e-9)
            }
            for (column in 0 until grid.columns) {
                assertEquals(sin(grid.longitudes[column] * PI / 180), grid.sinLongitudes[column], 1e-9)
                assertEquals(cos(grid.longitudes[column] * PI / 180), grid.cosLongitudes[column], 1e-9)
            }
            assertEquals(0, grid.bandStarts.first())
            assertEquals(grid.size, grid.bandStarts.last())
            for (band in 0 until grid.bands) {
                val rows = band * grid.rowsPerBand until (band + 1) * grid.rowsPerBand
                val cells = grid.bandStarts[band] until grid.bandStarts[band + 1]
                for (cell in cells) assertTrue("cell $cell in band $band", grid.cellRows[cell] in rows)
                for (cell in cells.drop(1)) {
                    assertTrue("from west to east", grid.cellColumns[cell - 1] <= grid.cellColumns[cell])
                }
            }
        }
        assertEquals("bands of 8 rows of 1.2 degrees", 8, coarse.rowsPerBand)
        assertEquals("bands of 25 rows of 0.4 degrees", 25, fine.rowsPerBand)
        assertEquals(15, coarse.bands)
        assertEquals(15, fine.bands)
    }

    @Test
    fun `knows the coarse cell of every cell of both grids`() {
        assertEquals(0, coarseCellAt(MAP_NORTH, -180.0))
        assertEquals(COARSE_ROWS * COARSE_COLUMNS - 1, coarseCellAt(MAP_SOUTH, 180.0))
        assertEquals("row by row", COARSE_COLUMNS - 1, coarseCellAt(MAP_NORTH, 180.0))
        assertEquals((COARSE_ROWS - 1) * COARSE_COLUMNS, coarseCellAt(MAP_SOUTH, -180.0))
        assertEquals("each coarse cell is its own", coarse.size, coarse.coarseCells().toSet().size)
        assertTrue(fine.coarseCells().max() < COARSE_ROWS * COARSE_COLUMNS)
    }

    @Test
    fun `the fine grid shows the same continents, in more detail`() {
        assertTrue("Berlin", fine.isLand(52.5, 13.4))
        assertTrue("Australia", fine.isLand(-25.0, 135.0))
        assertFalse("Atlantic", fine.isLand(30.0, -40.0))
        assertTrue("Konstanz", fine.isLand(47.66, 9.18))
        assertFalse("the North Sea off Germany, land in the coarse grid", fine.isLand(54.0, 8.0))
        assertTrue(fine.landShare in 0.25..0.4)
        assertTrue(fine.size > coarse.size * 8)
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
private fun LandGrid.isLand(latitude: Double, longitude: Double): Boolean = (0 until size).any { cell ->
    abs(latitudes[cellRows[cell].toInt()] - latitude) <= step / 2 &&
        abs(longitudes[cellColumns[cell].toInt()] - longitude) <= step / 2
}

private val LandGrid.landShare: Double get() = size.toDouble() / (columns * rows)

/** The coarse cell of each land cell. */
fun LandGrid.coarseCells(): List<Int> = List(size) { cell ->
    coarseCellAt(latitudes[cellRows[cell].toInt()], longitudes[cellColumns[cell].toInt()])
}
