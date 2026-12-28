package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.ui.components.SearchableDropdownState

internal fun bundled(
    name: String,
    country: String,
    timeZone: String,
    flag: String,
    utc: String = "+00:00",
    latitude: Double? = null,
    longitude: Double? = null,
) = City(name, country, timeZone, flag, utc, weatherZone = name, latitude, longitude)

internal fun custom(
    country: String = "",
    flag: String = "",
    timeZone: String = "Asia/Tokyo",
    name: String = "Zuhause",
    utc: String = "+09:00",
) = City(name, country, timeZone, flag, utc, weatherZone = name, isCustom = true)

/** The bundled cities of most tests, a few with what has to be told apart. */
internal val fewCities = listOf(
    // Listed first and sharing the zone of Paris, so a city of France has to be picked on purpose for
    // the coordinates.
    bundled("Monaco", "Monaco", "Europe/Paris", "mc.webp", "+02:00", 43.73, 7.42),
    bundled("Paris", "France", "Europe/Paris", "fr.webp", "+02:00", 48.86, 2.35),
    City.Berlin,
    tokyo,
    bundled("New York", "United States", "America/New_York", "us.webp", "-04:00"),
    bundled("Los Angeles", "United States", "America/Los_Angeles", "us.webp", "-07:00"),
    bundled("Seattle", "United States", "America/Los_Angeles", "us.webp", "-07:00"),
    bundled("Beijing", "China", "Asia/Shanghai", "cn.webp", "+08:00"),
    bundled("Hong Kong", "China", "Asia/Hong_Kong", "hk.webp", "+08:00"),
    // Custom cities offer neither their country nor their coordinates.
    custom(country = "Atlantis", flag = "gr.webp", timeZone = "Europe/Athens"),
)

/** The zones of each country in the tz database, as the app ships them. */
internal val allCountryZones: Map<String, List<CountryZone>> by lazy {
    CountryZone.parseAll(repositoryFile("assets/data/country_zones.json").readText())
}

/** The dialog with all bundled cities and zones. */
internal fun bundledState(language: String = "en", editing: City? = null) =
    CustomCityState(LogicData.cities, allCountryZones, LogicData.placeNames(language), editing)

internal val SearchableDropdownState.text: String get() = field.text.toString()

internal fun SearchableDropdownState.type(text: String) {
    field.setTextAndPlaceCursorAtEnd(text)
    onFieldChange()
}

/** Types [query] and returns what the menu lists then. */
internal fun SearchableDropdownState.search(query: String): List<String> {
    type(query)
    return shown.map { it.label }
}

/** Taps the field and returns what the menu lists then. */
internal fun SearchableDropdownState.tap(): List<String> {
    toggle()
    return if (isOpen) shown.map { it.label } else emptyList()
}

internal fun SearchableDropdownState.pick(label: String) = pick(shown.indexOfFirst { it.label == label })

/** Searches for [query] and picks the entry [label]. */
internal fun SearchableDropdownState.find(query: String, label: String = query) {
    type(query)
    pick(label)
}
