package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.testing.FakePreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of test/services/settings_provider_test.dart. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStoreTest {
    private val store = FakePreferences()
    private val double = FlutterPreferences.DOUBLE_PREFIX

    private fun TestScope.load() =
        SettingsStore(FlutterPreferences(store), backgroundScope, StandardTestDispatcher(testScheduler))

    @Test
    fun `has sensible defaults without stored values`() = runTest {
        val settings = load().settings.value
        assertEquals(ThemeMode.System, settings.themeMode)
        assertTrue(settings.use24Hour)
        assertTrue(settings.showSeconds)
        assertFalse(settings.showSecondsLocal)
        assertTrue(settings.showMoreInfo)
        assertTrue(settings.run { showSunTimes && showMoonPhase && showTimeDiff && showCalendarWeek })
        assertFalse(settings.run { showUtcOffset || showIanaZone || showDayOfYear || showCoordinates })
        assertFalse(settings.useFahrenheit)
        assertFalse(settings.useCustomColor)
        assertEquals(0xFF3F51B5.toInt(), settings.customColor)
        assertEquals(4, settings.colorIndex)
        assertEquals("https://wttr.in", settings.wttrServer)
        assertEquals(0.8, settings.widgetOpacity, 0.0)
        assertEquals(WidgetLayout.Detailed, settings.widgetLayout)
        assertFalse(settings.homeOverview)
        assertTrue("reading stores nothing", store.values.isEmpty())
    }

    @Test
    fun `loads values stored by previous app versions`() = runTest {
        store.values += mapOf(
            "flutter.themeMode" to "Dark",
            "flutter.use24hr" to false,
            "flutter.showSeconds" to false,
            "flutter.showSecondsLocal" to true,
            "flutter.spMoreInfo" to false,
            "flutter.useFahrenheit" to true,
            "flutter.useCustomColor" to true,
            "flutter.customColor" to 0xFFF44336,
            "flutter.colorIndex" to 0L,
            "flutter.wttrServer" to "https://example.org",
            "flutter.widgetOpacity" to "${double}0.5",
            "flutter.widgetLayout" to "compact",
        )
        assertEquals(
            Settings(
                themeMode = ThemeMode.Dark,
                use24Hour = false,
                showSeconds = false,
                showSecondsLocal = true,
                showMoreInfo = false,
                useFahrenheit = true,
                useCustomColor = true,
                customColor = 0xFFF44336.toInt(),
                colorIndex = 0,
                wttrServer = "https://example.org",
                widgetOpacity = 0.5,
                widgetLayout = WidgetLayout.Compact,
            ),
            load().settings.value,
        )
    }

    @Test
    fun `falls back to defaults for invalid stored values`() = runTest {
        for (index in listOf(99L, 19L, -1L, Long.MAX_VALUE)) {
            store.values += mapOf(
                "flutter.themeMode" to "Purple",
                "flutter.colorIndex" to index,
                "flutter.wttrServer" to "ftp://evil.example",
                "flutter.widgetLayout" to "huge",
                "flutter.widgetOpacity" to "0.5",
                "flutter.use24hr" to "false",
            )
            assertEquals(Settings(), load().settings.value)
        }
    }

    /** What is stored stays until the user changes it. */
    @Test
    fun `limits the stored opacity to what can be seen`() = runTest {
        for ((stored, opacity) in listOf(
            "5.0" to 1.0, "1.0" to 1.0, "0.11" to 0.11, "0.1" to 0.1, "0.0" to 0.1, "-1.0" to 0.1,
            "NaN" to 0.8, "Infinity" to 0.8, "-Infinity" to 0.8,
        )) {
            store.values["flutter.widgetOpacity"] = "$double$stored"
            assertEquals(stored, opacity, load().settings.value.widgetOpacity, 0.0)
            assertEquals("$double$stored", store.values["flutter.widgetOpacity"])
        }
    }

    @Test
    fun `a stored text that is no server gives the default one`() = runTest {
        for (text in listOf(
            "", "wttr.in", "ftp://wttr.in", "http://wttr.in/path", "https://user@wttr.in", "http://wttr.in:0",
            "https://wttr-.example.org",
        )) {
            store.values["flutter.wttrServer"] = text
            assertEquals(text, "https://wttr.in", load().settings.value.wttrServer)
            assertEquals(text, store.values["flutter.wttrServer"])
        }
    }

    @Test
    fun `leaves out values of another type`() = runTest {
        store.values += mapOf(
            "flutter.use24hr" to "no",
            "flutter.colorIndex" to "red",
            "flutter.widgetOpacity" to true,
            "flutter.themeMode" to 3L,
            "flutter.useFahrenheit" to true,
        )
        assertEquals("the others are read", Settings(useFahrenheit = true), load().settings.value)
    }

    // The owner's decision for the native app: such a server is not asked any
    // more, see WeatherService, but nothing the user has stored is changed.
    @Test
    fun `an http server of the Flutter app stays stored, though the app only loads over https`() = runTest {
        for (host in listOf("weather.example.org", "localhost", "wttr:8002", "[::1]:8002", "192.168.1.10:8002")) {
            val server = "http://$host"
            assertFalse("it cannot be entered any more", WttrServer.isValidUrl(server))
            store.values["flutter.wttrServer"] = server
            val settings = load()
            assertEquals(server, settings.settings.value.wttrServer)
            settings.setUse24Hour(false)
            runCurrent()
            assertEquals(server, store.values["flutter.wttrServer"])
        }
    }

    @Test
    fun `changes show at once and are stored afterwards, in their order`() = runTest {
        val settings = load()
        settings.setThemeMode(ThemeMode.Light)
        settings.setWidgetOpacity(0.2)
        settings.setWidgetOpacity(0.3)
        settings.setColorIndex(9)
        val shown = settings.settings.value
        assertEquals(ThemeMode.Light, shown.themeMode)
        assertEquals(0.3, shown.widgetOpacity, 0.0)
        assertEquals(seedColors[9], shown.customColor)
        assertTrue(store.values.isEmpty())
        runCurrent()
        assertEquals(
            mapOf(
                "flutter.themeMode" to "Light",
                "flutter.widgetOpacity" to "${double}0.3",
                "flutter.colorIndex" to 9L,
                "flutter.customColor" to 0xFF4CAF50,
            ),
            store.values.toMap(),
        )
    }

    @Test
    fun `of the positions of the slider only the last one is stored`() = runTest {
        val settings = load()
        val writes = listOf(0.2, 0.3, 0.4).map(settings::setWidgetOpacity)
        assertEquals(0.4, settings.settings.value.widgetOpacity, 0.0)
        runCurrent()
        assertEquals(listOf(true, true, false), writes.map { it.isCancelled })
        assertEquals("${double}0.4", store.values["flutter.widgetOpacity"])
    }

    @Test
    fun `stores each choice under the name it has in the Flutter app`() = runTest {
        val settings = load()
        for ((mode, name) in listOf(
            ThemeMode.Light to "Light", ThemeMode.Dark to "Dark", ThemeMode.System to "System",
        )) {
            settings.setThemeMode(mode)
            runCurrent()
            assertEquals(name, store.values["flutter.themeMode"])
            assertEquals(mode, load().settings.value.themeMode)
        }
        for ((layout, name) in listOf(WidgetLayout.Compact to "compact", WidgetLayout.Detailed to "detailed")) {
            settings.setWidgetLayout(layout)
            runCurrent()
            assertEquals(name, store.values["flutter.widgetLayout"])
            assertEquals(layout, load().settings.value.widgetLayout)
        }
    }

    @Test
    fun `stored values survive a reload`() = runTest {
        val settings = load()
        settings.setThemeMode(ThemeMode.Dark)
        settings.setColorIndex(2)
        runCurrent()
        assertEquals(settings.settings.value, load().settings.value)
        assertEquals(seedColors[2], load().settings.value.customColor)
    }

    // Port of "applyBackup rolls back preferences and keeps state on write failure".
    @Test
    fun `settings of a backup that cannot be stored change nothing`() = runTest {
        // The place in the list alone would not bring this color back.
        store.values += mapOf("flutter.colorIndex" to 3L, "flutter.customColor" to 0xFF123456)
        val settings = load()
        settings.setThemeMode(ThemeMode.Light)
        settings.setUseFahrenheit(true)
        settings.setWttrServer("https://wttr:8002")
        runCurrent()
        val before = settings.settings.value
        val seen = mutableListOf<Settings>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { settings.settings.collect { seen += it } }

        val restored = Settings(
            themeMode = ThemeMode.Dark, colorIndex = 1, wttrServer = "https://example.org", widgetOpacity = 0.5,
            widgetLayout = WidgetLayout.Compact,
        )
        for (key in listOf(PrefKeys.THEME_MODE, PrefKeys.CUSTOM_COLOR, PrefKeys.WTTR_SERVER, PrefKeys.WIDGET_LAYOUT)) {
            store.failing = "flutter.$key"
            assertFalse(key, settings.replaceAll(restored))
            assertEquals(key, before, load().settings.value)
            assertEquals(key, 0xFF123456, store.values["flutter.customColor"])
        }
        assertEquals("nobody is told of a change", listOf(before), seen)

        store.failing = null
        assertTrue(settings.replaceAll(restored))
        assertEquals(restored.copy(customColor = seedColors[1]), settings.settings.value)
        assertEquals(settings.settings.value, load().settings.value)
        assertEquals(2, seen.size)
    }
}
