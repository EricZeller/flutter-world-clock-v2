package de.ericz.worldclockv2.ui.cities

import de.ericz.worldclockv2.model.City

/** The names the user gave these favorites, by the ID of the city. */
internal fun List<City>.ownNames(): Map<String, String> =
    mapNotNull { city -> city.label?.let { city.id to it } }.toMap()

/** The same cities, those among them that the user gave [names] with these. */
internal fun List<City>.withNames(names: Map<String, String>): List<City> =
    if (names.isEmpty()) this else map { city -> names[city.id]?.let(city::withLabel) ?: city }
