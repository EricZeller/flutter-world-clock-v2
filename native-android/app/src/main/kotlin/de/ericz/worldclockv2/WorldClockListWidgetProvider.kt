package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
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
import de.ericz.worldclockv2.widget.WidgetTexts
import de.ericz.worldclockv2.widget.clockZone
import de.ericz.worldclockv2.widget.drawPacifico
import de.ericz.worldclockv2.widget.nextClockChange
import de.ericz.worldclockv2.widget.pacificoPaint
import de.ericz.worldclockv2.widget.scheduleUpdate
import de.ericz.worldclockv2.widget.widgetFontScale
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Shows the time in the first favorites, as many as fit into its height. */
class WorldClockListWidgetProvider : AppWidgetProvider() {
    /** A city of the list, and what a tap on it opens. */
    private class Row(val name: String, val timeZone: String, val uri: Uri)

    /**
     * How the texts of all rows are drawn: by what factor larger than usual, whether with the weekday, and how
     * wide a name is at most, in dp, before its row shrinks it.
     */
    private class Look(
        val timeFormat: String,
        val timeSize: Float,
        val scale: Float,
        val hasDay: Boolean,
        val maxNameWidth: Float
    )

    /**
     * The names of the cities in Pacifico. Widgets and orientations share those that look the same, which keeps
     * the update small.
     */
    private class NamePictures(private val context: Context, private val color: Int) {
        private val drawn = mutableMapOf<Pair<String, Float>, Bitmap>()

        /** [name] in its size on the screen, cut off if it is too long to be shrunk. */
        fun picture(name: String, look: Look): Bitmap {
            val metrics = context.resources.displayMetrics
            val size = NAME_SIZE * look.scale * metrics.density
            val paint = pacificoPaint(context, color, size)
            val maxWidth = look.maxNameWidth * metrics.density
            val text = TextUtils.ellipsize(name, paint, maxWidth, TextUtils.TruncateAt.END).toString()
            return drawn.getOrPut(text to size) {
                drawPacifico(text, paint, padding = 1).apply { density = metrics.densityDpi }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val now = Instant.now()
        val zones = TimeZones.of(context.assets)
        val data = WidgetPreferences.of(context)
        val rows = rows(context)
        val names = NamePictures(context, data.secondaryColor)
        val fontScale = context.resources.configuration.fontScale
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            fun views(widthKey: String, heightKey: String): RemoteViews {
                val shown = rows.take(rowsFitting(options.getInt(heightKey), fontScale))
                val look = lookFitting(context, data, options.getInt(widthKey))
                return list(context, data, shown.map { it to zones.clockZone(it.timeZone, now) }, look, names)
            }
            // The launcher shows the one for its own orientation.
            appWidgetManager.updateAppWidget(
                appWidgetId,
                RemoteViews(
                    /* landscape = */ views(
                        AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,
                        AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                    ),
                    /* portrait = */ views(
                        AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                        AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
                    )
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

    /**
     * The names need room in a [width] in dp that is not known from every
     * launcher: letters larger than usual shrink for them, and the weekday is
     * left out. A name that is still too long is shrunk by its row, and cut off
     * before it would get too small to read.
     */
    private fun lookFitting(context: Context, data: SharedPreferences, width: Int): Look {
        val use24Hour = data.use24Hour()
        val timeFormat = if (use24Hour) "HH:mm" else "hh:mm a"
        // The longer 12-hour format leaves the names too little room.
        val timeSize = if (use24Hour) 20f else 16f
        val fontScale = context.widgetFontScale
        if (width == 0) return Look(timeFormat, timeSize, fontScale, hasDay = true, MAX_NAME_DP * fontScale)
        val texts = WidgetTexts(context)
        val timeWidth = texts.width(timeFormat, timeSize, isBold = true)
        val needed = MIN_NAME_DP + timeWidth
        val room = width - SIDES_DP - GAP_DP
        val scale = minOf(fontScale, (room / needed).coerceAtLeast(MIN_SCALE))
        val dayWidth = GAP_DP + texts.width(DAY_FORMAT, DAY_SIZE) * scale
        val hasDay = room - needed * scale >= dayWidth
        val nameRoom = (room - timeWidth * scale - if (hasDay) dayWidth else 0f).coerceAtLeast(0f)
        val shrinking = (NAME_SIZE * scale / LEAST_NAME_SIZE).coerceAtLeast(1f)
        return Look(timeFormat, timeSize, scale, hasDay, minOf(MAX_NAME_DP * scale, nameRoom * shrinking))
    }

    /** The list with [rows], each with the zone for its clocks. */
    private fun list(
        context: Context,
        data: SharedPreferences,
        rows: List<Pair<Row, String>>,
        look: Look,
        names: NamePictures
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
                addView(R.id.widget_rows, view(context, data, row, clockZone, look, names.picture(row.name, look)))
            }
        }

    private fun view(
        context: Context,
        data: SharedPreferences,
        row: Row,
        clockZone: String,
        look: Look,
        name: Bitmap
    ): RemoteViews {
        val primaryColor = data.primaryColor
        return RemoteViews(context.packageName, R.layout.world_clock_list_widget_row).apply {
            setImageViewBitmap(R.id.widget_row_city, name)
            setContentDescription(R.id.widget_row_city, row.name)
            setTextColor(R.id.widget_row_day, primaryColor)
            setTextColor(R.id.widget_row_time, primaryColor)
            setTextSize(R.id.widget_row_day, DAY_SIZE * look.scale)
            setTextSize(R.id.widget_row_time, look.timeSize * look.scale)
            setViewVisibility(R.id.widget_row_day, if (look.hasDay) View.VISIBLE else View.GONE)
            setString(R.id.widget_row_day, "setTimeZone", clockZone)
            setString(R.id.widget_row_time, "setTimeZone", clockZone)
            // Both, so the app's setting counts instead of the device's.
            setCharSequence(R.id.widget_row_time, "setFormat12Hour", look.timeFormat)
            setCharSequence(R.id.widget_row_time, "setFormat24Hour", look.timeFormat)
            setOnClickPendingIntent(R.id.widget_row, WidgetIntents.launch(context, row.uri))
        }
    }

    private fun RemoteViews.setTextSize(viewId: Int, size: Float) =
        setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, size)

    private companion object {
        const val MAX_ROWS = HomeWidgetService.MAX_LISTED
        const val ROW_HEIGHT_DP = 34
        // Above and below the rows, see world_clock_list_widget.xml.
        const val PADDING_DP = 12
        // In a row, see world_clock_list_widget_row.xml: at both sides
        // together, and between the texts.
        const val SIDES_DP = 36
        const val GAP_DP = 8
        const val DAY_FORMAT = "EEE"
        const val DAY_SIZE = 12f
        const val NAME_SIZE = 17f
        // Smaller names could not be read.
        const val LEAST_NAME_SIZE = 10f
        // Enough for "Berlin" at the usual size.
        const val MIN_NAME_DP = 48
        const val MAX_NAME_DP = 200
        // Smaller letters could not be read.
        const val MIN_SCALE = 0.75f
    }
}
