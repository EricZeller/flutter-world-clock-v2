package de.ericz.worldclockv2.ui.home

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * When the page of a city asks the weather server: the groups "weather requests" and "cached weather" of
 * test/pages/home_page_test.dart and test/pages/app_shell_test.dart without the pages around it, and the rules
 * of the Dart code that those do not test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CityWeatherTest {
    private val store = FakePreferences()
    private val wttr = FakeWttr()

    /** What the server was asked for, such as `wttr.in/Berlin&lang=de`. */
    private val asked get() = wttr.requests.map { "${it.host}${it.path}" + it.query.removePrefix("format=j1") }

    private fun TestScope.now(): Instant = Instant.parse("2026-10-03T10:00:00Z").plusMillis(currentTime)

    private fun TestScope.service(clock: () -> Instant = { now() }) = WeatherService(
        FlutterPreferences(store), backgroundScope, StandardTestDispatcher(testScheduler), wttr, clock,
    )

    private fun request(server: String = "https://wttr.in", zone: String = "Berlin", lang: String? = null) =
        WeatherRequest(server, zone, lang)

    /** Stores a report that is [age] old. */
    private suspend fun TestScope.cache(age: Duration, request: WeatherRequest = request()) {
        service { now() - age }.refresh(request)
        wttr.requests.clear()
    }

    /** A page and what it is told. Whatever a change starts has happened when it returns. */
    private inner class Page(
        private val test: TestScope,
        val service: WeatherService = test.service(),
        private var request: WeatherRequest = request(),
        private var isActive: Boolean = true,
        private var isShown: Boolean = true,
    ) {
        private val scope: CoroutineScope =
            test.backgroundScope + Job(test.backgroundScope.coroutineContext.job)
        var updates = 0
        val weather = CityWeather(service, scope, { test.now() }) { updates++ }
        val shown get() = weather.shown.value
        val temperature get() = shown.report?.current?.temperature(fahrenheit = false)
        val description get() = shown.report?.current?.description

        private var isInSight = true

        init {
            scope.launch { weather.keepCurrent { isInSight } }
            change()
        }

        fun leaveApp() {
            isInSight = false
        }

        fun change(
            request: WeatherRequest = this.request,
            isActive: Boolean = this.isActive,
            isShown: Boolean = this.isShown,
        ) {
            this.request = request
            this.isActive = isActive
            this.isShown = isShown
            weather.update(request, isActive, isShown)
            test.runCurrent()
        }

        fun returnToApp() {
            isInSight = true
            weather.onResume()
            test.runCurrent()
        }

        fun pullDown() {
            scope.launch { weather.refresh() }
            test.runCurrent()
        }

        fun close() {
            scope.cancel()
            test.runCurrent()
        }
    }

    // What is shown

    @Test
    fun `is loading until the weather arrives`() = runTest {
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        assertEquals(ShownWeather(isLoading = true), page.shown)
        assertEquals(0, page.updates)

        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(20, page.temperature)
        assertFalse(page.shown.isLoading)
        assertEquals(1, page.updates)
        assertEquals(1, asked.size)
    }

    @Test
    fun `shows recent cached weather without downloading`() = runTest {
        cache(Duration.ofMinutes(14))
        val page = Page(this)
        assertEquals(20, page.temperature)
        assertNull(page.shown.failure)
        assertEquals(emptyList<String>(), asked)
        assertEquals(0, page.updates)
    }

    @Test
    fun `shows outdated cached weather while it downloads and while offline`() = runTest {
        cache(Duration.ofHours(1))
        wttr.offline = true
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        assertEquals(20, page.temperature)
        assertTrue(page.shown.isLoading)

        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(20, page.temperature)
        assertEquals(WeatherFailure.Network, page.shown.failure)
        assertEquals(1, asked.size)
        assertEquals("the widgets learn of a failure too", 1, page.updates)
    }

    @Test
    fun `shows why there is no weather`() = runTest {
        wttr.offline = true
        assertEquals(ShownWeather(null, WeatherFailure.Network, isLoading = false), Page(this).shown)
        wttr.offline = false
        wttr.status = 500
        assertEquals(
            ShownWeather(null, WeatherFailure.Server, isLoading = false),
            Page(this, request = request(zone = "Nowhere")).shown,
        )
    }

    @Test
    fun `a recent report in another language is not reused`() = runTest {
        cache(Duration.ZERO, request(lang = "de"))
        assertEquals("Cloudy", Page(this).description)
        assertEquals(listOf("wttr.in/Berlin"), asked)
    }

    // While the page stays open

    @Test
    fun `asks again after 15 minutes while it is shown`() = runTest {
        val page = Page(this)
        advanceTimeBy(Duration.ofMinutes(15).toMillis())
        assertEquals(1, asked.size)
        runCurrent()
        assertEquals(2, asked.size)
        assertEquals(2, page.updates)
        advanceTimeBy(Duration.ofMinutes(15).toMillis() + 1)
        assertEquals(3, asked.size)
    }

    @Test
    fun `asks again once a cached report is 15 minutes old`() = runTest {
        cache(Duration.ofMinutes(14))
        Page(this)
        advanceTimeBy(60_000)
        assertEquals(0, asked.size)
        runCurrent()
        assertEquals(1, asked.size)
    }

    @Test
    fun `asks again after 2 minutes while offline`() = runTest {
        wttr.offline = true
        Page(this)
        advanceTimeBy(120_000)
        assertEquals(1, asked.size)
        runCurrent()
        assertEquals(2, asked.size)
        wttr.offline = false
        advanceTimeBy(120_001)
        assertEquals(3, asked.size)
        advanceTimeBy(Duration.ofMinutes(14).toMillis())
        assertEquals("connected again", 3, asked.size)
    }

    @Test
    fun `a server that failed is asked again after two minutes`() = runTest {
        wttr.status = 503
        val page = Page(this)
        wttr.status = 200
        advanceTimeBy(120_000)
        assertEquals(1, asked.size)
        runCurrent()
        assertEquals(2, asked.size)
        assertEquals(20, page.temperature)
    }

    @Test
    fun `a server that is too slow is not asked twice in a row`() = runTest {
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        advanceTimeBy(15_001)
        assertEquals(WeatherFailure.Network, page.shown.failure)

        // The page has the widgets updated, which need the same weather.
        page.service.current(request())
        page.change(isShown = false)
        page.change(isShown = true)
        page.returnToApp()
        advanceTimeBy(119_000)
        assertEquals(1, asked.size)
        assertEquals(WeatherFailure.Network, page.shown.failure)
        advanceTimeBy(15_000)
        assertEquals(2, asked.size)
    }

    /** The clock can be set, and the phone can be taken to another time zone. */
    @Test
    fun `an attempt in the future does not keep the page from asking`() = runTest {
        var offset = Duration.ofHours(1)
        val service = service { now() + offset }
        val weather = CityWeather(service, backgroundScope, { now() + offset })
        backgroundScope.launch { weather.keepCurrent() }
        weather.update(request(), isActive = true, isShown = true)
        runCurrent()
        assertEquals(1, asked.size)
        offset = Duration.ZERO
        advanceTimeBy(15_001)
        assertEquals(2, asked.size)
    }

    @Test
    fun `only the page on screen refreshes in the background`() = runTest {
        val page = Page(this, isActive = false)
        assertEquals("a page loads as soon as it comes into view", 1, asked.size)
        advanceTimeBy(Duration.ofHours(1).toMillis())
        page.returnToApp()
        assertEquals(1, asked.size)

        page.change(isActive = true)
        assertEquals("due when it becomes the page on screen", 2, asked.size)
        page.change(isActive = false)
        page.change(isActive = true)
        assertEquals(2, asked.size)
    }

    // Pulling down

    @Test
    fun `recovers when the connection comes back`() = runTest {
        wttr.offline = true
        val page = Page(this)
        assertEquals(WeatherFailure.Network, page.shown.failure)

        wttr.offline = false
        page.pullDown()
        assertEquals(20, page.temperature)
        assertNull(page.shown.failure)
        assertEquals(2, asked.size)
    }

    @Test
    fun `pulling down asks a server again that just failed, and also for a fresh report`() = runTest {
        wttr.status = 503
        val page = Page(this)
        assertEquals(WeatherFailure.Server, page.shown.failure)
        assertEquals(1, asked.size)

        wttr.status = 200
        page.pullDown()
        assertEquals(2, asked.size)
        assertEquals(20, page.temperature)
        page.pullDown()
        assertEquals(3, asked.size)
    }

    @Test
    fun `pulling down waits for the answer to a request that is running`() = runTest {
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        val pull = backgroundScope.launch { page.weather.refresh() }
        runCurrent()
        assertTrue(pull.isActive)
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertTrue(pull.isCompleted)
        assertEquals(1, asked.size)
        assertEquals(1, page.updates)
    }

    // Another server or language

    @Test
    fun `a changed server is not answered by a running request`() = runTest {
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        page.change(isShown = false)
        page.change(request("https://example.org"), isShown = true)
        assertEquals(listOf("wttr.in/Berlin", "example.org/Berlin"), asked)

        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(20, page.temperature)
        assertEquals("the answer of the old server is not shown", 1, page.updates)
    }

    @Test
    fun `going back to a server whose request is still running does not send it again`() = runTest {
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        page.change(request("https://example.org"))
        page.change(request())
        assertEquals(listOf("wttr.in/Berlin", "example.org/Berlin"), asked)
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(20, page.temperature)
        assertFalse(page.shown.isLoading)
        assertEquals(2, asked.size)
    }

    @Test
    fun `a language change while loading requests translations`() = runTest {
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        page.change(request(lang = "de"))
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(listOf("wttr.in/Berlin", "wttr.in/Berlin&lang=de"), asked)
        assertEquals("Wolkig", page.description)
    }

    @Test
    fun `an older answer does not overwrite a newer one`() = runTest {
        val english = CompletableDeferred<Unit>()
        wttr.hold = english
        val page = Page(this)

        // The German request answers first, the English one afterwards.
        wttr.hold = null
        page.change(request(lang = "de"))
        assertEquals("Wolkig", page.description)
        english.complete(Unit)
        runCurrent()
        assertEquals("Wolkig", page.description)
    }

    @Test
    fun `an older answer does not overwrite a recent cached report`() = runTest {
        cache(Duration.ZERO, request(lang = "de"))
        wttr.hold = CompletableDeferred()
        val page = Page(this)
        assertEquals(1, asked.size)

        // The German report is recent, so nothing is downloaded for it.
        page.change(request(lang = "de"))
        assertEquals("Wolkig", page.description)
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals("Wolkig", page.description)
        assertEquals(1, asked.size)
        assertEquals(0, page.updates)
    }

    @Test
    fun `changing to a server that just failed asks it at once`() = runTest {
        wttr.status = 503
        val page = Page(this)
        page.change(request("https://example.org"))
        assertEquals("example.org/Berlin", asked.last())
        wttr.status = 200
        page.change(request())
        assertEquals(listOf("wttr.in/Berlin", "example.org/Berlin", "wttr.in/Berlin"), asked)
        assertEquals(20, page.temperature)
        assertNull(page.shown.failure)
    }

    // Leaving the app

    @Test
    fun `returning to the app during a retry does not start another`() = runTest {
        wttr.offline = true
        val page = Page(this)
        wttr.offline = false
        wttr.hold = CompletableDeferred()
        page.returnToApp()
        page.returnToApp()
        assertEquals(2, asked.size)
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(20, page.temperature)

        advanceTimeBy(15_001)
        assertEquals(2, asked.size)
    }

    @Test
    fun `returning to the app retries at once, but not a failing server`() = runTest {
        wttr.offline = true
        val page = Page(this)
        assertEquals(WeatherFailure.Network, page.shown.failure)
        wttr.offline = false
        wttr.status = 503
        page.returnToApp()
        assertEquals(WeatherFailure.Server, page.shown.failure)
        assertEquals(2, asked.size)

        wttr.status = 200
        page.returnToApp()
        assertEquals(2, asked.size)
        assertEquals(WeatherFailure.Server, page.shown.failure)

        // The retry is made up for when the server may be asked again.
        advanceTimeBy(120_000)
        assertEquals(2, asked.size)
        runCurrent()
        assertEquals(3, asked.size)
        assertEquals(20, page.temperature)
        assertNull(page.shown.failure)
    }

    @Test
    fun `returning to the app does not ask for a report that is still current`() = runTest {
        val page = Page(this)
        page.returnToApp()
        assertEquals(1, asked.size)
    }

    // Another tab

    @Test
    fun `due weather waits until the clocks are shown again`() = runTest {
        cache(Duration.ofMinutes(14))
        val page = Page(this)
        page.change(isShown = false)
        advanceTimeBy(Duration.ofMinutes(5).toMillis())
        page.returnToApp()
        assertEquals(0, asked.size)
        page.change(isShown = true)
        assertEquals(1, asked.size)
    }

    @Test
    fun `due weather waits as well if the hidden page is built anew`() = runTest {
        cache(Duration.ofHours(1))
        val page = Page(this, isShown = false)
        assertEquals(20, page.temperature)
        assertEquals(0, asked.size)
        page.change(isShown = true)
        assertEquals(1, asked.size)
    }

    @Test
    fun `a report the widgets got meanwhile is not downloaded again`() = runTest {
        cache(Duration.ofMinutes(14))
        val page = Page(this)
        page.change(isShown = false)
        advanceTimeBy(Duration.ofMinutes(5).toMillis())
        page.service.current(request())
        assertEquals(1, asked.size)
        page.change(isShown = true)
        assertEquals(1, asked.size)
        assertEquals(now(), page.shown.report?.fetchedAt)
    }

    @Test
    fun `a report the widgets got while the app was closed is shown at once`() = runTest {
        cache(Duration.ofMinutes(14))
        val page = Page(this)
        val left = page.shown.report?.fetchedAt
        page.leaveApp()
        advanceTimeBy(Duration.ofHours(3).toMillis())
        page.service.current(request())
        assertEquals(1, asked.size)
        assertEquals(left, page.shown.report?.fetchedAt)
        page.returnToApp()
        assertEquals(1, asked.size)
        assertEquals(now(), page.shown.report?.fetchedAt)
    }

    @Test
    fun `a lost connection is retried when the clocks are shown again`() = runTest {
        wttr.offline = true
        val page = Page(this)
        page.change(isShown = false)
        wttr.offline = false
        page.change(isShown = true)
        assertEquals(20, page.temperature)
        assertEquals(2, asked.size)
    }

    @Test
    fun `a page shown again tells of an error it missed`() = runTest {
        wttr.status = 503
        val page = Page(this, isShown = false)
        assertTrue(page.shown.isLoading)
        // A sync of the widgets asks meanwhile.
        page.service.current(request())
        page.change(isShown = true)
        assertEquals(ShownWeather(null, WeatherFailure.Server, isLoading = false), page.shown)
        assertEquals(1, asked.size)
    }

    @Test
    fun `a failing server is not asked again when the clocks are shown again`() = runTest {
        wttr.status = 429
        val page = Page(this)
        page.change(isShown = false)
        page.change(isShown = true)
        assertEquals(1, asked.size)
        assertEquals(WeatherFailure.Server, page.shown.failure)
    }

    // Another layout builds the page anew

    @Test
    fun `another layout does not ask a server that just failed`() = runTest {
        cache(Duration.ofHours(1))
        wttr.status = 429
        val service = service()
        Page(this, service).close()
        repeat(4) {
            val page = Page(this, service)
            assertEquals(WeatherFailure.Server, page.shown.failure)
            assertEquals("the older report stays", 20, page.temperature)
            assertFalse(page.shown.isLoading)
            page.close()
        }
        assertEquals(1, asked.size)

        advanceTimeBy(120_000)
        wttr.status = 200
        val page = Page(this, service)
        assertEquals(2, asked.size)
        assertNull(page.shown.failure)
    }

    @Test
    fun `the answer for a page that is gone is there for the next one`() = runTest {
        wttr.hold = CompletableDeferred()
        val service = service()
        val page = Page(this, service)
        page.close()
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertNull(page.shown.report)
        assertEquals(0, page.updates)
        assertNotNull(service.loadCached(request()))
        assertEquals(20, Page(this, service).temperature)
        assertEquals(1, asked.size)
    }

    // Reading the cache takes no time in the Flutter app, but a moment here

    @Test
    fun `what happens while the cache is read waits for it`() = runTest {
        cache(Duration.ofMinutes(1))
        val weather = CityWeather(service(), backgroundScope, { now() })
        // Swiped to, hidden, shown again and resumed before the report is there.
        weather.update(request(), isActive = false, isShown = true)
        weather.update(request(), isActive = true, isShown = true)
        weather.update(request(), isActive = true, isShown = false)
        weather.update(request(), isActive = true, isShown = true)
        weather.onResume()
        runCurrent()
        assertEquals(20, weather.shown.value.report?.current?.temperature(fahrenheit = false))
        assertEquals("the report is recent", 0, asked.size)
    }

    @Test
    fun `an answer that arrives while the cache is read is shown and not asked for again`() = runTest {
        cache(Duration.ofHours(1))
        wttr.status = 503
        val page = Page(this)
        wttr.status = 200
        wttr.hold = CompletableDeferred()
        page.pullDown()
        page.returnToApp()
        page.change(isShown = false)
        assertEquals(2, asked.size)
        // Shown again it is due, so the cache is read while the answer comes in.
        page.weather.update(request(), isActive = true, isShown = true)
        wttr.hold!!.complete(Unit)
        runCurrent()
        assertEquals(2, asked.size)
        assertEquals(now(), page.shown.report?.fetchedAt)
        assertFalse(page.shown.isLoading)
    }
}
