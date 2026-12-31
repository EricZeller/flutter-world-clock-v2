package de.ericz.worldclockv2.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.data.readStoredJson
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.util.dartString
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartJson
import de.ericz.worldclockv2.widget.WidgetPreferences.putFlag
import de.ericz.worldclockv2.widget.WidgetPreferences.putText
import de.ericz.worldclockv2.widget.WidgetPreferences.removeValue
import de.ericz.worldclockv2.widget.WidgetPreferences.text
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put

/**
 * What a widget shows as the weather [from] a time until the next one begins.
 * The last one counts for three hours; after it the widget shows no weather,
 * rather than an old one, until there is a new one.
 */
data class WidgetWeather(
    val from: Instant,
    val icon: String,
    val temperature: String,
    /** Read by screen readers. */
    val text: String,
    /** When it is over already, for what counts only for a short time. */
    val until: Instant? = null,
)

data class WidgetCity(
    /** `null` for the city of all widgets without their own. */
    val widgetId: Int?,
    val city: City,
    /** The name shown, in the app's language. */
    val name: String,
    /** The weather now and the forecast after it, in the order of time. */
    val weather: List<WidgetWeather>,
)

/** A favorite as the list widget shows it. */
data class ListedCity(
    /** See [City.id]. */
    val id: String,
    val name: String,
    val timeZone: String,
)

/**
 * This city with the name of the user's own that it has as one of the
 * [favorites]. One that is no favorite any more has none, since the user could
 * not change it.
 */
fun City.namedAsIn(favorites: List<City>): City = favorites.find { it == this } ?: withLabel(null)

/** The colors of the app's theme that the widgets are drawn in, as ARGB. */
data class WidgetColors(val background: Int, val primary: Int, val secondary: Int)

/** Hands the home screen widgets their data and has Android redraw them. */
class HomeWidgetService(
    private val context: Context,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    // Updates run one after another so their writes never interleave.
    private val lock = Mutex()

    /**
     * Writes the cities of all widgets and refreshes them once. The first of
     * the [favorites] are listed in the other kind of widget.
     */
    suspend fun update(
        cities: List<WidgetCity>,
        removedWidgetIds: Collection<Int>,
        favorites: List<ListedCity>,
        colors: WidgetColors,
        settings: Settings,
    ) = write {
        putCities(cities)
        for (widgetId in removedWidgetIds) {
            for (key in WidgetPreferences.cityKeys) removeValue(WidgetPreferences.forWidget(key, widgetId))
        }
        putText(WidgetPreferences.FAVORITES, encodeFavorites(favorites.take(MAX_LISTED)))
        putText(WidgetPreferences.BACKGROUND_COLOR, colors.background.toHex())
        putText(WidgetPreferences.PRIMARY_COLOR, colors.primary.toHex())
        putText(WidgetPreferences.SECONDARY_COLOR, colors.secondary.toHex())
        putText(WidgetPreferences.OPACITY, settings.widgetOpacity.dartString())
        putText(WidgetPreferences.LAYOUT, settings.widgetLayout.storedName)
        putFlag(WidgetPreferences.USE_24_HOUR, settings.use24Hour)
    }

    /** Writes nothing but these [cities] with their weather. */
    suspend fun updateCities(cities: List<WidgetCity>) = write { putCities(cities) }

    /**
     * Whether the widget has weather that is at least as new as that of [time]. What cannot be read, such as
     * that of version 1.14 and older, does not count, nor one from the future or a status without a temperature.
     */
    fun hasWeatherSince(time: Instant, widgetId: Int?, now: Instant): Boolean {
        val stored = WidgetPreferences.of(context).text(WidgetPreferences.forWidget(WidgetPreferences.WEATHER, widgetId))
        val first = (readStoredJson(stored) as? JsonArray)?.firstOrNull() as? JsonObject
        if (first?.get("temperature").string.isNullOrEmpty()) return false
        val from = first?.get("from").int ?: return false
        return from in time.toEpochMilli()..now.toEpochMilli()
    }

    private fun SharedPreferences.Editor.putCities(cities: List<WidgetCity>) {
        for (entry in cities) {
            fun key(key: String) = WidgetPreferences.forWidget(key, entry.widgetId)
            putText(key(WidgetPreferences.CITY), entry.name)
            putText(key(WidgetPreferences.WEATHER), encodeWeather(entry.weather))
            putText(key(WidgetPreferences.TIME_ZONE), entry.city.timeZone)
        }
    }

    fun updateTimeFormat(use24Hour: Boolean): Job = scope.launch {
        write { putFlag(WidgetPreferences.USE_24_HOUR, use24Hour) }
    }

    fun updateAppearance(opacity: Double, layout: WidgetLayout): Job = scope.launch {
        write {
            putText(WidgetPreferences.OPACITY, opacity.dartString())
            putText(WidgetPreferences.LAYOUT, layout.storedName)
        }
    }

    /** IDs of the widgets on the home screen, or `null` if unknown. */
    fun installedWidgetIds(): List<Int>? = widgetIds(providers)

    /** IDs of those with one city, the only ones that show weather. */
    fun cityWidgetIds(): List<Int>? = widgetIds(listOf(WorldClockWidgetProvider::class.java))

    private fun widgetIds(providers: List<Class<out AppWidgetProvider>>): List<Int>? = try {
        AppWidgetManager.getInstance(context)?.let { manager ->
            providers.flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }
        }
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not find the widgets", e)
        null
    }

    /**
     * The city shown by the widget that opens [uri]: for
     * `worldclock://widget/42` its own city or, like the widget, the first
     * favorite, and for `worldclock://city?id=` with [City.id] a city of the
     * list, also if it was removed from the favorites since. A list that was
     * drawn before it had IDs opens `worldclock://favorite/2`, the third one.
     */
    suspend fun cityOfTap(uri: Uri, cities: CityRepository): City {
        val number = uri.lastPathSegment?.toIntOrNull()
        val favorites = cities.loadFavorites()
        val city = when (uri.host) {
            "city" -> {
                val id = uri.getQueryParameter("id")
                favorites.find { it.id == id } ?: cities.loadAllCities().find { it.id == id }
            }
            "favorite" -> favorites.getOrNull(number ?: 0)
            else -> cities.loadWidgetCities()[number]?.namedAsIn(favorites)
        }
        return city ?: favorites.first()
    }

    /** Failures are only logged, since the app must keep working without the widgets. */
    private suspend fun write(change: SharedPreferences.Editor.() -> Unit) = lock.withLock {
        withContext(io) {
            if (!WidgetPreferences.edit(context, change)) Log.w(TAG, "Could not store the widget data")
        }
        try {
            refresh()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not update the widgets", e)
        }
    }

    private fun refresh() {
        val manager = AppWidgetManager.getInstance(context) ?: return
        for (provider in providers) {
            val ids = manager.getAppWidgetIds(ComponentName(context, provider))
            context.sendBroadcast(
                Intent(context, provider)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    .putExtra(WidgetIntents.DRAW_ONLY, true),
            )
        }
    }

    companion object {
        private const val TAG = "HomeWidgetService"

        /** How many favorites the widget with a list of them shows at most. */
        const val MAX_LISTED = 5

        private val providers =
            listOf(WorldClockWidgetProvider::class.java, WorldClockListWidgetProvider::class.java)

        fun encodeWeather(weather: List<WidgetWeather>): String = buildJsonArray {
            for (part in weather) addJsonObject {
                put("from", part.from.toEpochMilli())
                if (part.until != null) put("until", part.until.toEpochMilli())
                put("icon", part.icon)
                put("temperature", part.temperature)
                put("text", part.text)
            }
        }.toDartJson()

        fun encodeFavorites(favorites: List<ListedCity>): String = buildJsonArray {
            for (city in favorites) addJsonObject {
                put("id", city.id)
                put("name", city.name)
                put("timeZone", city.timeZone)
            }
        }.toDartJson()

        private fun Int.toHex() = "#" + toUInt().toString(16).padStart(8, '0')
    }
}
