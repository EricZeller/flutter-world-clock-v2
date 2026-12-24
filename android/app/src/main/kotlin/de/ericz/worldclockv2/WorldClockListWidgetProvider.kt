package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import es.antonborri.home_widget.HomeWidgetLaunchIntent
import es.antonborri.home_widget.HomeWidgetPlugin
import es.antonborri.home_widget.HomeWidgetProvider
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Shows the time in the first favorites, as many as fit into its height. */
class WorldClockListWidgetProvider : HomeWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        widgetData: SharedPreferences
    ) {
        val favorites = JSONArray(widgetData.getString("favorites", null) ?: DEFAULT_FAVORITES)
        for (appWidgetId in appWidgetIds) {
            val rows = minOf(
                favorites.length(),
                rowsFitting(context, appWidgetManager.getAppWidgetOptions(appWidgetId))
            )
            val views = RemoteViews(context.packageName, R.layout.world_clock_list_widget)
            views.setInt(
                R.id.widget_background_view,
                "setColorFilter",
                Color.parseColor(widgetData.getString("bgColor", "#042c4d"))
            )
            views.setInt(
                R.id.widget_background_view,
                "setImageAlpha",
                (widgetData.widgetOpacity() * 255).roundToInt()
            )
            views.removeAllViews(R.id.widget_rows)
            for (index in 0 until rows) {
                views.addView(
                    R.id.widget_rows,
                    row(context, widgetData, favorites.getJSONObject(index), index)
                )
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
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

    private fun rowsFitting(context: Context, options: Bundle): Int {
        // The launcher tells the height in both orientations.
        val isPortrait =
            context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        val height = options.getInt(
            if (isPortrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
            else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
        )
        // The rows share the height, so without one all of them are shown.
        return if (height == 0) MAX_ROWS else (height / ROW_HEIGHT_DP).coerceIn(2, MAX_ROWS)
    }

    private fun row(
        context: Context,
        data: SharedPreferences,
        city: JSONObject,
        index: Int
    ): RemoteViews {
        val timeZone = city.getString("timeZone")
        val timeFormat = if (data.use24Hour()) "HH:mm" else "hh:mm a"
        val primaryColor = Color.parseColor(data.getString("primaryColor", "#FFFFFF"))
        val secondaryColor = Color.parseColor(data.getString("secondaryColor", "#0aaea6"))
        return RemoteViews(context.packageName, R.layout.world_clock_list_widget_row).apply {
            setTextViewText(R.id.widget_row_city, city.getString("name"))
            setTextColor(R.id.widget_row_city, secondaryColor)
            setTextColor(R.id.widget_row_day, primaryColor)
            setTextColor(R.id.widget_row_time, primaryColor)
            setString(R.id.widget_row_day, "setTimeZone", timeZone)
            setString(R.id.widget_row_time, "setTimeZone", timeZone)
            // Both, so the app's setting counts instead of the device's.
            setCharSequence(R.id.widget_row_time, "setFormat12Hour", timeFormat)
            setCharSequence(R.id.widget_row_time, "setFormat24Hour", timeFormat)
            setOnClickPendingIntent(
                R.id.widget_row,
                HomeWidgetLaunchIntent.getActivity(
                    context,
                    MainActivity::class.java,
                    Uri.parse("worldclock://favorite/$index")
                )
            )
        }
    }

    private companion object {
        // Keep in sync with HomeWidgetService.maxListed.
        const val MAX_ROWS = 5
        const val ROW_HEIGHT_DP = 34
        // Until the app was opened for the first time.
        const val DEFAULT_FAVORITES = """[{"name": "Berlin", "timeZone": "Europe/Berlin"}]"""
    }
}
