package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.LatLng
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Test

/** The geometry of the map against the values of the Dart code. */
class MapGeometryReferenceTest {
    private val reference = mapReference("map_geometry")
    private val grids = mapOf("coarse" to landMask.coarse, "fine" to landMask.fine)

    @Test
    fun `projects like Dart`() {
        for (entry in reference.getValue("projection").objects) {
            val (width, height) = entry.getValue("size").doubles()
            val projection = MapProjection(MapSize(width, height))
            for (point in entry.getValue("points").jsonArray) {
                val (latitude, longitude, x, y) = point.doubles()
                assertEquals(MapPoint(x, y), projection.project(LatLng(latitude, longitude)))
            }
            for ((name, diameters) in entry.getValue("dots").jsonObject) {
                val expected = diameters.doubles()
                val actual = scales().map { projection.dotDiameter(grids.getValue(name), it) }
                assertEquals(expected, actual)
            }
        }
    }

    @Test
    fun `changes to the fine grid at the zoom levels of Dart`() {
        assertEquals(reference.getValue("fineShares").doubles(), scales().map(::fineLandShare))
    }

    @Test
    fun `has the land of the Dart grids`() {
        for ((name, grid) in grids) {
            val expected = reference.getValue("grids").jsonObject.getValue(name).jsonObject
            assertEquals(expected.number("columns"), grid.columns.toDouble(), 0.0)
            assertEquals(expected.number("rows"), grid.rows.toDouble(), 0.0)
            assertEquals(expected.number("step"), grid.step, 0.0)
            assertEquals(expected.number("drawnFrom"), grid.drawnFrom, 0.0)
            assertEquals(expected.number("cells"), grid.size.toDouble(), 0.0)
            assertEquals(
                expected.getValue("bandStarts").jsonArray.map { it.jsonPrimitive.int },
                grid.bandStarts.toList(),
            )
            val columns = List(grid.rows) { mutableListOf<Int>() }
            for (cell in 0 until grid.size) {
                columns[grid.cellRows[cell].toInt()] += grid.cellColumns[cell].toInt()
            }
            assertEquals(
                expected.getValue("rowHashes").jsonArray.map { it.jsonPrimitive.long },
                columns.map(::hash),
            )
        }
    }

    @Test
    fun `knows the coordinates of the Dart cells with their sines and cosines`() {
        for ((name, grid) in grids) {
            val expected = reference.getValue("grids").jsonObject.getValue(name).jsonObject
            for (sample in expected.getValue("samples").jsonArray.map { it.doubles() }) {
                val (latitude, longitude) = sample
                val row = ((MAP_NORTH - latitude) / grid.step - 0.5).roundToInt()
                val column = ((longitude + 180) / grid.step - 0.5).roundToInt()
                assertEquals(latitude, grid.latitudes[row], 0.0)
                assertEquals(longitude, grid.longitudes[column], 0.0)
                assertEquals(sample[2], grid.sinLatitudes[row], 1e-15)
                assertEquals(sample[3], grid.cosLatitudes[row], 1e-15)
                assertEquals(sample[4], grid.sinLongitudes[column], 1e-15)
                assertEquals(sample[5], grid.cosLongitudes[column], 1e-15)
                assertEquals(sample[6].toInt(), coarseCellAt(latitude, longitude))
            }
        }
    }

    @Test
    fun `finds the coarse cells of Dart, also outside of the map`() {
        for (entry in reference.getValue("coarseCells").jsonArray) {
            val (latitude, longitude, cell) = entry.doubles()
            assertEquals("$latitude, $longitude", cell.toInt(), coarseCellAt(latitude, longitude))
        }
    }

    @Test
    fun `knows the places of the time zones of Dart`() {
        val expected = reference.getValue("timeZones").jsonObject.mapValues { it.value.toLatLng() }
        assertEquals(expected.toList(), timeZoneCoordinates.toList())
        for ((zone, position) in reference.getValue("regions").jsonObject) {
            assertEquals(zone, position.toLatLng(), regionPoint(zone))
            assertEquals(zone, position.toLatLng(), cityPosition(city("Somewhere", zone)))
        }
    }

    private fun scales() = mapReference("map_cities").getValue("scales").doubles()

    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.content.toDouble()

    private fun JsonElement.toLatLng() =
        doubles().let { (latitude, longitude) -> LatLng(latitude, longitude) }
}
