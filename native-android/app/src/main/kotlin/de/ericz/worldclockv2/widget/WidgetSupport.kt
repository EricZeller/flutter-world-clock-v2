package de.ericz.worldclockv2.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.formatOffset
import de.ericz.worldclockv2.time.nextOffsetChange
import de.ericz.worldclockv2.time.utcOffset
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

// What the widgets have in common.

/** The shortest one Android allows without an exact alarm. */
private const val ALARM_WINDOW_MILLIS = 10 * 60 * 1000L

/** How far the font size of the phone counts in a widget. */
private const val MAX_FONT_SCALE = 1.3f

/**
 * What a TextClock takes for [timeZone]: its ID, with which it changes by
 * itself at the right second, or the offset at [now] if the phone does not know
 * the zone or has old rules for it. Those can be right now and wrong in a few
 * hours, so the next day counts as well; until it is over the widget is updated
 * several times.
 */
fun TimeZones.clockZone(
    timeZone: String,
    now: Instant,
    phoneOffset: (timeZone: String, at: Instant) -> Duration = ::offsetOfPhone,
): String {
    val isKnown = (0L..24).all { hour ->
        val at = now + Duration.ofHours(hour)
        phoneOffset(timeZone, at) == utcOffset(timeZone, at)
    }
    return if (isKnown) timeZone else "GMT${formatOffset(utcOffset(timeZone, now))}"
}

private fun offsetOfPhone(timeZone: String, at: Instant): Duration =
    Duration.ofMillis(TimeZone.getTimeZone(timeZone).getOffset(at.toEpochMilli()).toLong())

/** When the clocks of [timeZone] change next, or `null` if they do not within a year. */
fun TimeZones.nextClockChange(timeZone: String, now: Instant): Instant? =
    nextOffsetChange(timeZone, now, within = Duration.ofDays(366))?.at

/**
 * Updates all widgets of this provider again at [time]. The alarm does not wake
 * the phone; it waits until it is used. It is lost with a restart, but then
 * Android updates the widgets itself. With battery saver on, only the regular
 * updates of `updatePeriodMillis` come.
 */
fun AppWidgetProvider.scheduleUpdate(context: Context, appWidgetManager: AppWidgetManager, time: Instant) {
    val widgetIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
    val update = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, javaClass)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarms.setWindow(AlarmManager.RTC, time.toEpochMilli(), ALARM_WINDOW_MILLIS, update)
}

/**
 * Sets a text size that grows with the font size of the phone, but only as far
 * as the widget has room for.
 */
fun RemoteViews.setCappedTextSize(context: Context, viewId: Int, size: Float) {
    val scale = context.resources.configuration.fontScale.coerceAtMost(MAX_FONT_SCALE)
    setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, size * scale)
}
