package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.utcOffset
import java.time.Duration
import java.time.Instant

enum class CitySort { City, Country, Utc, Continent }

/**
 * Sorts cities with custom cities always listed first. Names are compared
 * ignoring case and diacritics, cities and countries by their names in the
 * language of [names], UTC offsets as they are at [now].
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
        CitySort.Utc -> compareBy({ it.offset }, { it.name })
        CitySort.Continent -> compareBy({ it.city.timeZone }, { it.name })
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
 * Search over name, country, time zone and UTC offset at [now] that ignores
 * case and diacritics. Cities are found by their names and countries in English
 * and in the language of [names], see [PlaceNames.searchText], and by offsets
 * such as `+1`, `UTC-05:00` or `gmt+5:30`.
 */
fun filterCities(
    cities: Iterable<City>,
    query: String,
    names: PlaceNames,
    now: Instant,
): List<City> {
    if (query.isBlank()) return cities.toList()
    val match = offsetInQuery.find(query)
    val offset = match?.let(::offsetOf)
    val search = SearchQuery(if (match == null) query else query.replaceRange(match.range, " "))
    return cities.filter { city ->
        (offset == null || names.zones.utcOffset(city.timeZone, now) == offset) &&
            search.matches(names.searchText(city))
    }
}

/** Spelled out like the digits: `\s` and `\d` stand for more characters on Android than in the tests. */
private const val SPACE = """[\s\p{Z}]"""

private val offsetInQuery = Regex(
    """(?<=^|$SPACE)(?:(?:utc|gmt)$SPACE*)?([+\-\u2212])([0-9]{1,2})(?::?([0-9]{2}))?(?=$SPACE|$)""" +
        """|(?<=^|$SPACE)(?:utc|gmt)(?=$SPACE|$)""",
    RegexOption.IGNORE_CASE,
)

/** The offset in a [match] of [offsetInQuery]; UTC alone is none. */
private fun offsetOf(match: MatchResult): Duration {
    val (sign, hours, minutes) = match.destructured
    val offset = Duration.ofHours(hours.ifEmpty { "0" }.toLong())
        .plusMinutes(minutes.ifEmpty { "0" }.toLong())
    return if (sign.isEmpty() || sign == "+") offset else offset.negated()
}
