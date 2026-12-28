package de.ericz.worldclockv2.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextClock
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.MainActivity
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.time.utcOffset
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.string
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the widget with one city draws, which has no test in the Flutter app. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [24, 28, 35])
class WorldClockWidgetProviderTest : WidgetTestBase(WorldClockWidgetProvider::class.java) {
    private val clocks = listOf(R.id.widget_time, R.id.widget_time_compact, R.id.widget_date)

    // The widget asks the device for the time, so not the clock but the
    // weather is moved: what is an hour old here is as after an hour.
    private val now: Instant = Instant.now()

    /** What the app stored [age] ago: the weather of then and from 1:30 and 4:30 hours after it. */
    private fun weather(age: Duration = Duration.ZERO): String = HomeWidgetService.encodeWeather(
        listOf(
            WidgetWeather(now - age, "☀️", "20°", "☀️ Sunny +20°C"),
            WidgetWeather(now - age + hours(1, 30), "☁️", "19°", "☁️ Cloudy +19°C"),
            WidgetWeather(now - age + hours(4, 30), "🌙", "-2°", "🌙 Clear -2°C"),
        ),
    )

    private fun hours(hours: Long, minutes: Long = 0): Duration = Duration.ofHours(hours).plusMinutes(minutes)

    private fun View.shownWeather(): String? = find<TextView>(R.id.widget_weather_icon)
        .takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun View.city(): String {
        val names = listOf(R.id.widget_city, R.id.widget_city_compact).map { find<ImageView>(it).contentDescription }
        assertEquals(names[0], names[1])
        return "${names[0]}"
    }

    private fun View.zone(): String {
        val zones = clocks.map { find<TextClock>(it).timeZone }
        assertEquals("all clocks show the same place", 1, zones.toSet().size)
        return zones.first()
    }

    @Test
    fun `shows Berlin without weather before the app was opened`() {
        val view = draw()
        assertEquals("Berlin", view.city())
        assertEquals("Europe/Berlin", view.zone())
        assertNull(view.shownWeather())
        assertNull(view.find<View>(R.id.widget_weather_icon).contentDescription)
        assertEquals(View.VISIBLE, view.find<View>(R.id.widget_detailed_layout).visibility)
        assertEquals(View.GONE, view.find<View>(R.id.widget_compact_layout).visibility)
        assertEquals("#ff042c4d" to 204, view.background())
        for (id in clocks) assertEquals("#ffffffff", hex(view.find<TextView>(id).currentTextColor))
        assertEquals("for the clocks", nextClockChange("Europe/Berlin"), alarmTime())
    }

    @Test
    fun `shows what the Flutter app stored, without the app being opened after the update`() {
        val written = DataReference.load("data_widgets").getValue("syncs").jsonArray.first().jsonObject
            .getValue("written").jsonObject.filterValues { !it.isAbsent }
        val fetchedAt = Instant.parse("2026-10-03T15:20:00.123Z")
        for ((key, value) in written) {
            write(key to (value.string ?: value.boolean), "home_widget.double.$key" to false)
        }
        // As if the weather had been downloaded just now.
        for (key in written.keys.filter { it.startsWith("weather") }) {
            val moved = Regex("\"from\":(\\d+)").replace(data.getString(key, null)!!) { match ->
                "\"from\":${match.groupValues[1].toLong() + now.toEpochMilli() - fetchedAt.toEpochMilli()}"
            }
            write(key to moved)
        }
        val others = draw(5)
        assertEquals("New York", others.city())
        assertEquals("America/New_York", others.zone())
        assertEquals("☁️ 20°", others.shownWeather())
        assertEquals("☁️ Cloudy +20°C", others.find<View>(R.id.widget_weather_icon).contentDescription)
        assertEquals("#ffeaddff" to 89, others.background())
        assertEquals("#ff4f378b", hex(others.find<TextView>(R.id.widget_time).currentTextColor))
        assertEquals(View.VISIBLE, others.find<View>(R.id.widget_compact_layout).visibility)
        assertEquals("hh:mm a", others.find<TextClock>(R.id.widget_time_compact).format24Hour)

        val own = draw(12)
        assertEquals("Adelaide", own.city())
        assertEquals("Australia/Adelaide", own.zone())
    }

    @Test
    fun `a widget with its own city shows it, all others the first favorite`() {
        write(
            "city" to "Tokyo", "timeZone" to "Asia/Tokyo", "weather" to weather(),
            "city_7" to "Paris", "timeZone_7" to "Europe/Paris",
            "weather_7" to HomeWidgetService.encodeWeather(
                listOf(WidgetWeather(now, "📡", "", "Connection error")),
            ),
            // Without a name this is no own city.
            "timeZone_8" to "Europe/Rome",
        )
        place(6, 7, 8)
        update(6, 7, 8)
        val (first, own, nameless) = listOf(6, 7, 8).map { shadowOf(manager).getViewFor(it) }
        assertEquals("Paris", own.city())
        assertEquals("Europe/Paris", own.zone())
        assertEquals("an icon alone has no space behind it", "📡", own.shownWeather())
        assertEquals("Connection error", own.find<View>(R.id.widget_weather_icon).contentDescription)
        for (view in listOf(first, nameless)) {
            assertEquals("Tokyo", view.city())
            assertEquals("Asia/Tokyo", view.zone())
            assertEquals("☀️ 20°", view.shownWeather())
        }
    }

    @Test
    fun `what an own city lacks comes from the first favorite`() {
        write("city" to "Tokyo", "timeZone" to "Asia/Tokyo", "weather" to weather(), "city_7" to "Paris")
        val view = draw(7)
        assertEquals("Paris", view.city())
        assertEquals("Asia/Tokyo", view.zone())
        assertEquals("☀️ 20°", view.shownWeather())
    }

    @Test
    fun `a blank name becomes Berlin`() {
        write("city" to "  ")
        assertEquals("Berlin", draw().city())
    }

    @Test
    fun `the layout is compact or detailed`() {
        for ((layout, isCompact) in listOf("compact" to true, "detailed" to false, "huge" to false, null to false)) {
            write("widgetLayout" to layout)
            val view = draw()
            val (visible, gone) = listOf(R.id.widget_compact_layout, R.id.widget_detailed_layout)
                .let { if (isCompact) it else it.reversed() }
            assertEquals(layout, View.VISIBLE, view.find<View>(visible).visibility)
            assertEquals(layout, View.GONE, view.find<View>(gone).visibility)
        }
    }

    @Test
    fun `the clock follows the setting of the app, not that of the device`() {
        for ((stored, use24Hour) in listOf(true to true, false to false, "false" to false, "x" to true, null to true)) {
            write("use24hr" to stored)
            val view = draw()
            val format = if (use24Hour) "HH:mm" else "hh:mm a"
            for (id in listOf(R.id.widget_time, R.id.widget_time_compact)) {
                assertEquals("$stored", format, view.find<TextClock>(id).format12Hour)
                assertEquals("$stored", format, view.find<TextClock>(id).format24Hour)
            }
            assertEquals(if (use24Hour) 25f else 19f, view.find<TextView>(R.id.widget_time_compact).textSize)
            // Newer versions shrink the time themselves.
            val time = view.find<TextView>(R.id.widget_time)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                assertEquals(if (use24Hour) 32f else 22f, time.textSize)
            } else {
                assertEquals(TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM, time.autoSizeTextType)
                assertEquals(14 to 32, time.autoSizeMinTextSize to time.autoSizeMaxTextSize)
            }
        }
    }

    @Test
    fun `an update of the same widget replaces everything`() {
        write("use24hr" to false, "widgetLayout" to "compact", "weather" to weather(), "city" to "Tokyo")
        val view = draw()
        write("use24hr" to true, "widgetLayout" to null, "weather" to null, "city" to "Paris")
        update(7)
        assertSame("Android keeps the views", view, shadowOf(manager).getViewFor(7))
        assertEquals("Paris", view.city())
        assertNull(view.shownWeather())
        assertEquals("HH:mm", view.find<TextClock>(R.id.widget_time).format12Hour)
        assertEquals(25f, view.find<TextView>(R.id.widget_time_compact).textSize)
        assertEquals(View.VISIBLE, view.find<View>(R.id.widget_detailed_layout).visibility)
    }

    @Test
    fun `takes the colors of the app`() {
        write("bgColor" to "#ff112233", "primaryColor" to "#ff445566", "secondaryColor" to "#ff778899")
        val view = draw()
        assertEquals("#ff112233" to 204, view.background())
        for (id in clocks + R.id.widget_weather_icon) {
            assertEquals("#ff445566", hex(view.find<TextView>(id).currentTextColor))
        }
    }

    @Test
    fun `an unreadable color falls back to that of the first start, the rest stays`() {
        for (unreadable in listOf<Any>("blueish", "", " ", "#12", "#", 5L)) {
            for (key in listOf("bgColor", "primaryColor", "secondaryColor")) {
                write("bgColor" to "#ff112233", "primaryColor" to "#ff445566", "secondaryColor" to "#ff778899")
                write("widgetOpacity" to "0.5", key to unreadable)
                val view = draw()
                val background = if (key == "bgColor") "#ff042c4d" else "#ff112233"
                assertEquals("$key $unreadable", background to 128, view.background())
                val primary = if (key == "primaryColor") "#ffffffff" else "#ff445566"
                for (id in clocks + R.id.widget_weather_icon) {
                    assertEquals("$key $unreadable", primary, hex(view.find<TextView>(id).currentTextColor))
                }
            }
        }
    }

    /** Reading them as texts would end the update with an error. */
    @Test
    fun `values of another type count as missing`() {
        val keys = listOf(
            "city", "weather", "timeZone", "widgetLayout", "bgColor", "primaryColor", "secondaryColor", "use24hr",
        )
        for (value in listOf(5L, 1, 0.5f, true)) {
            write(*keys.map { it to value }.toTypedArray())
            val view = draw()
            assertEquals("Berlin", view.city())
            assertEquals("Europe/Berlin", view.zone())
            assertNull(view.shownWeather())
            assertEquals(View.VISIBLE, view.find<View>(R.id.widget_detailed_layout).visibility)
            assertEquals("#ff042c4d" to 204, view.background())
            assertEquals("HH:mm", view.find<TextClock>(R.id.widget_time).format12Hour)
        }
        write("city" to "Tokyo", "timeZone" to "Asia/Tokyo", "weather" to weather())
        write("city_7" to 5L, "timeZone_7" to true, "weather_7" to 1)
        val view = draw()
        assertEquals("Tokyo", view.city())
        assertEquals("Asia/Tokyo", view.zone())
        assertEquals("☀️ 20°", view.shownWeather())
    }

    @Test
    fun `reads the opacity in every form it was stored in`() {
        for ((stored, alpha) in listOf(
            "0.35" to 89, "1.0" to 255, "0.0004" to 26, "0.0" to 26, "7" to 255, "half" to 204, "" to 204, "NaN" to 204,
            0.5f to 128, Float.NaN to 204, 1 to 255, 0L to 26, true to 204, null to 204,
            // A double as older versions of the plugin stored it.
            java.lang.Double.doubleToRawLongBits(0.5) to 255,
        )) {
            write("widgetOpacity" to stored)
            assertEquals("$stored", alpha, draw().background().second)
        }
    }

    @Test
    fun `texts grow with the font size of the phone as far as there is room`() {
        for ((fontScale, factor) in listOf(1f to 1f, 1.15f to 1.15f, 2f to 1.3f, 0.85f to 0.85f)) {
            RuntimeEnvironment.setFontScale(fontScale)
            write("weather" to weather())
            val view = draw()
            fun assertSize(size: Float, id: Int) =
                assertEquals("at $fontScale", size * factor, view.find<TextView>(id).textSize, 0.01f)
            assertSize(16f, R.id.widget_weather_icon)
            assertSize(12f, R.id.widget_date)
            assertSize(25f, R.id.widget_time_compact)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) assertSize(32f, R.id.widget_time)
        }
    }

    // The clocks

    /** See [ClockZoneTest] for phones with old rules. */
    @Test
    fun `the clocks go by the time zone rules of the app`() {
        for (zone in listOf("America/Vancouver", "America/Havana", "Africa/Casablanca", "Asia/Tokyo")) {
            write("timeZone" to zone)
            assertEquals(LogicData.timeZones.clockZone(zone, now), draw().zone())
        }
        // The app takes a zone it does not know for UTC, whether the phone knows it or not.
        for (zone in listOf("Asia/Calcutta", "Mars/Olympus_Mons")) {
            write("timeZone" to zone)
            assertEquals("GMT+00:00", draw().zone())
        }
        write("timeZone" to "UTC")
        assertEquals("UTC", draw().zone())
    }

    /** Robolectric knows it only for newer versions of Android. */
    @Test
    @Config(sdk = [35])
    fun `the date is in the order of the language`() {
        // The last one is that of all other tests.
        for ((language, format) in listOf(
            "de" to "EEE, d. MMM", "fr" to "EEE d MMM", "pt-rBR" to "EEE, d 'de' MMM", "ja" to "M月d日(EEE)",
            "en-rUS" to "EEE, MMM d",
        )) {
            RuntimeEnvironment.setQualifiers("+$language")
            val date = draw().find<TextClock>(R.id.widget_date)
            assertEquals(format, date.format12Hour)
            assertEquals(format, date.format24Hour)
        }
    }

    /** Its clocks name the days and months in the language of the launcher, also if the app has another one. */
    @Test
    @Config(sdk = [35])
    fun `the date is in the order of the language of the phone`() {
        val language = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("pt-BR"))
        try {
            assertEquals("EEE, MMM d", draw().find<TextClock>(R.id.widget_date).format24Hour)
        } finally {
            Locale.setDefault(language)
        }
    }

    /** The default is then the first language that the app has. */
    @Test
    fun `the language of the phone is its first one, also if the app does not have it`() {
        val languages = LocaleList.getDefault()
        LocaleList.setDefault(LocaleList.forLanguageTags("pl-PL,en-US"))
        Locale.setDefault(Locale.forLanguageTag("en-US"))
        try {
            RuntimeEnvironment.setQualifiers("+pl-rPL")
            assertEquals("pl", context.launcherLocale.language)
        } finally {
            LocaleList.setDefault(languages)
        }
    }

    /** Up to version 1.4 the app offered the city in this zone as well. */
    @Test
    fun `Kyiv keeps its time under the newer name of its zone`() {
        write("city" to "Kyiv", "timeZone" to "Europe/Kyiv")
        assertEquals(
            LogicData.timeZones.utcOffset("Europe/Kiev", now).toMillis(),
            TimeZone.getTimeZone(draw().zone()).getOffset(now.toEpochMilli()).toLong(),
        )
    }

    @Test
    fun `an alarm is set for when the clocks of a city change next`() {
        write("city" to "Tokyo", "timeZone" to "Asia/Tokyo", "weather" to weather(age = hours(100)))
        draw(6)
        assertTrue("there they never do", alarms.scheduledAlarms.isEmpty())

        write("city_7" to "New York", "timeZone_7" to "America/New_York", "timeZone_9" to "Europe/Berlin")
        draw(7)
        assertEquals(nextClockChange("America/New_York"), alarmTime())
        write("weather_7" to weather())
        update(7)
        assertEquals(
            "or when the weather does, if that is earlier",
            minOf((now + hours(1, 30)).toEpochMilli(), nextClockChange("America/New_York")),
            alarmTime(),
        )
    }

    private fun nextClockChange(zone: String) = LogicData.timeZones.nextClockChange(zone, now)!!.toEpochMilli()

    private fun alarmTime(): Long = alarms.scheduledAlarms.single().getTriggerAtMs()

    /** With a city of its own a widget says nothing about it. */
    @Test
    fun `the first favorite counts for the alarm only if a widget shows it`() {
        write(
            "city" to "Tokyo", "timeZone" to "Asia/Tokyo", "weather" to weather(age = hours(1)),
            "city_7" to "Osaka", "timeZone_7" to "Asia/Tokyo", "weather_7" to weather(),
        )
        draw(7)
        assertEquals((now + hours(1, 30)).toEpochMilli(), alarmTime())
        draw(8)
        assertEquals((now + hours(0, 30)).toEpochMilli(), alarmTime())
    }

    @Test
    fun `a removed widget is no reason for an alarm, and without any there is none`() {
        write(
            "city" to "Tokyo", "timeZone" to "Asia/Tokyo", "weather" to weather(),
            "city_7" to "Osaka", "timeZone_7" to "Asia/Tokyo", "weather_7" to weather(age = hours(1)),
        )
        place(7, 8)
        update(7, 8)
        assertEquals((now + hours(0, 30)).toEpochMilli(), alarmTime())
        remove(7)
        assertEquals((now + hours(1, 30)).toEpochMilli(), alarmTime())
        remove(8)
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `an alarm is gone once the last widget is or nothing changes any more`() {
        write("timeZone" to "Asia/Tokyo", "weather" to weather())
        draw()
        assertEquals(1, alarms.scheduledAlarms.size)
        send(AppWidgetManager.ACTION_APPWIDGET_DISABLED)
        assertTrue(alarms.scheduledAlarms.isEmpty())

        draw()
        assertEquals(1, alarms.scheduledAlarms.size)
        write("weather" to weather(age = hours(8)))
        draw()
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    // The weather over time. In Tokyo, where the clocks never change.

    @Test
    fun `shows the weather of the time, and none once the forecast is over`() {
        for ((age, shown) in listOf(
            hours(0) to "☀️ 20°",
            hours(1, 29) to "☀️ 20°",
            hours(1, 31) to "☁️ 19°",
            hours(4, 29) to "☁️ 19°",
            hours(4, 31) to "🌙 -2°",
            hours(7, 29) to "🌙 -2°",
            hours(7, 31) to null,
            hours(100) to null,
        )) {
            write("weather" to weather(age))
            assertEquals("after $age", shown, draw().shownWeather())
        }
    }

    @Test
    fun `the first weather also counts before its time, in case the clock was set back`() {
        write("weather" to weather(age = hours(-5)))
        assertEquals("☀️ 20°", draw().shownWeather())
    }

    /** Such as "Loading..." if the app was ended meanwhile. */
    @Test
    fun `what counts only for a short time is gone afterwards`() {
        fun loading(age: Duration) = HomeWidgetService.encodeWeather(
            listOf(WidgetWeather(now - age, "🛰️", "", "Loading...", until = now - age + Duration.ofMinutes(2))),
        )
        write("timeZone" to "Asia/Tokyo", "weather" to loading(age = Duration.ZERO))
        assertEquals("🛰️", draw().shownWeather())
        assertEquals((now + Duration.ofMinutes(2)).toEpochMilli(), alarmTime())
        write("weather" to loading(age = Duration.ofMinutes(3)))
        assertNull(draw().shownWeather())
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `there can be no weather between two parts`() {
        val parts = listOf(
            WidgetWeather(now - hours(2), "☀️", "20°", "", until = now - hours(1)),
            WidgetWeather(now + hours(1), "☁️", "19°", ""),
        )
        write("timeZone" to "Asia/Tokyo", "weather" to HomeWidgetService.encodeWeather(parts))
        assertNull(draw().shownWeather())
        assertEquals((now + hours(1)).toEpochMilli(), alarmTime())
    }

    @Test
    fun `an alarm that does not wake the phone is set for the next change of the weather`() {
        for ((age, next) in listOf(
            hours(-5) to hours(0),
            hours(0) to hours(1, 30),
            hours(1, 31) to hours(4, 30),
            // Then the forecast is over.
            hours(4, 31) to hours(7, 30),
        )) {
            write("weather" to weather(age), "timeZone" to "Asia/Tokyo")
            draw()
            val alarm = alarms.scheduledAlarms.single()
            assertEquals(AlarmManager.RTC, alarm.getType())
            assertEquals("after $age", (now - age + next).toEpochMilli(), alarm.getTriggerAtMs())
            assertEquals("without the permission for exact alarms", 600_000, alarm.windowLengthMs)
        }
    }

    @Test
    fun `no alarm is set once the forecast is over`() {
        write("weather" to weather(age = hours(7, 31)), "timeZone" to "Asia/Tokyo")
        draw()
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `the alarm draws the widgets again`() {
        write("weather" to weather(), "timeZone" to "Asia/Tokyo")
        val view = draw()
        val alarm = alarms.scheduledAlarms.single()
        write("weather" to weather(age = hours(1, 31)))
        alarms.fireAlarm(alarm)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("☁️ 19°", view.shownWeather())
        // Robolectric updates the widget with the list as well, which sets an alarm of its own.
        @Suppress("DEPRECATION")
        val next = alarms.scheduledAlarms.single {
            shadowOf(it.operation).savedIntent.component!!.className == WorldClockWidgetProvider::class.java.name
        }
        assertEquals(
            "the next alarm is set",
            (now - hours(1, 31) + hours(4, 30)).toEpochMilli(),
            next.getTriggerAtMs(),
        )
    }

    @Test
    fun `the alarm is for the widget whose weather changes first, and updates all`() {
        write(
            "weather" to weather(age = hours(0)), "timeZone" to "Asia/Tokyo",
            "city_7" to "Paris", "weather_7" to weather(age = hours(1)),
            // This one is no longer on the home screen.
            "city_9" to "Rome", "weather_9" to weather(age = hours(1, 20)),
        )
        place(6, 7)
        update(6)
        val alarm = alarms.scheduledAlarms.single()
        assertEquals((now + hours(0, 30)).toEpochMilli(), alarm.getTriggerAtMs())

        @Suppress("DEPRECATION")
        val operation = shadowOf(alarm.operation)
        assertTrue(operation.isBroadcast)
        assertTrue(operation.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        val intent = operation.savedIntent
        assertEquals(WorldClockWidgetProvider::class.java.name, intent.component!!.className)
        assertEquals(AppWidgetManager.ACTION_APPWIDGET_UPDATE, intent.action)
        assertEquals(listOf(6, 7), intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)!!.sorted())
    }

    @Test
    fun `unreadable weather is none, also that of version 1_14 and older`() {
        for (stored in listOf(
            "☀️ Sunny +20°C", "", "[", "{}", "[]", "[1]", """[{"from": 1}]""", "null",
            """[{"from": "soon", "icon": "☀️", "temperature": "20°", "text": ""}]""",
            """[{"from": 9000000000000, "until": "soon", "icon": "☀️", "temperature": "20°", "text": ""}]""",
        )) {
            write("weather" to stored, "timeZone" to "Asia/Tokyo")
            assertNull(stored, draw().shownWeather())
        }
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    // Taps

    @Test
    fun `a tap opens the city of the widget in the app`() {
        for (id in listOf(7, 42)) {
            val intent = draw(id).find<View>(android.R.id.background).tap()
            assertEquals(MainActivity::class.java.name, intent.component!!.className)
            assertEquals("es.antonborri.home_widget.action.LAUNCH", intent.action)
            assertEquals("worldclock://widget/$id", intent.dataString)
            assertEquals(intent.data, WidgetIntents.tappedUri(intent))
        }
    }

    // Removed and restored widgets

    /** IDs of the widgets with an own city. */
    private fun ownCities(): Set<Int> =
        data.all.keys.mapNotNull { it.substringAfter("city_", "").toIntOrNull() }.toSet()

    @Test
    fun `a deleted widget takes its own city with it`() {
        for (id in listOf(7, 8, 77)) {
            write("city_$id" to "Paris", "weather_$id" to weather(), "timeZone_$id" to "Europe/Paris")
        }
        write("city" to "Tokyo", "weather" to weather())
        send(AppWidgetManager.ACTION_APPWIDGET_DELETED) { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7) }
        assertEquals(
            setOf("city", "weather", "city_8", "weather_8", "timeZone_8", "city_77", "weather_77", "timeZone_77"),
            data.all.keys,
        )
    }

    private fun restore(old: IntArray, new: IntArray) {
        place(*new)
        send(AppWidgetManager.ACTION_APPWIDGET_RESTORED) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, old)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, new)
        }
    }

    private fun widgetCities(): Map<String, String> {
        val stored = JSONObject(appData.getString("flutter.widgetCities", null)!!)
        return stored.keys().asSequence().associateWith { stored.getJSONObject(it).getString("name") }
    }

    @Test
    fun `a restored widget keeps its own city under its new ID`() {
        write("city" to "Tokyo", "timeZone" to "Asia/Tokyo")
        val weather = weather()
        write("city_7" to "Paris", "timeZone_7" to "Europe/Paris", "weather_7" to weather, "city_9" to "Rome")
        appData.edit().putString(
            "flutter.widgetCities",
            """{"7": {"name": "Paris"}, "9": {"name": "Rome"}, "30": {"name": "Oslo"}}""",
        ).commit()
        restore(old = intArrayOf(7, 8, 9), new = intArrayOf(20, 21, 22))

        assertEquals(setOf(20, 22), ownCities())
        assertEquals(weather, data.getString("weather_20", null))
        assertEquals("Europe/Paris", data.getString("timeZone_20", null))
        assertFalse(data.contains("weather_22"))
        assertEquals(mapOf("30" to "Oslo", "20" to "Paris", "22" to "Rome"), widgetCities())
        // Android has the widgets drawn right afterwards.
        assertEquals("Paris", shadowOf(manager).getViewFor(20).city())
        assertEquals("Tokyo", shadowOf(manager).getViewFor(21).city())
    }

    @Test
    fun `old and new IDs of restored widgets may overlap`() {
        write("city_1" to "Paris", "city_2" to "Rome", "city_3" to "Oslo")
        appData.edit().putString(
            "flutter.widgetCities",
            """{"1": {"name": "Paris"}, "2": {"name": "Rome"}, "3": {"name": "Oslo"}}""",
        ).commit()
        // 1 becomes 2, 2 becomes 3, 4 without an own city becomes 1, and 3
        // stays on the old phone.
        restore(old = intArrayOf(1, 2, 4), new = intArrayOf(2, 3, 1))
        assertEquals(setOf(2, 3), ownCities())
        assertEquals("Paris", data.getString("city_2", null))
        assertEquals("Rome", data.getString("city_3", null))
        assertEquals(mapOf("2" to "Paris", "3" to "Rome"), widgetCities())
    }

    @Test
    fun `what an earlier widget left under a new ID does not come back`() {
        write("city" to "Tokyo", "city_20" to "Rome", "weather_20" to weather(), "timeZone_20" to "Europe/Rome")
        appData.edit().putString("flutter.widgetCities", """{"20": {"name": "Rome"}}""").commit()
        restore(old = intArrayOf(7), new = intArrayOf(20))
        assertEquals(setOf("city"), data.all.keys)
        assertTrue(widgetCities().isEmpty())
        assertEquals("Tokyo", shadowOf(manager).getViewFor(20).city())
    }

    @Test
    fun `restored widgets that swap their IDs swap their cities`() {
        write("city_1" to "Paris", "city_2" to "Rome")
        restore(old = intArrayOf(1, 2), new = intArrayOf(2, 1))
        assertEquals("Rome", data.getString("city_1", null))
        assertEquals("Paris", data.getString("city_2", null))
        assertFalse("nothing is made up", appData.contains("flutter.widgetCities"))
    }

    @Test
    fun `broken widget cities of the app do not stop the restore`() {
        for (broken in listOf<Any>("[broken", 5L)) {
            write("city_1" to "Paris", "city_5" to null)
            val edit = appData.edit()
            if (broken is Long) edit.putLong("flutter.widgetCities", broken)
            else edit.putString("flutter.widgetCities", "$broken")
            edit.commit()
            restore(old = intArrayOf(1), new = intArrayOf(5))
            assertEquals(broken, appData.all["flutter.widgetCities"])
            assertEquals("Paris", shadowOf(manager).getViewFor(5).city())
        }
    }

    @Test
    fun `finds data under the name with the package`() {
        context.getSharedPreferences("${context.packageName}.HomeWidgetPreferences", Context.MODE_PRIVATE)
            .edit().putString("city", "Lima").commit()
        assertEquals("Lima", draw().city())
        write("use24hr" to true)
        assertEquals("only without the usual data", "Berlin", draw().city())
    }
}
