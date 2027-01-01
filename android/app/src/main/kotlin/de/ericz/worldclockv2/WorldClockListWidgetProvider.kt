package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.widget.RemoteViews
import es.antonborri.home_widget.HomeWidgetPlugin
import es.antonborri.home_widget.HomeWidgetProvider
import kotlin.math.min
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
        val rows = rows(widgetData.stringOrNull("favorites")) ?: storedFavorites(context)
        val fontScale = context.resources.configuration.fontScale
        // Once per city: widgets and orientations share them, which keeps the
        // update small.
        val color = widgetData.colorOr("secondaryColor", DEFAULT_SECONDARY_COLOR)
        val names = rows.take(MAX_ROWS).associateWith { nameImage(context, it.name, color) }
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            fun views(heightKey: String) = list(
                context,
                widgetData,
                names.entries.take(rowsFitting(options.getInt(heightKey), fontScale)),
                now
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
        syncSchedule(context, appWidgetManager, rows, now)
    }

    private fun syncSchedule(
        context: Context,
        appWidgetManager: AppWidgetManager,
        rows: List<Row>,
        now: Long
    ) {
        val activeIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
        if (activeIds.isEmpty()) {
            cancelScheduledUpdate(context)
            return
        }
        val next = rows.mapNotNull { it.offsets.nextChange(now) }.minOrNull()
        if (next != null) {
            scheduleUpdate(context, appWidgetManager, next)
        } else {
            cancelScheduledUpdate(context)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val activeIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
        if (activeIds.isEmpty()) {
            cancelScheduledUpdate(context)
            return
        }
        val data = HomeWidgetPlugin.getData(context)
        val now = System.currentTimeMillis()
        val rows = rows(data.stringOrNull("favorites")) ?: storedFavorites(context)
        syncSchedule(context, appWidgetManager, rows, now)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelScheduledUpdate(context)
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
        .filter { !it.isNull("name") && !it.isNull("timeZone") }
        .map {
            Row(
                if (it.isNull("id")) "" else it.optString("id"),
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
            .stringOrNull("flutter.favoriteCities")
    )
        .filter { !it.isNull("name") && !it.isNull("timeZone") }
        .map {
            val name = it.getString("name")
            val country = if (it.isNull("country")) "" else it.optString("country")
            val timeZone = it.getString("timeZone")
            val isCustom = it.optBoolean("isCustom", false)
            val label = if (it.isNull("label")) "" else it.optString("label")
            Row(
                "$name|$country|$timeZone|$isCustom",
                label.ifBlank { name },
                timeZone,
                ZoneOffsets(null)
            )
        }
        .ifEmpty { listOf(Row("", "Berlin", "Europe/Berlin", ZoneOffsets(null))) }

    private fun objects(stored: String?): List<JSONObject> = try {
        val list = JSONArray(stored ?: "[]")
        (0 until list.length()).mapNotNull(list::optJSONObject)
    } catch (_: JSONException) {
        emptyList()
    }

    // The rows share the height, so without a known one all of them are shown.
    private fun rowsFitting(height: Int, fontScale: Float): Int {
        if (height == 0) return MAX_ROWS
        val available = (height - VERTICAL_PADDING_DP).coerceAtLeast(0)
        val scale = min(fontScale, MAX_FONT_SCALE).coerceAtLeast(0.5f)
        return (available / (ROW_HEIGHT_DP * scale)).toInt().coerceIn(2, MAX_ROWS)
    }

    private fun list(
        context: Context,
        data: SharedPreferences,
        names: List<Map.Entry<Row, Bitmap>>,
        now: Long
    ): RemoteViews =
        RemoteViews(context.packageName, R.layout.world_clock_list_widget).apply {
            setInt(
                R.id.widget_background_view,
                "setColorFilter",
                data.colorOr("bgColor", DEFAULT_BG_COLOR)
            )
            setInt(
                R.id.widget_background_view,
                "setImageAlpha",
                (data.widgetOpacity() * 255).roundToInt()
            )
            removeAllViews(R.id.widget_rows)
            for ((row, name) in names) {
                addView(R.id.widget_rows, view(context, data, row, name, now))
            }
        }

    /**
     * The name of a city in Pacifico, in its size on the screen. The row
     * shrinks one it has no room for, so a very long one is cut off before it
     * would get too small to read.
     */
    private fun nameImage(context: Context, name: String, color: Int): Bitmap {
        val metrics = context.resources.displayMetrics
        val scale = min(context.resources.configuration.fontScale, MAX_FONT_SCALE)
        val paint = pacificoPaint(context, color, NAME_SIZE_DP * scale * metrics.density)
        val maxWidth = MAX_NAME_WIDTH_DP * scale * metrics.density
        val text = TextUtils.ellipsize(name, paint, maxWidth, TextUtils.TruncateAt.END)
        return drawPacifico(text.toString(), paint, padding = 1)
            .apply { density = metrics.densityDpi }
    }

    private fun view(
        context: Context,
        data: SharedPreferences,
        row: Row,
        name: Bitmap,
        now: Long
    ): RemoteViews {
        val timeZone = row.offsets.clockZone(row.timeZone, now)
        val use24Hour = data.use24Hour()
        val timeFormat = if (use24Hour) "HH:mm" else "hh:mm a"
        val primaryColor = data.colorOr("primaryColor", DEFAULT_PRIMARY_COLOR)
        return RemoteViews(context.packageName, R.layout.world_clock_list_widget_row).apply {
            setImageViewBitmap(R.id.widget_row_city, name)
            setContentDescription(R.id.widget_row_city, row.name)
            setTextColor(R.id.widget_row_day, primaryColor)
            setTextColor(R.id.widget_row_time, primaryColor)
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
        const val NAME_SIZE_DP = 17f
        const val MAX_NAME_WIDTH_DP = 200f
        // 6dp top + 6dp bottom padding in world_clock_list_widget.xml.
        const val VERTICAL_PADDING_DP = 12
    }
}
