package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import es.antonborri.home_widget.HomeWidgetPlugin
import es.antonborri.home_widget.HomeWidgetProvider
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Shows the time in the first favorites, as many as fit into its height. */
class WorldClockListWidgetProvider : HomeWidgetProvider() {
    private class Row(
        val id: String,
        val name: String,
        val timeZone: String,
        val offsets: ZoneOffsets
    )

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        widgetData: SharedPreferences
    ) {
        val now = System.currentTimeMillis()
        val rows = rows(widgetData.getString("favorites", null)) ?: storedFavorites(context)
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            fun views(heightKey: String) = list(
                context, widgetData, rows.take(rowsFitting(options.getInt(heightKey))), now
            )
            // The launcher shows the one for its own orientation.
            appWidgetManager.updateAppWidget(
                appWidgetId,
                RemoteViews(
                    views(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
                    views(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                )
            )
        }
        rows.mapNotNull { it.offsets.nextChange(now) }
            .minOrNull()
            ?.let { scheduleUpdate(context, appWidgetManager, it) }
    }

    /** A widget that was resized may have room for more or fewer cities. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        onUpdate(
            context,
            appWidgetManager,
            intArrayOf(appWidgetId),
            HomeWidgetPlugin.getData(context)
        )
    }

    /** The favorites as HomeWidgetService stores them, or `null` without any. */
    private fun rows(stored: String?): List<Row>? = objects(stored)
        .filter { it.has("name") && it.has("timeZone") }
        .map {
            Row(
                it.optString("id"),
                it.getString("name"),
                it.getString("timeZone"),
                ZoneOffsets(it.optJSONObject("offsets"))
            )
        }
        .ifEmpty { null }

    /**
     * The favorites the app itself stored, which it has not handed to the
     * widgets yet: after an update from a version without this widget.
     */
    private fun storedFavorites(context: Context): List<Row> = objects(
        context.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)
            .getString("flutter.favoriteCities", null)
    )
        .filter { it.has("name") && it.has("timeZone") }
        .map {
            Row(
                "",
                it.optString("label").ifBlank { it.getString("name") },
                it.getString("timeZone"),
                ZoneOffsets(null)
            )
        }
        .ifEmpty { listOf(Row("", "Berlin", "Europe/Berlin", ZoneOffsets(null))) }

    private fun objects(stored: String?): List<JSONObject> = try {
        val list = JSONArray(stored ?: "[]")
        (0 until list.length()).mapNotNull(list::optJSONObject)
    } catch (e: JSONException) {
        emptyList()
    }

    // The rows share the height, so without a known one all of them are shown.
    private fun rowsFitting(height: Int): Int =
        if (height == 0) MAX_ROWS else (height / ROW_HEIGHT_DP).coerceIn(2, MAX_ROWS)

    private fun list(
        context: Context,
        data: SharedPreferences,
        rows: List<Row>,
        now: Long
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.world_clock_list_widget).apply {
            setInt(
                R.id.widget_background_view,
                "setColorFilter",
                Color.parseColor(data.getString("bgColor", "#042c4d"))
            )
            setInt(
                R.id.widget_background_view,
                "setImageAlpha",
                (data.widgetOpacity() * 255).roundToInt()
            )
            removeAllViews(R.id.widget_rows)
            for (row in rows) addView(R.id.widget_rows, view(context, data, row, now))
        }

    private fun view(
        context: Context,
        data: SharedPreferences,
        row: Row,
        now: Long
    ): RemoteViews {
        val timeZone = row.offsets.clockZone(row.timeZone, now)
        val use24Hour = data.use24Hour()
        val timeFormat = if (use24Hour) "HH:mm" else "hh:mm a"
        val primaryColor = Color.parseColor(data.getString("primaryColor", "#FFFFFF"))
        val secondaryColor = Color.parseColor(data.getString("secondaryColor", "#0aaea6"))
        return RemoteViews(context.packageName, R.layout.world_clock_list_widget_row).apply {
            setTextViewText(R.id.widget_row_city, row.name)
            setTextColor(R.id.widget_row_city, secondaryColor)
            setTextColor(R.id.widget_row_day, primaryColor)
            setTextColor(R.id.widget_row_time, primaryColor)
            setCappedTextSize(context, R.id.widget_row_city, 16f)
            setCappedTextSize(context, R.id.widget_row_day, 12f)
            // The longer 12-hour format leaves the names too little room.
            setCappedTextSize(context, R.id.widget_row_time, if (use24Hour) 20f else 16f)
            setString(R.id.widget_row_day, "setTimeZone", timeZone)
            setString(R.id.widget_row_time, "setTimeZone", timeZone)
            // Both, so the app's setting counts instead of the device's.
            setCharSequence(R.id.widget_row_time, "setFormat12Hour", timeFormat)
            setCharSequence(R.id.widget_row_time, "setFormat24Hour", timeFormat)
            setOnClickPendingIntent(
                R.id.widget_row,
                openCity(
                    context,
                    Uri.Builder()
                        .scheme("worldclock")
                        .authority("city")
                        .appendQueryParameter("id", row.id)
                        .build()
                )
            )
        }
    }

    private companion object {
        // Keep in sync with HomeWidgetService.maxListed.
        const val MAX_ROWS = 5
        const val ROW_HEIGHT_DP = 34
    }
}
