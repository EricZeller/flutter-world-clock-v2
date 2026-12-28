package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.testing.FakePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The file format of LegacySharedPreferencesPlugin.kt in shared_preferences_android 2.4.28. */
class FlutterPreferencesTest {
    private val store = FakePreferences()
    private val prefs = FlutterPreferences(store)

    @Test
    fun `stores each type like the plugin`() {
        assertTrue(prefs.setString("text", "ä\n{}"))
        assertTrue(prefs.setBoolean("flag", false))
        assertTrue(prefs.setInt("color", 0xFF3F51B5))
        assertTrue(prefs.setDouble("opacity", 0.35))
        assertTrue(prefs.setDouble("small", 0.0001))
        assertEquals(
            mapOf(
                "flutter.text" to "ä\n{}",
                "flutter.flag" to false,
                "flutter.color" to 4282339765L,
                "flutter.opacity" to "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu0.35",
                // The text of Kotlin, not of Dart.
                "flutter.small" to "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu1.0E-4",
            ),
            store.values.toMap(),
        )
        assertEquals("ä\n{}", prefs.getString("text"))
        assertEquals(false, prefs.getBoolean("flag"))
        assertEquals(4282339765L, prefs.getInt("color"))
        assertEquals(0.35, prefs.getDouble("opacity"))
        assertEquals(0.0001, prefs.getDouble("small"))
    }

    @Test
    fun `stores several values at once, each like alone`() {
        prefs.setString("text", "ä")
        prefs.setBoolean("flag", true)
        prefs.setInt("index", 4)
        prefs.setDouble("opacity", 0.0001)
        val together = FakePreferences()
        val values = mapOf("text" to "ä", "flag" to true, "index" to 4L, "opacity" to 0.0001)
        assertTrue(FlutterPreferences(together).setAll(values))
        assertEquals(store.values.toMap(), together.values.toMap())

        together.failing = "flutter.flag"
        assertFalse(FlutterPreferences(together).setAll(values))
        assertThrows(IllegalStateException::class.java) { prefs.setAll(mapOf("index" to 4)) }
    }

    @Test
    fun `reads numbers that Dart takes for an int or a double as well`() {
        store.values["flutter.int"] = 7
        store.values["flutter.float"] = 0.5f
        assertEquals(7L, prefs.getInt("int"))
        assertEquals(0.5, prefs.getDouble("float"))
    }

    @Test
    fun `a value of another type counts as missing`() {
        prefs.setString("text", "true")
        prefs.setBoolean("flag", true)
        prefs.setInt("int", 1)
        prefs.setDouble("double", 1.0)
        assertNull(prefs.getString("flag"))
        assertNull(prefs.getString("int"))
        assertNull(prefs.getString("double"))
        assertNull(prefs.getString("missing"))
        assertNull(prefs.getBoolean("text"))
        assertNull(prefs.getInt("double"))
        assertNull(prefs.getInt("flag"))
        assertNull(prefs.getDouble("text"))
        assertNull(prefs.getDouble("int"))
    }

    @Test
    fun `texts that stand for another type are no texts`() {
        for (text in listOf(
            "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3QurO0ABXNy",
            "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu![\"a\"]",
            "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBCaWdJbnRlZ2Vy1f",
        )) {
            store.values["flutter.text"] = text
            assertNull(text, prefs.getString("text"))
        }
        store.values["flutter.double"] = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUuhalf"
        assertNull(prefs.getDouble("double"))
    }

    @Test
    fun `only sees the keys of the Flutter app`() {
        store.values["use24hr"] = false
        assertNull(prefs.getBoolean("use24hr"))
    }

    @Test
    fun `tells whether a value reached the disk`() {
        store.failing = "flutter.a"
        assertFalse(prefs.setString("a", "x"))
        assertTrue(prefs.setString("b", "x"))
        assertFalse(prefs.remove("a"))
        assertNull(prefs.getString("a"))
    }
}
