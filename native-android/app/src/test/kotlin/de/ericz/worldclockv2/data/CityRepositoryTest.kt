package de.ericz.worldclockv2.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.repositoryFile
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Port of test/services/city_repository_test.dart. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CityRepositoryTest {
    private val store = FakePreferences()
    private val custom = City("Zuhause", "", "Europe/Berlin", "", "+02:00", "Zuhause", isCustom = true)

    private fun TestScope.repository(
        readAsset: (String) -> String = { repositoryFile("assets/$it").readText() },
    ) = CityRepository(FlutterPreferences(store), StandardTestDispatcher(testScheduler), readAsset)

    private fun City.json(vararg changes: Pair<String, String>): JsonObject =
        JsonObject(toJson() + changes.associate { (key, value) -> key to JsonPrimitive(value) })

    private fun list(vararg cities: JsonElement) = JsonArray(cities.toList()).toString()

    private fun stored(key: String) = store.values["flutter.$key"] as String?

    private fun store(key: String, value: String) {
        store.values["flutter.$key"] = value
    }

    @Test
    fun `loads the bundled cities`() = runTest {
        val cities = repository().loadAllCities()
        assertTrue(cities.size > 100)
        assertTrue(City.Berlin in cities)
        assertTrue(cities.none { it.isCustom })
    }

    @Test
    fun `loads the time zones of the countries once`() = runTest {
        val repository = repository()
        val zones = repository.loadCountryZones()
        val canada = zones.getValue("ca")
        val vancouver = canada.single { it.timeZone == "America/Vancouver" }
        assertEquals("MST - BC (most areas)", vancouver.comment)
        assertEquals(49.27, vancouver.latitude, 0.01)
        assertEquals(-123.12, vancouver.longitude, 0.01)
        assertTrue(canada.any { it.timeZone == "America/Toronto" })
        val japan = zones.getValue("jp").single()
        assertEquals("Asia/Tokyo", japan.timeZone)
        assertEquals("", japan.comment)
        assertSame(zones, repository.loadCountryZones())
    }

    @Test
    fun `without the time zones of the countries there are none`() = runTest {
        val broken = repository { throw IOException("no asset") }
        assertTrue(broken.loadCountryZones().isEmpty())
        assertTrue(repository { "[" }.loadCountryZones().isEmpty())
    }

    @Test
    fun `every bundled city has a bundled flag image and the other way round`() = runTest {
        // A flag without a city is a country the app lacks, like the
        // Philippines of issue #61 were.
        val flags = (repository().loadAllCities() + City.Berlin).map { it.flag }.filter { it.isNotEmpty() }.toSet()
        val images = repositoryFile("assets/flags").list()!!.filter { it.endsWith(".webp") }.toSet()
        assertEquals(images, flags)
    }

    @Test
    fun `maps PNG flags stored by older versions to the bundled WebP`() = runTest {
        val legacyBerlin = City.Berlin.json("flag" to "de.png")
        val legacyCustom = custom.json("flag" to "jp.png")
        store(CityRepository.FAVORITES, list(legacyBerlin, legacyCustom))
        store(CityRepository.SELECTED_CITY, "$legacyBerlin")
        store(CityRepository.CUSTOM_CITIES, list(legacyCustom))
        store(CityRepository.WIDGET_CITIES, """{"3": $legacyCustom}""")

        val repository = repository()
        val favorites = repository.loadFavorites()
        assertEquals(listOf("de.webp", "jp.webp"), favorites.map { it.flag })
        assertEquals("de.webp", repository.loadSelectedCity()!!.flag)
        assertEquals("jp.webp", repository.loadCustomCities().single().flag)
        assertEquals("jp.webp", repository.loadWidgetCities().getValue(3).flag)

        // Saving them again stores the new file names.
        repository.saveFavorites(favorites)
        assertFalse(".png" in stored(CityRepository.FAVORITES)!!)
    }

    @Test
    fun `loads stored bundled cities with the current bundled data`() = runTest {
        // Versions before the fix of the offsets stored Chicago at UTC-06:00.
        val repository = repository()
        val chicago = repository.loadBundledCities().single { it.name == "Chicago" }
        assertEquals("-05:00", chicago.utc)
        val stale = chicago.json("utc" to "-06:00", "flag" to "us.png")
        val staleCustom = custom.json("utc" to "+05:00")
        store(CityRepository.FAVORITES, list(stale, staleCustom))
        store(CityRepository.SELECTED_CITY, "$stale")
        store(CityRepository.WIDGET_CITIES, """{"3": $stale, "4": $staleCustom}""")

        val favorites = repository.loadFavorites()
        assertEquals(listOf("-05:00", "+05:00"), favorites.map { it.utc })
        assertSame(chicago, favorites.first())
        assertEquals("-05:00", repository.loadSelectedCity()!!.utc)
        val widgetCities = repository.loadWidgetCities()
        assertEquals("-05:00", widgetCities.getValue(3).utc)
        // Custom cities are the user's own data and stay as stored.
        assertEquals("+05:00", widgetCities.getValue(4).utc)
        assertTrue(favorites.last().isCustom)
    }

    @Test
    fun `a city keeps the name the user gave it with the current data`() = runTest {
        val repository = repository()
        val chicago = repository.loadBundledCities().single { it.name == "Chicago" }
        val stale = chicago.json("utc" to "-06:00", "label" to "Mama")
        store(CityRepository.FAVORITES, list(stale))
        store(CityRepository.WIDGET_CITIES, """{"3": $stale}""")
        for (city in listOf(
            repository.loadFavorites().single(),
            repository.loadWidgetCities().getValue(3),
            repository.resolveCities(listOf(City.fromJson(stale))).single(),
        )) {
            assertEquals("Mama", city.label)
            assertEquals("-05:00", city.utc)
            assertEquals(chicago.population, city.population)
        }
        assertNull(chicago.label)
    }

    @Test
    fun `keeps stored cities that are no longer bundled`() = runTest {
        val gone = City("Atlantis", "Nowhere", "Etc/UTC", "", "+00:00", "Atlantis")
        val repository = repository()
        repository.saveFavorites(listOf(gone))
        assertEquals(gone.toJson(), repository.loadFavorites().single().toJson())
    }

    @Test
    fun `without the bundled cities stored ones stay as they are, until they can be loaded`() = runTest {
        var isBroken = true
        val repository = repository {
            if (isBroken) throw IOException("no asset")
            repositoryFile("assets/$it").readText()
        }
        store(CityRepository.FAVORITES, list(City.Berlin.json("utc" to "+99:00")))
        assertEquals("+99:00", repository.loadFavorites().single().utc)
        isBroken = false
        assertEquals("+02:00", repository.loadFavorites().single().utc)
    }

    @Test
    fun `appends saved custom cities to the bundled ones`() = runTest {
        val repository = repository()
        assertTrue(repository.saveCustomCities(listOf(custom)))
        assertEquals(custom, repository.loadAllCities().last())
        assertEquals(listOf(custom), repository.loadCustomCities())
    }

    @Test
    fun `one unreadable city does not take the others with it`() = runTest {
        val unreadable = JsonObject(mapOf("name" to JsonPrimitive(1)))
        val cities = list(City.Berlin.toJson(), unreadable, JsonPrimitive("x"), custom.toJson())
        store(CityRepository.FAVORITES, cities)
        store(CityRepository.CUSTOM_CITIES, cities)
        store(
            CityRepository.WIDGET_CITIES,
            """{"3": ${City.Berlin.toJson()}, "4": $unreadable, "x": ${custom.toJson()}, "5": ${custom.toJson()}}""",
        )
        val repository = repository()
        assertEquals(listOf(City.Berlin, custom), repository.loadFavorites())
        assertEquals(listOf(City.Berlin, custom), repository.loadCustomCities())
        assertEquals(mapOf(3 to City.Berlin, 5 to custom), repository.loadWidgetCities())
    }

    @Test
    fun `without a readable favorite the single city of older versions counts`() = runTest {
        store(CityRepository.FAVORITES, """[{"name": 1}]""")
        store(CityRepository.SELECTED_CITY, "${custom.toJson()}")
        assertEquals(listOf(custom), repository().loadFavorites())
    }

    /** They could be stored up to version 1.14, and the second could not be deleted alone. */
    @Test
    fun `equal custom cities are loaded once`() = runTest {
        store(CityRepository.CUSTOM_CITIES, list(custom.toJson(), custom.json("utc" to "+05:00")))
        assertEquals(listOf("+02:00"), repository().loadCustomCities().map { it.utc })
    }

    /** The Flutter app lost them when the widget cities were read meanwhile. */
    @Test
    fun `favorites saved while the preferences are read again stay`() = runTest {
        val repository = repository()
        repository.saveFavorites(listOf(City.Berlin))
        listOf(
            launch { repository.loadWidgetCities() },
            launch { repository.saveFavorites(listOf(City.Berlin, custom)) },
        ).joinAll()
        assertEquals(listOf(City.Berlin, custom), repository.loadFavorites())
    }

    @Test
    fun `ignores broken stored data`() = runTest {
        for (broken in listOf("{not json", """[{"name": 1}]""", "[1]", "{}", "null", "1")) {
            for (key in listOf(CityRepository.SELECTED_CITY, CityRepository.CUSTOM_CITIES, CityRepository.FAVORITES)) {
                store(key, broken)
            }
            val repository = repository()
            assertNull(broken, repository.loadSelectedCity())
            assertTrue(broken, repository.loadCustomCities().isEmpty())
            assertEquals(broken, listOf(City.Berlin), repository.loadFavorites())
        }
    }

    @Test
    fun `ignores stored values of the wrong type`() = runTest {
        store.values += mapOf(
            "flutter.favoriteCities" to 42L,
            "flutter.customCities" to true,
            "flutter.widgetCities" to "${FlutterPreferences.DOUBLE_PREFIX}3.14",
            "flutter.currentCityIndex" to "2",
            "flutter.selectedOption" to 99L,
        )
        val repository = repository()
        assertEquals(listOf(City.Berlin), repository.loadFavorites())
        assertTrue(repository.loadCustomCities().isEmpty())
        assertTrue(repository.loadWidgetCities().isEmpty())
        assertEquals(0, repository.loadCurrentIndex())
        assertNull(repository.loadSelectedCity())
    }

    // Favorites

    @Test
    fun `favorites start with Berlin on a fresh install`() = runTest {
        val favorites = repository().loadFavorites()
        assertEquals(listOf(City.Berlin), favorites)
        assertTrue("the bundled one", favorites.single().population!! > 3_000_000)
        assertEquals("for the sun times without a connection", 52.5, favorites.single().latitude!!, 0.1)
    }

    @Test
    fun `favorites take over the single city of older versions`() = runTest {
        store(CityRepository.SELECTED_CITY, "${custom.toJson()}")
        assertEquals(custom, repository().loadSelectedCity())
        assertEquals(listOf(custom), repository().loadFavorites())
    }

    @Test
    fun `favorites are stored in order and keep the first as selection`() = runTest {
        val repository = repository()
        assertNull(repository.loadSelectedCity())
        assertTrue(repository.saveFavorites(listOf(custom, City.Berlin)))
        assertEquals(listOf(custom, City.Berlin), repository.loadFavorites())
        assertEquals(custom, repository.loadSelectedCity())
    }

    @Test
    fun `favorites ignore duplicates and fall back on broken data`() = runTest {
        store(CityRepository.FAVORITES, list(City.Berlin.toJson(), custom.toJson(), City.Berlin.toJson()))
        assertEquals(listOf(City.Berlin, custom), repository().loadFavorites())

        store(CityRepository.SELECTED_CITY, "${custom.toJson()}")
        for (broken in listOf("[]", "{not json", "{}", "[1]", """[{"name": "Berlin"}]""")) {
            store(CityRepository.FAVORITES, broken)
            assertEquals(broken, listOf(custom), repository().loadFavorites())
        }
    }

    @Test
    fun `at least one favorite must stay`() = runTest {
        val repository = repository()
        repository.saveFavorites(listOf(custom))
        val error = runCatching { repository.saveFavorites(emptyList()) }.exceptionOrNull()
        assertTrue("$error", error is IllegalArgumentException)
        assertEquals(listOf(custom), repository.loadFavorites())
    }

    @Test
    fun `tells if the favorites could not be stored`() = runTest {
        for (key in listOf(CityRepository.FAVORITES, CityRepository.SELECTED_CITY)) {
            store.failing = "flutter.$key"
            assertFalse(key, repository().saveFavorites(listOf(custom)))
        }
    }

    @Test
    fun `remembers the city shown last`() = runTest {
        val repository = repository()
        assertEquals(0, repository.loadCurrentIndex())
        repository.saveCurrentIndex(2)
        assertEquals(2, repository.loadCurrentIndex())
        assertEquals(2L, store.values["flutter.currentCityIndex"])
    }

    // Widget cities

    @Test
    fun `widget cities are stored per widget and can be removed`() = runTest {
        val repository = repository()
        assertTrue(repository.loadWidgetCities().isEmpty())
        repository.saveWidgetCity(7, custom)
        repository.saveWidgetCity(9, City.Berlin)
        repository.saveWidgetCity(7, City.Berlin)
        assertEquals(mapOf(7 to City.Berlin, 9 to City.Berlin), repository.loadWidgetCities())
        repository.removeWidgetCities(listOf(9, 42))
        assertEquals(mapOf(7 to City.Berlin), repository.loadWidgetCities())
    }

    @Test
    fun `widget cities follow an edited or deleted custom city`() = runTest {
        val renamed = City("Daheim", "", "Asia/Tokyo", "", "+09:00", "Daheim", isCustom = true)
        val repository = repository()
        repository.saveWidgetCity(7, custom)
        repository.saveWidgetCity(8, custom)
        repository.saveWidgetCity(9, City.Berlin)

        repository.replaceWidgetCity(custom, renamed)
        assertEquals(mapOf(7 to renamed, 8 to renamed, 9 to City.Berlin), repository.loadWidgetCities())
        repository.replaceWidgetCity(renamed, null)
        assertEquals(mapOf(9 to City.Berlin), repository.loadWidgetCities())

        val before = stored(CityRepository.WIDGET_CITIES)
        store.failing = "flutter.${CityRepository.WIDGET_CITIES}"
        repository.replaceWidgetCity(custom, null)
        assertEquals("nothing to do", before, stored(CityRepository.WIDGET_CITIES))
    }

    @Test
    fun `widget cities do not lose concurrent changes`() = runTest {
        val repository = repository()
        repository.saveWidgetCity(1, custom)
        listOf<suspend () -> Unit>(
            { repository.saveWidgetCity(7, custom) },
            { repository.saveWidgetCity(8, City.Berlin) },
            { repository.removeWidgetCities(listOf(1)) },
            { repository.replaceWidgetCity(custom, City.Berlin) },
        ).map { change -> launch { change() } }.joinAll()
        assertEquals(mapOf(7 to City.Berlin, 8 to City.Berlin), repository.loadWidgetCities())
    }

    @Test
    fun `widget cities ignore broken data`() = runTest {
        for (broken in listOf("""{"x": 1}""", """{"1": 1}""", "[]", "{", """{"x": ${City.Berlin.toJson()}}""")) {
            store(CityRepository.WIDGET_CITIES, broken)
            assertTrue(broken, repository().loadWidgetCities().isEmpty())
        }
    }

    @Test
    fun `widget cities include those saved by another instance of the app`() = runTest {
        // The widget configuration runs in an activity of its own, and a
        // restored widget gets a new ID behind the back of the repository.
        val repository = repository()
        assertTrue(repository.loadWidgetCities().isEmpty())
        store(CityRepository.WIDGET_CITIES, """{"5": ${custom.toJson()}}""")
        assertEquals(mapOf(5 to custom), repository.loadWidgetCities())
    }

    @Test
    fun `what was begun to be stored is stored, also when its page is closed`() = runTest {
        val repository = repository()
        val started = CompletableDeferred<Unit>()
        val page = launch {
            started.complete(Unit)
            repository.saveWidgetCity(7, custom)
        }
        val other = launch {
            started.await()
            repository.saveFavorites(listOf(custom))
        }
        started.await()
        page.cancelAndJoin()
        runCurrent()
        other.cancelAndJoin()
        assertEquals(mapOf(7 to custom), repository.loadWidgetCities())
        assertEquals(listOf(custom), repository.loadFavorites())
    }
}
