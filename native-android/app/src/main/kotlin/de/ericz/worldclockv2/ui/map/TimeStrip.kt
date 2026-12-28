package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.TimeZones
import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * The city nearest to every cell of the coarse grid of the map. The app knows
 * no borders of time zones, so a place is taken to have the time of its
 * nearest city, which is right wherever cities are not far apart.
 *
 * Finding them takes too long for the main thread.
 */
class NearestCities(cities: List<City>) {
    private val cities = cities.toList()
    private val nearest = IntArray(COARSE_ROWS * COARSE_COLUMNS)

    init {
        // The cities from south to north: the search of a row starts at its
        // latitude and stops in both directions once a city is further north
        // or south than the nearest one found is away, which leaves a few
        // dozen of the cities to look at instead of all of them.
        val count = cities.size
        val positions = this.cities.map(::cityPosition)
        val order = positions.indices.sortedBy { positions[it].latitude }.toIntArray()
        val latitudes = DoubleArray(count) { positions[order[it]].latitude }
        val longitudes = DoubleArray(count) { positions[order[it]].longitude }
        for (row in 0 until COARSE_ROWS) {
            val latitude = MAP_NORTH - (row + 0.5) * COARSE_STEP
            // A degree of longitude is shorter the further from the equator.
            val shrink = cos(latitude * PI / 180)
            var north = 0
            while (north < count && latitudes[north] < latitude) north++
            for (column in 0 until COARSE_COLUMNS) {
                val longitude = -180 + (column + 0.5) * COARSE_STEP
                var closest = -1
                var best = Double.POSITIVE_INFINITY

                /** Whether the city [i] is close enough in latitude to go on beyond it. */
                fun compare(i: Int): Boolean {
                    val dy = latitudes[i] - latitude
                    if (dy * dy >= best) return false
                    var dx = abs(longitudes[i] - longitude)
                    if (dx > 180) dx = 360 - dx
                    dx *= shrink
                    val distance = dx * dx + dy * dy
                    if (distance < best) {
                        best = distance
                        closest = order[i]
                    }
                    return true
                }

                var up = north
                var down = north - 1
                while (up < count || down >= 0) {
                    if (up < count) up = if (compare(up)) up + 1 else count
                    if (down >= 0) down = if (compare(down)) down - 1 else -1
                }
                nearest[row * COARSE_COLUMNS + column] = closest
            }
        }
    }

    /**
     * The city nearest to the coarse cell [cell], see [coarseCellAt], or
     * `null` without any city.
     */
    fun at(cell: Int): City? = cities.getOrNull(nearest[cell])

    /** The part of the map where it is as late as in [city] at [now]. */
    fun stripOf(city: City, zones: TimeZones, now: Instant): TimeStrip {
        val offsets = HashMap<String, Duration>()
        fun offset(city: City) = offsets.getOrPut(city.timeZone) { zones.find(city.timeZone).offsetAt(now) }
        val wanted = offset(city)
        val isSame = BooleanArray(cities.size) { offset(cities[it]) == wanted }
        return TimeStrip(BooleanArray(nearest.size) { cell -> nearest[cell] >= 0 && isSame[nearest[cell]] })
    }
}

/**
 * The part of the map that shares the time of a city: whether each cell of
 * the coarse grid is in it, see [coarseCellAt].
 */
class TimeStrip(val cells: BooleanArray) {
    fun contains(latitude: Double, longitude: Double): Boolean = cells[coarseCellAt(latitude, longitude)]
}
