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
    // Syncs run one after another, so an older one never overwrites a newer.
    private val lock = Mutex()

    /** What depends on the language of the app. */
    private class Texts(
        val name: (City) -> String,
        /** wttr.in translates the descriptions; English is its default. */
        val weatherLanguage: String?,
        val loading: String,
        val failures: Map<WeatherFailure, String>,
    )

    /**
     * Reads the texts of [resources] right away; the work itself runs after
     * any sync that is still in progress. [names] gives the name a city is
     * shown with. Without [download] only cached weather is used, which never
     * waits for the network.
     */
    fun sync(
        resources: Resources,
        names: (City) -> String,
        colors: WidgetColors,
        download: Boolean = true,
    ): Job {
        val texts = Texts(
            name = names,
            weatherLanguage = resources.getString(R.string.language).takeUnless { it == "en" },
            loading = weatherStatusText(resources, failure = null, isLoading = true),
            failures = WeatherFailure.entries.associateWith {
                weatherStatusText(resources, failure = it, isLoading = false)
            },
        )
        return scope.launch {
            lock.withLock {
                try {
                    sync(texts, colors, download)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not sync the home screen widgets", e)
                }
            }
        }
    }

    private suspend fun sync(texts: Texts, colors: WidgetColors, download: Boolean) {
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
        // In parallel, so a slow network delays the widgets only once.
        val shown = listOf(null to favorites.first()) +
            // The favorite has the current name of the user's own.
            widgetCities.map { (widgetId, city) -> widgetId to (favorites.find { it == city } ?: city) }
        val entries = coroutineScope {
            shown.map { (widgetId, city) -> async { entry(widgetId, city, texts, download) } }.awaitAll()
        }
        widgets.update(
            cities = entries,
            removedWidgetIds = cleared,
            favorites = favorites.map { ListedCity(it.id, texts.name(it), it.timeZone) },
            colors = colors,
            settings = settings.settings.value,
        )
    }

    private suspend fun entry(widgetId: Int?, city: City, texts: Texts, download: Boolean): WidgetCity {
        val request = WeatherRequest(settings.settings.value.wttrServer, city.weatherZone, texts.weatherLanguage)
        val result = if (download) weather.current(request) else WeatherResult(weather.loadCached(request))
        val parts = if (result.report != null) {
            weatherOf(result.report, city, timeZones(), settings.settings.value.useFahrenheit)
        } else {
            // Without a report the widget shows the same status as the app.
            listOf(
                WidgetWeather(
                    from = clock(),
                    icon = if (download) "🛜" else "🛰️",
                    temperature = "",
                    text = result.failure?.let(texts.failures::getValue) ?: texts.loading,
                ),
            )
        }
        return WidgetCity(widgetId, city, texts.name(city), parts)
    }

    companion object {
        private const val TAG = "HomeWidgetSync"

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
            for (from in (listOf(report.fetchedAt) + hours.map { it.first } + sunChanges).sorted()) {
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
