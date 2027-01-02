package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.readCities
import de.ericz.worldclockv2.data.readCity
import de.ericz.worldclockv2.data.readStoredJson
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.widget.HomeWidgetService
import de.ericz.worldclockv2.widget.MAX_FONT_SCALE
import de.ericz.worldclockv2.widget.WidgetIntents
import de.ericz.worldclockv2.widget.WidgetPreferences
import de.ericz.worldclockv2.widget.WidgetPreferences.backgroundColor
import de.ericz.worldclockv2.widget.WidgetPreferences.primaryColor
import de.ericz.worldclockv2.widget.WidgetPreferences.secondaryColor
import de.ericz.worldclockv2.widget.WidgetPreferences.text
import de.ericz.worldclockv2.widget.WidgetPreferences.use24Hour
import de.ericz.worldclockv2.widget.WidgetPreferences.widgetOpacity
import de.ericz.worldclockv2.widget.clockZone
import de.ericz.worldclockv2.widget.nextClockChange
import de.ericz.worldclockv2.widget.scheduleUpdate
import de.ericz.worldclockv2.widget.setCappedTextSize
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Shows the time in the first favorites, as many as fit into its height. */
class WorldClockListWidgetProvider : AppWidgetProvider() {
    /** A city of the list, and what a tap on it opens. */
    private class Row(val name: String, val timeZone: String, val uri: Uri)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val now = Instant.now()
        val zones = TimeZones.of(context.assets)
        val data = WidgetPreferences.of(context)
        val rows = rows(context)
        val fontScale = context.resources.configuration.fontScale
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            fun views(heightKey: String): RemoteViews {
                val shown = rows.take(rowsFitting(options.getInt(heightKey), fontScale))
                return list(context, data, shown.map { it to zones.clockZone(it.timeZone, now) })
            }
            // The launcher shows the one for its own orientation.
            appWidgetManager.updateAppWidget(
                appWidgetId,
                RemoteViews(
                    /* landscape = */ views(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
                    /* portrait = */ views(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                )
            )
        }
        scheduleNextChange(context, appWidgetManager, rows, now)
    }

    /** Has the widgets updated again when the clocks of one of the [rows] change next. */
    private fun scheduleNextChange(
        context: Context,
        appWidgetManager: AppWidgetManager,
        rows: List<Row>,
        now: Instant
    ) {
        val zones = TimeZones.of(context.assets)
        val next = rows.mapNotNull { zones.nextClockChange(it.timeZone, now) }.minOrNull()
        scheduleUpdate(context, appWidgetManager, next)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        scheduleNextChange(context, AppWidgetManager.getInstance(context), rows(context), Instant.now())
    }

    /** The last widget was removed. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        scheduleUpdate(context, AppWidgetManager.getInstance(context), time = null)
    }

    /** A widget that was resized may have room for more or fewer cities. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun rows(context: Context): List<Row> =
        rows(WidgetPreferences.of(context).text(WidgetPreferences.FAVORITES)).ifEmpty { storedFavorites(context) }

    /**
     * The favorites as HomeWidgetService stores them. Earlier versions gave
     * them no ID, so their place in the list has to do until the app is opened.
     * What cannot be read is left out.
     */
    private fun rows(stored: String?): List<Row> =
        (readStoredJson(stored) as? JsonArray).orEmpty().mapIndexedNotNull { index, json ->
            val city = json as? JsonObject
            val name = city?.get("name").string
            val timeZone = city?.get("timeZone").string
            if (name == null || timeZone == null) return@mapIndexedNotNull null
            val id = city?.get("id").string
            Row(name, timeZone, if (id == null) WidgetIntents.favoriteUri(index) else WidgetIntents.cityUri(id))
        }

    /**
     * The favorites the app itself stored, which it has not handed to the
     * widgets yet: after an update from a version without this widget. As in
     * the app, the single city of older versions stands for missing favorites.
     */
    private fun storedFavorites(context: Context): List<Row> {
        val stored = FlutterPreferences(context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE))
        return readCities(stored.getString(CityRepository.FAVORITES))
            .ifEmpty {
                listOf(readStoredJson(stored.getString(CityRepository.SELECTED_CITY))?.let(::readCity) ?: City.Berlin)
            }
            .map { Row(it.label ?: it.name, it.timeZone, WidgetIntents.cityUri(it.id)) }
    }

    // The rows share the height, so without a known one all of them are shown.
    private fun rowsFitting(height: Int, fontScale: Float): Int {
        if (height == 0) return MAX_ROWS
        val rowHeight = ROW_HEIGHT_DP * fontScale.coerceIn(0.5f, MAX_FONT_SCALE)
        return ((height - PADDING_DP) / rowHeight).toInt().coerceIn(2, MAX_ROWS)
    }

    /** The list with [rows], each with the zone for its clocks. */
    private fun list(
        context: Context,
        data: SharedPreferences,
        rows: List<Pair<Row, String>>
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.world_clock_list_widget).apply {
            setInt(R.id.widget_background_view, "setColorFilter", data.backgroundColor)
            setInt(
                R.id.widget_background_view,
                "setImageAlpha",
                (data.widgetOpacity() * 255).roundToInt()
            )
            removeAllViews(R.id.widget_rows)
            for ((row, clockZone) in rows) {
                addView(R.id.widget_rows, view(context, data, row, clockZone))
            }
        }

    private fun view(
        context: Context,
        data: SharedPreferences,
        row: Row,
        clockZone: String
    ): RemoteViews {
        val use24Hour = data.use24Hour()
        val timeFormat = if (use24Hour) "HH:mm" else "hh:mm a"
        val primaryColor = data.primaryColor
        return RemoteViews(context.packageName, R.layout.world_clock_list_widget_row).apply {
            setTextViewText(R.id.widget_row_city, row.name)
            setTextColor(R.id.widget_row_city, data.secondaryColor)
            setTextColor(R.id.widget_row_day, primaryColor)
            setTextColor(R.id.widget_row_time, primaryColor)
            setCappedTextSize(context, R.id.widget_row_city, 16f)
            setCappedTextSize(context, R.id.widget_row_day, 12f)
            // The longer 12-hour format leaves the names too little room.
            setCappedTextSize(context, R.id.widget_row_time, if (use24Hour) 20f else 16f)
            setString(R.id.widget_row_day, "setTimeZone", clockZone)
            setString(R.id.widget_row_time, "setTimeZone", clockZone)
            // Both, so the app's setting counts instead of the device's.
            setCharSequence(R.id.widget_row_time, "setFormat12Hour", timeFormat)
            setCharSequence(R.id.widget_row_time, "setFormat24Hour", timeFormat)
            setOnClickPendingIntent(R.id.widget_row, WidgetIntents.launch(context, row.uri))
        }
    }

    private companion object {
        const val MAX_ROWS = HomeWidgetService.MAX_LISTED
        const val ROW_HEIGHT_DP = 34
        // Above and below the rows, see world_clock_list_widget.xml.
        const val PADDING_DP = 12
    }
}
