package de.ericz.worldclockv2

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.children
import androidx.core.view.insets.ProtectionLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.keyboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class SystemBarsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    /** Opens the page that asks no server. */
    private val chooseCity = Intent(app, MainActivity::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)

    private fun launch(intent: Intent, test: (Activity) -> Unit) {
        ActivityScenario.launch<ComponentActivity>(intent).use { it.onActivity(test) }
    }

    /** How much of the window the content leaves to the bars at the top and the bottom. */
    private fun Activity.spaceForBars(): List<Int> {
        val window = window.decorView
        val insets = keyboard(height = 0, statusBar = 40, navigationBar = 30)
        window.dispatchApplyWindowInsets(insets.toWindowInsets())
        shadowOf(Looper.getMainLooper()).idle()
        val content = findViewById<View>(android.R.id.content)
        val top = IntArray(2).also(content::getLocationInWindow)[1]
        return listOf(top + content.paddingTop, window.height - top - content.height + content.paddingBottom)
    }

    @Test
    @Config(sdk = [24, 28, 30, 35])
    fun `the app draws behind the bars of the system`() = launch(chooseCity) { activity ->
        assertEquals(listOf(0, 0), activity.spaceForBars())
        assertEquals(Color.TRANSPARENT, activity.window.statusBarColor)
    }

    @Test
    @Config(sdk = [30])
    fun `another activity leaves space for them, unless it asks for the same`() =
        launch(Intent(app, ComponentActivity::class.java)) { activity ->
            assertEquals(listOf(40, 30), activity.spaceForBars())
        }

    @Test
    @Config(sdk = [24, 28, 30])
    fun `before Android 15 the navigation bar is black with light buttons`() = launch(chooseCity) {
        assertEquals(Color.BLACK, it.window.navigationBarColor)
        val bars = WindowCompat.getInsetsController(it.window, it.window.decorView)
        assertFalse(bars.isAppearanceLightNavigationBars)
    }

    @Test
    @Config(sdk = [35])
    fun `from Android 15 on nothing lies between the page and the navigation bar`() = launch(chooseCity) {
        val window = it.window.decorView as ViewGroup
        assertEquals(0, window.children.count { view -> view is ProtectionLayout })
    }

    /** The activity stays, so what Android does for the buttons has to stay as well. */
    @Test
    @Config(sdk = [35])
    fun `the buttons of the navigation bar stay readable when the configuration changes`() = launch(chooseCity) {
        assertTrue(it.window.isNavigationBarContrastEnforced)
        it.window.decorView.dispatchConfigurationChanged(Configuration(it.resources.configuration))
        assertTrue(it.window.isNavigationBarContrastEnforced)
    }
}
