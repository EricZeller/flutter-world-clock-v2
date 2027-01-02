package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.model.AppBackup
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.double
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.string
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Whoever updates from the Flutter app keeps everything: its Dart code stored
 * these values, which are read here and stored the same way.
 */
class StoredPreferencesTest {
    private val backup = AppBackup.fromJsonString(resourceText("/reference/data_backup_flutter.json"))
    private val village = backup.customCities.single()
    private val munich = LogicData.city("Munich").withLabel("Oma \"Lotti\"\n👵🏽")

    /** What the plugin makes of the values that Dart hands to it. */
    private fun stored(group: String): Map<String, Any> =
        DataReference.load("data_preferences").getValue(group).jsonObject.mapValues { (_, typed) ->
            val (type, value) = typed.jsonArray
            when (type.string) {
                "Bool" -> value.boolean!!
                "Int" -> value.int!!
                "Double" -> "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu" + value.double!!.toString()
                "String" -> value.string!!
                else -> error("no type of the plugin: $type")
            }
        }

    private fun storeOf(values: Map<String, Any>) = FakePreferences(*values.toList().toTypedArray())

    private fun settings(store: FakePreferences) =
        SettingsStore(FlutterPreferences(store), CoroutineScope(Dispatchers.Unconfined), Dispatchers.Unconfined)

    private fun cities(store: FakePreferences) =
        CityRepository(FlutterPreferences(store), Dispatchers.Unconfined) { repositoryFile("assets/$it").readText() }

    private val changed = Settings(
        themeMode = ThemeMode.Dark,
        use24Hour = false,
        showSeconds = false,
        showSecondsLocal = true,
        showMoreInfo = false,
        showSunTimes = false,
        showMoonPhase = false,
        showTimeDiff = false,
        showCalendarWeek = false,
        showUtcOffset = true,
        showIanaZone = true,
        showDayOfYear = true,
        showCoordinates = true,
        useFahrenheit = true,
        useCustomColor = true,
        customColor = 0xFF607D8B.toInt(),
        colorIndex = 18,
        wttrServer = "https://weather.example.org",
        widgetOpacity = 0.1 + 0.2,
        widgetLayout = WidgetLayout.Compact,
        homeOverview = true,
    )

    @Test
    fun `reads all settings of the Flutter app`() {
        assertEquals(changed, settings(storeOf(stored("settings"))).settings.value)
    }

    @Test
    fun `stores all settings like the Flutter app`() {
        val store = FakePreferences()
        with(settings(store)) {
            setThemeMode(changed.themeMode)
            setUse24Hour(changed.use24Hour)
            setShowSeconds(changed.showSeconds)
            setShowSecondsLocal(changed.showSecondsLocal)
            setShowMoreInfo(changed.showMoreInfo)
            setShowSunTimes(changed.showSunTimes)
            setShowMoonPhase(changed.showMoonPhase)
            setShowTimeDiff(changed.showTimeDiff)
            setShowCalendarWeek(changed.showCalendarWeek)
            setShowUtcOffset(changed.showUtcOffset)
            setShowIanaZone(changed.showIanaZone)
            setShowDayOfYear(changed.showDayOfYear)
            setShowCoordinates(changed.showCoordinates)
            setUseFahrenheit(changed.useFahrenheit)
            setUseCustomColor(changed.useCustomColor)
            setColorIndex(changed.colorIndex)
            setWttrServer(changed.wttrServer)
            setWidgetOpacity(changed.widgetOpacity)
            setWidgetLayout(changed.widgetLayout)
            setHomeOverview(changed.homeOverview)
            assertEquals(changed, settings.value)
        }
        assertEquals(stored("settings"), store.values.toMap())
    }

    @Test
    fun `stores the settings of a backup like the Flutter app`() = runBlocking {
        val store = FakePreferences()
        assertTrue(settings(store).replaceAll(backup.settings))
        assertEquals(stored("restored settings"), store.values.toMap())
    }

    @Test
    fun `reads all cities of the Flutter app`() = runBlocking {
        val cities = cities(storeOf(stored("cities")))
        fun List<City>.json() = map(City::toJson)
        assertEquals(listOf(LogicData.city("New York"), munich, village).json(), cities.loadFavorites().json())
        assertEquals(listOf(village).json(), cities.loadCustomCities().json())
        assertEquals(2, cities.loadCurrentIndex())
        assertEquals("New York", cities.loadSelectedCity()!!.name)
        val widgets = cities.loadWidgetCities()
        assertEquals(listOf(7, 12), widgets.keys.toList())
        assertEquals(
            listOf(LogicData.city("Tokyo"), LogicData.city("Oslo").withLabel("Süd")).json(),
            widgets.values.toList().json(),
        )
    }

    @Test
    fun `stores all cities like the Flutter app`() = runBlocking {
        val store = FakePreferences()
        with(cities(store)) {
            saveCustomCities(listOf(village))
            saveFavorites(listOf(LogicData.city("New York"), munich, village))
            saveCurrentIndex(2)
            saveWidgetCity(7, LogicData.city("Tokyo"))
            saveWidgetCity(12, village)
            saveWidgetCity(9, LogicData.city("Berlin"))
            removeWidgetCities(listOf(9))
            replaceWidgetCity(village, LogicData.city("Oslo").withLabel("Süd"))
        }
        assertEquals(stored("cities"), store.values.toMap())
    }
}
