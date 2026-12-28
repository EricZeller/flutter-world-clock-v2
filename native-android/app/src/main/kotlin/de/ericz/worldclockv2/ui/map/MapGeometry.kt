package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.LatLng
import kotlin.math.max
import kotlin.math.sqrt

/** Latitude of the northern and southern map edge. */
const val MAP_NORTH = 84.0
const val MAP_SOUTH = -60.0

/** Width divided by height of the (equirectangular) map. */
const val MAP_ASPECT_RATIO = 360 / (MAP_NORTH - MAP_SOUTH)

/**
 * A point on the map or on screen in logical pixels, in the precision that
 * the map is moved and zoomed with.
 */
data class MapPoint(val x: Double, val y: Double)

data class MapSize(val width: Double, val height: Double) {
    /** The smallest map that still covers the whole of a viewport of this size. */
    fun coveringMap(): MapSize {
        val height = max(height, width / MAP_ASPECT_RATIO)
        return MapSize(height * MAP_ASPECT_RATIO, height)
    }
}

/** Equirectangular projection of the map area onto a map of [size]. */
class MapProjection(val size: MapSize) {
    fun x(longitude: Double): Double = (longitude + 180) / 360 * size.width

    fun y(latitude: Double): Double = (MAP_NORTH - latitude) / (MAP_NORTH - MAP_SOUTH) * size.height

    fun project(point: LatLng) = MapPoint(x(point.longitude), y(point.latitude))

    /**
     * Diameter of a land dot of [grid] on this map at the zoom level [scale]:
     * 62% of a cell at the zoom level the grid is drawn from, then growing
     * with the square root of the zoom, so that dots zoomed in far stay dots
     * rather than blobs, but do not vanish between them either.
     */
    fun dotDiameter(grid: LandGrid, scale: Double = 1.0): Double =
        size.width / grid.columns * 0.62 * sqrt(grid.drawnFrom / scale)
}
