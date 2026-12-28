package de.ericz.worldclockv2.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.MainActivity
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The widgets on the home screen and what a tap on one of them opens. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [24, 28, 35])
class HomeWidgetServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val app = AppContainer(
        context, FakeWttr(),
        readAsset = { JsonArray(listOf(City.Berlin, tokyo, newYork).map(City::toJson)).toString() },
        preferences = FakePreferences(), scope = CoroutineScope(Dispatchers.Unconfined),
        storage = Dispatchers.Unconfined, files = Dispatchers.Unconfined,
    )

    // Port of "finds the city of the widget" in test/pages/widget_tap_test.dart.
    @Test
    fun `finds the city of the widget`() = runBlocking {
        app.cities.saveFavorites(listOf(tokyo, City.Berlin))
        app.cities.saveWidgetCity(42, newYork)
        suspend fun cityOf(uri: String) = app.homeWidgets.cityOfTap(Uri.parse(uri), app.cities)

        assertEquals(newYork, cityOf("worldclock://widget/42"))
        assertEquals("a widget without its own city shows the first favorite", tokyo, cityOf("worldclock://widget/7"))
        assertEquals(tokyo, cityOf(""))
        assertEquals(tokyo, cityOf("worldclock://widget/x"))
        assertEquals(City.Berlin, cityOf("worldclock://favorite/1"))
        assertEquals("the list is older than the favorites", tokyo, cityOf("worldclock://favorite/9"))
        assertEquals(tokyo, cityOf("worldclock://favorite/"))

        suspend fun cityOfRow(city: City) = app.homeWidgets.cityOfTap(WidgetIntents.cityUri(city.id), app.cities)
        assertEquals(City.Berlin, cityOfRow(City.Berlin))
        assertEquals("the list is older than the favorites", newYork, cityOfRow(newYork))
        assertEquals("unknown", tokyo, cityOfRow(City("Lost", "", "UTC", "", "", "")))
        assertEquals(tokyo, cityOf("worldclock://city?id="))
        assertEquals(tokyo, cityOf("worldclock://city"))
    }

    @Test
    fun `finds a city of the list with the name the user gave it, and custom cities`() = runBlocking {
        val custom = City("A|B", "", "Asia/Tokyo", "", "+09:00", "A", isCustom = true)
        app.cities.saveFavorites(listOf(City.Berlin, tokyo.withLabel("Mama")))
        app.cities.saveCustomCities(listOf(custom))
        suspend fun cityOfRow(city: City) = app.homeWidgets.cityOfTap(WidgetIntents.cityUri(city.id), app.cities)
        assertEquals("Mama", cityOfRow(tokyo).label)
        assertEquals(custom, cityOfRow(custom))
    }

    // Port of "uses current favorite label and strips stale label from non-favorites".
    @Test
    fun `the city of a widget has its present name as a favorite, or none`() = runBlocking {
        app.cities.saveFavorites(listOf(tokyo.withLabel("Home"), City.Berlin))
        app.cities.saveWidgetCity(42, tokyo.withLabel("Old"))
        app.cities.saveWidgetCity(43, newYork.withLabel("Stale"))
        suspend fun cityOf(widgetId: Int) = app.homeWidgets.cityOfTap(WidgetIntents.widgetUri(widgetId), app.cities)
        assertEquals(tokyo, cityOf(42))
        assertEquals("Home", cityOf(42).label)
        assertEquals(newYork, cityOf(43))
        assertNull(cityOf(43).label)
    }

    @Test
    fun `finds the widgets of both kinds`() {
        assertEquals(emptyList<Int>(), app.homeWidgets.installedWidgetIds())
        val manager = shadowOf(AppWidgetManager.getInstance(context))
        manager.bindAppWidgetId(3, ComponentName(context, WorldClockWidgetProvider::class.java))
        manager.bindAppWidgetId(5, ComponentName(context, WorldClockListWidgetProvider::class.java))
        assertEquals(listOf(3, 5), app.homeWidgets.installedWidgetIds())
    }

    // Intents

    @Test
    fun `only a tap on a widget opens a city`() {
        val tap = Intent("es.antonborri.home_widget.action.LAUNCH", Uri.parse("worldclock://widget/7"))
        assertEquals(Uri.parse("worldclock://widget/7"), WidgetIntents.tappedUri(tap))
        assertNull(WidgetIntents.tappedUri(null))
        assertNull(WidgetIntents.tappedUri(Intent(Intent.ACTION_MAIN)))
        assertNull(WidgetIntents.tappedUri(Intent(Intent.ACTION_VIEW, Uri.parse("worldclock://widget/7"))))
        // As the plugin of the Flutter app does it: the first favorite.
        assertEquals(Uri.EMPTY, WidgetIntents.tappedUri(Intent("es.antonborri.home_widget.action.LAUNCH")))
    }

    @Test
    fun `knows the widget that is configured`() {
        fun configure(id: Int?) = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .apply { if (id != null) putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
        assertEquals(7, WidgetIntents.configuredWidgetId(configure(7)))
        assertNull(WidgetIntents.configuredWidgetId(configure(null)))
        assertNull(WidgetIntents.configuredWidgetId(configure(AppWidgetManager.INVALID_APPWIDGET_ID)))
        assertNull(WidgetIntents.configuredWidgetId(configure(7).setAction(Intent.ACTION_MAIN)))
        assertNull(WidgetIntents.configuredWidgetId(null))
    }

    @Test
    fun `each widget has a tap of its own that nobody can change`() {
        val first = WidgetIntents.launch(context, WidgetIntents.widgetUri(1))
        assertEquals(first, WidgetIntents.launch(context, WidgetIntents.widgetUri(1)))
        assertNotEquals(first, WidgetIntents.launch(context, WidgetIntents.widgetUri(2)))
        assertNotEquals(first, WidgetIntents.launch(context, WidgetIntents.favoriteUri(1)))
        val shadow = shadowOf(first)
        assertTrue(shadow.isActivity)
        assertTrue(shadow.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertEquals(ComponentName(context, MainActivity::class.java), shadow.savedIntent.component)
        assertEquals("worldclock://widget/1", shadow.savedIntent.dataString)
    }

    /**
     * What the app has on top of itself is closed. Otherwise a second instance
     * would open above it, and the first overwrite its favorites later.
     */
    @Test
    fun `a tap returns to the running app instead of opening it a second time`() {
        val uri = WidgetIntents.widgetUri(1)
        // What the Flutter app left on the home screen, which keeps its flags.
        val old = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).setAction(WidgetIntents.LAUNCH_ACTION).setData(uri),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val new = WidgetIntents.launch(context, uri)
        assertNotEquals(old, new)
        assertEquals(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            shadowOf(new).savedIntent.flags,
        )
    }

    @Test
    @Config(sdk = [34, 35])
    fun `a tap may open the app while the launcher is in front`() {
        val allowed = ActivityOptions.makeBasic()
        @Suppress("DEPRECATION")
        val always = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        // Android 15 asks the app that made the tap, Android 14 had one name for all.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            allowed.pendingIntentCreatorBackgroundActivityStartMode = always
        } else {
            allowed.pendingIntentBackgroundActivityStartMode = always
        }
        val options = shadowOf(WidgetIntents.launch(context, WidgetIntents.widgetUri(1))).options
        assertEquals("${allowed.toBundle()}", "$options")
        assertNotEquals("${ActivityOptions.makeBasic().toBundle()}", "$options")
    }
}
