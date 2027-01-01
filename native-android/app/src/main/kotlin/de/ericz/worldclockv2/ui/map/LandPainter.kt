package de.ericz.worldclockv2.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.time.Daylight
import de.ericz.worldclockv2.time.dayLimit
import de.ericz.worldclockv2.time.twilightLimit
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** The dots by day, at twilight and by night, first outside and then inside of the strip. */
private const val SHADES = 6
private const val STRIP_SHADE = 3

/**
 * How strong the dots of each shade are. In the strip strong enough to stand
 * out at night as well, where it is a little darker still, but not as strong
 * as the markers of the cities on it.
 */
private val alphas = floatArrayOf(0.5f, 0.3f, 0.14f, 0.85f, 0.78f, 0.7f)

/**
 * Draws the land dots, dimmed where it is night. Around [FINE_LAND_FROM] the
 * fine grid takes over, so the dots stay dots instead of growing into blobs,
 * see [fineLandShare] and [MapProjection.dotDiameter]. The land of a
 * [TimeStrip] is drawn stronger in the same color: the part of the world with
 * the time of the tapped city.
 *
 * The dots are calculated anew only when the minute, the strip or the size of
 * the map change. While the map moves, each frame merely hands those on
 * screen to a canvas that is moved and zoomed. A layer with all of them would
 * have to be recorded again with every step of the zoom, which decides about
 * their size, and is too big for a texture.
 */
class LandPainter(private val mask: LandMask) {
    private val dotsOf = IdentityHashMap<LandGrid, LandDots>()
    private val paints = Array(SHADES) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    }

    /** Draws what [viewer] shows on a [canvas] in logical pixels. */
    fun draw(
        canvas: Canvas,
        viewer: MapViewer,
        sun: LatLng,
        strip: TimeStrip?,
        color: Color,
    ) {
        for (shade in paints.indices) paints[shade].color = color.copy(alpha = alphas[shade]).toArgb()
        canvas.save()
        canvas.translate(viewer.x.toFloat(), viewer.y.toFloat())
        canvas.scale(viewer.scale.toFloat(), viewer.scale.toFloat())
        val fine = fineLandShare(viewer.drawnScale)
        if (fine < 1) drawGrid(canvas, viewer, sun, strip, mask.coarse, share = 1 - fine)
        if (fine > 0) drawGrid(canvas, viewer, sun, strip, mask.fine, share = fine)
        canvas.restore()
    }

    /**
     * Draws the dots of [grid] with [share] of their full area, so the land
     * stays about as bright while one grid takes over from the other.
     */
    private fun drawGrid(
        canvas: Canvas,
        viewer: MapViewer,
        sun: LatLng,
        strip: TimeStrip?,
        grid: LandGrid,
        share: Double,
    ) {
        val x = viewer.x
        val y = viewer.y
        val scale = viewer.scale
        val dots = dotsOf[grid] ?: LandDots(grid).also { dotsOf[grid] = it }
        dots.update(viewer.projection, sun, strip)
        val diameter = (viewer.projection.dotDiameter(grid, viewer.drawnScale) * sqrt(share)).toFloat()
        for (paint in paints) paint.strokeWidth = diameter
        dots.draw(
            canvas,
            paints,
            left = (-x / scale).toFloat() - diameter,
            top = (-y / scale).toFloat(),
            right = ((viewer.viewport.width - x) / scale).toFloat() + diameter,
            bottom = ((viewer.viewport.height - y) / scale).toFloat(),
        )
    }
}

/**
 * The dots of [grid] on a map: band by band, in each band by shade and then
 * from west to east, so that those on screen are found at once and drawn with
 * a few calls.
 */
class LandDots(private val grid: LandGrid) {
    /** x and y of each dot. */
    private val points = FloatArray(2 * grid.size)

    /** The first dot of each shade of each band, and the number of dots at the end. */
    private val starts = IntArray(grid.bands * SHADES + 1)
    private val shades = ByteArray(grid.size)
    private var bandHeight = 0f

    private var projection: MapProjection? = null
    private var sun: LatLng? = null
    private var strip: TimeStrip? = null

    /** Places and shades the dots, if anything changed. */
    fun update(projection: MapProjection, sun: LatLng, strip: TimeStrip?) {
        if (projection === this.projection && sun == this.sun && strip === this.strip) return
        this.projection = projection
        this.sun = sun
        this.strip = strip
        shade(sun, strip)
        place(projection)
    }

    private fun shade(sun: LatLng, strip: TimeStrip?) {
        // The sun's elevation at a cell, like sunElevation, from the sines
        // and cosines of its row and column.
        val sinSun = sin(sun.latitude * PI / 180)
        val cosSun = cos(sun.latitude * PI / 180)
        val sinSunLongitude = sin(sun.longitude * PI / 180)
        val cosSunLongitude = cos(sun.longitude * PI / 180)
        val rowOffsets = DoubleArray(grid.rows) { grid.sinLatitudes[it] * sinSun }
        val rowFactors = DoubleArray(grid.rows) { grid.cosLatitudes[it] * cosSun }
        val columnFactors = DoubleArray(grid.columns) {
            grid.cosLongitudes[it] * cosSunLongitude + grid.sinLongitudes[it] * sinSunLongitude
        }
        val coarseRows = IntArray(grid.rows) { coarseRowAt(grid.latitudes[it]) * COARSE_COLUMNS }
        val coarseColumns = IntArray(grid.columns) { coarseColumnAt(grid.longitudes[it]) }
        for (cell in shades.indices) {
            val row = grid.cellRows[cell].toInt()
            val column = grid.cellColumns[cell].toInt()
            val elevation = rowOffsets[row] + rowFactors[row] * columnFactors[column]
            val daylight = when {
                elevation > dayLimit -> Daylight.Day
                elevation > twilightLimit -> Daylight.Twilight
                else -> Daylight.Night
            }
            val isInStrip = strip != null && strip.cells[coarseRows[row] + coarseColumns[column]]
            shades[cell] = (if (isInStrip) daylight.ordinal + STRIP_SHADE else daylight.ordinal).toByte()
        }
    }

    private fun place(projection: MapProjection) {
        val xs = FloatArray(grid.columns) { projection.x(grid.longitudes[it]).toFloat() }
        val ys = FloatArray(grid.rows) { projection.y(grid.latitudes[it]).toFloat() }
        bandHeight = (projection.size.height / grid.rows * grid.rowsPerBand).toFloat()
        var dot = 0
        for (band in 0 until grid.bands) {
            for (shade in 0 until SHADES) {
                starts[band * SHADES + shade] = dot
                for (cell in grid.bandStarts[band] until grid.bandStarts[band + 1]) {
                    if (shades[cell].toInt() != shade) continue
                    points[2 * dot] = xs[grid.cellColumns[cell].toInt()]
                    points[2 * dot + 1] = ys[grid.cellRows[cell].toInt()]
                    dot++
                }
            }
        }
        starts[starts.lastIndex] = dot
    }

    /** Draws the dots in a part of the map, each shade with its paint. */
    fun draw(canvas: Canvas, paints: Array<Paint>, left: Float, top: Float, right: Float, bottom: Float) {
        val firstBand = (top / bandHeight).toInt().coerceIn(0, grid.bands - 1)
        val lastBand = (bottom / bandHeight).toInt().coerceIn(0, grid.bands - 1)
        for (band in firstBand..lastBand) {
            for (shade in 0 until SHADES) {
                val start = starts[band * SHADES + shade]
                val end = starts[band * SHADES + shade + 1]
                val first = firstFrom(left, start, end)
                val count = firstFrom(right, first, end) - first
                if (count > 0) canvas.drawPoints(points, 2 * first, 2 * count, paints[shade])
            }
        }
    }

    /** The first dot from [start] until [end] that is not west of [x], or [end]. */
    private fun firstFrom(x: Float, start: Int, end: Int): Int {
        var low = start
        var high = end
        while (low < high) {
            val middle = (low + high) / 2
            if (points[2 * middle] < x) low = middle + 1 else high = middle
        }
        return low
    }
}
