package de.ericz.worldclockv2.ui.cities

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.util.CitySort
import de.ericz.worldclockv2.util.PlaceNames
import de.ericz.worldclockv2.util.deviceCity
import de.ericz.worldclockv2.util.filterCities
import de.ericz.worldclockv2.util.sortCities
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the page tells at the bottom of the screen. */
sealed interface CitiesMessage {
    data object KeepOneCity : CitiesMessage

    /** The city tapped on the map and its time, with a button that [adds] or removes it. */
    class Tapped(
        val city: City,
        val time: String,
        val adds: Boolean,
        val onButton: () -> Unit,
    ) : CitiesMessage

    class Added(val city: City, val time: String) : CitiesMessage

    class Removed(val city: City, val time: String) : CitiesMessage
}

/** What is open above the page. */
sealed interface CitiesDialog {
    class Rename(val city: City) : CitiesDialog

    /** Adds a city, or changes [editing]. */
    class CustomCity(
        val editing: City?,
        val countryZones: Map<String, List<CountryZone>>,
    ) : CitiesDialog
}

/** What the rules of the page need from the screen and the rest of the app. */
interface CitiesScreen {
    fun show(message: CitiesMessage)

    /** Takes back the last [CitiesMessage.Tapped] unless it is gone already. */
    fun takeBackTapped()

    /** The light haptic feedback of a changed favorite. */
    fun lightImpact()

    /** Called after favorites or custom cities are stored. */
    fun onFavoritesChanged()
}

/**
 * The cities the page shows and the rules by which they are changed. Each
 * change shows at once and is stored in [writes], which outlives the page, so
 * nothing is lost when it is left meanwhile.
 *
 * Cities are equal by what identifies them, whatever their flag or the name
 * the user gave them, so an edited list can be equal to the one before. The
 * lists are therefore told apart by reference.
 */
class CitiesState(
    private val repository: CityRepository,
    names: PlaceNames,
    private val writes: CoroutineScope,
    private val screen: CitiesScreen,
    /** What is typed into the search. */
    private val query: () -> String,
    private val use24Hour: () -> Boolean,
    private val clock: () -> Instant = Instant::now,
    private val deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
    private val computation: CoroutineContext = Dispatchers.Default,
) {
    /** Whether the stored cities are there; until then Berlin stands for the favorites. */
    var isLoaded: Boolean by mutableStateOf(false)
        private set

    /** All bundled and custom cities. */
    var cities: List<City> by mutableStateOf(emptyList(), referentialEqualityPolicy())
        private set

    var favorites: List<City> by mutableStateOf(listOf(City.Berlin), referentialEqualityPolicy())
        private set

    /** The names the user gave favorites, by the ID of the city. */
    private val ownNames: Map<String, String> by derivedStateOf(structuralEqualityPolicy()) {
        favorites.mapNotNull { city -> city.label?.let { city.id to it } }.toMap()
    }

    /** [cities] with the names the user gave the favorites, for the map. */
    val namedCities: List<City> by derivedStateOf(referentialEqualityPolicy()) { withOwnNames(cities) }

    private var deviceCity: City? by mutableStateOf(null)

    /** The city of the device's time zone, suggested while it is no favorite. */
    val suggestion: City? get() = deviceCity?.takeIf { it !in favorites }

    /** While searching, only the cities found are listed. */
    val isSearching: Boolean get() = query().isNotBlank()

    /** The time by which the offsets are shown, sorted and searched. They change with daylight saving time. */
    var now: Instant by mutableStateOf(clock())
        private set

    /** The names of the places in the language of the app, by which the cities are sorted and found. */
    var names: PlaceNames by mutableStateOf(names, referentialEqualityPolicy())
        private set

    private class Order(val sort: CitySort, val bundled: List<City>)

    /**
     * Sorting all bundled cities takes a while, so it is done once for each
     * order and language, not with every letter typed into the search.
     */
    private var order by mutableStateOf(Order(CitySort.City, emptyList()), referentialEqualityPolicy())

    /** The order chosen, which is not stored. */
    val sort: CitySort get() = order.sort

    /** All cities in the order chosen, in which a name of the user's own does not count. */
    private val sortedCities: List<City> by derivedStateOf(referentialEqualityPolicy()) {
        val custom = sortCities(cities.filter { it.isCustom }, order.sort, this.names, now)
        withOwnNames(custom + order.bundled)
    }

    /** The cities listed: in the order chosen, only those the search finds. */
    val visibleCities: List<City> by derivedStateOf(referentialEqualityPolicy()) {
        filterCities(sortedCities, query(), this.names, now)
    }

    val rows: List<CityRow> by derivedStateOf(referentialEqualityPolicy()) {
        if (isSearching) cityRows(visibleCities)
        else cityRows(visibleCities, favorites, suggestion)
    }

    /** The city last tapped on the map. */
    var tappedCity: City? by mutableStateOf(null, referentialEqualityPolicy())
        private set

    var dialog: CitiesDialog? by mutableStateOf(null)
        private set

    private fun withOwnNames(cities: List<City>): List<City> {
        val ownNames = ownNames
        return if (ownNames.isEmpty()) cities
        else cities.map { city -> ownNames[city.id]?.let(city::withLabel) ?: city }
    }

    suspend fun load() {
        val all = repository.loadAllCities()
        val stored = repository.loadFavorites()
        val sorted = sortBundled(all, order.sort, names)
        cities = all
        favorites = stored
        order = sorted
        isLoaded = true
    }

    /**
     * Reads the cities again, which another tab has changed. The order stays, as that can only be done to
     * custom cities. What is changed here in the meantime is not lost.
     */
    suspend fun reload() {
        takeBackMapTap()
        do {
            val before = edits
            val all = repository.loadAllCities()
            val stored = repository.loadFavorites()
            val isCurrent = edits == before
            if (isCurrent) {
                cities = all
                favorites = stored
                isLoaded = true
            }
        } while (!isCurrent)
    }

    suspend fun sortBy(sort: CitySort) {
        order = sortBundled(cities, sort, names)
    }

    /** Names and sorts the cities in the language of [names]. */
    suspend fun translate(names: PlaceNames) {
        val sorted = sortBundled(cities, order.sort, names)
        this.names = names
        order = sorted
        prepareSearch()
    }

    private suspend fun sortBundled(cities: List<City>, sort: CitySort, names: PlaceNames): Order {
        val now = now
        return withContext(computation) {
            Order(sort, sortCities(cities.filterNot { it.isCustom }, sort, names, now))
        }
    }

    /** Looks the offsets up again, which is due when the page is shown after a while. */
    suspend fun updateOffsets() {
        now = clock()
        if (order.sort == CitySort.Utc) order = sortBundled(cities, order.sort, names)
    }

    /** Works out what the cities are found by, so the first letter shows its results as fast as the others. */
    suspend fun prepareSearch() {
        val all = namedCities
        val names = names
        withContext(computation) { all.forEach(names::searchText) }
    }

    /**
     * Finds the city to suggest. [countryCode] is the one of the device's
     * language. Repeated whenever the app is opened again, since the page stays
     * open while the device travels to another time zone.
     */
    suspend fun suggestDeviceCity(countryCode: String?) {
        if (!isLoaded) return
        val bundled = repository.loadBundledCities()
        deviceCity = deviceCity(bundled, names.zones, countryCode, clock(), deviceOffset)
    }

    /** Adds or removes [city]; returns whether it is a favorite afterwards. */
    fun toggleFavorite(city: City): Boolean {
        val isFavorite = city in favorites
        if (isFavorite && favorites.size == 1) {
            screen.show(CitiesMessage.KeepOneCity)
            return true
        }
        screen.lightImpact()
        favorites = if (isFavorite) favorites.filter { it != city } else favorites + city
        store { repository.saveFavorites(favorites) }
        return !isFavorite
    }

    fun moveFavorite(from: Int, to: Int) {
        favorites = favorites.toMutableList().apply { add(to, removeAt(from)) }
        store { repository.saveFavorites(favorites) }
    }

    /**
     * A tap on a city of the map shows its name and time with a button to add
     * or remove it, so a tap on the wrong one of two close markers does not
     * change the favorites.
     */
    fun onMapTap(city: City) {
        tappedCity = city
        val adds = city !in favorites
        screen.show(CitiesMessage.Tapped(city, timeIn(city), adds) { toggleFromMap(city, adds) })
    }

    /** Adds or removes [city] as its button said; nothing if the list did it in the meantime. */
    private fun toggleFromMap(city: City, adds: Boolean) {
        if ((city in favorites) == adds) return
        tappedCity = null
        val isFavorite = toggleFavorite(city)
        if (isFavorite != adds) return
        val time = timeIn(city)
        screen.show(if (isFavorite) CitiesMessage.Added(city, time) else CitiesMessage.Removed(city, time))
    }

    private fun timeIn(city: City): String =
        names.zones.formatTime(city.timeZone, clock(), use24Hour(), showSeconds = false)

    /**
     * Takes back the message of a city tapped on the map, whose button would
     * add a city as it was before it was edited or deleted.
     */
    private fun takeBackMapTap() {
        screen.takeBackTapped()
        tappedCity = null
    }

    /**
     * Gives a bundled city a name of the user's own. A custom city has one
     * already, which is edited along with the rest of it.
     */
    suspend fun editFavorite(city: City, isShown: () -> Boolean) {
        val custom = if (city.isCustom) cities.firstOrNull { it == city } else null
        if (custom != null) editCustomCity(custom, isShown) else dialog = CitiesDialog.Rename(city)
    }

    /** Opens the dialog for a new city, or for [editing], if the page [isShown] once its data is there. */
    suspend fun editCustomCity(editing: City?, isShown: () -> Boolean) {
        val countryZones = repository.loadCountryZones()
        // Another tab may have been opened meanwhile.
        if (isShown()) dialog = CitiesDialog.CustomCity(editing, countryZones)
    }

    fun closeDialog() {
        dialog = null
    }

    /** Shows the favorite [city] as [name]. If that is empty or its own name, the user has none for it anymore. */
    fun rename(city: City, name: String) {
        val renamed = city.withLabel(name.takeUnless { it.isEmpty() || it == names.cityName(city) })
        favorites = favorites.map { if (it == city) renamed else it }
        store {
            repository.saveFavorites(favorites)
            repository.replaceWidgetCity(city, renamed)
        }
    }

    /**
     * Adds [city], or puts it in the place of [editing]. An equal one is
     * replaced, as the app could not tell the two apart. A new city is shown
     * right away; an edited one keeps its place and stays a favorite only if it
     * was one.
     */
    fun saveCustomCity(editing: City?, city: City) {
        takeBackMapTap()
        val position = if (editing == null) -1 else cities.indexOf(editing)
        val others = cities.mapIndexedNotNull { index, item ->
            if (index == position) city else item.takeIf { it != city }
        }
        cities = if (position < 0) others + city else others
        val favoriteIndex = if (editing == null) -1 else favorites.indexOf(editing)
        if (favoriteIndex >= 0) {
            favorites = favorites.mapIndexedNotNull { index, item ->
                if (index == favoriteIndex) city else item.takeIf { it != city }
            }
        } else if (editing == null) {
            favorites = favorites.filter { it != city } + city
        }
        store {
            // The favorites first: the clocks read them again as soon as they are shown.
            repository.saveFavorites(favorites)
            storeCustomCities()
            if (editing != null) repository.replaceWidgetCity(editing, city)
        }
    }

    fun deleteCustomCity(city: City) {
        takeBackMapTap()
        cities = cities.filter { it != city }
        favorites = favorites.filter { it != city }.ifEmpty { listOf(City.Berlin) }
        store {
            repository.saveFavorites(favorites)
            storeCustomCities()
            repository.replaceWidgetCity(city, null)
        }
    }

    private suspend fun storeCustomCities() = repository.saveCustomCities(cities.filter { it.isCustom })

    /** Counts what was stored. */
    private var edits = 0

    private fun store(write: suspend () -> Unit) {
        edits++
        writes.launch {
            write()
            screen.onFavoritesChanged()
        }
    }
}
