package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.time.listedUtcOffset
import de.ericz.worldclockv2.ui.components.DropdownEntry
import de.ericz.worldclockv2.ui.components.SearchableDropdownState
import de.ericz.worldclockv2.util.PlaceNames
import de.ericz.worldclockv2.util.foldForSearch
import de.ericz.worldclockv2.util.matchesSearch
import java.time.Instant

/**
 * What is entered in the [CustomCityDialog]: a new city, or the changes to [editing]. The countries,
 * their flags and their time zones are those of the bundled cities among [cities] and of
 * [countryZones], see [countryOptions].
 */
class CustomCityState(
    private val cities: List<City>,
    private val countryZones: Map<String, List<CountryZone>>,
    private var names: PlaceNames,
    val editing: City? = null,
) {
    val name = TextFieldState(editing?.name.orEmpty())

    var country: CountryOption? by mutableStateOf(null)
        private set
    var timeZone: String? by mutableStateOf(null)
        private set

    /**
     * The country of an edited city that is none of the list; shown as an error until another country
     * is picked or typed.
     */
    var unknownCountry: String? by mutableStateOf(null)
        private set

    /** The country in the field is only the picked one as long as nothing else is typed. */
    val countryMenu = SearchableDropdownState(
        matches = ::matchesSearch,
        onTextChange = { text ->
            if (country != null && text != country?.label) change { country = null }
            if (unknownCountry != null && text != unknownCountry) change { unknownCountry = null }
        },
        onPick = ::pickCountry,
    )

    val zoneMenu = SearchableDropdownState(
        matches = ::matchesSearch,
        onTextChange = { text ->
            if (timeZone != null && text != timeZone?.let(::timeZoneLabel)) change { timeZone = null }
        },
        onPick = { change { timeZone = it } },
    )

    private var countries: List<CountryOption> = countryOptions(cities, countryZones, names)

    init {
        if (editing != null) showEditing(editing)
        offerEntries()
    }

    private fun showEditing(editing: City) {
        val match = matchCountry(editing)
        val name = editing.country.trim()
        country = match
        if (match != null) {
            countryMenu.setText(match.label)
        } else if (name.isNotEmpty()) {
            unknownCountry = name
            countryMenu.setText(name)
        }
        // Shown even if it is no zone of the country, so it can be fixed. A zone that is offered as
        // another one, such as Europe/Busingen as Europe/Berlin, is shown as that one.
        val zone = match?.zoneFor(editing.timeZone) ?: editing.timeZone
        timeZone = zone
        zoneMenu.setText(timeZoneLabel(zone))
    }

    /**
     * The country [city] was saved with. Cities of older versions could combine any flag, country name
     * and time zone, so the flag and the name are both tried, preferring a country that has the city's
     * time zone and then the flag. The name may be in English or in the app's language. A city without
     * country and without a known flag gets the only country of its zone.
     */
    private fun matchCountry(city: City): CountryOption? {
        fun hasZone(country: CountryOption) = country.zoneFor(city.timeZone) != null
        val name = foldForSearch(city.country.trim())
        val ofFlag = countries.firstOrNull { it.flag == city.flag }
        if (name.isEmpty() && ofFlag == null) return countries.singleOrNull(::hasZone)
        val candidates = countries.filter {
            it.flag == city.flag || foldForSearch(it.name) == name || foldForSearch(it.localName) == name
        }
        return candidates.firstOrNull(::hasZone) ?: ofFlag ?: candidates.firstOrNull()
    }

    /** Labels everything in the language of [names]; what is picked stays. */
    fun relabel(names: PlaceNames) {
        if (names === this.names) return
        this.names = names
        countries = countryOptions(cities, countryZones, names)
        val picked = country?.let { old -> countries.first { it.flag == old.flag } }
        country = picked
        if (picked != null) countryMenu.setText(picked.label)
        offerEntries()
    }

    /**
     * Picks the country of [flag] and keeps the time zone only if it is one of the country's, or
     * offered as one of them. Otherwise the zone of the country's bundled cities is preselected if they
     * all have the same one, such as Europe/Berlin for Germany. That also picks the only zone of a
     * country.
     */
    private fun pickCountry(flag: String?) {
        val picked = countries.firstOrNull { it.flag == flag } ?: return
        val zone = picked.zoneFor(timeZone)
            ?: picked.zones.values.singleOrNull { it.cities.isNotEmpty() }?.timeZone
        val text = zone?.let(::timeZoneLabel).orEmpty()
        change {
            country = picked
            timeZone = zone
            if (text != zoneMenu.field.text.toString()) zoneMenu.setText(text)
        }
    }

    private fun change(change: () -> Unit) {
        change()
        offerEntries()
    }

    private fun offerEntries() {
        countryMenu.offer(countries.map { DropdownEntry(it.flag, it.label, it.searchText) })
        val zones = country?.zones?.values.orEmpty()
        zoneMenu.offer(zones.map { DropdownEntry(it.timeZone, it.label, it.searchText, it.comment) })
    }

    /** The picked zone, if it is one of the picked country. */
    val zone: ZoneOption? get() = country?.zones?.get(timeZone)

    /** Whether a zone is shown that is none of the country. */
    val isZoneForeign: Boolean get() = country != null && timeZone != null && zone == null

    val canSave: Boolean get() = name.text.isNotBlank() && zone != null

    /**
     * The city as it is entered. It gets the offset of a bundled city in the zone, else the zone's. The
     * map shows it at the zone's principal location (Berlin for Europe/Berlin), or at the first bundled
     * city of a zone that zone.tab lacks.
     */
    fun save(now: Instant): City {
        val country = checkNotNull(country)
        val zone = checkNotNull(zone)
        val name = name.text.trim().toString()
        val template = zone.cities.firstOrNull()
        return City(
            name = name,
            country = country.name,
            timeZone = zone.timeZone,
            flag = country.flag,
            utc = template?.utc ?: names.zones.listedUtcOffset(zone.timeZone, now),
            // With the country, so wttr.in does not pick a namesake elsewhere.
            weatherZone = "$name, ${country.name}",
            latitude = zone.countryZone?.latitude ?: template?.latitude,
            longitude = zone.countryZone?.longitude ?: template?.longitude,
            isCustom = true,
        )
    }
}
