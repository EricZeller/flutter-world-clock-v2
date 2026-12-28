package de.ericz.worldclockv2.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextClock
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.MainActivity
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.util.string
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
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
            0 to 5, 1 to 2, 67 to 2, 101 to 2, 102 to 3, 135 to 3, 136 to 4, 170 to 5, 900 to 5,
        )) {
            setHeight(7, portrait = height, landscape = 0)
            assertEquals("$height dp", rows, draw().names().size)
        }
    }

    @Test
    fun `never shows more cities than there are`() {
        for (count in 0..3) {
            writeFavorites(count)
            assertEquals(zones.take(count).map { it.substringAfter('/') }, draw().names())
        }
    }

    @Test
    fun `turned on its side the lower height counts`() {
        writeFavorites(5)
        place(7)
        setHeight(7, portrait = 170, landscape = 102)
        assertEquals(5, draw().names().size)
        RuntimeEnvironment.setQualifiers("+land")
        assertEquals(3, draw().names().size)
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
        assertSame("Android keeps the views", view, shadowOf(manager).getViewFor(7))
        assertEquals("the old rows are gone", listOf("Tokyo", "Paris"), view.names())
    }

    @Test
    fun `a tap on a row opens its city in the app`() {
        writeFavorites(3)
        for ((index, row) in draw().rows().withIndex()) {
            val intent = row.find<View>(R.id.widget_row).tap()
            assertEquals(MainActivity::class.java.name, intent.component!!.className)
            assertEquals("es.antonborri.home_widget.action.LAUNCH", intent.action)
            assertEquals("worldclock://favorite/$index", intent.dataString)
        }
    }

    /**
     * A fault of the Flutter app that is kept: unlike the other widget this one
     * does not catch it. The app never writes such data.
     */
    @Test
    fun `broken data ends the update with an error`() {
        for (broken in listOf("[", "{}", """[{"name": "Tokyo"}]""", "[1]")) {
            write("favorites" to broken)
            assertThrows(broken, JSONException::class.java) { draw() }
        }
        writeFavorites(1)
        for (key in listOf("bgColor", "primaryColor", "secondaryColor")) {
            write("bgColor" to null, "primaryColor" to null, "secondaryColor" to null, key to "blueish")
            assertThrows(key, IllegalArgumentException::class.java) { draw() }
        }
    }
}
