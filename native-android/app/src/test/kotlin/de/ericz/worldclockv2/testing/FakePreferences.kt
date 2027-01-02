package de.ericz.worldclockv2.testing

import android.content.SharedPreferences

/**
 * Preferences in memory. Like Android's they keep a value that could not be
 * written to the disk ([failing]) and only tell so.
 */
class FakePreferences(vararg values: Pair<String, Any>) : SharedPreferences {
    val values = mutableMapOf(*values)

    /** The key whose changes do not reach the disk. */
    var failing: String? = null

    /** Called with the keys once their changes are stored. */
    var onChange: ((keys: Set<String>) -> Unit)? = null

    override fun getAll(): Map<String, *> = values.toMap()

    override fun getString(key: String, default: String?) = values[key] as String? ?: default

    override fun getStringSet(key: String, default: Set<String>?): Set<String>? = error("not used")

    override fun getInt(key: String, default: Int) = values[key] as Int? ?: default

    override fun getLong(key: String, default: Long) = values[key] as Long? ?: default

    override fun getFloat(key: String, default: Float) = values[key] as Float? ?: default

    override fun getBoolean(key: String, default: Boolean) = values[key] as Boolean? ?: default

    override fun contains(key: String) = key in values

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()

        private fun change(key: String, value: Any?) = apply { changes[key] = value }

        override fun putString(key: String, value: String?) = change(key, value)

        override fun putStringSet(key: String, values: Set<String>?) = change(key, values)

        override fun putInt(key: String, value: Int) = change(key, value)

        override fun putLong(key: String, value: Long) = change(key, value)

        override fun putFloat(key: String, value: Float) = change(key, value)

        override fun putBoolean(key: String, value: Boolean) = change(key, value)

        override fun remove(key: String) = change(key, null)

        override fun clear() = apply { values.keys.forEach { changes[it] = null } }

        override fun commit(): Boolean {
            for ((key, value) in changes) {
                if (value == null) values.remove(key) else values[key] = value
            }
            onChange?.invoke(changes.keys)
            return failing !in changes
        }

        override fun apply() {
            commit()
        }
    }
}
