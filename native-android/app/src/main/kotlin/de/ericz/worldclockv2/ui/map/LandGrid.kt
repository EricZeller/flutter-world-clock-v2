package de.ericz.worldclockv2.ui.map

import android.content.res.AssetManager
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** How many dots a dot splits into along each side when the next finer grid is drawn. */
const val LAND_SPLIT = 3

/** How far to zoom out again until the coarser grid is back, so that fingers that hold still cannot make it flicker. */
private const val COARSER_BELOW = 0.9

/**
 * Which of the grids is drawn at the zoom level [scale], if it was [level] so
 * far: the finest whose dots are as big on screen as the coarse ones are
 * without zoom.
 */
fun LandMask.levelAt(scale: Double, level: Int): Int =
    levels.indices.last { it == 0 || scale >= levels[it].drawnFrom * if (it <= level) COARSER_BELOW else 1.0 }

/**
 * How fine the dots may be at the zoom level [scale], in levels: who zooms out
 * fast is ahead of the animation, and a grid that is too fine would have many
 * times as many dots on screen.
 */
fun LandMask.finestAt(scale: Double): Float =
    levels.drop(1).sumOf { ((scale / it.drawnFrom - 0.6) / (COARSER_BELOW - 0.6)).coerceIn(0.0, 1.0) }.toFloat()

const val COARSE_COLUMNS = 300
const val COARSE_ROWS = 120
const val COARSE_STEP = 1.2

/**
 * The dot grids of the map, written by `tools/generate_land_mask.dart`: a
 * coarse one for the map as a whole and finer ones for the map zoomed in,
 * where the coarse dots would have grown into blobs. In the cell of a dot lie
 * [LAND_SPLIT] x [LAND_SPLIT] of the next grid, the one in the middle at the
 * same place.
 */
class LandMask(data: ByteArray) {
    val levels: List<LandGrid> = buildList {
        var start = 0
        var drawnFrom = 1.0
        while (start < data.size) {
            val grid = LandGrid(data, start, drawnFrom)
            add(grid)
            start += grid.byteCount
            drawnFrom *= LAND_SPLIT
        }
    }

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
 * The cells of a dot grid, land or sea, with what shading them needs ready:
 * the sines and cosines of the coordinates of each row and column, so that the
 * sun's elevation at a cell is a few multiplications.
 */
class LandGrid(
    private val data: ByteArray,
    private val start: Int,
    /** The zoom level the grid is drawn from. */
    val drawnFrom: Double,
) {
    val columns = ByteBuffer.wrap(data).getShort(start).toInt()
    val rows = ByteBuffer.wrap(data).getShort(start + 2).toInt()

    /** How many cells of this grid are in one of the coarse grid along each side. */
    val perCoarseCell = columns / COARSE_COLUMNS

    /** Size of a cell in degrees. */
    val step = 360.0 / columns

    /** The centers of the rows and columns. */
    val latitudes = DoubleArray(rows) { MAP_NORTH - (it + 0.5) * step }
    val longitudes = DoubleArray(columns) { -180 + (it + 0.5) * step }

    val sinLatitudes = DoubleArray(rows) { sin(latitudes[it] * PI / 180) }
    val cosLatitudes = DoubleArray(rows) { cos(latitudes[it] * PI / 180) }
    val sinLongitudes = DoubleArray(columns) { sin(longitudes[it] * PI / 180) }
    val cosLongitudes = DoubleArray(columns) { cos(longitudes[it] * PI / 180) }

    /** How much of the data this grid takes. */
    val byteCount get() = HEADER_BYTES + (columns * rows + 7) / 8

    fun isLand(row: Int, column: Int): Boolean {
        val index = row * columns + column
        return data[start + HEADER_BYTES + (index shr 3)].toInt() and (1 shl (index and 7)) != 0
    }

    private companion object {
        const val HEADER_BYTES = 4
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
