package de.ericz.worldclockv2.ui.home

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.widget.WidgetPreferences
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Port of the groups "weather requests", "cached weather" and "home screen widget" of
 * test/pages/home_page_test.dart and test/pages/app_shell_test.dart with the whole home page: when it asks the
 * weather server and updates the home screen widgets. [CityWeatherTest] has the rules in detail.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeWeatherTest : HomePageTesting() {
    // Pulling down

    @Test
    fun `recovers when the connection comes back`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(offline = true))
        show(app)
        assertShown("Connection error")

        app.wttr.offline = false
        val requests = app.wttr.requests.size
        pullDown()
        assertShown("☁️ Cloudy +20°C")
        assertNotShown("Last updated")
        assertEquals(requests + 1, app.wttr.requests.size)
    }

    @Test
    fun `pulling down asks a server again that just failed`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(status = 503))
        show(app)
        assertShown("Weather unavailable")
        assertEquals(1, app.wttr.requests.size)

        app.wttr.status = 200
        pullDown()
        assertEquals(2, app.wttr.requests.size)
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `pulling down shows that it asks until the answer is there`() = uiTest {
        val app = TestApp(this)
        show(app)
        app.wttr.hold = CompletableDeferred()
        onNodeWithContentDescription("Refresh").assertDoesNotExist()
        onRoot().performTouchInput {
            down(Offset(centerX, height * 0.3f))
            repeat(10) { moveBy(Offset(0f, height * 0.05f)) }
        }
        screenshot("home/pulling")
        assertEquals("only once the finger is lifted", 1, app.wttr.requests.size)
        onRoot().performTouchInput { up() }
        waitForIdle()
        screenshot("home/refreshing")
        onNodeWithContentDescription("Refresh").assertIsDisplayed()
        assertEquals(2, app.wttr.requests.size)

        app.wttr.hold!!.complete(Unit)
        waitForIdle()
        onNodeWithContentDescription("Refresh").assertDoesNotExist()
    }

    @Test
    fun `pulling down a bit asks nothing`() = uiTest {
        val app = TestApp(this)
        show(app)
        // The page is about 640 dp high, a quarter of it is needed.
        onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.3f), Offset(centerX, height * 0.3f + 120.dp.toPx()), 400)
        }
        waitForIdle()
        onNodeWithContentDescription("Refresh").assertDoesNotExist()
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `scrolling back and on past the top asks nothing`() = uiTest {
        val app = TestApp(this)
        app.size = DpSize(480.dp, 400.dp)
        show(app)
        fun drag(from: Float, to: Float) = onRoot().performTouchInput {
            // The page takes the upper part of the screen.
            val high = width * (400f / 480f)
            down(Offset(centerX, high * from))
            repeat(20) { step -> moveTo(Offset(centerX, high * (from + (to - from) * (step + 1) / 20))) }
            repeat(20) { move() }
        }
        drag(from = 0.75f, to = 0.5f)
        onRoot().performTouchInput { up() }
        waitForIdle()
        drag(from = 0.25f, to = 0.85f)
        waitForIdle()
        onNodeWithContentDescription("Refresh").assertDoesNotExist()
        onRoot().performTouchInput { up() }
        waitForIdle()
        assertEquals(1, app.wttr.requests.size)

        // The next one starts at the top.
        drag(from = 0.25f, to = 0.85f)
        waitForIdle()
        onNodeWithContentDescription("Refresh").assertExists()
        onRoot().performTouchInput { up() }
        waitForIdle()
        assertEquals(2, app.wttr.requests.size)
    }

    // When the server is asked

    @Test
    fun `a changed server is not answered by a running request`() = uiTest {
        val app = TestApp(this)
        app.wttr.hold = CompletableDeferred()
        show(app)
        assertEquals(1, app.wttr.requests.size)

        inAnotherTab {
            app.container.settings.setWttrServer("https://example.org")
            settingsRevision++
        }
        assertEquals(listOf("wttr.in", "example.org"), app.hosts)
        app.wttr.hold!!.complete(Unit)
        assertShown("☁️ Cloudy +20°C")
        assertEquals(2, app.wttr.requests.size)
    }

    @Test
    fun `changing to a server that just failed asks it at once`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(status = 503))
        show(app)
        fun changeServer(server: String) = inAnotherTab {
            app.container.settings.setWttrServer(server)
            settingsRevision++
        }
        changeServer("https://example.org")
        assertEquals("example.org", app.hosts.last())
        app.wttr.status = 200
        changeServer("https://wttr.in")
        assertEquals("wttr.in", app.hosts.last())
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `a language change while loading requests translations`() = uiTest {
        val app = TestApp(this)
        app.wttr.hold = CompletableDeferred()
        var language by mutableStateOf("en")
        showIn(app) { language }
        language = "de"
        waitForIdle()
        app.wttr.hold!!.complete(Unit)
        assertShown("☁️ Wolkig +20°C", "Deutschland, UTC+02:00")
        assertEquals(listOf("format=j1", "format=j1&lang=de"), app.wttr.requests.map { it.query })
        assertEquals(listOf("☁️", "20°", "☁️ Wolkig +20°C"), app.widgetWeather())
    }

    /** Shows the page in a language that can change meanwhile. */
    private fun AndroidComposeUiTest<ComponentActivity>.showIn(app: TestApp, language: () -> String) {
        setAppContent(app) {
            DeviceConfigurationOverride(DeviceConfigurationOverride.Locales(LocaleList(language()))) {
                CompositionLocalProvider(LocalPlaceNames provides app.container.placeNames(language())) {
                    HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {})
                }
            }
        }
        waitForIdle()
    }

    @Test
    fun `returning to the app during a retry does not start another`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(offline = true))
        show(app)
        app.wttr.offline = false
        app.wttr.hold = CompletableDeferred()
        returnToApp(app)
        returnToApp(app)
        val requests = app.wttr.requests.size
        app.wttr.hold!!.complete(Unit)
        assertShown("☁️ Cloudy +20°C")
        pass(app, Duration.ZERO)
        assertEquals(requests, app.wttr.requests.size)
    }

    @Test
    fun `returning to the app retries at once, but not a failing server`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(offline = true))
        show(app)
        assertShown("Connection error")
        app.wttr.offline = false
        app.wttr.status = 503
        // A real answer takes a moment, so the page and the widgets wait for the same.
        app.wttr.hold = CompletableDeferred()
        returnToApp(app)
        app.wttr.hold!!.complete(Unit)
        assertShown("Weather unavailable")

        app.wttr.status = 200
        val requests = app.wttr.requests.size
        returnToApp(app)
        assertEquals(requests, app.wttr.requests.size)
        assertShown("Weather unavailable")

        // The retry is made up for when the server may be asked again.
        pass(app, Duration.ofMinutes(2))
        assertEquals(requests + 1, app.wttr.requests.size)
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `due weather waits until the clocks are shown again, in every layout`() = uiTest {
        val app = TestApp(this)
        app.size = phone
        app.cacheWeather(Duration.ofMinutes(14))
        show(app)
        inAnotherTab {
            pass(app, Duration.ofMinutes(2))
            for (size in listOf(rail, tablet, phone)) {
                app.size = size
                waitForIdle()
            }
            assertEquals(0, app.wttr.requests.size)
        }
        assertEquals(1, app.wttr.requests.size)
    }

    /** The widgets look after themselves then. */
    @Test
    fun `nothing is asked while the app is in the background`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ofMinutes(14))
        show(app)
        runOnUiThread { app.leave() }
        pass(app, Duration.ofMinutes(20))
        assertEquals(0, app.wttr.requests.size)
        // The page and the widgets share the answer if it takes a moment, as it always does.
        val answer = CompletableDeferred<Unit>().also { app.wttr.hold = it }
        runOnUiThread { app.comeBack() }
        waitForIdle()
        answer.complete(Unit)
        waitForIdle()
        assertEquals(1, app.wttr.requests.size)
        pass(app, Duration.ofMinutes(15))
        assertEquals("it goes on as before", 2, app.wttr.requests.size)
    }

    @Test
    fun `returning to the app keeps the widgets current in any tab`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, index = 1))
        app.cacheWeather(Duration.ofMinutes(14))
        app.cacheWeather(Duration.ofMinutes(14), "Tokyo")
        show(app)
        inAnotherTab {
            pass(app, Duration.ofMinutes(2))
            assertEquals(0, app.wttr.requests.size)
            val updates = app.widgets.updates
            returnToApp(app)
            assertTrue(app.widgets.updates > updates)
            assertEquals(listOf("/Berlin"), app.paths)
        }
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
    }

    @Test
    fun `a report the widgets got meanwhile is not downloaded again`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ofMinutes(14))
        show(app)
        inAnotherTab {
            pass(app, Duration.ofMinutes(2))
            returnToApp(app)
            assertEquals(1, app.wttr.requests.size)
        }
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `leaving the settings costs none and updates the widgets`() = uiTest {
        val app = TestApp(this)
        show(app)
        assertEquals("20°", app.widgetWeather()[1])
        inAnotherTab {
            app.container.settings.setUseFahrenheit(true)
            settingsRevision++
        }
        assertShown("☁️ Cloudy +68°F")
        assertEquals("68°", app.widgetWeather()[1])
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `a server changed in the settings is asked once`() = uiTest {
        val app = TestApp(this)
        show(app)
        inAnotherTab {
            app.container.settings.setWttrServer("https://wttr.example.org")
            settingsRevision++
        }
        assertEquals(listOf("wttr.in", "wttr.example.org"), app.hosts)
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `editing the favorites costs none`() = uiTest {
        val app = TestApp(this)
        show(app)
        assertEquals(listOf("/Berlin"), app.paths)
        inAnotherTab {
            app.store { saveFavorites(listOf(City.Berlin, tokyo, newYork)) }
            favoritesRevision++
        }
        assertPosition(1, 3)
        assertEquals(listOf("/Berlin"), app.paths)
    }

    @Test
    fun `old weather says so while the new one is loading`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ofDays(1))
        app.wttr.hold = CompletableDeferred()
        show(app)
        assertShown("☁️ Cloudy +20°C")
        assertEquals(1, count(hasText("Last updated", substring = true)))
        app.wttr.hold!!.complete(Unit)
        assertNotShown("Last updated")
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `a lost connection is retried when the clocks are shown again`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(offline = true))
        show(app)
        assertShown("Connection error")
        inAnotherTab { app.wttr.offline = false }
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `resizing the window or the keyboard costs no request and no update`() = uiTest {
        val app = TestApp(
            this,
            wttr = FakeWttr(status = 503),
            preferences = favorites(City.Berlin, tokyo),
        )
        app.size = phone
        app.insets = keyboard(0)
        show(app)
        val requests = app.wttr.requests.size
        val updates = app.widgets.updates
        for (width in 490..590 step 20) {
            app.size = DpSize(width.dp, 840.dp)
            waitForIdle()
        }
        app.insets = keyboard(300)
        waitForIdle()
        assertEquals(requests, app.wttr.requests.size)
        assertEquals(updates, app.widgets.updates)
    }

    @Test
    fun `another layout does not ask a server that just failed`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(status = 429))
        app.size = phone
        show(app)
        assertEquals(1, app.wttr.requests.size)
        for (size in listOf(rail, tablet, rail, phone, tablet)) {
            app.size = size
            assertShown("Weather unavailable")
        }
        assertEquals(1, app.wttr.requests.size)

        app.elapsedMillis += Duration.ofMinutes(2).toMillis()
        app.wttr.status = 200
        app.size = phone
        assertShown("☁️ Cloudy +20°C")
        assertEquals(2, app.wttr.requests.size)
    }

    // Home screen widgets

    @Test
    fun `widgets only receive the stored city, never the default`() = uiTest {
        val app = TestApp(this, preferences = mapOf(CityRepository.SELECTED_CITY to "${tokyo.toJson()}"))
        val written = mutableListOf<String?>()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { preferences, key ->
            if (key == "city" || key == "timeZone") written += preferences.getString(key, null)
        }
        val preferences = WidgetPreferences.of(ApplicationProvider.getApplicationContext<Context>())
        preferences.registerOnSharedPreferenceChangeListener(listener)
        show(app)
        preferences.unregisterOnSharedPreferenceChangeListener(listener)
        assertEquals(setOf("Tokyo", "Asia/Tokyo"), written.toSet())
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather())
    }

    @Test
    fun `widgets do not keep the weather of the previous city`() = uiTest {
        val app = TestApp(this)
        show(app)
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather())

        // Another city without cached weather while offline.
        app.wttr.offline = true
        inAnotherTab {
            app.store { saveFavorites(listOf(tokyo)) }
            favoritesRevision++
        }
        assertShown("Connection error")
        assertEquals("Tokyo", app.widgets.current["city"])
        assertEquals(listOf("📡", "", "Connection error"), app.widgetWeather())
    }

    @Test
    fun `a city chosen for a widget in the background gets its weather on return`() = uiTest {
        val app = TestApp(this)
        val widget = app.widgets.place()
        show(app)
        app.store { saveWidgetCity(widget, tokyo) }
        returnToApp(app)
        assertEquals("Tokyo", app.widgets.current["city_$widget"])
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather(widget))
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
    }

    @Test
    fun `returning downloads weather for widgets only when it is outdated`() = uiTest {
        val app = TestApp(this)
        val widget = app.widgets.place()
        app.store { saveWidgetCity(widget, tokyo) }
        show(app)
        assertEquals(setOf("/Berlin", "/Tokyo"), app.paths.toSet())
        returnToApp(app)
        returnToApp(app)
        assertEquals(2, app.wttr.requests.size)
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather(widget))
    }

    @Test
    fun `returning downloads outdated weather for widgets again`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ofHours(1), "Tokyo")
        val widget = app.widgets.place()
        show(app)
        app.store { saveWidgetCity(widget, tokyo) }
        returnToApp(app)
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather(widget))
    }

    @Test
    fun `returning repeatedly during a download fetches each city once`() = uiTest {
        val app = TestApp(this)
        val widget = app.widgets.place()
        show(app)
        app.wttr.hold = CompletableDeferred()
        app.store { saveWidgetCity(widget, tokyo) }
        returnToApp(app)
        returnToApp(app)
        app.wttr.hold!!.complete(Unit)
        waitForIdle()
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather(widget))
    }

    @Test
    fun `widgets show the first city, not the one on screen`() = uiTest {
        val app = TestApp(this, preferences = favorites(tokyo, City.Berlin, index = 1))
        show(app)
        assertShown("Germany, UTC+02:00")
        assertEquals("Tokyo", app.widgets.current["city"])
    }

    @Test
    fun `another language updates the widgets, also when no weather is due`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ZERO)
        app.cacheWeather(Duration.ZERO, lang = "de")
        var language by mutableStateOf("en")
        showIn(app) { language }
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), app.widgetWeather())
        val updates = app.widgets.updates
        language = "de"
        waitForIdle()
        assertEquals(listOf("☁️", "20°", "☁️ Wolkig +20°C"), app.widgetWeather())
        assertEquals(updates + 1, app.widgets.updates)
        assertEquals(emptyList<String>(), app.paths)
    }

    @Test
    fun `each answer and other colors update the widgets, but not the overview or another tab`() = uiTest {
        val app = TestApp(this, hasSlowStorage = true)
        fun settle() {
            mainClock.advanceTimeBy(100)
            waitForIdle()
        }
        app.wttr.hold = CompletableDeferred()
        show(app)
        settle()
        assertEquals("the favorites do not wait for the weather", 1, app.widgets.updates)
        assertEquals("Berlin", app.widgets.current["city"])
        assertEquals(listOf("🛰️", "", "Loading..."), app.widgetWeather())
        app.wttr.hold!!.complete(Unit)
        settle()
        assertEquals("☁️ Cloudy +20°C", app.widgetWeather()[2])
        assertEquals("the widgets and the page wait for the same answer", 1, app.wttr.requests.size)
        assertEquals("and it is written once", 2, app.widgets.updates)

        app.container.settings.setUseCustomColor(true)
        settle()
        app.container.settings.setColorIndex(8)
        settle()
        assertEquals("once for each color", 4, app.widgets.updates)
        tap("Show all cities")
        tap("Show one city")
        inAnotherTab {}
        settle()
        assertEquals("not for the overview or another tab", 4, app.widgets.updates)
    }
}
