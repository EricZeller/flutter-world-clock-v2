package de.ericz.worldclockv2.ui.home

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.SectionsReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.testing.withDeviceZone
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/** What the Dart tests of the home page check of its weather, apart from when it is requested. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherSectionTest {
    private val fetchedAt = Instant.parse("2026-10-03T10:20:00Z")
    private val sunTimes = Regex("""^\d\d:\d\d – \d\d:\d\d$""")
    private var opened = 0
    private lateinit var view: View

    private fun answer() = Json.parseToJsonElement(resourceText("/fixtures/wttr_berlin_de.json")).jsonObject

    private fun report(lang: String? = null, change: JsonObject.() -> JsonObject = { this }) =
        WeatherReport.fromWttr(answer().change(), fetchedAt, lang)

    /** The answer with [values] in place of those of the current weather. */
    private fun JsonObject.withCurrent(vararg values: Pair<String, JsonElement>): JsonObject {
        val current = getValue("current_condition").jsonArray.first().jsonObject
        return JsonObject(this + ("current_condition" to JsonArray(listOf(JsonObject(current + values)))))
    }

    private fun AndroidComposeUiTest<ComponentActivity>.showWeather(
        report: WeatherReport? = null,
        failure: WeatherFailure? = null,
        isLoading: Boolean = false,
        city: City = City.Berlin,
        app: TestApp = TestApp(this),
    ) = setAppContent(app) {
        view = LocalView.current
        WeatherSection(city, report, failure, isLoading) { opened++ }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.sunChips() = onAllNodes(
        SemanticsMatcher("has sun times") { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { sunTimes.matches(it.text) }
        },
    )

    @Test
    fun `shows the weather and opens the forecast when it is tapped`() = uiTest {
        showWeather(report())
        val line = onNodeWithText("☁️ Cloudy +20°C")
        line.assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Show forecast")))
            .assert(
                SemanticsMatcher("says what a tap does") {
                    it.config[SemanticsActions.OnClick].label == "Show forecast"
                },
            )
        line.performClick()
        waitForIdle()
        assertEquals(1, opened)
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(view).lastHapticFeedbackPerformed())
    }

    @Test
    fun `uses Fahrenheit and 12h times when configured`() = uiTest {
        val app = TestApp(this, preferences = mapOf("useFahrenheit" to true, "use24hr" to false))
        showWeather(report(), app = app)
        onNodeWithText("☁️ Cloudy +68°F").assertExists()
        onNodeWithText("07:11 AM – 06:39 PM").assertExists()
    }

    @Test
    fun `shows a loading text until weather arrives`() = uiTest {
        showWeather(isLoading = true)
        onNodeWithText("🛰️ Loading...").assertHasNoClickAction()
    }

    @Test
    fun `shows a connection error without cached weather`() = uiTest {
        showWeather(failure = WeatherFailure.Network)
        onNodeWithText("🛜 Connection error").assertHasNoClickAction()
        onAllNodesWithText("Last updated", substring = true).assertCountEquals(0)
    }

    @Test
    fun `shows an API error when the server rejects the city`() = uiTest {
        showWeather(failure = WeatherFailure.Server)
        onNodeWithText("🛜 Couldn't connect to API").assertHasNoClickAction()
    }

    @Test
    fun `shows outdated weather while offline`() = withDeviceZone("Europe/Berlin") {
        uiTest {
            showWeather(report(), failure = WeatherFailure.Network)
            onNodeWithText("☁️ Cloudy +20°C").assertHasClickAction()
            onNodeWithText("Last updated 12:20").assertExists()
        }
    }

    @Test
    fun `an update of another day has its date`() = withDeviceZone("Europe/Berlin") {
        uiTest(language = "de") {
            val app = TestApp(this, start = Instant.parse("2026-10-05T10:00:00Z"))
            showWeather(report(), failure = WeatherFailure.Server, app = app)
            onNodeWithText("Zuletzt aktualisiert 3. Okt., 12:20").assertExists()
        }
    }

    @Test
    fun `shows sunrise, sunset and the moon phase with the extra info`() = uiTest {
        showWeather(report())
        sunChips().assertCountEquals(1)
        onNode(hasText("🌗") and hasText("Last quarter · 53%") and hasStateDescription("Moon phase")).assertExists()
    }

    @Test
    fun `shows the texts in the app language`() = uiTest(language = "de") {
        showWeather(report(lang = "de"))
        onNodeWithText("☁️ Wolkig +20°C").assertExists()
        onNodeWithText("Letztes Viertel · 53%").assertExists()
    }

    @Test
    fun `hides the moon phase when the server does not send it`() = uiTest {
        showWeather(
            report {
                val days = getValue("weather").jsonArray.map { JsonObject(it.jsonObject - "astronomy") }
                JsonObject(this + ("weather" to JsonArray(days)))
            },
        )
        sunChips().assertCountEquals(1)
        onAllNodesWithText("Last quarter", substring = true).assertCountEquals(0)
        onAllNodesWithText("🌗").assertCountEquals(0)
    }

    @Test
    fun `hides the extra info when it is disabled`() = uiTest {
        showWeather(report(), app = TestApp(this, preferences = mapOf("spMoreInfo" to false)))
        sunChips().assertCountEquals(0)
        onAllNodesWithText("Last quarter", substring = true).assertCountEquals(0)
    }

    @Test
    fun `shows only the extra info chosen in the settings`() = uiTest {
        val app = TestApp(this, preferences = mapOf("showSunTimes" to false))
        showWeather(report(), app = app)
        sunChips().assertCountEquals(0)
        onNodeWithText("Last quarter · 53%").assertExists()

        app.container.settings.setShowSunTimes(true)
        app.container.settings.setShowMoonPhase(false)
        waitForIdle()
        sunChips().assertCountEquals(1)
        onAllNodesWithText("Last quarter", substring = true).assertCountEquals(0)
    }

    @Test
    fun `shows sunrise and sunset of a bundled city without a connection`() = uiTest {
        showWeather(failure = WeatherFailure.Network, city = SectionsReference.berlin)
        sunChips().assertCountEquals(1)
    }

    /** Where a custom city is, only its weather tells. */
    @Test
    fun `shows no sun times of a custom city without a connection`() = uiTest {
        val custom = City.fromJson(JsonObject(tokyo.toJson() + ("isCustom" to JsonPrimitive(true))))
        showWeather(failure = WeatherFailure.Network, city = custom)
        sunChips().assertCountEquals(0)
    }

    /** Offline nothing else makes the page draw the weather again. */
    @Test
    fun `shows the moon once the sun has set`() = uiTest {
        // The sun sets at 18:39 in Berlin.
        val app = TestApp(this, start = Instant.parse("2026-10-03T16:00:30Z"))
        showWeather(report { withCurrent("weatherCode" to JsonPrimitive("113")) }, WeatherFailure.Network, app = app)
        onNodeWithText("☀️ Cloudy +20°C").assertExists()

        app.elapsedMillis = 60 * 60_000
        mainClock.advanceTimeBy(1000)
        onNodeWithText("🌙 Cloudy +20°C").assertExists()
    }

    @Test
    fun `a long text shrinks to fit`() = uiTest(Screen.Narrow, fontScale = 2f) {
        val description = JsonObject(mapOf("value" to JsonPrimitive("Patchy light rain with thunder")))
        showWeather(report { withCurrent("weatherDesc" to JsonArray(listOf(description))) })
        val line = onNodeWithText("☁️ Patchy light rain with thunder +20°C").getBoundsInRoot()
        assertTrue("${line.width}", line.width <= 288.dp)
        assertTrue("${line.height}", line.height < 50.dp)
    }
}
