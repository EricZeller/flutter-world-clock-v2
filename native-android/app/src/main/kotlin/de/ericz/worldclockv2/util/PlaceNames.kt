package de.ericz.worldclockv2.util

import android.content.res.AssetManager
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.liveUtcOffset
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Countries and cities in an app language. Cities are stored with their
 * English name and the English name of their country, which are translated when
 * they are shown ([name], [country]), and can be found by their [otherNames]
 * besides their own.
 */
class PlaceNames private constructor(
    /** The rules behind the offsets in [details] and [searchText]. */
    val zones: TimeZones,
    /** Countries by the ISO code of their flag. */
    private val englishCountries: Map<String, String>,
    private val countries: Map<String, String>,
    /** Cities by [key], only those with another name than in English. */
    private val cities: Map<String, String>,
    private val exonyms: Map<String, List<String>>,
) {
    private val searchTexts = ConcurrentHashMap<SearchKey, SearchTexts>()
    private val sortableNames = ConcurrentHashMap<String, SortableName>()

    /**
     * The country of [city] in the language: Deutschland for Germany in German.
     * Cities name their country in English and are translated by the ISO code of
     * their flag, as long as they name that flag's country: older versions could
     * save a custom city with any flag and any country, which is shown as it was
     * entered.
     */
    fun country(city: City): String {
        if (city.flag.isEmpty()) return city.country
        val code = CountryZone.countryCode(city.flag)
        if (englishCountries[code] != city.country) return city.country
        return countries[code] ?: city.country
    }

    /**
     * The name [city] is shown with: the one the user gave it, or else its
     * [cityName].
     */
    fun name(city: City): String = city.label ?: cityName(city)

    /**
     * The name of [city] itself: München for Munich in German. A custom city is
     * called as it was entered.
     */
    fun cityName(city: City): String =
        if (city.isCustom) city.name else cities[key(city)] ?: city.name

    /** The [name] of [city] to sort by, folded only the first time. */
    fun sortableName(city: City): SortableName = sortable(name(city))

    /** The [country] of [city] to sort by, folded only the first time. */
    fun sortableCountry(city: City): SortableName = sortable(country(city))

    private fun sortable(name: String) = sortableNames.getOrPut(name) { SortableName(name) }

    /**
     * The country and current offset shown below a city, such as `Deutschland,
     * UTC+01:00` in winter. A city the user gave a name comes with its own:
     * `Toronto, Kanada, UTC-05:00` below `Mama`.
     */
    fun details(city: City, now: Instant): String = listOfNotNull(
        city.label?.let { cityName(city) },
        country(city),
        zones.liveUtcOffset(city.timeZone, now),
    ).filter { it.isNotEmpty() }.joinToString(", ")

    /**
     * Other names of the bundled [city] in the language, such as München for
     * Munich. A custom city is only found by its own name.
     */
    fun otherNames(city: City): List<String> =
        if (city.isCustom) emptyList() else exonyms[key(city)].orEmpty()

    /**
     * Everything [city] is found by: its names, its country in English and in
     * the language, its time zone and current offset. See [matchesSearch].
     */
    fun searchText(city: City, now: Instant): String {
        val key = SearchKey(city.name, city.country, city.timeZone, city.flag, city.isCustom)
        val texts = searchTexts.getOrPut(key) { searchTextsOf(city) }
        val offset = foldForSearch(zones.liveUtcOffset(city.timeZone, now))
        return if (texts.german == null) texts.plain + offset
        else texts.plain + offset + " " + texts.german + offset
    }

    /** Folded once, since every letter typed into a search field looks through all cities. */
    private fun searchTextsOf(city: City): SearchTexts {
        val names = listOf(city.name) + otherNames(city)
        val text = (names + city.country + country(city) + city.timeZone)
            .filter { it.isNotEmpty() }
            .joinToString("") { "$it " }
        val plain = foldForSearch(text)
        return SearchTexts(plain, german = foldForSearch(text, german = true).takeIf { it != plain })
    }

    /** All of a city that decides about its [SearchTexts]. */
    private data class SearchKey(
        val name: String,
        val country: String,
        val timeZone: String,
        val flag: String,
        val isCustom: Boolean,
    )

    /**
     * What [searchTextOf] makes of a city without its offset, the only part that
     * changes: all names, and again with umlauts spelled out if there are any.
     */
    private class SearchTexts(val plain: String, val german: String?)

    companion object {
        private val translations = setOf("de", "es", "fr", "pt")

        /** The names in [language], in English if the app is not translated into it. */
        fun load(assets: AssetManager, language: String, zones: TimeZones): PlaceNames =
            load(language, zones) { path -> assets.open(path).bufferedReader().use { it.readText() } }

        fun load(language: String, zones: TimeZones, readAsset: (path: String) -> String): PlaceNames {
            fun read(language: String) =
                StrictJson.parseToJsonElement(readAsset("place_names/$language.json")).jsonObject
            fun JsonObject.names(section: String) =
                getValue(section).jsonObject.mapValues { it.value.jsonPrimitive.content }

            val english = read("en").names("countries")
            if (language !in translations) return PlaceNames(zones, english, english, emptyMap(), emptyMap())
            val names = read(language)
            return PlaceNames(
                zones = zones,
                englishCountries = english,
                countries = names.names("countries"),
                cities = names.names("cities"),
                exonyms = names.getValue("exonyms").jsonObject.mapValues { (_, others) ->
                    others.jsonArray.map { it.jsonPrimitive.content }
                },
            )
        }

        /**
         * What a bundled city is listed under: its name and the ISO code of its
         * flag, `Hyderabad|in`, since the Hyderabads of India and Pakistan have
         * names of their own in other languages.
         */
        private fun key(city: City) = "${city.name}|${CountryZone.countryCode(city.flag)}"
    }
}
