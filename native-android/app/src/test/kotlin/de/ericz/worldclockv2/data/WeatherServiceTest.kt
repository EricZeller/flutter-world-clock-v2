package de.ericz.worldclockv2.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Port of test/services/weather_service_test.dart, and what only the native app has to take care of. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WeatherServiceTest {
    private val store = FakePreferences()
    private val prefs = FlutterPreferences(store)
    private var now: Instant = local(12, 0)

    /** On 3 October 2026 on the clocks of the device. */
    private fun local(hour: Int, minute: Int): Instant =
        LocalDateTime.of(2026, 10, 3, hour, minute).atZone(ZoneId.systemDefault()).toInstant()

    private fun TestScope.serviceFor(http: HttpClient) =
        WeatherService(prefs, backgroundScope, StandardTestDispatcher(testScheduler), http) { now }

    private fun request(zone: String = "Berlin", lang: String? = null, server: String = SERVER) =
        WeatherRequest(server, zone, lang)

    private fun cache(): JsonObject =
        StrictJson.parseToJsonElement(prefs.getString(WeatherService.CACHE_KEY)!!).jsonObject

    // The address

    @Test
    fun `encodes the location and adds the language`() {
        assertEquals("https://wttr.in/S%C3%A3o%20Paulo?format=j1&lang=pt", request("São Paulo", "pt").url)
        assertEquals(
            "https://example.org/Washington%2C%20D.C.?format=j1",
            request("Washington, D.C.", server = "https://example.org").url,
        )
    }

    @Test
    fun `passes the coordinates of a bundled city`() {
        // wttr.in decodes the comma; the Hyderabads of India and Pakistan
        // cannot be mixed up this way.
        assertEquals("https://wttr.in/17.38%2C78.46?format=j1", request("17.38,78.46").url)
    }

    @Test
    fun `builds the same address as Dart`() {
        for (sample in DataReference.load("data_formats").getValue("urls").jsonArray.map { it.jsonObject }) {
            assertEquals(sample["url"].string, request(sample["zone"].string!!, sample["lang"].string).url)
        }
    }

    // refresh

    @Test
    fun `refresh returns a fresh report and caches it`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        val result = service.refresh(request(lang = "de"))
        assertTrue(result.isFresh)
        assertNull(result.failure)
        assertEquals("Wolkig", result.report!!.current.description)
        assertEquals("format=j1&lang=de", wttr.requests.single().query)
        assertEquals(result.report, service.loadCached(request(lang = "de")))
    }

    @Test
    fun `refresh falls back to the cache when offline`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        val fresh = service.refresh(request())
        wttr.offline = true
        val result = service.refresh(request())
        assertEquals(WeatherFailure.Network, result.failure)
        assertFalse(result.isFresh)
        assertEquals(fresh.report, result.report)
    }

    @Test
    fun `refresh reports a network failure without cache`() = runTest {
        assertEquals(
            WeatherResult(null, WeatherFailure.Network),
            serviceFor(FakeWttr(offline = true)).refresh(request()),
        )
    }

    @Test
    fun `refresh reports a server failure for error responses`() = runTest {
        for (status in listOf(204, 206, 304, 401, 404, 429, 500, 503)) {
            val result = serviceFor(FakeWttr(status)).refresh(request("Nowhere"))
            assertEquals("$status", WeatherResult(null, WeatherFailure.Server), result)
        }
    }

    @Test
    fun `refresh reports a server failure for unreadable data`() = runTest {
        val answers = DataReference.load("data_weather").getValue("answers").jsonArray.map { it.jsonObject }
        val unreadable = answers.filter { it["report"] !is JsonObject }
        assertTrue(unreadable.size > 20)
        for (answer in unreadable) {
            val wttr = FakeWttr(body = answer["source"].string!!)
            val result = serviceFor(wttr).refresh(request(lang = answer["lang"].string))
            assertEquals(wttr.body, WeatherResult(null, WeatherFailure.Server), result)
        }
        val notUtf8 = HttpClient { HttpResponse(200, byteArrayOf(0x7b, 0xff.toByte(), 0x7d)) }
        assertEquals(WeatherFailure.Server, serviceFor(notUtf8).refresh(request()).failure)
    }

    @Test
    fun `refresh does not mix up cached locations`() = runTest {
        val service = serviceFor(FakeWttr())
        service.refresh(request())
        assertNull(service.loadCached(request("Tokyo")))
    }

    // The connection

    @Test
    fun `gives up after 15 seconds for the whole request and ends it`() = runTest {
        var hops = 0
        var canceled = false
        val service = serviceFor { _ ->
            hops++
            try {
                // Each answer comes in time, all of them together do not.
                delay(6_000)
            } catch (e: CancellationException) {
                canceled = true
                throw e
            }
            HttpResponse(302, location = "/$hops")
        }
        val result = service.refresh(request())
        assertEquals(WeatherFailure.Network, result.failure)
        assertEquals(15_000, currentTime)
        assertEquals(3, hops)
        assertTrue(canceled)
    }

    @Test
    fun `follows up to five redirects like the Flutter app`() = runTest {
        val body = FakeWttr().body.encodeToByteArray()
        fun redirects(count: Int, asked: MutableList<String>) = HttpClient { url ->
            asked += "$url"
            if (asked.size > count) HttpResponse(200, body)
            else HttpResponse(listOf(301, 302, 303, 307, 308)[asked.size % 5], location = "/hop${asked.size}?x=1")
        }

        val asked = mutableListOf<String>()
        assertTrue(serviceFor(redirects(5, asked)).refresh(request()).isFresh)
        assertEquals(
            listOf("$SERVER/Berlin?format=j1") + (1..5).map { "$SERVER/hop$it?x=1" },
            asked,
        )
        assertEquals(
            WeatherFailure.Network,
            serviceFor(redirects(6, mutableListOf())).refresh(request()).failure,
        )
    }

    @Test
    fun `follows a redirect to another server and one next to the last page`() = runTest {
        val asked = mutableListOf<String>()
        serviceFor { url ->
            asked += "$url"
            when (asked.size) {
                1 -> HttpResponse(301, location = "https://weather.example.org/de/Berlin?format=j1")
                2 -> HttpResponse(302, location = "Mitte")
                else -> HttpResponse(404)
            }
        }.refresh(request())
        assertEquals(
            listOf("https://weather.example.org/de/Berlin?format=j1", "https://weather.example.org/de/Mitte"),
            asked.drop(1),
        )
    }

    @Test
    fun `a redirect that leads nowhere is a network failure`() = runTest {
        for ((location, requests) in listOf(null to 1, "/again" to 2, "ftp://example.org/x" to 1, "unknown://x" to 1)) {
            var asked = 0
            val result = serviceFor {
                asked++
                HttpResponse(302, location = location)
            }.refresh(request())
            assertEquals("$location", WeatherFailure.Network, result.failure)
            assertEquals("$location", requests, asked)
        }
    }

    // The owner's decision for the native app: unlike the Flutter app it does
    // not load anything over an unencrypted connection.
    @Test
    fun `a redirect to http is a server failure and is not followed, since cleartext stays blocked`() = runTest {
        val asked = mutableListOf<String>()
        val result = serviceFor { url ->
            asked += "$url"
            HttpResponse(301, location = "http://wttr.in/Berlin?format=j1")
        }.refresh(request())
        assertEquals(WeatherFailure.Server, result.failure)
        assertEquals(listOf("$SERVER/Berlin?format=j1"), asked)
    }

    @Test
    fun `asks every server that can be entered`() = runTest {
        for ((server, asked) in listOf(
            "HTTPS://WTTR.IN" to "https://WTTR.IN",
            "https://[::1]:8002" to "https://[::1]:8002",
            "https://wttr:8002" to "https://wttr:8002",
        )) {
            assertTrue(server, WttrServer.isValidUrl(server))
            val wttr = FakeWttr()
            assertTrue(server, serviceFor(wttr).refresh(request(server = server)).isFresh)
            assertEquals(listOf("$asked/Berlin?format=j1"), wttr.requests.map { "$it" })
        }
    }

    @Test
    fun `a stored http server is not asked and counts as offline, since cleartext stays blocked`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        val old = request(server = "http://weather.example.org")
        assertEquals(WeatherResult(null, WeatherFailure.Network), service.refresh(old))

        // The report that the Flutter app downloaded from it stays visible.
        val report = service.refresh(request()).report!!
        store.values["flutter.weatherCache"] = """{"${old.cacheKey}": ${report.toJson()}}"""
        assertEquals(WeatherResult(report, WeatherFailure.Network), service.refresh(old))
        assertEquals(1, wttr.requests.size)
        assertNull("may be asked again at any time", service.recentServerFailure(old))
    }

    @Test
    fun `a broken server address is a network failure`() = runTest {
        for (server in listOf("", "wttr.in", "ftp://wttr.in", "https:/", "HTTP://wttr.in")) {
            val wttr = FakeWttr(offline = true)
            assertEquals(server, WeatherFailure.Network, serviceFor(wttr).refresh(request(server = server)).failure)
        }
    }

    @Test
    fun `any error of the connection is a network failure`() = runTest {
        val broken = serviceFor { throw IllegalStateException("closed") }
        assertEquals(WeatherFailure.Network, broken.refresh(request()).failure)
        assertThrows(WeatherException::class.java) { runBlocking { broken.fetch(request()) } }
    }

    // cache

    @Test
    fun `the cache keeps only the most recently fetched locations`() = runTest {
        val service = serviceFor(FakeWttr())
        for (i in 0..WeatherService.MAX_CACHED_LOCATIONS) {
            now = local(12, i)
            service.refresh(request("City $i"))
        }
        assertNull(service.loadCached(request("City 0")))
        assertNotNull(service.loadCached(request("City 1")))
        assertNotNull(service.loadCached(request("City ${WeatherService.MAX_CACHED_LOCATIONS}")))
        assertEquals(WeatherService.MAX_CACHED_LOCATIONS, cache().size)
    }

    @Test
    fun `the cache has room for many favorites and widget cities`() = runTest {
        assertEquals(50, WeatherService.MAX_CACHED_LOCATIONS)
        val service = serviceFor(FakeWttr())
        repeat(WeatherService.MAX_CACHED_LOCATIONS) { service.refresh(request("City $it", "de")) }
        assertEquals(WeatherService.MAX_CACHED_LOCATIONS, cache().size)
        assertNotNull(service.loadCached(request("City 0", "de")))
        // The full cache stays small enough to keep in the preferences.
        val size = prefs.getString(WeatherService.CACHE_KEY)!!.encodeToByteArray().size
        assertTrue("$size bytes", size < 256 * 1024)
    }

    @Test
    fun `the cache is read again only once it has changed`() = runTest {
        val service = serviceFor(FakeWttr())
        service.refresh(request())
        val read = service.readCache()
        assertNotNull(service.loadCached(request()))
        assertSame(read, service.readCache())

        val stored = prefs.getString(WeatherService.CACHE_KEY)!!
        prefs.setString(WeatherService.CACHE_KEY, stored.replace("Cloudy", "Foggy"))
        assertEquals("Foggy", service.loadCached(request())!!.current.description)
        prefs.setString(WeatherService.CACHE_KEY, "{")
        assertNull(service.loadCached(request()))
        prefs.setString(WeatherService.CACHE_KEY, stored)
        assertEquals("Cloudy", service.loadCached(request())!!.current.description)
    }

    @Test
    fun `the cache keeps reports that finish downloading together`() = runTest {
        val service = serviceFor(FakeWttr())
        listOf("Berlin", "Tokyo").map { async { service.refresh(request(it)) } }.awaitAll()
        assertNotNull(service.loadCached(request("Berlin")))
        assertNotNull(service.loadCached(request("Tokyo")))
    }

    @Test
    fun `a corrupted cache is ignored and replaced`() = runTest {
        for (content in listOf<Any>(
            "not json", "[]", "null", """{"$SERVER|Berlin|en": 1}""", """{"$SERVER|Berlin|en": {}}""", 42L,
        )) {
            val stored = "$content"
            store.values["flutter.weatherCache"] = content
            val wttr = FakeWttr(offline = true)
            val service = serviceFor(wttr)
            assertNull(stored, service.loadCached(request()))
            assertEquals(stored, WeatherResult(null, WeatherFailure.Network), service.refresh(request()))
            wttr.offline = false
            assertTrue(stored, service.current(request()).isFresh)
            assertNotNull(stored, service.loadCached(request()))
        }
    }

    @Test
    fun `a full disk does not hide the fresh report`() = runTest {
        store.failing = "flutter.weatherCache"
        assertTrue(serviceFor(FakeWttr()).refresh(request()).isFresh)
    }

    /** JSON has no `NaN`, so it would keep the report and all others from being cached. */
    @Test
    fun `a report from nowhere is shown and cached without its place`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request("Tokyo"))
        wttr.body = wttr.body.replace("\"52.517\"", "\"NaN\"")
        assertTrue(service.refresh(request()).isFresh)
        assertNull(service.loadCached(request())!!.current.location)
        assertNotNull(service.loadCached(request("Tokyo"))!!.current.location)
    }

    @Test
    fun `is written exactly as the Flutter app writes it`() = runTest {
        val expected = DataReference.load("data_weather").getValue("stored").jsonArray.map { it.string }
        val service = serviceFor(FakeWttr())
        val written = listOf(
            request("Berlin", "de") to Instant.parse("2026-10-03T12:00:00Z"),
            request("São Paulo") to Instant.parse("2026-10-03T12:01:00Z"),
            request("Berlin", "de") to Instant.parse("2026-10-03T12:02:00.000005Z"),
        ).map { (request, time) ->
            now = time
            service.refresh(request)
            prefs.getString(WeatherService.CACHE_KEY)
        }
        assertEquals(expected, written)
    }

    /** Those of older versions have the time of the device without its offset. */
    @Test
    fun `the cache compares when reports were fetched, however that is written`() = runTest {
        withDeviceZone("Asia/Tokyo") {
            val service = serviceFor(FakeWttr())
            service.refresh(request())
            val report = cache().values.single().jsonObject
            fun fetchedAt(time: String) = JsonObject(report + ("fetchedAt" to JsonPrimitive(time)))

            // 9:00 in UTC, then 10:00, but the text of the first is greater.
            val old = "2026-10-03T18:00:00.000"
            val new = "2026-10-03T10:00:00.000Z"
            store.values["flutter.weatherCache"] = JsonObject(
                mapOf(
                    request(lang = "es").cacheKey to fetchedAt("yesterday"),
                    request(lang = "de").cacheKey to fetchedAt(old),
                    request(lang = "fr").cacheKey to fetchedAt(new),
                    request(lang = "pt").cacheKey to JsonPrimitive(1),
                ),
            ).toString()
            val offline = serviceFor(FakeWttr(offline = true))
            assertEquals(Instant.parse(new), offline.refresh(request()).report!!.fetchedAt)

            // With the next report two too many: the unreadable time and the old one go.
            val others = (2..<WeatherService.MAX_CACHED_LOCATIONS).associate { "City $it" to fetchedAt(new) }
            store.values["flutter.weatherCache"] = JsonObject(
                mapOf("new" to fetchedAt(new), "old" to fetchedAt(old), "broken" to fetchedAt("yesterday")) + others,
            ).toString()
            now = Instant.parse("2026-10-03T11:00:00Z")
            service.refresh(request())
            assertEquals(WeatherService.MAX_CACHED_LOCATIONS, cache().size)
            assertFalse("broken" in cache())
            assertFalse("old" in cache())
            assertTrue("new" in cache())
        }
    }

    // sharing

    @Test
    fun `concurrent refreshes of the same place share one download`() = runTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val service = serviceFor(wttr)
        val results = listOf("Berlin", "Berlin", "Tokyo").map { async { service.refresh(request(it)) } }
        runCurrent()
        wttr.hold!!.complete(Unit)
        results.awaitAll()
        assertEquals(listOf("/Berlin", "/Tokyo"), wttr.requests.map { it.path })
        service.refresh(request())
        assertEquals("a later refresh downloads", 3, wttr.requests.size)
    }

    @Test
    fun `a caller that no longer waits does not end the download`() = runTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val service = serviceFor(wttr)
        val gone = launch { service.refresh(request()) }
        val waiting = async { service.refresh(request()) }
        runCurrent()
        gone.cancel()
        runCurrent()
        wttr.hold!!.complete(Unit)
        assertTrue(waiting.await().isFresh)
        assertEquals(1, wttr.requests.size)

        wttr.hold = CompletableDeferred()
        val alsoGone = launch { service.refresh(request("Tokyo")) }
        runCurrent()
        alsoGone.cancel()
        wttr.hold!!.complete(Unit)
        advanceTimeBy(1)
        assertNotNull("cached for the next time", service.loadCached(request("Tokyo")))
    }

    @Test
    fun `an answer without any wait does not block the next refresh`() = runTest {
        val wttr = FakeWttr()
        // Runs everything at once, like the main thread of the app does.
        val immediate = UnconfinedTestDispatcher(testScheduler)
        val service = WeatherService(prefs, CoroutineScope(immediate), immediate, wttr) { now }
        repeat(3) { assertTrue(service.refresh(request()).isFresh) }
        assertEquals(3, wttr.requests.size)
    }

    @Test
    fun `current() uses a recent cache and refreshes an old one`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request())
        service.current(request())
        assertEquals(1, wttr.requests.size)

        now += Duration.ofMinutes(15).minusNanos(1)
        service.current(request())
        assertEquals(1, wttr.requests.size)
        now += Duration.ofNanos(1)
        assertTrue(service.current(request()).isFresh)
        assertEquals(2, wttr.requests.size)
    }

    @Test
    fun `current() does not take a report from the future for a recent one`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request())
        now -= Duration.ofHours(1)
        service.current(request())
        assertEquals("the clock was set back since", 2, wttr.requests.size)
    }

    // after an error of the server

    /** It may still work on the answer, so asking again at once makes it worse. */
    @Test
    fun `a server that is too slow is not asked again for two minutes either`() = runTest {
        var asked = 0
        for (slow in listOf(
            HttpClient { asked++; awaitCancellation() },
            // The connection has the same limit of its own.
            HttpClient { asked++; throw SocketTimeoutException("Read timed out") },
        )) {
            asked = 0
            val service = serviceFor(slow)
            val failure = service.current(request())
            assertEquals("it still counts as no connection", WeatherResult(null, WeatherFailure.Network), failure)
            assertEquals(failure, service.recentServerFailure(request()))
            now += Duration.ofSeconds(119)
            assertEquals(failure, service.current(request()))
            assertEquals(1, asked)
            now += Duration.ofSeconds(1)
            service.current(request())
            assertEquals(2, asked)
        }
    }

    @Test
    fun `an error from the future does not keep the server from being asked`() = runTest {
        val wttr = FakeWttr(status = 503)
        val service = serviceFor(wttr)
        service.current(request())
        now -= Duration.ofMinutes(5)
        assertNull("the clock was set back since", service.recentServerFailure(request()))
        service.current(request())
        assertEquals(2, wttr.requests.size)
    }

    @Test
    fun `after an error of the server current() waits before it asks again`() = runTest {
        val wttr = FakeWttr(status = 429)
        val service = serviceFor(wttr)
        service.current(request())
        assertEquals(1, wttr.requests.size)

        wttr.status = 200
        now += Duration.ofSeconds(119)
        assertEquals(WeatherFailure.Server, service.current(request()).failure)
        assertEquals(1, wttr.requests.size)
        assertTrue("German is another request", service.current(request(lang = "de")).isFresh)
        now += Duration.ofSeconds(1)
        assertTrue(service.current(request()).isFresh)
        assertEquals(3, wttr.requests.size)
    }

    @Test
    fun `after an error of the server refresh() asks at once, and its success ends the wait`() = runTest {
        val wttr = FakeWttr(status = 503)
        val service = serviceFor(wttr)
        service.refresh(request())
        service.refresh(request())
        assertEquals(2, wttr.requests.size)

        wttr.status = 200
        service.refresh(request())
        assertNull(service.recentServerFailure(request()))
        assertTrue(service.current(request()).isFresh)
        assertEquals(3, wttr.requests.size)
    }

    @Test
    fun `after an error of the server current() still has the last report meanwhile`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request(lang = "de"))
        now += Duration.ofHours(1)
        wttr.status = 503
        service.current(request())
        val result = service.current(request())
        assertEquals(WeatherFailure.Server, result.failure)
        assertEquals("Wolkig", result.report!!.current.description)
        assertEquals(2, wttr.requests.size)
    }

    @Test
    fun `a failed connection is retried without waiting`() = runTest {
        val wttr = FakeWttr(offline = true)
        val service = serviceFor(wttr)
        service.current(request())
        wttr.offline = false
        assertTrue(service.current(request()).isFresh)

        val refused = serviceFor { throw ConnectException("Connection refused") }
        refused.current(request("Tokyo"))
        assertNull(refused.recentServerFailure(request("Tokyo")))
    }

    @Test
    fun `failures of the server can be forgotten`() = runTest {
        val wttr = FakeWttr(status = 500)
        val service = serviceFor(wttr)
        val failure = service.refresh(request())
        assertEquals(failure, service.recentServerFailure(request()))
        service.forgetServerFailures()
        assertNull(service.recentServerFailure(request()))
        service.current(request())
        assertEquals(2, wttr.requests.size)
    }

    // cache per request

    @Test
    fun `keeps reports of other languages and servers apart`() = runTest {
        val service = serviceFor(FakeWttr())
        service.refresh(request(lang = "de"))
        assertNotNull(service.loadCached(request(lang = "de")))
        assertNull("English is another request", service.loadCached(request()))
        assertNull(
            "another server is another request",
            service.loadCached(request(lang = "de", server = "https://example.org")),
        )
    }

    @Test
    fun `current() downloads again after a language change`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.current(request(lang = "de"))
        service.current(request())
        assertEquals(listOf("format=j1&lang=de", "format=j1"), wttr.requests.map { it.query })
    }

    @Test
    fun `offline, a report in another language is better than none`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request(lang = "de"))
        wttr.offline = true
        val result = service.refresh(request())
        assertEquals(WeatherFailure.Network, result.failure)
        assertEquals("Wolkig", result.report!!.current.description)
    }

    @Test
    fun `after any failure a report of another server is better than none`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        val report = service.refresh(request(server = "https://example.org")).report
        wttr.offline = true
        assertEquals(WeatherResult(report, WeatherFailure.Network), service.refresh(request()))
        wttr.offline = false
        wttr.status = 503
        assertEquals(WeatherResult(report, WeatherFailure.Server), service.refresh(request()))
    }

    @Test
    fun `offline, the newest report of the place counts`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        for ((minute, lang) in listOf(30 to "de", 45 to "fr", 15 to "es")) {
            now = local(12, minute)
            service.refresh(request(lang = lang))
        }
        wttr.offline = true
        assertEquals(local(12, 45), service.refresh(request()).report!!.fetchedAt)
    }

    @Test
    fun `offline, a report of a place with a line in its name is found`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request("Home | Work", lang = "de"))
        wttr.offline = true
        val result = service.refresh(request("Home | Work"))
        assertEquals(WeatherFailure.Network, result.failure)
        assertEquals("Wolkig", result.report!!.current.description)
        for (part in listOf("Home ", " Work", "Home", "")) {
            assertNull(part, service.refresh(request(part)).report)
        }
    }

    /** The others are compared as instants, see above. */
    @Test
    fun `offline, a newer report that cannot be read does not hide an older one`() = runTest {
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request(lang = "de"))
        val report = cache().values.single().jsonObject
        fun fetchedAt(time: String) = report + ("fetchedAt" to JsonPrimitive(time))
        store.values["flutter.weatherCache"] = JsonObject(
            mapOf(
                request(server = "https://other.example", lang = "es").cacheKey to
                    JsonObject(fetchedAt("2026-10-03T13:00:00.000Z") + ("current" to JsonPrimitive("broken"))),
                // 10:00 in UTC, although the text is the greatest.
                request(lang = "fr").cacheKey to JsonObject(fetchedAt("2026-10-03T15:00:00.000+05:00")),
                request(lang = "de").cacheKey to JsonObject(fetchedAt("2026-10-03T12:00:00.000Z")),
            ),
        ).toString()
        wttr.offline = true
        val result = service.refresh(request())
        assertEquals(WeatherFailure.Network, result.failure)
        assertEquals(Instant.parse("2026-10-03T12:00:00Z"), result.report!!.fetchedAt)
    }

    @Test
    fun `offline, a report cached by version 1_10 is used`() = runTest {
        // Version 1.10 cached the reports by zone alone.
        val wttr = FakeWttr()
        val service = serviceFor(wttr)
        service.refresh(request(lang = "de"))
        store.values["flutter.weatherCache"] = JsonObject(mapOf("Berlin" to cache().values.single())).toString()
        wttr.offline = true

        val result = service.refresh(request())
        assertEquals(WeatherFailure.Network, result.failure)
        assertEquals("Wolkig", result.report!!.current.description)
        assertEquals(local(12, 0), result.report.fetchedAt)
        assertNull(service.refresh(request("Paris")).report)
    }

    @Test
    fun `the end of the scope of the app ends a running download`() = runTest {
        var canceled = false
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val hanging = HttpClient {
            try {
                awaitCancellation()
            } finally {
                canceled = true
            }
        }
        val service = WeatherService(prefs, scope, StandardTestDispatcher(testScheduler), hanging) { now }
        val caller = launch { service.refresh(request()) }
        runCurrent()
        scope.cancel()
        caller.join()
        assertTrue(canceled)
    }

    private companion object {
        const val SERVER = "https://wttr.in"
    }
}
