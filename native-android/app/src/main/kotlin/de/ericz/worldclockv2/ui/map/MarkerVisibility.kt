package de.ericz.worldclockv2.ui.map

import de.ericz.worldclockv2.model.City

/** Cities of this size are labeled when the map is zoomed in a little. */
const val METROPOLIS_POPULATION = 5_000_000

/**
 * Cities of this size are labeled at a medium zoom and have markers at every
 * zoom; smaller ones are labeled only when zoomed in far.
 */
const val BIG_CITY_POPULATION = 1_000_000

/**
 * A city of at least [BIG_CITY_POPULATION] inhabitants or a capital; also a
 * city of an older version, whose population is unknown.
 */
fun isBigCity(city: City): Boolean =
    city.isCapital || city.population == null || city.population >= BIG_CITY_POPULATION

/**
 * Whether the marker of [city] is drawn at the zoom level [scale]: those of
 * smaller cities only once the map is zoomed in, so that 800 cities do not
 * cover the continents. Selected and custom cities are always drawn.
 */
fun isMarkerVisible(city: City, isSelected: Boolean, scale: Double): Boolean =
    isSelected || city.isCustom || isBigCity(city) || scale >= 2

/**
 * Whether the name of [city] is drawn at the zoom level [scale]: the bigger
 * the city, the sooner; capitals like big cities. Custom cities count as
 * metropolises; a city of an older version without a population as a small
 * one.
 */
fun isLabelVisible(city: City, isSelected: Boolean, scale: Double): Boolean {
    val population = city.population ?: 0
    return when {
        isSelected -> true
        city.isCustom || population >= METROPOLIS_POPULATION -> scale >= 1.6
        population >= BIG_CITY_POPULATION || city.isCapital -> scale >= 3
        else -> scale >= 5
    }
}
