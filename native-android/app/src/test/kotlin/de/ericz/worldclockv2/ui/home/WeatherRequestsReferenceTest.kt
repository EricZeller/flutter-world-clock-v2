package de.ericz.worldclockv2.ui.home

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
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
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plays random sequences of what can happen to the page of a city and compares each request and what is shown
 * with the Flutter app, see `tools/reference/weather_requests_reference_test.dart`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WeatherRequestsReferenceTest {
    @Test
    fun `asks the server exactly when the Flutter app does`() {
        val sequences = StrictJson.parseToJsonElement(resourceText("/reference/weather_requests.json")).jsonArray
        assertTrue(sequences.size >= 200)
        sequences.forEachIndexed { index, sequence ->
            val steps = sequence.jsonArray.map { it.string!! }.chunked(2)
            runTest {
                val player = Player(this)
                val played = mutableListOf<String>()
                for ((step, expected) in steps) {
                    player.play(step)
                    played += step
                    assertEquals("sequence $index: ${played.joinToString(" > ")}", expected, player.state())
                }
            }
        }
    }

    private class Player(private val test: TestScope) {
        private val start = Instant.parse("2026-10-03T10:00:00Z")
        private val store = FakePreferences()
        private val wttr = FakeWttr()
        private val service = service(::now)

        private var server = SERVERS.first()
        private var language = "en"
        private var isActive = true
        private var isShown = true

        /** As the page remembers it: from when it was built, shown, hidden or got another language. */
        private var seenServer = server
        private lateinit var scope: CoroutineScope
        private lateinit var weather: CityWeather
        private var updates = 0
        private val pulls = mutableListOf<Job>()
        private var reported = 0

        private fun now(): Instant = start.plusMillis(test.currentTime)

        private fun service(clock: () -> Instant) = WeatherService(
            FlutterPreferences(store), test.backgroundScope, StandardTestDispatcher(test.testScheduler), wttr, clock,
        )

        private fun request(server: String) =
            WeatherRequest(server, "Berlin", language.takeUnless { it == "en" })

        fun play(steps: String) {
            for (step in steps.split(", ")) {
                val value = step.substringAfter(' ', "")
                when (step.substringBefore(' ')) {
                    "cached" -> {
                        val past = service { start - Duration.ofSeconds(value.toLong()) }
                        test.backgroundScope.launch { past.refresh(request(server)) }
                        test.runCurrent()
                        wttr.requests.clear()
                    }
                    "inactive" -> isActive = false
                    "hidden" -> isShown = false
                    "open" -> open()
                    "rebuild" -> {
                        scope.cancel()
                        open()
                    }
                    "pass" -> test.advanceTimeBy(Duration.ofSeconds(value.toLong()).toMillis())
                    "show", "hide" -> {
                        isShown = step == "show"
                        seenServer = server
                        update()
                    }
                    "activate", "deactivate" -> {
                        isActive = step == "activate"
                        update()
                    }
                    "server" -> server = SERVERS[value.toInt()]
                    "language" -> {
                        language = value
                        seenServer = server
                        update()
                    }
                    "offline" -> wttr.offline = true
                    "online" -> wttr.offline = false
                    "broken" -> wttr.status = 503
                    "repaired" -> wttr.status = 200
                    "hold" -> wttr.hold = CompletableDeferred()
                    "answer" -> {
                        wttr.hold!!.complete(Unit)
                        wttr.hold = null
                    }
                    "resume" -> weather.onResume()
                    "pull" -> pulls += scope.launch { weather.refresh() }
                    "widgets" -> test.backgroundScope.launch { service.current(request(server)) }
                    else -> error(step)
                }
                test.runCurrent()
            }
        }

        private fun open() {
            scope = test.backgroundScope + Job(test.backgroundScope.coroutineContext.job)
            weather = CityWeather(service, scope, ::now) { updates++ }
            pulls.clear()
            seenServer = server
            update()
            scope.launch { weather.keepCurrent() }
        }

        private fun update() = weather.update(request(seenServer), isActive, isShown)

        fun state(): String {
            val requests = wttr.requests.drop(reported).map { url ->
                "${SERVERS.indexOf("${url.protocol}://${url.host}")}${if ("lang=de" in url.query) "de" else "en"}"
            }
            reported = wttr.requests.size
            val shown = weather.shown.value
            val report = shown.report?.let {
                (if (it.current.description == "Wolkig") "de" else "en") + Duration.between(start, it.fetchedAt).seconds
            }
            return listOf(
                requests.joinToString("+").ifEmpty { "-" },
                report ?: "-",
                shown.failure?.name?.lowercase() ?: "-",
                if (shown.isLoading) "loading" else "-",
                updates,
                pulls.count { it.isActive },
            ).joinToString(" ")
        }
    }

    private companion object {
        val SERVERS = listOf("https://wttr.in", "https://example.org")
    }
}
