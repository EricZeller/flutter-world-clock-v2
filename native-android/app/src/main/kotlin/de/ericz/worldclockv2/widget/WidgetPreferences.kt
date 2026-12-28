package de.ericz.worldclockv2.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import de.ericz.worldclockv2.data.Settings

/**
 * What the home screen widgets show, in the file and format of the Flutter
 * plugin `home_widget`: next to each value the plugin notes whether it is a
 * double, which none of them is.
 */
object WidgetPreferences {
    const val FILE = "HomeWidgetPreferences"
    private const val DOUBLE_FLAG = "home_widget.double."

    const val CITY = "city"
    const val WEATHER = "weather"
    const val TIME_ZONE = "timeZone"
    const val FAVORITES = "favorites"
    const val BACKGROUND_COLOR = "bgColor"
    const val PRIMARY_COLOR = "primaryColor"
    const val SECONDARY_COLOR = "secondaryColor"
    const val OPACITY = "widgetOpacity"
    const val LAYOUT = "widgetLayout"
    const val USE_24_HOUR = "use24hr"

    /** Keys that each widget can have for its own city, see [forWidget]. */
    val cityKeys = listOf(CITY, WEATHER, TIME_ZONE)

    /** The key of a widget with its own city, such as `city_42`; without an ID that of all others. */
    fun forWidget(key: String, widgetId: Int?): String = if (widgetId == null) key else "${key}_$widgetId"

    fun of(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun SharedPreferences.Editor.putText(key: String, value: String): SharedPreferences.Editor =
        putBoolean(DOUBLE_FLAG + key, false).putString(key, value)

    fun SharedPreferences.Editor.putFlag(key: String, value: Boolean): SharedPreferences.Editor =
        putBoolean(DOUBLE_FLAG + key, false).putBoolean(key, value)

    fun SharedPreferences.Editor.removeValue(key: String): SharedPreferences.Editor =
        remove(DOUBLE_FLAG + key).remove(key)

    @SuppressLint("ApplySharedPref")
    fun edit(context: Context, change: SharedPreferences.Editor.() -> Unit): Boolean =
        of(context).edit().apply(change).commit()

    // A widget cannot show an error, so whatever is stored has to give a value.

    /** `null` also for a value of another type. */
    fun SharedPreferences.text(key: String): String? = all[key] as? String

    val SharedPreferences.backgroundColor: Int get() = color(BACKGROUND_COLOR, "#042c4d")
    val SharedPreferences.primaryColor: Int get() = color(PRIMARY_COLOR, "#ffffff")
    val SharedPreferences.secondaryColor: Int get() = color(SECONDARY_COLOR, "#0aaea6")

    private fun SharedPreferences.color(key: String, default: String): Int = try {
        // An empty text is another kind of error.
        Color.parseColor(text(key)?.ifEmpty { null } ?: default)
    } catch (_: IllegalArgumentException) {
        Color.parseColor(default)
    }

    fun SharedPreferences.widgetOpacity(): Float {
        val default = 0.8f
        return when (val value = all[OPACITY]) {
            is Float -> value
            is Long -> value.toFloat()
            is Int -> value.toFloat()
            is String -> value.toFloatOrNull()?.takeUnless { it.isNaN() } ?: default
            else -> default
        }.coerceIn(Settings.MIN_WIDGET_OPACITY.toFloat(), 1f)
    }

    fun SharedPreferences.use24Hour(): Boolean = when (val value = all[USE_24_HOUR]) {
        is Boolean -> value
        is String -> value.toBooleanStrictOrNull() ?: true
        else -> true
    }
}
