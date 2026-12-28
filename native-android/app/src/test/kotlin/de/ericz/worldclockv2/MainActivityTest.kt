package de.ericz.worldclockv2

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.WindowManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.widget.WidgetIntents
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The activity with the real services of the app, as the launcher and the home screen widgets start it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [28, 34, 35])
class MainActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun storeFavorites() {
        val preferences = context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE).edit()
        for ((key, value) in favorites(tokyo, newYork, index = 1)) {
            val name = FlutterPreferences.PREFIX + key
            if (value is Long) preferences.putLong(name, value) else preferences.putString(name, value as String)
        }
        // A server without https is never asked, so the test needs no network.
        preferences.putString(FlutterPreferences.PREFIX + PrefKeys.WTTR_SERVER, "http://wttr.in").commit()
    }

    private fun start(intent: Intent, test: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launchActivityForResult<MainActivity>(intent.setClass(context, MainActivity::class.java))
            .use(test)

    private fun tapOnFavorite(index: Int) =
        Intent(WidgetIntents.LAUNCH_ACTION, WidgetIntents.favoriteUri(index))

    private fun assertPosition(position: Int) =
        compose.onNodeWithContentDescription("City $position of 2").assertIsDisplayed()

    @Test
    fun `draws behind the status bar and leaves the navigation bar black before Android 15`() =
        start(Intent(Intent.ACTION_MAIN)) { scenario ->
            scenario.onActivity { activity ->
                val window = activity.window
                val drawsBars = WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                assertEquals(drawsBars, window.attributes.flags and drawsBars)
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    assertEquals(Color.TRANSPARENT, window.statusBarColor)
                    assertEquals(Color.BLACK, window.navigationBarColor)
                }
            }
        }

    @Test
    fun `opens the city shown last`() = start(Intent(Intent.ACTION_MAIN)) { assertPosition(2) }

    @Test
    fun `a tapped widget opens its city only once`() = start(tapOnFavorite(0)) { scenario ->
        assertPosition(1)
        assertEquals(0L, storedIndex())
        context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE).edit()
            .putLong("flutter." + CityRepository.CURRENT_INDEX, 1).commit()
        scenario.recreate()
        assertPosition(2)
    }

    @Test
    fun `an app opened from the recent ones does not repeat the tap`() =
        start(tapOnFavorite(0).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)) { assertPosition(2) }

    @Test
    fun `a widget tapped while the app runs opens its city`() = start(Intent(Intent.ACTION_MAIN)) { scenario ->
        assertPosition(2)
        scenario.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, tapOnFavorite(0))
        }
        compose.waitForIdle()
        assertPosition(1)
    }

    @Test
    fun `chooses the city of a widget and leaves without one unless it was chosen`() {
        val configure = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 42)
        start(configure) { scenario ->
            compose.onNodeWithText("City for this widget").assertIsDisplayed()
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(0)
            scenario.onActivity { it.finish() }
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
    }

    @Test
    fun `without the ID of a widget the configuration opens the app`() =
        start(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)) { assertPosition(2) }

    private fun storedIndex(): Long =
        context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE)
            .getLong("flutter." + CityRepository.CURRENT_INDEX, -1)
}
