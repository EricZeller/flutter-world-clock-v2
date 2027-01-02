package de.ericz.worldclockv2.data

import android.annotation.SuppressLint
import android.content.SharedPreferences

/**
 * The preferences of the app, in the file, with the keys and in the types of
 * the Flutter plugin `shared_preferences`, which wrote them up to version
 * 1.14: every key starts with `flutter.`, an int is a Long and a double the
 * text of Kotlin after [DOUBLE_PREFIX].
 *
 * A value of another type than asked for counts as missing. Writes return
 * whether the value reached the disk, like those of the plugin.
 */
class FlutterPreferences(private val store: SharedPreferences) {
    fun getString(key: String): String? =
        (value(key) as? String)?.takeUnless { value -> otherTypes.any(value::startsWith) }

    fun getBoolean(key: String): Boolean? = value(key) as? Boolean

    fun getInt(key: String): Long? = when (val value = value(key)) {
        is Long -> value
        is Int -> value.toLong()
        else -> null
    }

    fun getDouble(key: String): Double? = when (val value = value(key)) {
        is String -> value.takeIf { it.startsWith(DOUBLE_PREFIX) }
            ?.removePrefix(DOUBLE_PREFIX)?.toDoubleOrNull()
        is Float -> value.toDouble()
        else -> null
    }

    fun setString(key: String, value: String): Boolean = edit { putString(PREFIX + key, value) }

    fun setBoolean(key: String, value: Boolean): Boolean = edit { putBoolean(PREFIX + key, value) }

    fun setInt(key: String, value: Long): Boolean = edit { putLong(PREFIX + key, value) }

    fun setDouble(key: String, value: Double): Boolean =
        edit { putString(PREFIX + key, DOUBLE_PREFIX + value) }

    /** Stores all [values], which are texts, booleans, longs and doubles, or if that fails none of them. */
    fun setAll(values: Map<String, Any>): Boolean = edit {
        for ((key, value) in values) {
            when (value) {
                is String -> putString(PREFIX + key, value)
                is Boolean -> putBoolean(PREFIX + key, value)
                is Long -> putLong(PREFIX + key, value)
                is Double -> putString(PREFIX + key, DOUBLE_PREFIX + value)
                else -> error("$key is no preference: $value")
            }
        }
    }

    fun remove(key: String): Boolean = edit { remove(PREFIX + key) }

    private fun value(key: String): Any? = store.all[PREFIX + key]

    @SuppressLint("ApplySharedPref")
    private inline fun edit(change: SharedPreferences.Editor.() -> Unit): Boolean =
        store.edit().apply(change).commit()

    companion object {
        const val FILE = "FlutterSharedPreferences"
        const val PREFIX = "flutter."
        const val DOUBLE_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu"

        /** How texts begin that the plugin reads as a double, a list or a big integer. */
        private val otherTypes = listOf(
            DOUBLE_PREFIX,
            "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu",
            "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBCaWdJbnRlZ2Vy",
        )
    }
}
