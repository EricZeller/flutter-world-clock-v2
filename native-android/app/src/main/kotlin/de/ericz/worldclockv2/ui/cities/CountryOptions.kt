package de.ericz.worldclockv2.ui.cities

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.util.PlaceNames
import de.ericz.worldclockv2.util.SortableName
import de.ericz.worldclockv2.util.searchTextOf

/**
 * A country of the bundled cities, identified by its flag: the flags are named by ISO code, so Hong
 * Kong stays apart from the rest of China although the cities of both name China as their country.
 */
class CountryOption(
    val flag: String,
    /** The English name the country's cities are saved with. */
    val name: String,
    /** The name in the app's language, see [PlaceNames.country]. */
    val localName: String,
    /**
     * The [localName], followed by its capital or biggest city if another flag has the same name:
     * China (Beijing) and China (Hong Kong).
     */
    val label: String,
    /** The zones of its cities and of the tz database, by IANA id and sorted by label. */
    val zones: Map<String, ZoneOption>,
    /** Everything the country can be found by: its label, its English name and the names of its capital. */
    val searchText: String,
) {
    /**
     * The zone of [zones] that [timeZone] is or is offered as, such as `Europe/Berlin` for
     * `Europe/Busingen`, see [CountryZone.sameTime].
     */
    fun zoneFor(timeZone: String?): String? =
        if (timeZone in zones) timeZone
        else zones.values.firstOrNull { timeZone in it.countryZone?.sameTime.orEmpty() }?.timeZone
}

/**
 * A time zone of a country: one of the tz database's zones of the country, one of its bundled cities,
 * or usually both.
 */
class ZoneOption(
    val timeZone: String,
    /** The zone in the tz database's list of the country's zones. */
    val countryZone: CountryZone?,
    /** The bundled cities of the country in this zone. */
    val cities: List<City>,
    names: PlaceNames,
) {
    val label: String = timeZoneLabel(timeZone)

    /** Where in the country the zone applies, such as `MST - BC (most areas)`. */
    val comment: String = countryZone?.comment.orEmpty()

    /**
     * Everything the zone can be found by: its label, its cities, where it applies and the zones it is
     * offered for.
     */
    val searchText: String = searchTextOf(
        buildList {
            add(label)
            cities.forEach { addAll(names.namesOf(it)) }
            add(comment)
            countryZone?.sameTime?.forEach { (zone, comment) ->
                add(timeZoneLabel(zone))
                add(comment)
            }
        },
    )
}

/** `America/New_York` reads better and is easier to find as `America/New York`. */
fun timeZoneLabel(timeZone: String): String = timeZone.replace('_', ' ')

/**
 * The countries of the bundled [cities], labeled in the language of [names] and sorted by label, with
 * the zones of their cities and of [countryZones]. Custom cities are left out: they may spell their
 * country differently.
 */
fun countryOptions(
    cities: List<City>,
    countryZones: Map<String, List<CountryZone>>,
    names: PlaceNames,
): List<CountryOption> {
    val citiesByFlag = cities.filter { !it.isCustom && it.flag.isNotEmpty() }.groupBy { it.flag }
    val flagsPerName = citiesByFlag.values.groupingBy { names.country(it.first()) }.eachCount()
    return citiesByFlag.map { (flag, citiesOfCountry) ->
        val name = citiesOfCountry.first().country
        val localName = names.country(citiesOfCountry.first())
        val mainCity = mainCity(citiesOfCountry)
        val label =
            if (flagsPerName.getValue(localName) > 1) "$localName (${names.name(mainCity)})" else localName
        val listedZones = countryZones[CountryZone.countryCode(flag)].orEmpty()
        CountryOption(
            flag = flag,
            name = name,
            localName = localName,
            label = label,
            zones = zoneOptions(citiesOfCountry, listedZones, names),
            // Found by its names and its capital's, not by every city: with 800 cities, "ab" would
            // list India for Ahmedabad.
            searchText = searchTextOf(listOf(label, name) + names.namesOf(mainCity)),
        )
    }.sortedBy { SortableName(it.label) }
}

/** A country without [countryZones] in the tz database's list (Kosovo) still has those of its [cities]. */
private fun zoneOptions(
    cities: List<City>,
    countryZones: List<CountryZone>,
    names: PlaceNames,
): Map<String, ZoneOption> {
    val listed = countryZones.associateBy { it.timeZone }
    val used = cities.groupBy { it.timeZone }
    return (listed.keys + used.keys)
        .map { ZoneOption(it, listed[it], used[it].orEmpty(), names) }
        .sortedBy { SortableName(it.label) }
        .associateBy { it.timeZone }
}

/** The capital among [cities], else the most populous, else the first. */
private fun mainCity(cities: List<City>): City =
    cities.firstOrNull { it.isCapital } ?: cities.maxBy { it.population ?: 0 }

/** A city's own name and those of its language, such as München. */
private fun PlaceNames.namesOf(city: City): List<String> = listOf(city.name) + otherNames(city)
