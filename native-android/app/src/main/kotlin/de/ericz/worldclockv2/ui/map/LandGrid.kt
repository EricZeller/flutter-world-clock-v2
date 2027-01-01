package de.ericz.worldclockv2.ui.map

import android.content.res.AssetManager
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The zoom level in the middle of the change to the fine dot grid: its dots
 * are then as big on screen as the coarse ones are without zoom.
 */
const val FINE_LAND_FROM = 3.0

/** How far below and above [FINE_LAND_FROM] both grids are drawn. */
private const val FINE_LAND_BLEND = 0.9

/**
 * How much of the land is drawn with the fine grid at the zoom level [scale],
 * from 0 to 1; the coarse one draws the rest. Around [FINE_LAND_FROM] the
 * coarse dots shrink while the fine ones grow.
 */
fun fineLandShare(scale: Double): Double {
    val done = ((scale - FINE_LAND_FROM) / (2 * FINE_LAND_BLEND) + 0.5).coerceIn(0.0, 1.0)
    return done * done * (3 - 2 * done)
}

const val COARSE_COLUMNS = 300
const val COARSE_ROWS = 120
const val COARSE_STEP = 1.2

/**
 * The dot grids of the map, written by `tools/generate_land_mask.dart`: the
 * coarse one for the map as a whole, the fine one around [FINE_LAND_FROM] and
 * on, where the coarse dots would have grown into blobs. Each is decoded when
 * it is used first.
 */
class LandMask(data: ByteArray) {
    val coarse by lazy { LandGrid(data, start = 0, drawnFrom = 1.0) }
    val fine by lazy { LandGrid(data, start = LandGrid.byteCount(data, 0), drawnFrom = FINE_LAND_FROM) }

    companion object {
        const val ASSET = "data/land_mask.bin"
        private var loaded: LandMask? = null

        /** The grids, kept from one opening of the map to the next. */
        @Synchronized
        fun of(assets: AssetManager): LandMask =
            loaded ?: LandMask(assets.open(ASSET).use { it.readBytes() }).also { loaded = it }
    }
}

/**
 * The land cells of a dot grid, sorted by bands of [BAND_DEGREES] from the
 * north and by longitude within a band, so that the dots off screen can be
 * skipped when the map is zoomed in.
 *
 * With what shading them needs ready: the sines and cosines of the
 * coordinates of each row and column, so that the sun's elevation at a cell
 * is a few multiplications.
 */
class LandGrid(
    data: ByteArray,
    start: Int,
    /** The zoom level the grid is drawn from. */
    val drawnFrom: Double,
) {
    val columns = ByteBuffer.wrap(data).getShort(start).toInt()
    val rows = ByteBuffer.wrap(data).getShort(start + 2).toInt()

    /** Size of a cell in degrees. */
    val step = 360.0 / columns

    /** The centers of the rows and columns. */
    val latitudes = DoubleArray(rows) { MAP_NORTH - (it + 0.5) * step }
    val longitudes = DoubleArray(columns) { -180 + (it + 0.5) * step }

    val sinLatitudes = DoubleArray(rows) { sin(latitudes[it] * PI / 180) }
    val cosLatitudes = DoubleArray(rows) { cos(latitudes[it] * PI / 180) }
    val sinLongitudes = DoubleArray(columns) { sin(longitudes[it] * PI / 180) }
    val cosLongitudes = DoubleArray(columns) { cos(longitudes[it] * PI / 180) }

    val rowsPerBand = (BAND_DEGREES / step).roundToInt()

    /** The index of the first cell of each band, and the number of cells at the end. */
    val bandStarts: IntArray

    /** The row and column of each land cell. */
    val cellRows: ShortArray
    val cellColumns: ShortArray

    init {
        fun isLand(row: Int, column: Int): Boolean {
            val index = row * columns + column
            return data[start + HEADER_BYTES + (index shr 3)].toInt() and (1 shl (index and 7)) != 0
        }
        val bands = (rows + rowsPerBand - 1) / rowsPerBand
        val count = (0 until rows).sumOf { row -> (0 until columns).count { isLand(row, it) } }
        bandStarts = IntArray(bands + 1)
        cellRows = ShortArray(count)
        cellColumns = ShortArray(count)
        var cell = 0
        for (band in 0 until bands) {
            bandStarts[band] = cell
            val bandRows = band * rowsPerBand until minOf((band + 1) * rowsPerBand, rows)
            for (column in 0 until columns) {
                for (row in bandRows) {
                    if (!isLand(row, column)) continue
                    cellRows[cell] = row.toShort()
                    cellColumns[cell] = column.toShort()
                    cell++
                }
            }
        }
        bandStarts[bands] = cell
    }

    /** The number of land cells. */
    val size: Int get() = cellRows.size

    val bands: Int get() = bandStarts.size - 1

    companion object {
        /** The height of the bands the dots are drawn in. */
        const val BAND_DEGREES = 10.0
        private const val HEADER_BYTES = 4

        /** How much of [data] the grid at [start] takes. */
        fun byteCount(data: ByteArray, start: Int): Int {
            val cells = ByteBuffer.wrap(data).getShort(start) * ByteBuffer.wrap(data).getShort(start + 2)
            return HEADER_BYTES + (cells + 7) / 8
        }
    }
}

/**
 * The cell of the coarse grid, land or sea, that a point lies in: its row
 * times [COARSE_COLUMNS] plus its column. What is known per region of the
 * map, such as its time, is kept by these cells for both grids.
 */
fun coarseCellAt(latitude: Double, longitude: Double): Int =
    coarseRowAt(latitude) * COARSE_COLUMNS + coarseColumnAt(longitude)

fun coarseRowAt(latitude: Double): Int =
    floor((MAP_NORTH - latitude) / COARSE_STEP).toInt().coerceIn(0, COARSE_ROWS - 1)

fun coarseColumnAt(longitude: Double): Int =
    floor((longitude + 180) / COARSE_STEP).toInt().coerceIn(0, COARSE_COLUMNS - 1)
