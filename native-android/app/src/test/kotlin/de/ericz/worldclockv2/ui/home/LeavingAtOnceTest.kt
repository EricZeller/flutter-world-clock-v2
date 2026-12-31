package de.ericz.worldclockv2.ui.home

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.WidgetRecorder
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.shell.AppShell
import de.ericz.worldclockv2.ui.shell.ShellState
import de.ericz.worldclockv2.ui.shell.Tab
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The app is stopped right after it was paused, as when the screen is locked. This takes a real activity: the
 * other tests update what is shown by a clock of their own, whether the app is stopped or not.
 *
 * Compose then draws with a dispatcher that all tests share. If one of them ends while something is still to
 * be done there, it waits for good, and nothing is drawn any more. A package that only this test names gives
 * it an environment of its own.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], instrumentedPackages = ["de.ericz.worldclockv2.only.LeavingAtOnceTest"])
class LeavingAtOnceTest {
    @Test
    fun `edited favorites reach the widgets although nothing is drawn before the app is stopped`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val widgets = WidgetRecorder(context)
        val looper = shadowOf(Looper.getMainLooper())
        val stored = favorites(City.Berlin, tokyo).map { (key, value) -> FlutterPreferences.PREFIX + key to value }
        val container = AppContainer(
            context = context,
            http = FakeWttr(),
            clock = { Instant.parse("2026-10-03T10:20:30Z") },
            preferences = FakePreferences(*stored.toTypedArray()),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            storage = Dispatchers.Unconfined,
            files = Dispatchers.Unconfined,
        )
        val shell = ShellState { true }
        val taps = MutableStateFlow<Uri?>(null)
        Robolectric.buildActivity(ComponentActivity::class.java).use { controller ->
            controller.setup().get().setContent {
                CompositionLocalProvider(
                    LocalAppContainer provides container,
                    LocalPlaceNames provides container.placeNames("en"),
                ) {
                    WorldClockTheme(currentSettings()) {
                        AppShell(shell, rememberSettingsPageState(), taps, {}, {}, {})
                    }
                }
            }
            shell.select(Tab.Cities)
            looper.idleFor(Duration.ofSeconds(1))
            runBlocking { container.cities.saveFavorites(listOf(tokyo)) }
            shell.onFavoritesChanged(Tab.Cities)
            looper.idleFor(Duration.ofSeconds(1))
            assertEquals("not with every edit", "Berlin", widgets.current["city"])

            controller.pause().stop()
            assertEquals("nothing was drawn in between", "Berlin", widgets.current["city"])
            looper.idleFor(Duration.ofSeconds(1))
            assertEquals("Tokyo", widgets.current["city"])

            runBlocking { container.cities.saveFavorites(listOf(City.Berlin)) }
            shell.onFavoritesChanged(Tab.Cities)
            looper.idleFor(Duration.ofSeconds(1))
            assertEquals("saving took longer than leaving the app", "Berlin", widgets.current["city"])
        }
    }
}
