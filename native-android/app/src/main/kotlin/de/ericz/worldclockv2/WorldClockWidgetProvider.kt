package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.widget.WidgetIntents
import de.ericz.worldclockv2.widget.WidgetPreferences
import de.ericz.worldclockv2.widget.WidgetPreferences.backgroundColor
import de.ericz.worldclockv2.widget.WidgetPreferences.primaryColor
import de.ericz.worldclockv2.widget.WidgetPreferences.secondaryColor
import de.ericz.worldclockv2.widget.WidgetPreferences.text
import de.ericz.worldclockv2.widget.WidgetPreferences.use24Hour
import de.ericz.worldclockv2.widget.WidgetPreferences.widgetOpacity
import de.ericz.worldclockv2.widget.WidgetTexts
import de.ericz.worldclockv2.widget.WidgetWeatherService
import de.ericz.worldclockv2.widget.clockZone
import de.ericz.worldclockv2.widget.launcherLocale
import de.ericz.worldclockv2.widget.nextClockChange
import de.ericz.worldclockv2.widget.scheduleUpdate
import de.ericz.worldclockv2.widget.setCappedTextSize
import de.ericz.worldclockv2.widget.widgetFontScale
import java.time.Instant
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Shows the time, date and weather of one city: its own or the first favorite. */
class WorldClockWidgetProvider : AppWidgetProvider() {
    /** See [WidgetIntents.DRAW_ONLY]. */
    private var isDrawOnly = false

    override fun onReceive(context: Context, intent: Intent) {
        isDrawOnly = intent.getBooleanExtra(WidgetIntents.DRAW_ONLY, false)
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        draw(context, appWidgetManager, appWidgetIds)
        if (!isDrawOnly) WidgetWeatherService.start(context)
    }

    private fun draw(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val data = dataOf(context)
        val zones = TimeZones.of(context.assets)
        val now = System.currentTimeMillis()
        val use24Hour = data.use24Hour()
        val timeFormat = if (use24Hour) "HH:mm" else "hh:mm a"
        // In the order of the language: "Thu, Dec 24" or "Do., 24. Dez.".
        val dateFormat = DateFormat.getBestDateTimePattern(context.launcherLocale, "EEEdMMM")
        val isCompact = data.text(WidgetPreferences.LAYOUT) == "compact"
        val widthForAll =
            if (isCompact) widthForName(context, timeFormat, use24Hour)
            else widthForDate(context, dateFormat, timeFormat, use24Hour)
        val widthForWeather = if (isCompact) widthForAll else widthForWeather(context)
        for (appWidgetId in appWidgetIds) {
            val shown = ShownCity(data, appWidgetId)
            // All layouts share one bitmap to keep the update small.
            val cityBitmap = createPacificoText(context, shown.name, data.secondaryColor)
            // Without room for the name beside the time, the compact widget has
            // them one above the other, like the detailed one.
            fun views(room: Room) = RemoteViews(context.packageName, R.layout.world_clock_widget).apply {
                val city = shown.name
                val weather = shown.weather.at(now)
                val timeZone = zones.clockZone(shown.timeZone, Instant.ofEpochMilli(now))
                val primaryColor = data.primaryColor

                setViewVisibility(
                    R.id.widget_weather_icon,
                    if (weather != null && room.forWeather) View.VISIBLE else View.GONE
                )
                setViewVisibility(R.id.widget_date, if (room.forAll) View.VISIBLE else View.GONE)
                setTextViewText(R.id.widget_weather_icon, weather?.short)
                // Screen readers read the city image, the full weather text and
                // then the time and date of the TextClocks.
                setContentDescription(R.id.widget_city, city)
                setContentDescription(R.id.widget_city_compact, city)
                setContentDescription(R.id.widget_weather_icon, weather?.text)

                // Apply layout logic
                if (isCompact && room.forAll) {
                    setViewVisibility(R.id.widget_detailed_layout, View.GONE)
                    setViewVisibility(R.id.widget_compact_layout, View.VISIBLE)
                } else {
                    setViewVisibility(R.id.widget_detailed_layout, View.VISIBLE)
                    setViewVisibility(R.id.widget_compact_layout, View.GONE)
                }

                // Apply colors and transparency
                setInt(R.id.widget_background_view, "setColorFilter", data.backgroundColor)
                setInt(R.id.widget_background_view, "setImageAlpha", (data.widgetOpacity() * 255).roundToInt())
                setImageViewBitmap(R.id.widget_city, cityBitmap)
                setImageViewBitmap(R.id.widget_city_compact, cityBitmap)
                setViewPadding(R.id.widget_city_compact, 0, room.compactNameTop, 0, 0)
                setTextColor(R.id.widget_time, primaryColor)
                setTextColor(R.id.widget_time_compact, primaryColor)
                setTextColor(R.id.widget_date, primaryColor)
                setTextColor(R.id.widget_weather_icon, primaryColor)

                // TextClock handling
                setString(R.id.widget_time, "setTimeZone", timeZone)
                setString(R.id.widget_time_compact, "setTimeZone", timeZone)
                setString(R.id.widget_date, "setTimeZone", timeZone)

                setCharSequence(R.id.widget_date, "setFormat12Hour", dateFormat)
                setCharSequence(R.id.widget_date, "setFormat24Hour", dateFormat)

                // TextClock otherwise follows the device's 12/24-hour setting.
                // Set both formats so the app's setting is authoritative.
                setCharSequence(R.id.widget_time, "setFormat12Hour", timeFormat)
                setCharSequence(R.id.widget_time, "setFormat24Hour", timeFormat)
                setCharSequence(R.id.widget_time_compact, "setFormat12Hour", timeFormat)
                setCharSequence(R.id.widget_time_compact, "setFormat24Hour", timeFormat)
                // Android 8+ shrinks the time to fit; older versions get a
                // smaller fixed size for the longer 12-hour format. The size is
                // always set, since an update may reuse the existing views.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    setCappedTextSize(context, R.id.widget_time, fixedTimeSize(use24Hour))
                }
                setCappedTextSize(context, R.id.widget_weather_icon, WEATHER_SIZE)
                setCappedTextSize(context, R.id.widget_date, DATE_SIZE)
                // The compact time sits next to the city name, so the longer
                // 12-hour format is drawn smaller on every Android version.
                setCappedTextSize(context, R.id.widget_time_compact, compactTimeSize(use24Hour))

                // A tap opens the city in the app, see HomeWidgetService.
                setOnClickPendingIntent(
                    android.R.id.background,
                    WidgetIntents.launch(context, WidgetIntents.widgetUri(appWidgetId))
                )
            }
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            // Not every launcher tells the size.
            fun size(key: String) = options.getInt(key).takeUnless { it == 0 } ?: Int.MAX_VALUE
            fun roomIn(width: Int, height: Int): Room {
                // Two lines in a low widget would be smaller than one.
                val isLow = isCompact && height < HEIGHT_FOR_TWO_LINES_DP
                return Room(
                    forAll = width >= widthForAll || isLow,
                    forWeather = width >= widthForWeather || isLow,
                    compactNameTop =
                        if (isCompact) compactNameTop(context, cityBitmap, width - widthForAll + MIN_NAME_DP) else 0
                )
            }
            val inPortrait = roomIn(
                size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
                size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            )
            val inLandscape = roomIn(
                size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
                size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            )
            appWidgetManager.updateAppWidget(
                appWidgetId,
                if (inPortrait == inLandscape) views(inPortrait)
                // The launcher shows the one for its own orientation.
                else RemoteViews(/* landscape = */ views(inLandscape), /* portrait = */ views(inPortrait))
            )
        }
        scheduleNextChange(context, appWidgetManager, now)
    }

    /** What a widget is large enough for, and where the name of the compact one begins, see [compactNameTop]. */
    private data class Room(val forAll: Boolean, val forWeather: Boolean, val compactNameTop: Int)

    /** A widget that was resized may have room for more or less. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        draw(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    /** From which width on, in dp, the compact widget has the name beside the time. */
    private fun widthForName(context: Context, timeFormat: String, use24Hour: Boolean): Float =
        PADDING_DP + MIN_NAME_DP + 12 + WidgetTexts(context)
            .width(timeFormat, compactTimeSize(use24Hour) * context.widgetFontScale, isBold = true)

    /**
     * How far below the top of its place the compact widget draws the [name],
     * in pixels, if that has only this [width] in dp. The layout has a name that
     * shrinks at the very top: too high beside the time, and in a low widget cut
     * off, as the place is higher than the widget there.
     */
    private fun compactNameTop(context: Context, name: Bitmap, width: Float): Int {
        val height = (width.coerceAtLeast(0f) * name.height / name.width).coerceAtMost(COMPACT_NAME_DP)
        return ((COMPACT_NAME_DP - height) / 2 * context.resources.displayMetrics.density).roundToInt()
    }

    /**
     * From which width on, in dp, the detailed widget has the date beside the
     * time. The time shrinks for it, but not below the size of the weather.
     */
    private fun widthForDate(
        context: Context,
        dateFormat: String,
        timeFormat: String,
        use24Hour: Boolean
    ): Float {
        val texts = WidgetTexts(context)
        val leastTimeSize =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) fixedTimeSize(use24Hour) else WEATHER_SIZE
        return PADDING_DP + texts.width(timeFormat, leastTimeSize * context.widgetFontScale, isBold = true) +
            8 + texts.width(dateFormat, DATE_SIZE * context.widgetFontScale)
    }

    /** From which width on, in dp, the detailed widget has the weather beside the name. */
    private fun widthForWeather(context: Context): Float =
        PADDING_DP + SMALL_NAME_DP + 8 + WEATHER_DP * context.widgetFontScale

    /** Of the time in the detailed layout before Android 8, which cannot shrink it. */
    private fun fixedTimeSize(use24Hour: Boolean): Float = if (use24Hour) 32f else 22f

    private fun compactTimeSize(use24Hour: Boolean): Float = if (use24Hour) 25f else 19f

    private fun dataOf(context: Context): SharedPreferences {
        val data = WidgetPreferences.of(context)
        if (data.all.isNotEmpty()) return data
        // Try with package prefix as well
        return context.getSharedPreferences(
            "${context.packageName}.${WidgetPreferences.FILE}",
            Context.MODE_PRIVATE
        )
    }

    /**
     * What a widget shows. One with a city of its own has keys like "city_42";
     * all others show the app's first city from the plain keys.
     */
    private inner class ShownCity(private val data: SharedPreferences, private val widgetId: Int) {
        private val isOwn = data.contains(WidgetPreferences.forWidget(WidgetPreferences.CITY, widgetId))

        val name = value(WidgetPreferences.CITY)?.ifBlank { null } ?: "Berlin"
        val weather = weatherParts(value(WidgetPreferences.WEATHER))
        val timeZone = value(WidgetPreferences.TIME_ZONE) ?: "Europe/Berlin"

        private fun value(key: String): String? =
            (if (isOwn) data.text(WidgetPreferences.forWidget(key, widgetId)) else null) ?: data.text(key)
    }

    /**
     * What a widget shows as the weather from a time on: until another one, or
     * if that is missing until the next part begins.
     */
    private class WeatherPart(val from: Long, val until: Long?, val short: String, val text: String)

    /**
     * The weather and forecast that the app's HomeWidgetService stored; none
     * before the first time and after an update from version 1.14 or older.
     */
    private fun weatherParts(stored: String?): List<WeatherPart> = try {
        val parts = JSONArray(stored ?: "[]")
        List(parts.length()) { index ->
            val part = parts.getJSONObject(index)
            val from = part.getLong("from")
            val isLast = index == parts.length() - 1
            WeatherPart(
                from = from,
                until = when {
                    !part.isNull("until") -> part.getLong("until")
                    isLast -> from + LAST_PART_MILLIS
                    else -> null
                },
                short = "${part.getString("icon")} ${part.getString("temperature")}".trim(),
                text = part.getString("text")
            )
        }
    } catch (_: JSONException) {
        emptyList()
    }

    /**
     * The part for [time], or `null` once it is over. The first one also counts
     * before its time, in case the clock was set back since.
     */
    private fun List<WeatherPart>.at(time: Long): WeatherPart? =
        (lastOrNull { it.from <= time } ?: firstOrNull())?.takeUnless { it.until != null && time >= it.until }

    /** Has the widgets updated again when the weather or the clocks of one of them change next. */
    private fun scheduleNextChange(context: Context, appWidgetManager: AppWidgetManager, now: Long) {
        val data = dataOf(context)
        val zones = TimeZones.of(context.assets)
        val next = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
            .map { ShownCity(data, it) }
            .flatMap { shown ->
                shown.weather.flatMap { listOfNotNull(it.from, it.until) } +
                    listOfNotNull(zones.nextClockChange(shown.timeZone, Instant.ofEpochMilli(now))?.toEpochMilli())
            }
            .filter { it > now }
            .minOrNull()
        scheduleUpdate(context, appWidgetManager, next?.let(Instant::ofEpochMilli))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val editor = WidgetPreferences.of(context).edit()
        for (appWidgetId in appWidgetIds) {
            for (key in WidgetPreferences.cityKeys) editor.remove("${key}_$appWidgetId")
        }
        editor.apply()
        scheduleNextChange(context, AppWidgetManager.getInstance(context), System.currentTimeMillis())
    }

    /** The last widget was removed. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        scheduleUpdate(context, AppWidgetManager.getInstance(context), time = null)
        WidgetWeatherService.stop(context)
    }

    /**
     * After a backup is restored, e.g. on a new phone, the launcher gives the
     * widgets new IDs. Their own cities are stored by widget ID, so they are
     * moved from [oldWidgetIds] to the [newWidgetIds] at the same position.
     * The two may overlap, so all values are read before any is written.
     * AppWidgetProvider calls onUpdate for the new IDs right afterwards.
     */
    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        super.onRestored(context, oldWidgetIds, newWidgetIds)
        val count = minOf(oldWidgetIds.size, newWidgetIds.size)
        val oldIds = oldWidgetIds.take(count)
        val newIds = newWidgetIds.take(count)
        rekeyWidgetData(
            WidgetPreferences.of(context),
            oldIds,
            newIds
        )
        rekeyWidgetCities(
            context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE),
            oldIds,
            newIds
        )
    }

    /** Moves the `<key>_<id>` values of [WidgetPreferences.cityKeys] to the new IDs. */
    private fun rekeyWidgetData(
        data: SharedPreferences,
        oldIds: List<Int>,
        newIds: List<Int>
    ) {
        val all = data.all
        val moved = mutableMapOf<String, String>()
        oldIds.zip(newIds).forEach { (oldId, newId) ->
            for (key in WidgetPreferences.cityKeys) {
                val value = all["${key}_$oldId"] as? String ?: continue
                moved["${key}_$newId"] = value
            }
        }
        val editor = data.edit()
        // Within one edit the last change of a key wins, so the moved values
        // replace the removals of IDs that are both old and new.
        for (id in oldIds + newIds) {
            for (key in WidgetPreferences.cityKeys) editor.remove("${key}_$id")
        }
        for ((key, value) in moved) editor.putString(key, value)
        editor.apply()
    }

    /**
     * Moves the entries of the app's widget cities, a JSON object by widget
     * ID that `CityRepository` keeps in the app's shared preferences.
     */
    private fun rekeyWidgetCities(
        prefs: SharedPreferences,
        oldIds: List<Int>,
        newIds: List<Int>
    ) {
        val stored = prefs.text(WIDGET_CITIES) ?: return
        val cities = try {
            JSONObject(stored)
        } catch (e: JSONException) {
            return
        }
        val changed = (oldIds + newIds).map { it.toString() }.toSet()
        val result = JSONObject()
        for (key in cities.keys()) {
            if (key !in changed) result.put(key, cities.get(key))
        }
        oldIds.zip(newIds).forEach { (oldId, newId) ->
            cities.opt(oldId.toString())?.let { result.put(newId.toString(), it) }
        }
        prefs.edit().putString(WIDGET_CITIES, result.toString()).apply()
    }

    /**
     * Renders [text] in Pacifico, which RemoteViews cannot use directly on all
     * Android versions. The bitmap is cropped to the height of a reference text
     * with tall accents and deep descenders, so every name is drawn at the same
     * scale and fills its row without empty space above or below.
     */
    private fun createPacificoText(context: Context, text: String, color: Int): Bitmap {
        val typeface = ResourcesCompat.getFont(context, R.font.pacifico)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = 96f
            this.typeface = typeface
        }
        val value = text.ifBlank { "Berlin" }
        // Keep very long names small enough for the widget update.
        val naturalWidth = paint.measureText(value)
        if (naturalWidth > MAX_BITMAP_WIDTH) {
            paint.textSize *= MAX_BITMAP_WIDTH / naturalWidth
        }
        val reference = Rect().also { paint.getTextBounds(REFERENCE_TEXT, 0, REFERENCE_TEXT.length, it) }
        val bounds = Rect().also { paint.getTextBounds(value, 0, value.length, it) }
        // Glyphs beyond the reference (stacked accents, other scripts) extend
        // the bitmap instead of being cut off.
        val top = minOf(reference.top, bounds.top)
        val bottom = maxOf(reference.bottom, bounds.bottom)
        val padding = 6
        val width = (bounds.width() + 2 * padding).coerceAtLeast(1)
        val height = bottom - top + 2 * padding
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawText(
            value,
            (padding - bounds.left).toFloat(),
            (padding - top).toFloat(),
            paint
        )
        return bitmap
    }

    private companion object {
        const val REFERENCE_TEXT = "ÅHlgjy"
        const val WIDGET_CITIES = FlutterPreferences.PREFIX + CityRepository.WIDGET_CITIES
        // Keep in sync with WidgetWeather in the app.
        const val LAST_PART_MILLIS = 3 * 60 * 60 * 1000L
        const val MAX_BITMAP_WIDTH = 1200f
        const val WEATHER_SIZE = 16f
        const val DATE_SIZE = 12f
        // At both sides together, see world_clock_widget.xml.
        const val PADDING_DP = 36
        // The height of the name in the compact widget.
        const val COMPACT_NAME_DP = 46f
        // Enough for a short name; longer ones are drawn smaller.
        const val MIN_NAME_DP = 48
        const val HEIGHT_FOR_TWO_LINES_DP = 64
        // Beside the weather, which is worth a small name.
        const val SMALL_NAME_DP = 36
        // For "☀️ 20°".
        const val WEATHER_DP = 52
    }
}
