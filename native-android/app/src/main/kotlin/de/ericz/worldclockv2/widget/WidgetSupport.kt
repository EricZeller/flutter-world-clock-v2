package de.ericz.worldclockv2.widget

import android.app.AlarmManager
import android.app.LocaleManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.LocaleList
import android.util.TypedValue
import android.widget.RemoteViews
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.formatOffset
import de.ericz.worldclockv2.time.nextOffsetChange
import de.ericz.worldclockv2.time.offsetChanges
import de.ericz.worldclockv2.time.utcOffset
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.TimeZone

// What the widgets have in common.

/** The shortest one Android allows without an exact alarm. */
private const val ALARM_WINDOW_MILLIS = 10 * 60 * 1000L

/** How far the font size of the phone counts in a widget. */
const val MAX_FONT_SCALE = 1.3f

/**
 * What a TextClock takes for [timeZone]: its ID, with which it changes by
 * itself at the right second, or the offset at [now] if the phone does not know
 * the zone or has old rules for it. Those can be right now and wrong soon, so
 * the next two weeks count as well; until they are over the widget is updated
 * many times. A difference that begins later is left to these updates.
 */
fun TimeZones.clockZone(
    timeZone: String,
    now: Instant,
    /** `null` if the phone does not know the zone. */
    phoneOffset: (timeZone: String, at: Instant) -> Duration? = ::offsetOfPhone,
): String {
    val times = (0L..24).map { now + Duration.ofHours(it) } +
        (2L..14).map { now + Duration.ofDays(it) } +
        offsetChanges(timeZone, now, within = Duration.ofDays(14)).flatMap { sequenceOf(it.at.minusMillis(1), it.at) }
    val isKnown = times.all { phoneOffset(timeZone, it) == utcOffset(timeZone, it) }
    return if (isKnown) timeZone else "GMT${formatOffset(utcOffset(timeZone, now))}"
}

private fun offsetOfPhone(timeZone: String, at: Instant): Duration? {
    val zone = TimeZone.getTimeZone(timeZone)
    // What Java answers for a zone it does not know.
    if (zone.id == "GMT" && timeZone != "GMT") return null
    return Duration.ofMillis(zone.getOffset(at.toEpochMilli()).toLong())
}

/** When the clocks of [timeZone] change next, or `null` if they do not within a year. */
fun TimeZones.nextClockChange(timeZone: String, now: Instant): Instant? =
    nextOffsetChange(timeZone, now, within = Duration.ofDays(366))?.at

/**
 * Updates all widgets of this provider again at [time], and only then. Without
 * a time, or once no widget is left, they are not updated any more.
 *
 * The alarm does not wake the phone; it waits until it is used. It is lost with
 * a restart, but then Android updates the widgets itself. With battery saver
 * on, only the regular updates of `updatePeriodMillis` come.
 */
fun AppWidgetProvider.scheduleUpdate(context: Context, appWidgetManager: AppWidgetManager, time: Instant?) {
    val widgetIds = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
    val update = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, javaClass)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds)
            .putExtra(WidgetIntents.DRAW_ONLY, true),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    if (time == null || widgetIds.isEmpty()) {
        alarms.cancel(update)
        update.cancel()
    } else {
        alarms.setWindow(AlarmManager.RTC, time.toEpochMilli(), ALARM_WINDOW_MILLIS, update)
    }
}

/**
 * The first language of the phone, in which the clocks of a launcher name the days and months. The default of
 * the app is the first one it has texts for, or since Android 13 the one chosen for it alone.
 */
val Context.launcherLocale: Locale
    get() {
        val locales =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) LocaleList.getDefault()
            else getSystemService(LocaleManager::class.java).systemLocales
        return locales[0] ?: Locale.getDefault()
    }

/** The font size of the phone, but only as far as the widgets have room for it. */
val Context.widgetFontScale: Float get() = resources.configuration.fontScale.coerceAtMost(MAX_FONT_SCALE)

/** Sets a text size that grows with the [widgetFontScale]. */
fun RemoteViews.setCappedTextSize(context: Context, viewId: Int, size: Float) =
    setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, size * context.widgetFontScale)
