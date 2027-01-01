package de.ericz.worldclockv2

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.text.TextPaint
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import es.antonborri.home_widget.HomeWidgetLaunchIntent
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.min
import org.json.JSONException
import org.json.JSONObject

// What the widgets have in common. HomeWidgetService stores the values.

internal const val DEFAULT_BG_COLOR = 0xFF042C4D.toInt()
internal const val DEFAULT_PRIMARY_COLOR = Color.WHITE
internal const val DEFAULT_SECONDARY_COLOR = 0xFF0AAEA6.toInt()
internal const val MAX_FONT_SCALE = 1.3f

internal fun SharedPreferences.stringOrNull(key: String): String? = all[key] as? String

internal fun SharedPreferences.stringOr(key: String, default: String): String =
    stringOrNull(key) ?: default

internal fun parseColorOr(value: String?, fallback: Int): Int {
    if (value.isNullOrBlank()) return fallback
    return try {
        Color.parseColor(value)
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

internal fun SharedPreferences.colorOr(key: String, fallback: Int): Int =
    parseColorOr(stringOrNull(key), fallback)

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
    private val until = stored?.optLong("until") ?: 0L
    private val changes: List<Pair<Long, Int>> = parseChanges(stored)

    /**
     * What a TextClock takes for [timeZone]: its ID when the phone's own rules
     * agree with the app's across the upcoming window, or the fixed offset at
     * [now] if the phone does not know the zone or has stale/abolished DST
     * rules about to diverge.
     */
    fun clockZone(timeZone: String, now: Long): String {
        val minutes = changes.lastOrNull { it.first <= now }?.second
        if (minutes == null || now >= until || phoneMatches(timeZone, now)) {
            return timeZone
        }
        val sign = if (minutes < 0) "-" else "+"
        return String.format(
            Locale.ROOT, "GMT%s%02d:%02d", sign, abs(minutes) / 60, abs(minutes) % 60
        )
    }

    private fun phoneMatches(timeZone: String, now: Long): Boolean {
        val phone = TimeZone.getTimeZone(timeZone)
        if (phone.id == "GMT" && !isGmtId(timeZone)) return false

        fun matchesAt(time: Long): Boolean {
            val expected = changes.lastOrNull { it.first <= time }?.second ?: return false
            return phone.getOffset(time) == expected * 60_000
        }

        if (!matchesAt(now)) return false

        // Limit comparison to the next 14 days (capped at [until]) so a future
        // rule change months away does not needlessly give up native TextClock
        // DST handling today, while still catching stale/abolished phone DST
        // well ahead of time across 3-hour periodic updates.
        val windowEnd = min(until, now + LOOKAHEAD_MILLIS)
        for ((at, _) in changes) {
            if (at <= now) continue
            if (at >= windowEnd) break
            if (!matchesAt(at - 1L) || !matchesAt(at)) return false
        }

        var sample = now + DAY_MILLIS
        while (sample < windowEnd) {
            if (!matchesAt(sample)) return false
            sample += DAY_MILLIS
        }
        if (windowEnd - 1L > now && !matchesAt(windowEnd - 1L)) return false
        return true
    }

    fun nextChange(now: Long): Long? = changes.firstOrNull { it.first > now }?.first

    companion object {
        private const val DAY_MILLIS = 24L * 60 * 60 * 1000
        private const val LOOKAHEAD_MILLIS = 14L * DAY_MILLIS

        private fun isGmtId(timeZone: String): Boolean =
            timeZone.equals("GMT", ignoreCase = true) ||
                timeZone.equals("UTC", ignoreCase = true) ||
                timeZone.equals("Etc/GMT", ignoreCase = true) ||
                timeZone.equals("Etc/UTC", ignoreCase = true)

        private fun parseChanges(stored: JSONObject?): List<Pair<Long, Int>> {
            val list = stored?.optJSONArray("changes") ?: return emptyList()
            val result = ArrayList<Pair<Long, Int>>(list.length())
            for (i in 0 until list.length()) {
                val entry = list.optJSONArray(i) ?: return emptyList()
                if (entry.length() < 2) return emptyList()
                try {
                    result.add(entry.getLong(0) to entry.getInt(1))
                } catch (_: JSONException) {
                    return emptyList()
                }
            }
            return result.sortedBy { it.first }
        }

        fun parse(stored: String?): ZoneOffsets = try {
            ZoneOffsets(stored?.let(::JSONObject))
        } catch (_: JSONException) {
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
    if (widgetIds.isEmpty()) {
        cancelScheduledUpdate(context)
        return
    }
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

/** Cancels any pending update alarm for this widget provider. */
internal fun AppWidgetProvider.cancelScheduledUpdate(context: Context) {
    val existing = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, javaClass)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
    ) ?: return
    val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarms.cancel(existing)
    existing.cancel()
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
    val scale = min(context.resources.configuration.fontScale, MAX_FONT_SCALE)
    setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_DIP, sp * scale)
}

/** Draws in Pacifico with [textSize] in pixels. */
internal fun pacificoPaint(context: Context, color: Int, textSize: Float): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.textSize = textSize
        typeface = ResourcesCompat.getFont(context, R.font.pacifico)
    }

/**
 * Draws [text] as an image, since the texts of a widget cannot have a font of
 * the app. It is cropped to the height of a reference text with tall accents
 * and deep descenders, so every name is drawn at the same scale and fills its
 * row without empty space above or below.
 */
internal fun drawPacifico(text: String, paint: TextPaint, padding: Int): Bitmap {
    val reference = Rect().also { paint.getTextBounds(REFERENCE_TEXT, 0, REFERENCE_TEXT.length, it) }
    val bounds = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
    // Glyphs beyond the reference (stacked accents, other scripts) extend
    // the bitmap instead of being cut off.
    val top = minOf(reference.top, bounds.top)
    val bottom = maxOf(reference.bottom, bounds.bottom)
    val bitmap = Bitmap.createBitmap(
        (bounds.width() + 2 * padding).coerceAtLeast(1),
        bottom - top + 2 * padding,
        Bitmap.Config.ARGB_8888
    )
    Canvas(bitmap).drawText(
        text,
        (padding - bounds.left).toFloat(),
        (padding - top).toFloat(),
        paint
    )
    return bitmap
}

private const val REFERENCE_TEXT = "ÅHlgjy"
