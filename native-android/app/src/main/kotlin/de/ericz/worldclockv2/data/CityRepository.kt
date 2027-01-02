package de.ericz.worldclockv2.data

import android.util.Log
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.model.InvalidCityException
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.toDartJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Loads the bundled city list and persists custom cities, the favorites and
 * the cities of the home screen widgets. The `save` functions return `false`
 * if the values could not be stored.
 */
class CityRepository(
    private val prefs: FlutterPreferences,
    private val io: CoroutineDispatcher,
    private val readAsset: (String) -> String,
) {
    private val bundledLock = Mutex()
    private var bundled: List<City>? = null
    private var bundledByIdentity: Map<City, City>? = null
    private var countryZones: Map<String, List<CountryZone>>? = null
    private val widgetCitiesLock = Mutex()

    suspend fun loadAllCities(): List<City> = loadBundledCities() + loadCustomCities()

    /** The cities shipped with the app. Loaded once; tried again after an error. */
    suspend fun loadBundledCities(): List<City> = bundledLock.withLock {
        bundled ?: withContext(io) {
            StrictJson.parseToJsonElement(readAsset(CITIES_ASSET)).jsonArray.map(City::fromJson)
        }.also { bundled = it }
    }

    /**
     * Replaces stored copies of bundled cities by their current bundled
     * version, so fixes to the city list (e.g. a corrected UTC offset) reach
     * favorites and widget cities saved by older versions. They keep the name
     * the user gave them. Custom cities and cities that are no longer bundled
     * stay as stored.
     */
    private suspend fun resolver(): (City) -> City {
        val current = try {
            bundledByIdentity
                ?: loadBundledCities().associateBy { it }.also { bundledByIdentity = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load $CITIES_ASSET", e)
            return { it }
        }
        return { city ->
            val bundled = if (city.isCustom) null else current[city]
            when {
                bundled == null -> city
                city.label == null -> bundled
                else -> bundled.withLabel(city.label)
            }
        }
    }

    /** [cities] in their current bundled version, without duplicates, in their order. */
    suspend fun resolveCities(cities: Iterable<City>): List<City> = cities.map(resolver()).distinct()

    /**
     * The time zones of each country by ISO code, from the tz database.
     * Without them the dialog for custom cities still offers the zones of the
     * bundled cities.
     */
    suspend fun loadCountryZones(): Map<String, List<CountryZone>> = countryZones ?: withContext(io) {
        try {
            CountryZone.parseAll(readAsset(COUNTRY_ZONES_ASSET))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load $COUNTRY_ZONES_ASSET", e)
            emptyMap()
        }
    }.also { countryZones = it }

    suspend fun loadCustomCities(): List<City> =
        readCities(CUSTOM_CITIES) ?: emptyList()

    suspend fun saveCustomCities(cities: Iterable<City>): Boolean =
        write { setString(CUSTOM_CITIES, cities.toJson()) }

    /**
     * The cities shown on the home screen, never empty. Older versions stored
     * a single city, which becomes the first favorite.
     */
    suspend fun loadFavorites(): List<City> {
        val stored = readCities(FAVORITES)
        if (!stored.isNullOrEmpty()) return resolveCities(stored)
        return listOf(loadSelectedCity() ?: resolver()(City.Berlin))
    }

    suspend fun saveFavorites(favorites: List<City>): Boolean {
        require(favorites.isNotEmpty()) { "at least one city must stay" }
        return write {
            val stored = setString(FAVORITES, favorites.toJson())
            setString(SELECTED_CITY, favorites.first().toJson().toDartJson()) && stored
        }
    }

    /** Index of the favorite shown last on the home screen. */
    suspend fun loadCurrentIndex(): Int =
        withContext(io) { prefs.getInt(CURRENT_INDEX) }?.toInt() ?: 0

    suspend fun saveCurrentIndex(index: Int): Boolean =
        write { setInt(CURRENT_INDEX, index.toLong()) }

    /**
     * Cities of home screen widgets that were given their own city, by
     * Android widget ID. Other widgets show the first favorite.
     */
    suspend fun loadWidgetCities(): Map<Int, City> {
        val stored = withContext(io) {
            readOrNull { prefs.getString(WIDGET_CITIES)?.let(::parseWidgetCities) }
        } ?: return emptyMap()
        val resolve = resolver()
        return stored.mapValues { (_, city) -> resolve(city) }
    }

    suspend fun saveWidgetCity(widgetId: Int, city: City) =
        updateWidgetCities { it + (widgetId to city) }

    suspend fun removeWidgetCities(widgetIds: Collection<Int>) =
        updateWidgetCities { it - widgetIds.toSet() }

    /**
     * Gives widgets that show [city] its edited version [replacement], or
     * without one returns them to the first favorite.
     */
    suspend fun replaceWidgetCity(city: City, replacement: City?) = updateWidgetCities { cities ->
        when {
            city !in cities.values -> null
            replacement == null -> cities.filterValues { it != city }
            else -> cities.mapValues { (_, shown) -> if (shown == city) replacement else shown }
        }
    }

    /**
     * Stores what [update] makes of the stored widget cities; `null` keeps
     * them unchanged. One change after another, so concurrent ones do not
     * start from the same old map and overwrite each other.
     */
    private suspend fun updateWidgetCities(update: (Map<Int, City>) -> Map<Int, City>?) {
        withContext(NonCancellable) {
            widgetCitiesLock.withLock {
                val updated = update(loadWidgetCities())
                if (updated != null) {
                    val json = JsonObject(updated.entries.associate { (id, city) -> "$id" to city.toJson() })
                    write { setString(WIDGET_CITIES, json.toDartJson()) }
                }
            }
        }
    }

    /** The single city of versions before 1.11, or `null` if there is none or it is broken. */
    suspend fun loadSelectedCity(): City? {
        val stored = withContext(io) {
            readOrNull {
                prefs.getString(SELECTED_CITY)?.let { City.fromJson(StrictJson.parseToJsonElement(it)) }
            }
        }
        return stored?.let(resolver())
    }

    /** `null` if there are none or one of them is broken. */
    private suspend fun readCities(key: String): List<City>? = withContext(io) {
        readOrNull {
            prefs.getString(key)?.let { stored ->
                StrictJson.parseToJsonElement(stored).jsonArray.map(City::fromJson)
            }
        }
    }

    private fun parseWidgetCities(stored: String): Map<Int, City> =
        StrictJson.parseToJsonElement(stored).jsonObject.entries
            .associate { (id, city) -> id.toInt() to City.fromJson(city) }

    private fun <T> readOrNull(read: () -> T?): T? = try {
        read()
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Unreadable preference", e)
        null
    } catch (e: InvalidCityException) {
        Log.w(TAG, "Unreadable preference", e)
        null
    }

    /** What was begun to be stored is stored, also when the page that did so is closed. */
    private suspend fun write(change: FlutterPreferences.() -> Boolean): Boolean =
        withContext(NonCancellable + io) { prefs.change() }

    private fun Iterable<City>.toJson(): String = JsonArray(map(City::toJson)).toDartJson()

    companion object {
        private const val TAG = "CityRepository"
        const val CITIES_ASSET = "data/cities.json"
        const val COUNTRY_ZONES_ASSET = "data/country_zones.json"

        /** Kept equal to the first favorite, so a downgrade still finds a city. */
        const val SELECTED_CITY = "selectedOption"
        const val CUSTOM_CITIES = "customCities"
        const val FAVORITES = "favoriteCities"
        const val CURRENT_INDEX = "currentCityIndex"
        const val WIDGET_CITIES = "widgetCities"
    }
}
