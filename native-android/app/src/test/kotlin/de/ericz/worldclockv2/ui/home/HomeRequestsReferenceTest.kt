package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Plays random sequences of what the user, the server and the time do to the whole home page and compares the
 * requests, the updates of the home screen widgets and the shown city with the Flutter app, see
 * `tools/reference/home_requests_reference_test.dart`.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeRequestsReferenceTest : HomePageTesting() {
    private val cities = listOf(City.Berlin, tokyo, newYork)
    private val servers = listOf("https://wttr.in", "https://example.org")

    private fun citiesOf(names: String) = names.split(',').map { name -> cities.first { it.name == name } }

    @Test
    fun `asks the server and updates the widgets exactly when the Flutter app does`() {
        val sequences = StrictJson.parseToJsonElement(resourceText("/reference/home_requests.json")).jsonArray
        assertTrue(sequences.size >= 50)
        val differences = sequences.mapIndexedNotNull { index, sequence ->
            firstDifference(sequence.jsonArray.map { it.string!! }.chunked(2))?.let { "sequence $index: $it" }
        }
        assertEquals("", differences.joinToString("\n"))
    }

    /** Plays [steps], each with its result in the Flutter app, up to the first one with another result here. */
    private fun firstDifference(steps: List<List<String>>): String? {
        val (shown, names) = steps.first().first().removePrefix("open ").split(' ', limit = 2)
        var difference: String? = null
        isTabShown = true
        uiTest {
            val app = TestApp(
                this,
                cities = cities,
                preferences = favorites(*citiesOf(names).toTypedArray(), index = shown.toInt()),
                hasSlowStorage = true,
            )
            app.size = DpSize(540.dp, 1200.dp)
            // The server answers only when a step says so.
            app.wttr.hold = CompletableDeferred()
            val player = Player(this, app)
            val played = mutableListOf<String>()
            for ((step, expected) in steps) {
                played += step
                val result = player.play(step)
                if (result != expected) {
                    difference = "${played.joinToString(" > ")}: [$result] instead of [$expected]"
                    return@uiTest
                }
            }
        }
        return difference
    }

    private inner class Player(private val test: AndroidComposeUiTest<ComponentActivity>, private val app: TestApp) {
        private val widget = app.widgets.place()
        private var isEdited = false
        private var requests = 0
        private var updates = app.widgets.updates

        /** Each step takes as long as with the Flutter app. Returns its result shortly before the end. */
        fun play(step: String): String = with(test) {
            val value = step.substringAfter(' ', "")
            var end = mainClock.currentTime + 2_300
            when (step.substringBefore(' ')) {
                "open" -> show(app)
                "answer" -> {
                    val hold = app.wttr.hold!!
                    app.wttr.hold = CompletableDeferred()
                    hold.complete(Unit)
                }
                "offline" -> app.wttr.offline = true
                "online" -> app.wttr.offline = false
                "broken" -> app.wttr.status = 503
                "repaired" -> app.wttr.status = 200
                "pass" -> {
                    // Only the end of the time passes bit by bit, enough for each page to look once
                    // whether its weather is due.
                    app.elapsedMillis += value.toLong() * 1_000 - CityWeather.CHECK_INTERVAL_MILLIS
                    end = mainClock.currentTime + CityWeather.CHECK_INTERVAL_MILLIS
                }
                "hide" -> isTabShown = false
                "show" -> showTab()
                "leave" -> {
                    settingsRevision++
                    showTab()
                }
                "edit" -> {
                    app.store { saveFavorites(citiesOf(value)) }
                    isEdited = true
                }
                "server" -> app.container.settings.setWttrServer(servers[value.toInt()])
                "swipe" -> if (value == "on") swipeToNext() else swipeToPrevious()
                "overview" -> app.container.settings.setHomeOverview(true)
                "pick" -> onNode(hasText(value) and hasClickAction()).performClick()
                "resume" -> returnToApp(app)
                "pull" -> pullDown()
                "widget" -> app.store { saveWidgetCity(widget, citiesOf(value).single()) }
                "tap" -> app.taps.value = "worldclock://favorite/$value".toUri()
                else -> error(step)
            }
            waitForIdle()
            assertTrue("$step took too long", mainClock.currentTime <= end - 300)
            mainClock.advanceTimeBy(end - 300 - mainClock.currentTime, ignoreFrameDuration = true)
            state().also { mainClock.advanceTimeBy(300, ignoreFrameDuration = true) }
        }

        private fun showTab() {
            isTabShown = true
            if (isEdited) {
                // Whether the widgets are updated twice if both come at once is a matter of milliseconds.
                test.waitForIdle()
                test.mainClock.advanceTimeBy(500)
                favoritesRevision++
            }
            isEdited = false
        }

        private fun state(): String {
            val asked = app.wttr.requests.drop(requests)
                .map { "${servers.indexOf("${it.protocol}://${it.host}")}${it.path}" }.sorted()
            requests = app.wttr.requests.size
            val newUpdates = app.widgets.updates - updates
            updates = app.widgets.updates
            return listOf(
                asked.joinToString(" ").ifEmpty { "-" },
                newUpdates,
                app.storedIndex,
                if (app.container.settings.settings.value.homeOverview) "overview" else "pages",
            ).joinToString(", ")
        }
    }
}
