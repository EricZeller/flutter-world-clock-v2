package de.ericz.worldclockv2.ui.cities

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.ui.components.DropdownEntry
import de.ericz.worldclockv2.ui.components.SearchableDropdownState
import de.ericz.worldclockv2.util.matchesSearch
import java.time.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the dialog offers, finds, saves and shows for all bundled cities, compared with the Dart code by
 * `tools/reference/dialogs_reference_test.dart`.
 */
class CountryOptionsReferenceTest {
    private val countryZones =
        CountryZone.parseAll(repositoryFile("assets/data/country_zones.json").readText())
    private val reference by lazy { LogicReference.load("dialogs_countries") }
    private val pairs = ('a'..'z').flatMap { first -> ('a'..'z').map { "$first$it" } }

    private fun state(language: String = "en", editing: City? = null) =
        CustomCityState(LogicData.cities, countryZones, LogicData.placeNames(language), editing)

    private fun options(language: String) =
        countryOptions(LogicData.cities, countryZones, LogicData.placeNames(language))

    private fun flagsFound(options: List<CountryOption>, query: String) =
        options.filter { matchesSearch(it.searchText, query) }.joinToString(" ") { it.flag }

    private fun zonesFound(country: CountryOption, query: String) =
        country.zones.values.filter { matchesSearch(it.searchText, query) }.joinToString(" ") { it.timeZone }

    @Test
    fun `the countries are labeled and sorted as in Dart`() {
        for (language in LogicData.languages) {
            assertEquals(
                language,
                reference.map("labels").getValue(language).jsonArray.map { it.texts },
                options(language).map { listOf(it.flag, it.label) },
            )
        }
    }

    @Test
    fun `the countries are found as in Dart`() {
        for ((language, searches) in reference.map("searches")) {
            val options = options(language)
            for ((query, flags) in searches.jsonArray.map { it.texts }) {
                assertEquals("$query in $language", flags, flagsFound(options, query))
            }
        }
        reference.assertLines(
            "every search",
            LogicData.languages.associateWith { language ->
                val options = options(language)
                pairs.map { it to flagsFound(options, it) }
                    .filter { (_, flags) -> flags.isNotEmpty() }
                    .map { (query, flags) -> "$query $flags" }
            },
        )
    }

    @Test
    fun `each country offers and finds the zones it has in Dart`() {
        val options = options("en").sortedBy { it.flag }
        assertEquals(
            reference.map("zones").mapValues { (_, zones) -> zones.jsonArray.map { it.texts } },
            options.associate { country ->
                country.flag to country.zones.values.map { listOf(it.timeZone, it.label, it.comment) }
            },
        )
        for ((flag, searches) in reference.map("zone searches")) {
            val country = options.single { it.flag == flag }
            for ((query, zones) in searches.jsonObject) {
                assertEquals("$query in $flag", zones.text, zonesFound(country, query))
            }
        }
        reference.assertLines(
            "every zone search",
            options.associate { country ->
                country.flag to pairs.map { it to zonesFound(country, it) }
                    .filter { (_, zones) -> zones.isNotEmpty() }
                    .map { (query, zones) -> "$query $zones" }
            },
        )
    }

    @Test
    fun `picking a country preselects the zone it does in Dart`() {
        val state = state()
        for ((flag, zone) in reference.map("preselected")) {
            state.pickCountry("us.webp")
            state.zoneMenu.field.edit { replace(0, length, "x") }
            state.zoneMenu.onFieldChange()
            state.pickCountry(flag)
            assertEquals(flag, zone.text, state.timeZone)
        }
    }

    @Test
    fun `every zone of every country is saved as in Dart`() {
        val july = Instant.parse("${reference["year"].text}-12-28T08:00:00Z")
        val state = state()
        state.name.edit { append(" Mein Ort ") }
        val saved = reference.list("saved").map { (it as JsonArray).map { value -> value.text } }
        assertEquals(388, saved.size)
        for (expected in saved) {
            state.pickCountry(expected[0]!!)
            state.pickZone(expected[1]!!)
            val city = state.save(july)
            assertEquals(
                expected,
                listOf(
                    city.flag, city.timeZone, city.name, city.country, city.utc, city.weatherZone,
                    "${city.latitude}", "${city.longitude}", "${city.isCustom}",
                ),
            )
        }
    }

    @Test
    fun `cities of older versions are shown as in Dart`() {
        val hints = mapOf(
            "en" to "Pick a country first",
            "de" to "Wähle zuerst ein Land",
            "fr" to "Choisissez d’abord un pays",
        )
        for ((language, rows) in LogicReference.load("dialogs_editing").map("shown")) {
            for (row in rows.jsonArray.map { (it as JsonArray).map { value -> value.text } }) {
                val (flag, country, zone) = row
                val city = City("Zuhause", country!!, zone!!, flag!!, "+09:00", "Zuhause", isCustom = true)
                val state = state(language, city)
                val isKnown = state.country != null
                val shown = listOf(
                    state.country?.flag,
                    "${state.countryMenu.field.text}",
                    "${state.unknownCountry != null}",
                    state.timeZone,
                    "${state.zoneMenu.field.text}",
                    "$isKnown",
                    if (isKnown) state.zone?.comment?.ifEmpty { null } else hints[language],
                    "${state.isZoneForeign}",
                    "${state.canSave}",
                )
                assertEquals("$flag, $country, $zone in $language", row.drop(3), shown)
            }
        }
    }
}

/** Picks the country of [flag] in the menu, whatever is typed there. */
internal fun CustomCityState.pickCountry(flag: String) = countryMenu.pick { it.value == flag }

internal fun CustomCityState.pickZone(timeZone: String) = zoneMenu.pick { it.value == timeZone }

private fun SearchableDropdownState.pick(isWanted: (DropdownEntry) -> Boolean) {
    if (isOpen) close()
    toggle()
    pick(shown.indexOfFirst(isWanted))
}
