package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.utcOffset
import java.time.Instant

enum class CitySort { City, Country, Utc, Continent }

/**
 * Sorts cities with custom cities always listed first. Names are compared
 * ignoring case and diacritics, cities and countries as [names] shows them,
 * UTC offsets as they are at [now]. Cities with the same offset or time zone
 * keep the order of [cities].
 */
fun sortCities(
    cities: Iterable<City>,
    sort: CitySort,
    names: PlaceNames,
    now: Instant,
): List<City> {
    val order: Comparator<SortKeys> = when (sort) {
        CitySort.City -> compareBy { it.name }
        CitySort.Country -> compareBy({ it.country }, { it.name })
        CitySort.Utc -> compareBy { it.offset }
        CitySort.Continent -> compareBy { it.city.timeZone }
    }
    return cities.map { SortKeys(it, names, now) }
        .sortedWith(compareBy<SortKeys> { !it.city.isCustom }.then(order))
        .map { it.city }
}

/** What a city is sorted by, found out when it is needed and not again for every comparison. */
private class SortKeys(val city: City, names: PlaceNames, now: Instant) {
    val name by lazy(LazyThreadSafetyMode.NONE) { names.sortableName(city) }
    val country by lazy(LazyThreadSafetyMode.NONE) { names.sortableCountry(city) }
    val offset by lazy(LazyThreadSafetyMode.NONE) { names.zones.utcOffset(city.timeZone, now) }
}

/**
 * Search over name, country, time zone and UTC offset that ignores case and
 * diacritics. Cities are found by their names and countries in English and in
 * the language of [names], see [PlaceNames.searchText].
 */
fun filterCities(
    cities: Iterable<City>,
    query: String,
    names: PlaceNames,
    now: Instant,
): List<City> {
    if (query.isBlank()) return cities.toList()
    val search = SearchQuery(query)
    return cities.filter { search.matches(names.searchText(it, now)) }
}
