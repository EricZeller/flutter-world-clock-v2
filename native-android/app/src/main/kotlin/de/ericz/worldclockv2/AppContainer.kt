package de.ericz.worldclockv2

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import de.ericz.worldclockv2.data.BackupService
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.HttpClient
import de.ericz.worldclockv2.data.SettingsStore
import de.ericz.worldclockv2.data.UrlConnectionClient
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.util.PlaceNames
import de.ericz.worldclockv2.widget.HomeWidgetService
import de.ericz.worldclockv2.widget.HomeWidgetSync
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class WorldClockApplication : Application() {
    val container by lazy { AppContainer(this) }
}

/**
 * The services of the app, one of each for the whole process. Tests replace
 * what lies outside of it: the server, the time or the bundled cities.
 */
class AppContainer(
    private val context: Context,
    http: HttpClient = UrlConnectionClient(),
    val clock: () -> Instant = Instant::now,
    /** Reads the bundled files with cities and countries, see [CityRepository]. */
    readAsset: (path: String) -> String = { path ->
        context.assets.open(path).bufferedReader().use { it.readText() }
    },
    preferences: SharedPreferences =
        context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE),
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    /** Runs one task after another, so values are stored in the order they were changed. */
    storage: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    files: CoroutineDispatcher = Dispatchers.IO,
    /** For what would hold up the screen. */
    val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    private val flutterPreferences = FlutterPreferences(preferences)
    val timeZones by lazy { TimeZones.load(context.assets) }
    val settings = SettingsStore(flutterPreferences, scope, storage)
    val cities = CityRepository(flutterPreferences, storage, readAsset)
    val weather = WeatherService(flutterPreferences, scope, storage, http, clock)
    val homeWidgets = HomeWidgetService(context, scope, storage)
    val homeWidgetSync =
        HomeWidgetSync(cities, weather, settings, homeWidgets, { timeZones }, scope, clock)
    val backups = BackupService(
        flutterPreferences, cities, settings, homeWidgets, context.contentResolver,
        BuildConfig.VERSION_NAME, storage, files, clock,
    )

    private val placeNames = ConcurrentHashMap<String, PlaceNames>()

    /** The names of cities and countries in [language], loaded once. */
    fun placeNames(language: String): PlaceNames =
        placeNames.getOrPut(language) { PlaceNames.load(context.assets, language, timeZones) }
}
