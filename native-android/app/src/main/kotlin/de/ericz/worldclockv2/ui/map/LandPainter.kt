package de.ericz.worldclockv2.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.Daylight
import de.ericz.worldclockv2.time.dayLimit
import de.ericz.worldclockv2.time.twilightLimit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** The dots by day, at twilight and by night, first outside and then inside of the strip. */
private const val SHADES = 6
private const val STRIP_SHADE = 3

/**
 * How strong the dots of each shade are. In the strip strong enough to stand
 * out at night as well, where it is a little darker still, but not as strong
 * as the markers of the cities on it.
 */
private val alphas = floatArrayOf(0.5f, 0.3f, 0.14f, 0.85f, 0.78f, 0.7f)

/** In how many steps a wave is drawn, as all dots of one call have the same size. */
private const val WAVE_STEPS = 16

/**
 * Draws the land dots, dimmed where it is night. The further the map is zoomed
 * in, the finer the grid, so the dots stay dots instead of growing into blobs,
 * see [levelAt] and [MapProjection.dotDiameter]: each dot splits into those of
 * the next grid in its cell, and they join again on the way back, in a wave
 * that starts where the map was zoomed, see [MapViewer.focus]. The land of a
 * [TimeStrip] is drawn stronger in the same color: the part of the world
 * with the time of the tapped city.
 *
 * Only the cells on screen are looked at. As the grid becomes finer with the
 * zoom, they are about as many at every zoom level.
 */
class LandPainter(private val mask: LandMask) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    /** The dots that are drawn in one call: of one shade, and of one size. */
    private class Dots {
        var points = FloatArray(256)
        var size = 0

        fun add(x: Float, y: Float) {
            if (size == points.size) points = points.copyOf(2 * size)
            points[size++] = x
            points[size++] = y
        }
    }

    /** For each step of the wave the dots of each shade that come from a coarser one, then the others. */
    private val groups = Array(SHADES * 2 * WAVE_STEPS) { Dots() }

    /** How far the dots are at each step of the wave. */
    private val progress = FloatArray(WAVE_STEPS) {
        val done = it / (WAVE_STEPS - 1f)
        done * done * (3 - 2 * done)
    }

    /** Draws what [viewer] shows on a [canvas] in logical pixels. */
    fun draw(
        canvas: Canvas,
        viewer: MapViewer,
        sun: LatLng,
        strip: TimeStrip?,
        color: Color,
        /** What the map is drawn on. */
        background: Color,
        /** The grid, and between two how far the dots are split. */
        level: Float,
    ) {
        val projection = viewer.projection
        val scale = viewer.scale
        val coarserLevel = floor(level).toInt().coerceIn(mask.levels.indices)
        val split = level - coarserLevel
        val coarser = mask.levels[coarserLevel]
        val isSplitting = split > 0f
        val grid = if (isSplitting) mask.levels[coarserLevel + 1] else coarser
        val cellWidth = projection.size.width / grid.columns
        val cellHeight = projection.size.height / grid.rows

        // A dot on its way may be on screen when its place is not.
        val margin = if (isSplitting) LAND_SPLIT else 1
        val left = -viewer.x / scale
        val top = -viewer.y / scale
        val firstColumn = (floor(left / cellWidth).toInt() - margin).coerceIn(0, grid.columns - 1)
        val lastColumn = (((left + viewer.viewport.width / scale) / cellWidth).toInt() + margin)
            .coerceIn(0, grid.columns - 1)
        val firstRow = (floor(top / cellHeight).toInt() - margin).coerceIn(0, grid.rows - 1)
        val lastRow = (((top + viewer.viewport.height / scale) / cellHeight).toInt() + margin)
            .coerceIn(0, grid.rows - 1)

        // The sun's elevation at a cell, like sunElevation, from the sines and
        // cosines of its row and column.
        val sinSun = sin(sun.latitude * PI / 180)
        val cosSun = cos(sun.latitude * PI / 180)
        val sinSunLongitude = sin(sun.longitude * PI / 180)
        val cosSunLongitude = cos(sun.longitude * PI / 180)

        val focusX = (viewer.focus.x - viewer.x) / scale
        val focusY = (viewer.focus.y - viewer.y) / scale
        val farthest = hypot(viewer.viewport.width, viewer.viewport.height) / scale * 0.75

        for (group in groups) group.size = 0
        for (row in firstRow..lastRow) {
            val offset = grid.sinLatitudes[row] * sinSun
            val factor = grid.cosLatitudes[row] * cosSun
            val y = ((row + 0.5) * cellHeight).toFloat()
            val originRow = row / LAND_SPLIT
            val originY = ((originRow + 0.5) * LAND_SPLIT * cellHeight).toFloat()
            val stripRow = row / grid.perCoarseCell * COARSE_COLUMNS
            for (column in firstColumn..lastColumn) {
                if (!grid.isLand(row, column)) continue
                val elevation = offset + factor *
                    (grid.cosLongitudes[column] * cosSunLongitude + grid.sinLongitudes[column] * sinSunLongitude)
                val daylight = when {
                    elevation > dayLimit -> Daylight.Day
                    elevation > twilightLimit -> Daylight.Twilight
                    else -> Daylight.Night
                }
                val isInStrip = strip != null && strip.cells[stripRow + column / grid.perCoarseCell]
                val shade = if (isInStrip) daylight.ordinal + STRIP_SHADE else daylight.ordinal
                val x = ((column + 0.5) * cellWidth).toFloat()
                if (!isSplitting) {
                    groups[shade].add(x, y)
                    continue
                }
                val originColumn = column / LAND_SPLIT
                val originX = ((originColumn + 0.5) * LAND_SPLIT * cellWidth).toFloat()
                // All dots of a cell are on their way together: first those at the focus, at last the farthest.
                val distance = (hypot(originX - focusX, originY - focusY) / farthest).coerceAtMost(1.0)
                val step = ((split * 2 - distance).coerceIn(0.0, 1.0) * (WAVE_STEPS - 1)).toInt()
                if (coarser.isLand(originRow, originColumn)) {
                    val done = progress[step]
                    groups[shade + SHADES * step]
                        .add(originX + (x - originX) * done, originY + (y - originY) * done)
                } else {
                    groups[shade + SHADES * (WAVE_STEPS + step)].add(x, y)
                }
            }
        }

        canvas.save()
        canvas.translate(viewer.x.toFloat(), viewer.y.toFloat())
        canvas.scale(scale.toFloat(), scale.toFloat())
        val diameter = projection.dotDiameter(grid, viewer.drawnScale).toFloat()
        val coarserDiameter = projection.dotDiameter(coarser, viewer.drawnScale).toFloat()
        for ((index, group) in groups.withIndex()) {
            if (group.size == 0) continue
            val shadeColor = color.copy(alpha = alphas[index % SHADES])
            // Dots on top of each other would be darker if one could see through them.
            paint.color = (if (isSplitting) shadeColor.compositeOver(background) else shadeColor).toArgb()
            val step = index / SHADES
            paint.strokeWidth = when {
                !isSplitting -> diameter
                // Out of nothing where the coarser grid has sea.
                step >= WAVE_STEPS -> diameter * progress[step - WAVE_STEPS]
                // Small early on, so they soon come apart instead of growing into blocks.
                else -> coarserDiameter + (diameter - coarserDiameter) * (2 * progress[step]).coerceAtMost(1f)
            }
            if (paint.strokeWidth > 0) canvas.drawPoints(group.points, 0, group.size, paint)
        }
        canvas.restore()
    }
}
