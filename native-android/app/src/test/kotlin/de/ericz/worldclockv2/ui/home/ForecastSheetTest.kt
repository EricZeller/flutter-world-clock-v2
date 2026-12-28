package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ForecastSheetTest {
    /** The day in Berlin when the tests take place. */
    private val today = LocalDate.of(2026, 10, 3)
    private val fetchedAt = Instant.parse("2026-10-03T10:20:00Z")

    /** A day of the forecast, counted from today in Berlin. */
    private fun day(offset: Int, rain: Int = 0, snow: Int = 0) = buildJsonObject {
        put("date", "${today.plusDays(offset.toLong())}")
        put("mintempC", "${offset - 10}")
        put("maxtempC", "${offset + 10}")
        putJsonArray("hourly") {
            addJsonObject {
                put("time", "1200")
                put("weatherCode", "326")
                put("chanceofrain", "$rain")
                put("chanceofsnow", "$snow")
            }
        }
    }

    private fun reportOf(vararg days: JsonObject) = WeatherReport.fromWttr(
        buildJsonObject {
            putJsonArray("current_condition") {
                addJsonObject {
                    put("weatherCode", "326")
                    put("temp_C", "-3")
                    put("temp_F", "27")
                }
            }
            put("weather", buildJsonArray { days.forEach(::add) })
        },
        fetchedAt,
    )

    private fun berlinAnswer() = Json.parseToJsonElement(resourceText("/fixtures/wttr_berlin_de.json")).jsonObject

    /** This answer with every entry of the list [key] changed. */
    private fun JsonObject.with(key: String, change: (JsonObject) -> JsonObject) =
        JsonObject(this + (key to JsonArray(getValue(key).jsonArray.map { change(it.jsonObject) })))

    private fun AndroidComposeUiTest<ComponentActivity>.showForecast(
        report: WeatherReport = WeatherReport.fromWttr(berlinAnswer(), fetchedAt),
        city: City = City.Berlin,
        preferences: Map<String, Any> = emptyMap(),
    ) {
        setAppContent(TestApp(this, preferences = preferences)) {
            ForecastSheet(city, report, isOffline = false, onDismiss = {})
        }
        waitForIdle()
    }

    /** The tiles of the days with their texts. Unlike the hours they have the lowest and the highest temperature. */
    private fun AndroidComposeUiTest<ComponentActivity>.days(): List<List<String>> =
        onAllNodes(hasText("° / ", substring = true)).fetchSemanticsNodes().map { node ->
            node.config[SemanticsProperties.Text].map { it.text } +
                node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
        }

    @Test
    fun `leaves out the days that are over in the city`() = uiTest {
        showForecast(reportOf(day(-1), day(0), day(1)))
        onNodeWithText("2-day forecast").assertExists()
        assertEquals(
            listOf(
                listOf("🌨", "Today", "", "-10° / 10°", "Chance of rain 0%"),
                listOf("🌨", "Tomorrow", "", "-9° / 11°", "Chance of rain 0%"),
            ),
            days(),
        )
    }

    @Test
    fun `shows no days of a forecast that is used up`() = uiTest {
        showForecast(reportOf(day(-3), day(-2), day(-1)))
        assertEquals(emptyList<Any>(), days())
        onAllNodesWithText("forecast", substring = true).assertCountEquals(0)
        onAllNodesWithText("Next hours").assertCountEquals(0)
    }

    @Test
    fun `shows the chance of snow where it is higher than that of rain`() = uiTest {
        showForecast(reportOf(day(1, rain = 12, snow = 58), day(2, rain = 34)))
        assertEquals(listOf("Chance of snow 58%", "Chance of rain 34%"), days().map { it.last() })
        onAllNodes(hasContentDescription("12%", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `names the day after tomorrow in the app language`() = uiTest(language = "de") {
        showForecast(reportOf(day(0), day(1), day(2)))
        assertEquals(listOf("Heute", "Morgen", "Montag"), days().map { it[1] })
        onNodeWithText("3-Tage-Vorhersage").assertExists()
    }

    @Test
    fun `shows the weather of now, the hours and the days`() = uiTest {
        showForecast()
        onNodeWithText("Berlin").assertExists()
        // The symbols of the hours and days are part of their tiles.
        onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("☁️"))))
            .assertCountEquals(1)
        onNodeWithText("+20°C").assertExists()
        onNodeWithText("Cloudy").assertExists()
        onNodeWithText("Feels like +20°C").assertExists()
        onNode(hasText("60%") and hasStateDescription("Humidity")).assertExists()
        onNode(hasText("5 km/h") and hasStateDescription("Wind")).assertExists()
        // It is 12:20, so the slot of 12:00 is running.
        onNode(hasText("12:00") and hasText("18°") and hasContentDescription("Chance of rain 18%")).assertExists()
        onAllNodesWithText("09:00").assertCountEquals(0)
        onNodeWithText("3-day forecast").assertExists()
        assertEquals(listOf("15° / 20°", "15° / 21°", "13° / 22°"), days().map { it[3] })
        onNodeWithText("Last updated", substring = true).assertExists()
    }

    @Test
    fun `shows the UV index and the moon phase`() = uiTest {
        showForecast()
        onNode(hasText("UV 0 · low") and hasStateDescription("UV index")).assertExists()
        onNode(hasText("Last quarter · 53%") and hasStateDescription("Moon phase")).assertExists()
        assertEquals(listOf("UV 2 · low", "UV 2 · low", "UV 1 · low"), days().map { it.last() })
    }

    @Test
    fun `hides the UV index and the moon phase without data`() = uiTest {
        val answer = berlinAnswer()
            .with("current_condition") { JsonObject(it - "uvIndex") }
            .with("weather") { day ->
                JsonObject(day - "uvIndex").with("astronomy") { JsonObject(it - "moon_phase" - "moon_illumination") }
            }
        showForecast(WeatherReport.fromWttr(answer, fetchedAt))
        onNodeWithText("60%").assertExists()
        assertEquals("15° / 20°", days().first()[3])
        onAllNodesWithText("UV", substring = true).assertCountEquals(0)
        onAllNodesWithContentDescription("UV", substring = true).assertCountEquals(0)
        onAllNodesWithText("quarter", substring = true).assertCountEquals(0)
    }

    /** It begins at sunset, whatever sunset wttr.in sends. */
    @Test
    fun `shows the moon in the hours after sunset`() = uiTest {
        val clear = "weatherCode" to JsonPrimitive("113")
        val answer = berlinAnswer().with("current_condition") { JsonObject(it + clear) }.with("weather") { day ->
            day.with("hourly") { JsonObject(it + clear) }
                .with("astronomy") { JsonObject(it + ("sunset" to JsonPrimitive("03:00 PM"))) }
        }
        showForecast(WeatherReport.fromWttr(answer, fetchedAt))
        onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString("☀️"))))
            .assertCountEquals(1)
        for ((hour, symbol) in listOf("12:00" to "☀️", "15:00" to "☀️", "18:00" to "☀️", "21:00" to "🌙")) {
            onNode(hasText(hour) and hasText(symbol)).assertExists(hour)
        }
        assertEquals("at midday", listOf("☀️", "☀️", "☀️"), days().map { it.first() })
    }

    @Test
    fun `follows the units and the clock format`() = uiTest {
        showForecast(preferences = mapOf("useFahrenheit" to true, "use24hr" to false))
        onNodeWithText("+68°F").assertExists()
        onNodeWithText("Feels like +68°F").assertExists()
        onNodeWithText("3 mph").assertExists()
        onNodeWithText("12 PM").assertExists()
        onNodeWithText("3 PM").assertExists()
        onNodeWithText("07:11 AM – 06:39 PM").assertExists()
    }

    /** They belong to the weather here and not to the extra info of the page. */
    @Test
    fun `shows the sun and the moon whatever the settings of the page are`() = uiTest {
        showForecast(
            preferences = mapOf("spMoreInfo" to false, "showSunTimes" to false, "showMoonPhase" to false),
        )
        onNodeWithText("07:11 – 18:39").assertExists()
        onNodeWithText("Last quarter · 53%").assertExists()
    }

    @Test
    fun `an own name of the city comes first`() = uiTest {
        showForecast(city = tokyo.withLabel("Mama"))
        onNodeWithText("Mama").assertExists()
        onAllNodesWithText("Tokyo").assertCountEquals(0)
    }

    @Test
    fun `stays as it is when the page gets newer weather`() = uiTest {
        var report by mutableStateOf(reportOf(day(0)))
        setAppContent(TestApp(this)) { ForecastSheet(City.Berlin, report, isOffline = false, onDismiss = {}) }
        onNodeWithText("1-day forecast").assertExists()
        report = reportOf(day(0), day(1), day(2))
        waitForIdle()
        onNodeWithText("1-day forecast").assertExists()
    }

    @Test
    fun `screen readers can close it with the handle`() = uiTest {
        var isDismissed = false
        setAppContent(TestApp(this)) {
            if (!isDismissed) ForecastSheet(City.Berlin, reportOf(day(0)), isOffline = false) { isDismissed = true }
        }
        onNodeWithContentDescription("Dismiss")
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(true, isDismissed)
    }

    /** For the finger the hours scroll sideways, and screen readers find all eight of them. */
    @Test
    fun `the hours scroll sideways`() = uiTest {
        showForecast()
        onAllNodesWithText("09:00").assertCountEquals(0)
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(10_000f, 0f)) }
        waitForIdle()
        onNodeWithText("09:00").assertExists()
    }
}
