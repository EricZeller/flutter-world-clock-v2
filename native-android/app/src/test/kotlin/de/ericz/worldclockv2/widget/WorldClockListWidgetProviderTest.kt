package de.ericz.worldclockv2.widget

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextClock
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.MainActivity
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.util.string
import java.time.Instant
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the widget with a list of favorites draws, which has no test in the Flutter app. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [24, 28, 35])
class WorldClockListWidgetProviderTest : WidgetTestBase(WorldClockListWidgetProvider::class.java) {
    private val zones = listOf("Asia/Tokyo", "Europe/Paris", "Africa/Cairo", "Asia/Kabul", "America/Lima")

    private fun writeFavorites(count: Int) = write(
        "favorites" to HomeWidgetService.encodeFavorites(
            zones.take(count).map { ListedCity(id = it, name = it.substringAfter('/'), timeZone = it) },
        ),
    )

    private fun View.rows(): List<View> =
        find<ViewGroup>(R.id.widget_rows).let { rows -> List(rows.childCount, rows::getChildAt) }

    private fun View.names() = rows().map { "${it.find<TextView>(R.id.widget_row_city).text}" }

    private fun setHeight(id: Int, portrait: Int, landscape: Int) = manager.updateAppWidgetOptions(
        id,
        Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, portrait)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, landscape)
        },
    )

    @Test
    fun `shows Berlin before the app was opened`() {
        val view = draw()
        assertEquals(listOf("Berlin"), view.names())
        val row = view.rows().single()
        assertEquals("Europe/Berlin", row.find<TextClock>(R.id.widget_row_time).timeZone)
        assertEquals("HH:mm", row.find<TextClock>(R.id.widget_row_time).format12Hour)
        assertEquals("#ff0aaea6", hex(row.find<TextView>(R.id.widget_row_city).currentTextColor))
        assertEquals("#ffffffff", hex(row.find<TextView>(R.id.widget_row_time).currentTextColor))
        assertEquals("#ff042c4d" to 204, view.background())
    }

    @Test
    fun `shows the favorites that the Flutter app stored`() {
        val written = DataReference.load("data_widgets").getValue("syncs").jsonArray.first().jsonObject
            .getValue("written").jsonObject
        for (key in listOf("favorites", "bgColor", "primaryColor", "secondaryColor", "widgetOpacity")) {
            write(key to written[key].string, "home_widget.double.$key" to false)
        }
        write("use24hr" to false, "home_widget.double.use24hr" to false)
        val view = draw()
        assertEquals(listOf("New York", "Munich", "Oma \"Lotti\"", "Kathmandu", "Sydney"), view.names())
        assertEquals("#ffeaddff" to 89, view.background())
        val row = view.rows()[3]
        for (id in listOf(R.id.widget_row_day, R.id.widget_row_time)) {
            assertEquals("Asia/Kathmandu", row.find<TextClock>(id).timeZone)
            assertEquals("#ff4f378b", hex(row.find<TextView>(id).currentTextColor))
        }
        assertEquals("#ff6750a4", hex(row.find<TextView>(R.id.widget_row_city).currentTextColor))
        assertEquals("hh:mm a", row.find<TextClock>(R.id.widget_row_time).format12Hour)
        assertEquals("hh:mm a", row.find<TextClock>(R.id.widget_row_time).format24Hour)
        assertEquals("EEE", row.find<TextClock>(R.id.widget_row_day).format24Hour)
    }

    @Test
    fun `shows as many cities as fit into the height, at least two`() {
        writeFavorites(5)
        place(7)
        for ((height, rows) in listOf(
            0 to 5, 1 to 2, 113 to 2, 114 to 3, 147 to 3, 148 to 4, 181 to 4, 182 to 5, 900 to 5,
        )) {
            setHeight(7, portrait = height, landscape = 0)
            assertEquals("$height dp", rows, draw().names().size)
        }
    }

    /** As far as the letters grow with it. */
    @Test
    fun `with larger letters fewer cities fit`() {
        writeFavorites(5)
        place(7)
        for ((fontScale, height, rows) in listOf(
            Triple(1.3f, 144, 2), Triple(1.3f, 145, 3), Triple(2f, 188, 3), Triple(2f, 189, 4),
            Triple(0.85f, 98, 2), Triple(0.85f, 99, 3), Triple(0.3f, 96, 4), Triple(0.3f, 97, 5),
        )) {
            RuntimeEnvironment.setFontScale(fontScale)
            setHeight(7, portrait = height, landscape = 0)
            assertEquals("$height dp at $fontScale", rows, draw().names().size)
        }
    }

    @Test
    fun `never shows more cities than there are`() {
        for (count in 1..3) {
            writeFavorites(count)
            assertEquals(zones.take(count).map { it.substringAfter('/') }, draw().names())
        }
    }

    /** The launcher then shows what the last update drew for it. */
    @Test
    fun `turned on its side the widget has the rows for the lower height, without an update`() {
        writeFavorites(5)
        place(7)
        setHeight(7, portrait = 182, landscape = 114)
        assertEquals(5, draw().names().size)
        RuntimeEnvironment.setQualifiers("+land")
        shadowOf(manager).reconstructWidgetViewAsIfPhoneWasRotated(7)
        assertEquals(3, shadowOf(manager).getViewFor(7).names().size)
    }

    @Test
    fun `a resized widget is drawn again`() {
        writeFavorites(5)
        val view = draw()
        assertEquals(5, view.names().size)
        setHeight(7, portrait = 70, landscape = 70)
        send(AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, manager.getAppWidgetOptions(7))
        }
        val resized = shadowOf(manager).getViewFor(7)
        // Android 7 makes new ones for a widget with two orientations.
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.N) assertSame("Android keeps the views", view, resized)
        assertEquals("the old rows are gone", listOf("Tokyo", "Paris"), resized.names())
    }

    @Test
    fun `texts grow with the font size of the phone as far as there is room`() {
        writeFavorites(1)
        for ((fontScale, factor) in listOf(1f to 1f, 1.15f to 1.15f, 2f to 1.3f)) {
            RuntimeEnvironment.setFontScale(fontScale)
            for ((use24Hour, timeSize) in listOf(true to 20f, false to 16f)) {
                write("use24hr" to use24Hour)
                val row = draw().rows().single()
                for ((id, size) in listOf(
                    R.id.widget_row_city to 16f, R.id.widget_row_day to 12f, R.id.widget_row_time to timeSize,
                )) {
                    assertEquals("at $fontScale", size * factor, row.find<TextView>(id).textSize, 0.01f)
                }
            }
        }
    }

    // The clocks

    /** See [ClockZoneTest] for phones with old rules. */
    @Test
    fun `the clocks go by the time zone rules of the app`() {
        // The app takes a zone it does not know for UTC.
        val zones = listOf("America/Vancouver", "America/Havana", "Asia/Tokyo", "Asia/Calcutta")
        write("favorites" to HomeWidgetService.encodeFavorites(zones.map { ListedCity(it, it, it) }))
        val expected = zones.dropLast(1).map { LogicData.timeZones.clockZone(it, Instant.now()) } + "GMT+00:00"
        for (id in listOf(R.id.widget_row_day, R.id.widget_row_time)) {
            assertEquals(expected, draw().rows().map { it.find<TextClock>(id).timeZone })
        }
    }

    @Test
    fun `an alarm is set for when the clocks of one of the cities change next`() {
        writeFavorites(1)
        draw()
        assertTrue("in Tokyo they never do", alarms.scheduledAlarms.isEmpty())
        writeFavorites(3)
        draw()
        val changes = zones.take(3).mapNotNull { LogicData.timeZones.nextClockChange(it, Instant.now()) }
        assertEquals(changes.min().toEpochMilli(), alarms.scheduledAlarms.single().getTriggerAtMs())
        writeFavorites(1)
        draw()
        assertTrue("it is of no use any more", alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `without a widget there is no alarm`() {
        writeFavorites(3)
        place(7, 8)
        update(7, 8)
        remove(7)
        assertEquals(1, alarms.scheduledAlarms.size)
        remove(8)
        assertTrue(alarms.scheduledAlarms.isEmpty())

        draw(9)
        assertEquals(1, alarms.scheduledAlarms.size)
        send(AppWidgetManager.ACTION_APPWIDGET_DISABLED)
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    // Taps

    private fun View.uris() = rows().map { row ->
        val intent = row.find<View>(R.id.widget_row).tap()
        assertEquals(MainActivity::class.java.name, intent.component!!.className)
        assertEquals("es.antonborri.home_widget.action.LAUNCH", intent.action)
        intent.data
    }

    @Test
    fun `a tap on a row opens its city in the app`() {
        val cities = listOf(City.Berlin, tokyo, City("A|B & C?", "", "Asia/Tokyo", "", "+09:00", "", isCustom = true))
        write("favorites" to HomeWidgetService.encodeFavorites(cities.map { ListedCity(it.id, it.name, it.timeZone) }))
        val uris = draw().uris()
        assertEquals("worldclock://city?id=Berlin%7CGermany%7CEurope%2FBerlin%7Cfalse", "${uris.first()}")
        assertEquals(cities.map { it.id }, uris.map { it!!.getQueryParameter("id") })
    }

    /** Until the app is opened after the update. */
    @Test
    fun `rows stored without an ID open the favorite at their place`() {
        write("favorites" to """[{"name":"Tokyo","timeZone":"Asia/Tokyo"},1,{"name":"Paris","timeZone":"Europe/Paris"}]""")
        val view = draw()
        assertEquals(listOf("Tokyo", "Paris"), view.names())
        assertEquals(listOf("worldclock://favorite/0", "worldclock://favorite/2"), view.uris().map { "$it" })
    }

    // Before the app has handed over the favorites

    private val withoutFavorites = listOf(
        null, "[", "{}", "null", "[]", "[1]", """[{"name": "Tokyo"}]""", """[{"name": 1, "timeZone": 2}]""", 5L, true,
    )

    @Test
    fun `without favorites for the widget it shows those the app has stored`() {
        val stored = listOf(tokyo.withLabel("Mama"), City.Berlin).joinToString { "${it.toJson()}" }
        appData.edit().putString("flutter.favoriteCities", "[$stored, {}]").commit()
        for (favorites in withoutFavorites) {
            write("favorites" to favorites)
            val view = draw()
            assertEquals("$favorites", listOf("Mama", "Berlin"), view.names())
            assertEquals(listOf(tokyo.id, City.Berlin.id), view.uris().map { it!!.getQueryParameter("id") })
        }
    }

    /** Version 1.10 and older stored only this one, and the later ones store favorites once they are edited. */
    @Test
    fun `without any favorites it shows the single city of older versions`() {
        appData.edit().putString("flutter.selectedOption", "${tokyo.toJson()}").commit()
        for (favorites in withoutFavorites) {
            write("favorites" to favorites)
            val view = draw()
            assertEquals("$favorites", listOf("Tokyo"), view.names())
            assertEquals("$favorites", listOf(tokyo.id), view.uris().map { it!!.getQueryParameter("id") })
        }
        appData.edit().putString("flutter.selectedOption", "[").commit()
        assertEquals("unreadable", listOf("Berlin"), draw().names())
    }

    @Test
    fun `without any favorites it shows Berlin`() {
        for (favorites in withoutFavorites) {
            write("favorites" to favorites)
            assertEquals("$favorites", listOf("Berlin"), draw().names())
        }
        appData.edit().putLong("flutter.favoriteCities", 5L).commit()
        assertEquals("of another type", listOf("Berlin"), draw().names())
    }

    @Test
    fun `an unreadable color falls back to that of the first start, the rest stays`() {
        writeFavorites(1)
        for (unreadable in listOf<Any>("blueish", "", 5L)) {
            for (key in listOf("bgColor", "primaryColor", "secondaryColor")) {
                write("bgColor" to "#ff112233", "primaryColor" to "#ff445566", "secondaryColor" to "#ff778899")
                write("widgetOpacity" to "0.5", key to unreadable)
                val view = draw()
                val row = view.rows().single()
                fun color(id: Int) = hex(row.find<TextView>(id).currentTextColor)
                val background = if (key == "bgColor") "#ff042c4d" else "#ff112233"
                assertEquals("$key $unreadable", background to 128, view.background())
                val primary = if (key == "primaryColor") "#ffffffff" else "#ff445566"
                assertEquals(listOf(primary, primary), listOf(R.id.widget_row_day, R.id.widget_row_time).map(::color))
                val secondary = if (key == "secondaryColor") "#ff0aaea6" else "#ff778899"
                assertEquals("$key $unreadable", secondary, color(R.id.widget_row_city))
            }
        }
    }
}
