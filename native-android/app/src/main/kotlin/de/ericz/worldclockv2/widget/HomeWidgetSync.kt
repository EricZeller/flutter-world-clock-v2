package de.ericz.worldclockv2.widget

import android.content.res.Resources
import android.util.Log
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.SettingsStore
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.data.WeatherResult
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.citySunTimes
import de.ericz.worldclockv2.time.isNightIn
import de.ericz.worldclockv2.util.weatherStatusText
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pushes the cities and their weather to the home screen widgets: widgets with
 * their own city show it, all others the first favorite, independent of which
 * city the home screen currently shows.
 */
class HomeWidgetSync(
    private val cities: CityRepository,
    private val weather: WeatherService,
    private val settings: SettingsStore,
    private val widgets: HomeWidgetService,
    private val timeZones: () -> TimeZones,
    /** Syncs run in it to their end, also when the page that asked is gone. */
    private val scope: CoroutineScope,
    private val clock: () -> Instant = Instant::now,
) {
    // The widgets are written one after another, so an older write never
    // overwrites a newer.
    private val lock = Mutex()

    /** What one sync writes with, read when it was asked for. */
    private class Sync(
        val name: (City) -> String,
        val weatherLanguage: String?,
        val loading: String,
        val failures: Map<WeatherFailure, String>,
        val colors: WidgetColors,
    )

    /** One that is not the latest any more stops. */
    private var latest: Sync? = null

    /**
     * Shows the cities as they are now with the weather that is known, and
     * then with new weather where that is older than
     * [WeatherService.REFRESH_INTERVAL]. An edited favorite does not wait for
     * a slow server that way. A city without any weather shows meanwhile that
     * it is loading.
     *
     * Every sync loads what is missing, so one that is stopped by a newer one
     * leaves no widget without its weather.
     *
     * Reads the texts of [resources] right away. [names] gives the name a city
     * is shown with.
     */
    fun sync(
        resources: Resources,
        names: (City) -> String,
        colors: WidgetColors,
    ): Job {
        val sync = Sync(
            name = names,
            weatherLanguage = weatherLanguage(resources),
            loading = weatherStatusText(resources, failure = null, isLoading = true),
            failures = WeatherFailure.entries.associateWith {
                weatherStatusText(resources, failure = it, isLoading = false)
            },
            colors = colors,
        )
        latest = sync
        return launchLogged {
            val outdated = write(sync)
            if (outdated.isEmpty() || sync !== latest) return@launchLogged
            val results = coroutineScope {
                outdated.map { city -> async { city to weather.current(requestFor(city, sync.weatherLanguage)) } }.awaitAll()
            }
            write(sync, results.toMap())
        }
    }

    /**
     * Has the widgets show no weather instead of saying that it is loading, for
     * when the user does not wait for it any longer. They still get it as soon
     * as it is there.
     */
    fun stopLoading(): Job = launchLogged { latest?.let { write(it, isLoading = false) } }

    private fun launchLogged(update: suspend () -> Unit): Job = scope.launch { logged(update) }

    /** An error ends only this [update] and never reaches the user. */
    private suspend fun logged(update: suspend () -> Unit) = try {
        update()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not sync the home screen widgets", e)
        Unit
    }

    /**
     * Writes the widgets once it is their turn, with the weather of [results]
     * or else that of the cache. Returns the cities without recent weather.
     */
    private suspend fun write(
        sync: Sync,
        results: Map<City, WeatherResult> = emptyMap(),
        isLoading: Boolean = true,
    ): Collection<City> = lock.withLock {
        if (sync === latest) writeCities(sync, results, isLoading) else emptyList()
    }

    private suspend fun writeCities(
        sync: Sync,
        results: Map<City, WeatherResult>,
        isLoading: Boolean,
    ): Collection<City> {
        var widgetCities = cities.loadWidgetCities()
        // Forget widgets that were removed from the home screen.
        val installed = widgets.installedWidgetIds()
        val removed = if (installed == null) emptySet() else widgetCities.keys - installed.toSet()
        if (removed.isNotEmpty()) {
            cities.removeWidgetCities(removed)
            widgetCities = widgetCities - removed
        }
        // Widgets that lost their own city, e.g. a deleted custom city, must
        // drop its keys to show the first favorite again.
        val cleared = removed + installed.orEmpty().filter { it !in widgetCities }

        val favorites = cities.loadFavorites()
        val shown = listOf(null to favorites.first()) +
            widgetCities.map { (widgetId, city) -> widgetId to city.namedAsIn(favorites) }
        val known = shown.map { (_, city) -> city }.distinct().associateWith { city ->
            results[city] ?: WeatherResult(weather.loadCached(requestFor(city, sync.weatherLanguage)))
        }
        // The page that waited for the same weather may have asked for a sync of its own meanwhile, which
        // writes the same.
        if (sync !== latest) return emptyList()
        val now = clock()
        widgets.update(
            cities = shown.map { (widgetId, city) ->
                val (report, failure) = known.getValue(city)
                val parts = if (report == null) statusOf(failure, sync, isLoading, now)
                else weatherOf(report, city, timeZones(), settings.settings.value.useFahrenheit)
                WidgetCity(widgetId, city, sync.name(city), parts)
            },
            removedWidgetIds = cleared,
            favorites = favorites.map { ListedCity(it.id, sync.name(it), it.timeZone) },
            colors = sync.colors,
            settings = settings.settings.value,
        )
        return known.filterValues { it.report?.isYoungerThan(WeatherService.REFRESH_INTERVAL, now) != true }.keys
    }

    /**
     * Loads the weather that is older than [BACKGROUND_INTERVAL], while the app is closed, and hands it to the
     * widgets that have an older one. The others stay as they are: their forecast is worth more than an error.
     *
     * Everything else is left to [sync]. Only the app knows its colors, and after a restore the cities of the
     * widgets are there before the widgets, which must not look as if they were removed.
     */
    suspend fun refreshWeather(resources: Resources, names: (City) -> String) = logged {
        val language = weatherLanguage(resources)
        val outdated = citiesWithWeather().values.distinct().filter { city ->
            weather.loadCached(requestFor(city, language))?.isYoungerThan(BACKGROUND_INTERVAL, clock()) != true
        }
        coroutineScope {
            outdated.map { city -> async { weather.current(requestFor(city, language)) } }.awaitAll()
        }
        lock.withLock {
            // The user may have changed them during the download.
            val updated = citiesWithWeather().mapNotNull { (widgetId, city) ->
                val report = weather.loadCached(requestFor(city, language))
                    ?.takeUnless { widgets.hasWeatherSince(it.fetchedAt, widgetId, now = clock()) }
                    ?: return@mapNotNull null
                val parts = weatherOf(report, city, timeZones(), settings.settings.value.useFahrenheit)
                WidgetCity(widgetId, city, names(city), parts)
            }
            if (updated.isNotEmpty()) widgets.updateCities(updated)
        }
    }

    /** The cities whose weather is on the home screen, by widget; the first favorite has no ID. */
    private suspend fun citiesWithWeather(): Map<Int?, City> {
        val widgetIds = widgets.cityWidgetIds().orEmpty()
        if (widgetIds.isEmpty() || settings.settings.value.widgetLayout == WidgetLayout.Compact) return emptyMap()
        val own = cities.loadWidgetCities()
        val favorites = cities.loadFavorites()
        return widgetIds.associate { id ->
            val city = own[id]
            if (city == null) null to favorites.first() else id to city.namedAsIn(favorites)
        }
    }

    /** wttr.in translates the descriptions; English is its default. */
    private fun weatherLanguage(resources: Resources): String? =
        resources.getString(R.string.language).takeUnless { it == "en" }

    private fun requestFor(city: City, weatherLanguage: String?) =
        WeatherRequest(settings.settings.value.wttrServer, city.weatherZone, weatherLanguage)

    /** What a widget shows without any weather: the same status as the app. */
    private fun statusOf(
        failure: WeatherFailure?,
        sync: Sync,
        isLoading: Boolean,
        now: Instant,
    ): List<WidgetWeather> {
        val status = when {
            failure != null -> WidgetWeather(now, "📡", temperature = "", sync.failures.getValue(failure))
            isLoading -> WidgetWeather(now, "🛰️", temperature = "", sync.loading, until = now + LOADING_TIME)
            else -> null
        }
        return listOfNotNull(status)
    }

    companion object {
        private const val TAG = "HomeWidgetSync"

        /**
         * How old weather has to be to load it again while the app is closed. The server itself keeps its
         * answers for about an hour.
         */
        val BACKGROUND_INTERVAL: Duration = Duration.ofHours(1)

        /** How long a widget says that it is loading, in case the app is ended meanwhile. */
        private val LOADING_TIME: Duration = Duration.ofMinutes(2)

        /**
         * The weather of [report] from when it was fetched on, so a widget
         * stays current while the app is closed. Like in the app, an hour of
         * the forecast counts from 90 minutes before it, and the symbol changes
         * when the sun rises or sets.
         */
        fun weatherOf(
            report: WeatherReport,
            city: City,
            timeZones: TimeZones,
            fahrenheit: Boolean,
        ): List<WidgetWeather> {
            val place = report.current.location
            val zone = timeZones.find(city.timeZone)
            val hours = report.days
                .flatMap { day ->
                    day.hours.map { hour ->
                        val time = zone.instantOf(day.date.atStartOfDay().plusHours(hour.hour.toLong()))
                        time - Duration.ofMinutes(90) to hour
                    }
                }
                .filter { (from) -> from > report.fetchedAt }
            val end = hours.lastOrNull()?.let { (from) -> from + Duration.ofHours(3) } ?: report.fetchedAt
            val sunChanges = report.days
                .mapNotNull { timeZones.citySunTimes(city, zone.instantOf(it.date.atTime(12, 0)), place) }
                .flatMap { listOfNotNull(it.sunrise, it.sunset) }
                .filter { it > report.fetchedAt && it < end }

            val parts = mutableListOf<WidgetWeather>()
            for (from in (listOf(report.fetchedAt) + hours.map { it.first } + sunChanges).toSortedSet()) {
                // A minute later: at the very sunrise it is neither day nor night.
                val night = isNightIn(city, from + Duration.ofMinutes(1), place)
                val begun = hours.lastOrNull { (begin) -> begin <= from }
                val hour = begun?.second
                val part = WidgetWeather(
                    from = from,
                    icon = hour?.symbol(night) ?: report.current.symbol(night),
                    temperature = "${hour?.temperature(fahrenheit) ?: report.current.temperature(fahrenheit)}°",
                    text = hour?.summary(fahrenheit, night) ?: report.summary(fahrenheit, night),
                )
                // Where the sun does not show, its rise and set change nothing.
                if (parts.isEmpty() || begun?.first == from || part.icon != parts.last().icon) parts += part
            }
            return parts
        }
    }
}
