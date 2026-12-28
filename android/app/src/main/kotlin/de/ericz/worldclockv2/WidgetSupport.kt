package de.ericz.worldclockv2

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.TypedValue
import android.widget.RemoteViews
import es.antonborri.home_widget.HomeWidgetLaunchIntent
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.min
import org.json.JSONException
import org.json.JSONObject

// What the widgets have in common. HomeWidgetService stores the values.

internal fun SharedPreferences.widgetOpacity(): Float {
    val default = 0.8f
    return when (val value = all["widgetOpacity"]) {
        is Float -> value
        is Double -> value.toFloat()
        is Long -> value.toFloat()
        is Int -> value.toFloat()
        is String -> value.toFloatOrNull() ?: default
        else -> default
    }.coerceIn(0.1f, 1f)
}

internal fun SharedPreferences.use24Hour(): Boolean =
    when (val value = all["use24hr"]) {
        is Boolean -> value
        is String -> value.toBooleanStrictOrNull() ?: true
        else -> true
    }

/**
 * The UTC offsets of a time zone by the app's own time zone data, which is
 * newer than that of many phones: `{"until": time, "changes": [[time,
 * minutes], ...]}`.
 */
internal class ZoneOffsets(stored: JSONObject?) {
    private val until = stored?.optLong("until") ?: 0
    private val changes = stored?.optJSONArray("changes")?.let { list ->
        List(list.length()) { list.getJSONArray(it).run { getLong(0) to getInt(1) } }
    } ?: emptyList()

    /**
     * What a TextClock takes for [timeZone]: its ID, or the offset at [now] if
     * the phone does not know the zone or has old rules for it.
     */
    fun clockZone(timeZone: String, now: Long): String {
        val minutes = changes.lastOrNull { it.first <= now }?.second
        if (minutes == null || now >= until ||
            TimeZone.getTimeZone(timeZone).getOffset(now) == minutes * 60_000
        ) {
            return timeZone
        }
        val sign = if (minutes < 0) "-" else "+"
        return String.format(
            Locale.ROOT, "GMT%s%02d:%02d", sign, abs(minutes) / 60, abs(minutes) % 60
        )
    }

    fun nextChange(now: Long): Long? = changes.firstOrNull { it.first > now }?.first

    companion object {
        fun parse(stored: String?): ZoneOffsets = try {
            ZoneOffsets(stored?.let(::JSONObject))
        } catch (e: JSONException) {
            ZoneOffsets(null)
        }
    }
}

/**
 * Updates the widgets of this provider again at [time]. The alarm does not
 * wake the phone; it waits until it is used. It is lost with a restart, but
 * then Android updates the widgets itself. With battery saver on, only the
 * regular updates of `updatePeriodMillis` come.
 */
internal fun AppWidgetProvider.scheduleUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    time: Long
) {
    val widgetIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
    val update = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, javaClass)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    // The shortest window Android allows without an exact alarm.
    alarms.setWindow(AlarmManager.RTC, time, 10 * 60 * 1000L, update)
}

/**
 * Opens the city of [uri] in the app. The flags close what the app has on top
 * of itself, such as a web page or the file dialog: a second instance of the
 * app above it would overwrite the favorites of the first.
 */
internal fun openCity(context: Context, uri: Uri): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    Intent(context, MainActivity::class.java)
        .setAction(HomeWidgetLaunchIntent.HOME_WIDGET_LAUNCH_ACTION)
        .setData(uri)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        ),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)

/**
 * Sets a text size that grows with the font size of the phone, but only as
 * far as the widget has room for.
 */
internal fun RemoteViews.setCappedTextSize(context: Context, viewId: Int, sp: Float) {
    val scale = min(context.resources.configuration.fontScale, 1.3f)
    setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, sp * scale)
}
