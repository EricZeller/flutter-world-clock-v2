package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City
import kotlin.math.hypot

/** The cities of the map with their places, kept as long as the list stays as it is. */
class MapCities(private val source: List<City>) {
    val all: List<City> = source.toList()
    val positions = all.map(::cityPosition)

    /** Which city is nearest to each part of the map, found when the first one is tapped. */
    val nearest by lazy { NearestCities(all) }

    /**
     * Whether this was made from [cities] as they are now: the list may have
     * got or lost a custom city since, or an edited one in its place, which
     * can still be equal to the one before.
     */
    fun isOf(cities: List<City>): Boolean =
        cities === source && cities.size == all.size && all.indices.all { cities[it] === all[it] }
}

/** The markers of [cities], of which the selected ones and the highlighted one stand out. */
class MapMarkers(val cities: MapCities, selected: Collection<City>, private val highlighted: City?) {
    /** Whether each city is a selected one or the highlighted one. */
    val isSelected: BooleanArray

    /**
     * The cities by their importance: the highlighted one, whose name no
     * favorite close to it may cover, the selected ones, custom ones and then
     * the biggest. Whoever comes first is on top of the others, and their
     * labels give way to its own.
     */
    val order: IntArray

    init {
        val favorites = selected.toSet()
        val layers = cities.all.map { city ->
            when (city) {
                highlighted -> 2
                in favorites -> 1
                else -> 0
            }
        }
        isSelected = BooleanArray(layers.size) { layers[it] > 0 }
        order = layers.indices.sortedWith(
            compareByDescending<Int> { layers[it] }
                .thenByDescending { cities.all[it].isCustom }
                .thenByDescending { cities.all[it].population ?: 0 }
        ).toIntArray()
    }

    /**
     * The marker closest to a [place] of the map within [TAP_RADIUS] on
     * screen, if any is drawn there at the zoom level [scale]. Of several at the
     * same place, such as custom cities of one time zone, the one after the
     * highlighted city.
     */
    fun closestTo(place: MapPoint, projection: MapProjection, scale: Double): City? {
        val closest = mutableListOf<City>()
        var distance = TAP_RADIUS / scale
        for ((index, city) in cities.all.withIndex()) {
            if (!isMarkerVisible(city, isSelected[index], scale)) continue
            val position = projection.project(cities.positions[index])
            val current = hypot(position.x - place.x, position.y - place.y)
            if (current < distance) {
                distance = current
                closest.clear()
                closest += city
            } else if (current == distance && closest.isNotEmpty()) {
                closest += city
            }
        }
        if (closest.isEmpty()) return null
        return closest[(closest.indexOf(highlighted) + 1) % closest.size]
    }

    companion object {
        /** How close (in logical pixels on screen) a tap must be to a marker. */
        const val TAP_RADIUS = 24.0
    }
}
