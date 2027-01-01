package de.ericz.worldclockv2.ui.cities

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.util.CitySort
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of test/pages/location_page_test.dart, without the screen. */
class CitiesStateTest {
    private val munich = City("Munich", "Germany", "Europe/Berlin", "de.webp", "+02:00", "Munich")

    private fun custom(
        name: String = "Zuhause",
        country: String = "Japan",
        timeZone: String = "Asia/Tokyo",
        flag: String = "",
    ) = City(name, country, timeZone, flag, "+09:00", name, isCustom = true)

    /** The keys written to the preferences, in order. */
    private val writes = mutableListOf<String>()
    private val stored = FakePreferences()

    /** Runs after something was read and before anybody gets it. */
    private var onRead = {}
    private val preferences = FlutterPreferences(
        object : SharedPreferences by stored {
            override fun getAll(): Map<String, *> = stored.all.toMap().also { onRead() }

            override fun edit(): SharedPreferences.Editor {
                val editor = stored.edit()
                return object : SharedPreferences.Editor by editor {
                    override fun putString(key: String, value: String?): SharedPreferences.Editor {
                        writes += key.removePrefix(FlutterPreferences.PREFIX)
                        editor.putString(key, value)
                        return this
                    }
                }
            }
        },
    )

    private var query by mutableStateOf("")
    private var now = Instant.parse("2026-12-28T12:00:00Z")
    private var deviceZone = "Asia/Kolkata"
    private val messages = mutableListOf<CitiesMessage>()
    private var takenBack = 0
    private var haptics = 0
    private var changes = 0

    private val screen = object : CitiesScreen {
        override fun show(message: CitiesMessage) {
            messages += message
        }

        override fun takeBackTapped() {
            takenBack++
        }

        override fun lightImpact() {
            haptics++
        }

        override fun onFavoritesChanged() {
            changes++
        }
    }

    private fun repository(bundled: List<City>) =
        CityRepository(preferences, Dispatchers.Unconfined) { path ->
            if (path == CityRepository.CITIES_ASSET) JsonArray(bundled.map(City::toJson)).toString() else "{}"
        }

    private fun state(repository: CityRepository, language: String = "en") = CitiesState(
        repository = repository,
        names = LogicData.placeNames(language),
        writes = CoroutineScope(Dispatchers.Unconfined),
        screen = screen,
        query = { query },
        use24Hour = { true },
        clock = { now },
        deviceOffset = { offsetsOf(deviceZone)(it) },
        computation = EmptyCoroutineContext,
    )

    /** The page as it is once it has loaded. */
    private fun open(repository: CityRepository, language: String = "en"): CitiesState =
        state(repository, language).also { runBlocking { it.load() } }

    private fun open(vararg bundled: City) = open(repository(bundled.toList()))

    private fun CitiesState.listed(): List<String> = visibleCities.map { names.name(it) }

    // The favorites

    @Test
    fun `shows the stored city as favorite`() {
        preferences.setString(CityRepository.SELECTED_CITY, tokyo.toJson().toString())
        val state = open(City.Berlin, tokyo)
        assertEquals(listOf(tokyo), state.favorites)
        assertEquals(listOf("Berlin", "Tokyo"), state.listed())
    }

    @Test
    fun `checking cities adds and removes favorites`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        val state = open(repository)
        assertEquals(listOf(City.Berlin), state.favorites)

        assertTrue(state.toggleFavorite(tokyo))
        assertEquals(listOf(City.Berlin, tokyo), state.favorites)
        assertEquals(listOf(City.Berlin, tokyo), repository.loadFavorites())

        assertFalse(state.toggleFavorite(City.Berlin))
        assertEquals(listOf(tokyo), state.favorites)
        assertEquals(listOf(tokyo), repository.loadFavorites())
        assertEquals("older versions read the first favorite", tokyo, repository.loadSelectedCity())
        assertEquals(2, haptics)
        assertEquals(2, changes)
    }

    @Test
    fun `the last city cannot be removed`() {
        val state = open(City.Berlin, tokyo)
        assertTrue(state.toggleFavorite(City.Berlin))
        assertEquals(listOf(City.Berlin), state.favorites)
        assertEquals(listOf(CitiesMessage.KeepOneCity), messages)
        assertEquals(0, haptics)
        assertEquals(emptyList<String>(), writes)
    }

    @Test
    fun `favorites can be removed and reordered`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo, newYork))
        repository.saveFavorites(listOf(City.Berlin, tokyo, newYork))
        val state = open(repository)

        state.toggleFavorite(tokyo)
        assertEquals(listOf(City.Berlin, newYork), state.favorites)

        haptics = 0
        state.moveFavorite(1, 0)
        assertEquals(listOf(newYork, City.Berlin), state.favorites)
        assertEquals(listOf(newYork, City.Berlin), repository.loadFavorites())
        assertEquals("a moved favorite cannot be felt", 0, haptics)
    }

    @Test
    fun `a favorite moves to where it is dropped`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo, newYork, munich))
        val all = listOf(City.Berlin, tokyo, newYork, munich)
        repository.saveFavorites(all)
        val state = open(repository)
        state.moveFavorite(0, 3)
        assertEquals(listOf(tokyo, newYork, munich, City.Berlin), state.favorites)
        state.moveFavorite(3, 1)
        assertEquals(listOf(tokyo, City.Berlin, newYork, munich), state.favorites)
    }

    // The map

    private val lastTap get() = messages.last() as CitiesMessage.Tapped

    @Test
    fun `a city tapped on the map is added on request only`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        val state = open(repository)

        state.onMapTap(tokyo)
        assertEquals(tokyo, state.tappedCity)
        assertEquals("21:00", lastTap.time)
        assertTrue(lastTap.adds)
        assertEquals("the tap alone adds nothing", listOf(City.Berlin), repository.loadFavorites())
        assertEquals(0, haptics)

        lastTap.onButton()
        assertEquals(listOf(City.Berlin, tokyo), repository.loadFavorites())
        assertNull(state.tappedCity)
        val added = messages.last() as CitiesMessage.Added
        assertEquals(tokyo, added.city)
        assertEquals("21:00", added.time)

        state.onMapTap(tokyo)
        assertFalse(lastTap.adds)
        lastTap.onButton()
        assertEquals(listOf(City.Berlin), repository.loadFavorites())
        assertEquals(tokyo, (messages.last() as CitiesMessage.Removed).city)
    }

    @Test
    fun `the button of a tapped city does nothing if the list did it meanwhile`() {
        val state = open(City.Berlin, tokyo)
        state.onMapTap(tokyo)
        val tap = lastTap
        state.toggleFavorite(tokyo)
        tap.onButton()
        assertEquals(listOf(City.Berlin, tokyo), state.favorites)
        assertSame(tap, messages.last())
        assertEquals(1, haptics)
    }

    @Test
    fun `the last city cannot be removed on the map either`() {
        val state = open(City.Berlin, tokyo)
        state.onMapTap(City.Berlin)
        lastTap.onButton()
        assertEquals(listOf(City.Berlin), state.favorites)
        assertSame(CitiesMessage.KeepOneCity, messages.last())
    }

    // What another tab has changed

    @Test
    fun `cities changed elsewhere are read again and take back the tapped city`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo, newYork))
        val state = open(repository)
        val home = custom()
        state.onMapTap(tokyo)
        takenBack = 0
        repository.saveCustomCities(listOf(home))
        repository.saveFavorites(listOf(home, City.Berlin))
        state.reload()
        assertEquals(listOf(home, City.Berlin), state.favorites)
        assertEquals("in the order chosen", listOf("Zuhause", "Berlin", "New York", "Tokyo"), state.listed())
        assertEquals(1, takenBack)
        assertNull(state.tappedCity)
    }

    @Test
    fun `reading the cities again does not lose what is changed meanwhile`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo, newYork))
        val state = open(repository)
        repository.saveFavorites(listOf(City.Berlin, tokyo))
        // The custom cities are read, then the favorites.
        var reads = 0
        onRead = { if (++reads == 2) state.toggleFavorite(newYork) }
        state.reload()
        assertEquals("both are read again", 4, reads)
        assertEquals(listOf(City.Berlin, newYork), state.favorites)
        assertEquals(state.favorites, repository.loadFavorites())
    }

    /** The map needs no order, so it reads its cities the same way from the start. */
    @Test
    fun `the cities can be read without an order`() = runBlocking {
        val state = state(repository(listOf(City.Berlin, tokyo)))
        assertFalse(state.isLoaded)
        state.reload()
        assertTrue(state.isLoaded)
        assertEquals(listOf(City.Berlin, tokyo), state.namedCities)
    }

    // The list

    @Test
    fun `search filters the list`() {
        val state = open(City.Berlin, tokyo)
        assertEquals(2, state.visibleCities.size)
        query = "japan"
        assertEquals(listOf("Tokyo"), state.listed())
        query = " "
        assertEquals("a blank search finds everything", listOf("Berlin", "Tokyo"), state.listed())
    }

    @Test
    fun `only the cities found are listed while searching`() {
        val state = open(City.Berlin, tokyo)
        assertEquals(
            listOf(
                "favorites", "favorite 6 7 Berlin|Germany|Europe/Berlin|false",
                "cities",
                "city 6 7 Berlin|Germany|Europe/Berlin|false",
                "city 5 5 Tokyo|Japan|Asia/Tokyo|false",
                "end",
            ),
            state.rows.map { it.key },
        )
        query = "ber"
        assertEquals(listOf("city 6 7 Berlin|Germany|Europe/Berlin|false", "end"), state.rows.map { it.key })
        query = " "
        assertEquals(6, state.rows.size)
    }

    @Test
    fun `search finds German names`() {
        preferences.setString(
            CityRepository.CUSTOM_CITIES,
            JsonArray(listOf(custom(country = "Atlantis").toJson())).toString(),
        )
        val state = open(repository(listOf(City.Berlin, tokyo, munich)), "de")
        val names = listOf("Zuhause", "Berlin", "München", "Tokio")
        assertEquals("the custom city as entered", names, state.listed())

        fun found(text: String): List<String> {
            query = text
            return state.listed()
        }
        assertEquals(listOf("Berlin", "München"), found("deutschland"))
        assertEquals(listOf("München"), found("Muenchen"))
        assertEquals(listOf("München"), found("munich"))
        assertEquals("the English names are found as well", listOf("Berlin", "München"), found("germany"))
        assertEquals(listOf("Zuhause"), found("atlantis"))
    }

    @Test
    fun `sorts all cities but not the favorites`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo, newYork, munich))
        repository.saveFavorites(listOf(tokyo, City.Berlin))
        repository.saveCustomCities(listOf(custom("Zuhause")))
        val state = open(repository)
        assertEquals(listOf("Zuhause", "Berlin", "Munich", "New York", "Tokyo"), state.listed())
        state.sortBy(CitySort.Utc)
        assertEquals(listOf("Zuhause", "New York", "Berlin", "Munich", "Tokyo"), state.listed())
        state.sortBy(CitySort.Country)
        assertEquals(listOf("Zuhause", "Berlin", "Munich", "Tokyo", "New York"), state.listed())
        state.sortBy(CitySort.Continent)
        assertEquals(listOf("Zuhause", "New York", "Tokyo", "Berlin", "Munich"), state.listed())
        assertEquals(listOf(tokyo, City.Berlin), state.favorites)
    }

    @Test
    fun `the offsets follow daylight saving time`() = runBlocking {
        val lagos = City("Lagos", "Nigeria", "Africa/Lagos", "ng.webp", "+01:00", "Lagos")
        now = Instant.parse("2026-03-29T00:30:00Z")
        val state = open(City.Berlin, lagos)
        state.sortBy(CitySort.Utc)
        query = "utc+01:00"
        assertEquals("both are in winter", listOf("Berlin", "Lagos"), state.listed())

        now = Instant.parse("2026-03-29T01:30:00Z")
        state.updateOffsets()
        assertEquals(now, state.now)
        assertEquals(listOf("Lagos"), state.listed())
        query = ""
        assertEquals("Berlin is further east by the clock", listOf("Lagos", "Berlin"), state.listed())
    }

    @Test
    fun `another language names and sorts the cities anew`() = runBlocking {
        val vienna = City("Vienna", "Austria", "Europe/Vienna", "at.webp", "+02:00", "Vienna")
        val warsaw = City("Warsaw", "Poland", "Europe/Warsaw", "pl.webp", "+02:00", "Warsaw")
        val state = open(vienna, warsaw)
        state.sortBy(CitySort.Country)
        assertEquals(listOf("Vienna", "Warsaw"), state.listed())
        query = "warschau"
        assertEquals(emptyList<String>(), state.listed())
        state.translate(LogicData.placeNames("de"))
        assertEquals(listOf("Warschau"), state.listed())
    }

    @Test
    fun `an equal custom city is replaced, as nobody could tell the two apart`() = runBlocking {
        val repository = repository(listOf(City.Berlin))
        repository.saveCustomCities(listOf(custom("One"), custom("Two"), custom("Three")))
        repository.saveFavorites(listOf(City.Berlin, custom("Two")))
        val state = open(repository)
        state.saveCustomCity(editing = null, custom("Two", flag = "jp.webp"))
        assertEquals("a new one comes last", listOf("One", "Three", "Two"), repository.customNames())
        assertEquals("jp.webp", state.cities.last().flag)
        assertEquals(listOf("Berlin", "Two"), state.favorites.map { it.name })
        assertEquals("jp.webp", state.favorites.last().flag)

        state.saveCustomCity(state.cities.first { it.name == "One" }, custom("Two"))
        assertEquals("an edited one keeps its place", listOf("Two", "Three"), repository.customNames())
        assertEquals("keys are unique", state.rows.size, state.rows.map { it.key }.toSet().size)
    }

    private suspend fun CityRepository.customNames() = loadCustomCities().map { it.name }

    /** Only a backup that somebody edited has such a city. */
    @Test
    fun `a custom city with a name of the user's own is edited and deleted like any other`() = runBlocking {
        val repository = repository(listOf(City.Berlin))
        repository.saveCustomCities(listOf(custom("Hut"), custom("Farm")))
        repository.saveFavorites(listOf(custom("Hut").withLabel("Papa"), City.Berlin))
        val state = open(repository)
        assertEquals(listOf("Farm", "Papa", "Berlin"), state.listed())

        state.saveCustomCity(state.visibleCities[1], custom("House"))
        assertEquals(listOf("House", "Farm"), repository.customNames())
        assertEquals(listOf("House", "Berlin"), state.favorites.map { it.name })
        state.rename(state.favorites.first(), "Papa")
        state.deleteCustomCity(state.visibleCities[1])
        assertEquals(listOf("Farm"), repository.customNames())
        assertEquals(listOf(City.Berlin), state.favorites)
    }

    /** Only a backup made by hand has such cities. */
    @Test
    fun `cities whose names and countries only read the same together have rows of their own`() = runBlocking {
        val repository = repository(listOf(City.Berlin))
        val cities = listOf(custom("A|B", country = "C"), custom("A", country = "B|C"))
        repository.saveCustomCities(cities)
        repository.saveFavorites(cities)
        val state = open(repository)
        assertEquals(cities, state.favorites)
        assertEquals(state.rows.size, state.rows.map { it.key }.toSet().size)
    }

    // The names of the user

    @Test
    fun `a name of the user's own is shown for the favorite and its widget`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        repository.saveFavorites(listOf(City.Berlin, tokyo))
        repository.saveWidgetCity(7, tokyo)
        val state = open(repository)
        writes.clear()

        state.rename(state.favorites[1], "Mama")

        assertEquals(listOf(null, "Mama"), state.favorites.map { it.label })
        val row = state.rows.filterIsInstance<CityRow.Favorite>().last()
        assertEquals("Mama", state.names.name(row.city))
        assertEquals("at the place of Tokyo", listOf("Berlin", "Mama"), state.listed())
        assertEquals("on the map as well", listOf(null, "Mama"), state.namedCities.map { it.label })
        assertTrue(tokyo in state.favorites)
        assertEquals(listOf(null, "Mama"), repository.loadFavorites().map { it.label })
        assertEquals("Mama", repository.loadWidgetCities()[7]!!.label)
        assertEquals(1, changes)
        assertEquals(
            listOf(CityRepository.FAVORITES, CityRepository.SELECTED_CITY, CityRepository.WIDGET_CITIES),
            writes,
        )
    }

    /** It prepares itself anew for each, which takes a while. */
    @Test
    fun `the map gets another list only when a city or a name changes`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        repository.saveFavorites(listOf(City.Berlin, tokyo.withLabel("Mama")))
        val state = open(repository)
        val cities = state.namedCities
        query = "ber"
        state.sortBy(CitySort.Country)
        state.moveFavorite(0, 1)
        state.toggleFavorite(City.Berlin)
        assertSame(cities, state.namedCities)

        state.rename(state.favorites.single(), "Papa")
        assertEquals(listOf(null, "Papa"), state.namedCities.map { it.label })
        state.saveCustomCity(editing = null, custom())
        assertEquals(listOf("Berlin", "Tokyo", "Zuhause"), state.namedCities.map { it.name })
    }

    @Test
    fun `a name of the user's own is gone when it is empty or the one of the city`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        for ((language, name) in listOf("en" to "", "en" to "Tokyo", "de" to "Tokio")) {
            repository.saveFavorites(listOf(tokyo.withLabel("Mama")))
            val state = open(repository, language)
            state.rename(state.favorites.single(), name)
            assertNull(name, state.favorites.single().label)
            assertNull(name, repository.loadFavorites().single().label)
        }
    }

    @Test
    fun `a favorite opens the dialog that fits it`() = runBlocking {
        val home = custom("Home")
        val repository = repository(listOf(City.Berlin))
        repository.saveCustomCities(listOf(home))
        repository.saveFavorites(listOf(City.Berlin, home, custom("Gone")))
        val state = open(repository)

        state.editFavorite(state.favorites[0]) { true }
        assertEquals(City.Berlin, (state.dialog as CitiesDialog.Rename).city)
        state.closeDialog()
        assertNull(state.dialog)

        state.editFavorite(state.favorites[1]) { true }
        val editing = (state.dialog as CitiesDialog.CustomCity).editing
        assertSame("the city of the list", state.cities.last(), editing)

        state.editFavorite(state.favorites[2]) { true }
        assertEquals("not in the list anymore", "Gone", (state.dialog as CitiesDialog.Rename).city.name)
    }

    @Test
    fun `the dialog of a custom city does not open in another tab`() = runBlocking {
        val state = open(City.Berlin)
        state.editCustomCity(editing = null) { false }
        assertNull(state.dialog)
        state.editCustomCity(editing = null) { true }
        assertNull((state.dialog as CitiesDialog.CustomCity).editing)
    }

    // The custom cities

    @Test
    fun `adds a custom city to the favorites`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        val state = open(repository)
        writes.clear()
        state.saveCustomCity(editing = null, custom())

        assertEquals(listOf("Zuhause", "Berlin", "Tokyo"), state.listed())
        assertEquals(listOf(City.Berlin, custom()), state.favorites)
        assertEquals(listOf(custom()), repository.loadCustomCities())
        assertEquals(listOf(City.Berlin, custom()), repository.loadFavorites())
        assertEquals(
            "the favorites first",
            listOf(CityRepository.FAVORITES, CityRepository.SELECTED_CITY, CityRepository.CUSTOM_CITIES),
            writes,
        )
        assertEquals(1, changes)
    }

    @Test
    fun `editing a favorite custom city keeps its place`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        repository.saveCustomCities(listOf(custom()))
        repository.saveFavorites(listOf(custom(), City.Berlin))
        repository.saveWidgetCity(7, custom())
        val state = open(repository)
        writes.clear()

        // Only the flag changes, so the city stays equal to the old one.
        state.saveCustomCity(state.cities.last(), custom(flag = "jp.webp"))

        assertEquals(listOf("Zuhause", "Berlin"), state.favorites.map { it.name })
        assertEquals("jp.webp", state.favorites.first().flag)
        assertEquals("the list shows it", "jp.webp", state.visibleCities.first().flag)
        assertEquals("jp.webp", (state.rows[1] as CityRow.Favorite).city.flag)
        assertEquals("jp.webp", repository.loadFavorites().first().flag)
        assertEquals("the widget shows the edited city", "jp.webp", repository.loadWidgetCities()[7]!!.flag)
        assertEquals(
            listOf(
                CityRepository.FAVORITES, CityRepository.SELECTED_CITY,
                CityRepository.CUSTOM_CITIES, CityRepository.WIDGET_CITIES,
            ),
            writes,
        )
        assertEquals(1, changes)
    }

    @Test
    fun `a favorite custom city whose country is renamed stays in place`() = runBlocking {
        val before = custom(country = "Deutschland", timeZone = "Europe/Berlin", flag = "de.webp")
        val after = custom(country = "Germany", timeZone = "Europe/Berlin", flag = "de.webp")
        assertNotEquals(before, after)
        val repository = repository(listOf(City.Berlin, tokyo))
        repository.saveCustomCities(listOf(before))
        repository.saveFavorites(listOf(tokyo, before, City.Berlin))
        repository.saveWidgetCity(7, before)
        val state = open(repository)

        state.saveCustomCity(state.cities.last(), after)

        assertEquals(listOf(tokyo, after, City.Berlin), state.favorites)
        assertEquals(listOf(tokyo, after, City.Berlin), repository.loadFavorites())
        assertEquals(listOf(after), repository.loadCustomCities())
        assertEquals("the widget shows the edited city", after, repository.loadWidgetCities()[7])
    }

    @Test
    fun `editing a custom city does not make it a favorite`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        repository.saveCustomCities(listOf(custom()))
        val state = open(repository)
        state.saveCustomCity(state.cities.last(), custom("Home"))
        assertEquals(listOf(City.Berlin), state.favorites)
        assertEquals(listOf("Home", "Berlin", "Tokyo"), state.listed())
    }

    @Test
    fun `a custom city that is edited until it equals a favorite updates that one`() = runBlocking {
        val repository = repository(listOf(City.Berlin))
        repository.saveCustomCities(listOf(custom("Home"), custom("Office", flag = "jp.webp")))
        repository.saveFavorites(listOf(custom("Home").withLabel("My Home"), City.Berlin))
        val state = open(repository)
        state.saveCustomCity(state.cities.last(), custom("Home", flag = "jp.webp"))
        assertEquals("in its place", listOf(custom("Home"), City.Berlin), state.favorites)
        assertEquals("jp.webp", state.favorites.first().flag)
        assertEquals("with its name", "My Home", state.favorites.first().label)
        assertEquals(listOf("jp.webp"), repository.loadCustomCities().map { it.flag })
        assertEquals("My Home", repository.loadFavorites().first().label)
    }

    @Test
    fun `an edited custom city takes the place of an equal favorite`() = runBlocking {
        val repository = repository(listOf(City.Berlin))
        repository.saveCustomCities(listOf(custom("One"), custom("Two")))
        repository.saveFavorites(listOf(custom("Two"), City.Berlin, custom("One")))
        val state = open(repository)
        state.saveCustomCity(state.cities.first { it.name == "One" }, custom("Two"))
        assertEquals("not twice", listOf(City.Berlin, custom("Two")), state.favorites)
    }

    @Test
    fun `deleting the selected custom city falls back to Berlin`() = runBlocking {
        val repository = repository(listOf(City.Berlin, tokyo))
        repository.saveCustomCities(listOf(custom()))
        repository.saveFavorites(listOf(custom()))
        repository.saveWidgetCity(7, custom())
        repository.saveWidgetCity(9, tokyo)
        val state = open(repository)

        state.deleteCustomCity(state.cities.last())

        assertEquals(listOf("Berlin", "Tokyo"), state.listed())
        assertEquals(listOf(City.Berlin), state.favorites)
        assertEquals(emptyList<City>(), repository.loadCustomCities())
        assertEquals(listOf(City.Berlin), repository.loadFavorites())
        val widgetCities = repository.loadWidgetCities()
        assertEquals("widget 7 falls back to the first favorite", mapOf(9 to tokyo), widgetCities)
    }

    @Test
    fun `an edited, deleted or new city takes back the one tapped on the map`() = runBlocking {
        val repository = repository(listOf(City.Berlin))
        repository.saveCustomCities(listOf(custom()))
        val state = open(repository)
        for (change in listOf<() -> Unit>(
            { state.saveCustomCity(state.cities.last(), custom("Home")) },
            { state.deleteCustomCity(state.cities.last()) },
            { state.saveCustomCity(editing = null, custom("New")) },
        )) {
            state.onMapTap(state.cities.last())
            takenBack = 0
            change()
            assertEquals(1, takenBack)
            assertNull(state.tappedCity)
        }
    }

    // The city of the device's time zone

    private fun openIn(zone: String, favorites: List<City>, country: String? = "DE"): CitiesState {
        deviceZone = zone
        val repository = repository(listOf(City.Berlin, tokyo, newYork))
        runBlocking { repository.saveFavorites(favorites) }
        return open(repository).also { runBlocking { it.suggestDeviceCity(country) } }
    }

    @Test
    fun `the city of the device is suggested and added on request`() {
        val state = openIn("Europe/Berlin", listOf(tokyo))
        assertEquals(City.Berlin, state.suggestion)
        assertTrue("above the favorites", state.rows.first() is CityRow.Suggestion)
        state.toggleFavorite(state.suggestion!!)
        assertNull(state.suggestion)
        assertEquals(CityRow.FavoritesHeading, state.rows.first())
        assertEquals(listOf(tokyo, City.Berlin), state.favorites)
    }

    @Test
    fun `the city suggested is not guessed in another country than the device's`() {
        assertEquals(newYork, openIn("America/New_York", listOf(City.Berlin), "US").suggestion)
        assertNull(openIn("Europe/Berlin", listOf(tokyo), "US").suggestion)
        assertNull(openIn("Europe/Berlin", listOf(tokyo), "").suggestion)
        assertNull(openIn("Europe/Berlin", listOf(tokyo), null).suggestion)
    }

    @Test
    fun `the city suggested changes when the app is opened again after a journey`() = runBlocking {
        val state = openIn("Europe/Berlin", listOf(City.Berlin))
        assertNull("it is a favorite", state.suggestion)
        deviceZone = "Asia/Tokyo"
        state.suggestDeviceCity("JP")
        assertEquals(tokyo, state.suggestion)
        state.suggestDeviceCity("DE")
        assertNull("no city matches", state.suggestion)
    }

    @Test
    fun `the city suggested is gone while it is checked`() {
        val state = openIn("Europe/Berlin", listOf(tokyo))
        state.toggleFavorite(City.Berlin)
        assertNull(state.suggestion)
        state.toggleFavorite(City.Berlin)
        assertEquals(City.Berlin, state.suggestion)
        query = "ber"
        assertFalse(state.rows.any { it is CityRow.Suggestion })
    }

    // The real cities

    @Test
    fun `lists all bundled cities under keys of their own`() {
        val state = open(repository(LogicData.cities))
        assertEquals(852, state.visibleCities.size)
        assertEquals(state.rows.size, state.rows.map { it.key }.toSet().size)
        query = "york"
        assertEquals(
            listOf("Atlanta", "Baltimore", "Boston", "Charlotte", "Columbus"),
            state.listed().take(5),
        )
    }
}
