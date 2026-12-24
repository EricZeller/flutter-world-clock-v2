package de.ericz.worldclockv2

import android.content.SharedPreferences

// The app's settings for all of its widgets, as HomeWidgetService stores them.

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
