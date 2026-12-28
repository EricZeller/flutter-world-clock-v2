package de.ericz.worldclockv2

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.widget.WidgetIntents
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** The activity with the real services of the app, as the launcher and the home screen widgets start it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28, 35])
class MainActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stored = context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE)

    @Before
    fun storeFavorites() {
        val edit = stored.edit()
        for ((key, value) in favorites(tokyo, newYork, index = 1)) {
            val name = FlutterPreferences.PREFIX + key
            if (value is Long) edit.putLong(name, value) else edit.putString(name, value as String)
        }
        // A server without https is never asked, so the test needs no network.
        edit.putString(FlutterPreferences.PREFIX + PrefKeys.WTTR_SERVER, "http://wttr.in").commit()
    }

    private fun start(intent: Intent, test: (ActivityController<MainActivity>) -> Unit) {
        intent.setClass(context, MainActivity::class.java)
        Robolectric.buildActivity(MainActivity::class.java, intent).use { test(it.setup()) }
    }

    private fun tapOnFavorite(index: Int) =
        Intent(WidgetIntents.LAUNCH_ACTION, WidgetIntents.favoriteUri(index))

    /** The services work in the background, which the clock of the test does not wait for. */
    private fun waitFor(what: SemanticsMatcher) {
        repeat(500) {
            compose.waitForIdle()
            if (compose.onAllNodes(what).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) return
            Thread.sleep(10)
        }
        fail("Not shown: ${what.description}")
    }

    private fun assertPosition(position: Int) = waitFor(hasContentDescription("City $position of 2"))

    @Test
    fun `paints the system bars itself, or Android would make both black`() =
        start(Intent(Intent.ACTION_MAIN)) {
            val drawsBars = WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
            assertEquals(drawsBars, it.get().window.attributes.flags and drawsBars)
        }

    @Test
    fun `opens the city shown last`() = start(Intent(Intent.ACTION_MAIN)) { assertPosition(2) }

    @Test
    fun `a tapped widget opens its city only once`() = start(tapOnFavorite(0)) {
        assertPosition(1)
        stored.edit().putLong(FlutterPreferences.PREFIX + CityRepository.CURRENT_INDEX, 1).commit()
        it.recreate()
        assertPosition(2)
    }

    @Test
    fun `an app opened from the recent ones does not repeat the tap`() =
        start(tapOnFavorite(0).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)) { assertPosition(2) }

    @Test
    fun `a widget tapped while the app runs opens its city`() = start(Intent(Intent.ACTION_MAIN)) {
        assertPosition(2)
        it.newIntent(tapOnFavorite(0))
        assertPosition(1)
    }

    @Test
    fun `a widget tapped while the app is in the background opens its city`() = start(Intent(Intent.ACTION_MAIN)) {
        assertPosition(2)
        it.pause().stop().newIntent(tapOnFavorite(0)).restart().resume()
        assertPosition(1)
    }

    /** Android starts the activity again as it was, with the old tap, and only then hands over the new one. */
    @Test
    fun `a widget tapped after Android ended the app opens its city, not that of the tap before`() {
        val oldTap = tapOnFavorite(1).setClass(context, MainActivity::class.java)
        Robolectric.buildActivity(MainActivity::class.java, oldTap).use {
            it.setup(Bundle()).newIntent(tapOnFavorite(0))
            assertPosition(1)
        }
    }

    @Test
    fun `chooses the city of a widget, which is not added without a choice`() {
        val configure = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        start(configure) {
            waitFor(hasText("City for this widget"))
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(0)
            assertEquals(Activity.RESULT_CANCELED, shadowOf(it.get()).resultCode)
        }
    }

    @Test
    fun `the chosen city belongs to the widget the launcher asked about`() {
        // Launchers place a widget before they have it configured. The other one has its city already.
        for (id in listOf(41, 42)) {
            shadowOf(AppWidgetManager.getInstance(context))
                .bindAppWidgetId(id, ComponentName(context, WorldClockWidgetProvider::class.java))
        }
        val widgetCities = FlutterPreferences.PREFIX + CityRepository.WIDGET_CITIES
        stored.edit().putString(widgetCities, """{"41": ${tokyo.toJson()}}""").commit()
        val configure = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        start(configure) {
            waitFor(hasText("New York"))
            compose.onAllNodesWithText("New York").onFirst().performClick()
            val activity = it.get()
            for (attempt in 1..500) {
                compose.waitForIdle()
                if (activity.isFinishing) break
                Thread.sleep(10)
            }
            val result = shadowOf(activity)
            assertEquals(Activity.RESULT_OK, result.resultCode)
            assertEquals(42, result.resultIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
            val cities = JSONObject(stored.getString(widgetCities, null)!!)
            assertEquals(
                mapOf("41" to "Tokyo", "42" to "New York"),
                cities.keys().asSequence().associateWith { cities.getJSONObject(it).getString("name") },
            )
        }
    }

    /** Its process then has no application class of the app. */
    @Test
    @Config(application = Application::class)
    fun `opens while Android backs up the app`() = start(Intent(Intent.ACTION_MAIN)) { assertPosition(2) }

    /** Before Android 9 a window looks for something that can take the focus, which would open the keyboard. */
    @Test
    @Config(sdk = [24, 28, 35])
    fun `no text field has the focus by itself`() {
        val configure = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        start(configure) {
            val search = compose.onNode(hasSetTextAction())
            search.assertIsNotFocused()
            search.performClick()
            search.assertIsFocused()
            search.performImeAction()
            search.assertIsNotFocused()
        }
    }

    @Test
    fun `without the ID of a widget the configuration opens the app`() =
        start(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)) { assertPosition(2) }

    private val launcherTap = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    private fun endsAtOnce(intent: Intent, isTaskRoot: Boolean, savedState: Bundle? = null): Boolean {
        intent.setClass(context, MainActivity::class.java)
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent)
        shadowOf(controller.get()).setIsTaskRoot(isTaskRoot)
        return controller.use { it.create(savedState).get().isFinishing }
    }

    @Test
    fun `the launcher opens no second app above a web page of the first`() =
        assertTrue(endsAtOnce(launcherTap, isTaskRoot = false))

    @Test
    fun `the launcher opens the app, also again after Android ended it`() {
        assertFalse(endsAtOnce(launcherTap, isTaskRoot = true))
        assertFalse(endsAtOnce(launcherTap, isTaskRoot = true, savedState = Bundle()))
    }

    @Test
    fun `a widget and the choice of its city open the app above others`() {
        val configure = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        assertFalse(endsAtOnce(configure, isTaskRoot = false))
        assertFalse(endsAtOnce(tapOnFavorite(0), isTaskRoot = false))
        assertFalse(endsAtOnce(tapOnFavorite(0), isTaskRoot = false, savedState = Bundle()))
    }
}
