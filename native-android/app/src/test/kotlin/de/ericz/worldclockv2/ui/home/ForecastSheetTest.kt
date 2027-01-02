package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.TextLook
import de.ericz.worldclockv2.testing.assertLooks
import de.ericz.worldclockv2.testing.layoutsOf
import de.ericz.worldclockv2.testing.looksOf
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareBefore
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.ui.theme.AppFont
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ForecastSheetTest {
    /** The day in Berlin when the tests take place. */
    private val today = LocalDate.of(2026, 10, 3)
    private val fetchedAt = Instant.parse("2026-10-03T10:20:00Z")
    private lateinit var colors: ColorScheme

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
        isOffline: Boolean = false,
    ) {
        setAppContent(TestApp(this, preferences = preferences)) {
            colors = MaterialTheme.colorScheme
            ForecastSheet(city, report, isOffline, onDismiss = {})
        }
        waitForIdle()
    }

    /** The bounds of the first text that says [text], without what is around it. */
    private fun AndroidComposeUiTest<ComponentActivity>.boundsOf(text: String) =
        onAllNodesWithText(text, substring = true, useUnmergedTree = true).onFirst().getBoundsInRoot()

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
    fun `a day without hours has no weather of its own`() = uiTest {
        showForecast(reportOf(JsonObject(day(0) + ("hourly" to JsonArray(emptyList()))), day(1)))
        assertEquals(listOf("✨", "Today", "-10° / 10°", "Chance of rain 0%"), days().first())
        val (today, tomorrow) = listOf("Today", "Tomorrow").map { onNodeWithText(it).getBoundsInRoot().height.value }
        assertEquals("one line", 56f, today, 0.5f)
        assertEquals("two lines", 72f, tomorrow, 0.5f)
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
        // It says itself what it is.
        onNode(hasText("Feels like +20°C") and SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assertExists()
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
    fun `says for a custom city where its weather is from`() {
        val place = buildJsonObject {
            put("latitude", "51.5")
            put("longitude", "10.5")
            putJsonArray("areaName") { addJsonObject { put("value", "Steinrode") } }
        }
        val report = WeatherReport.fromWttr(
            JsonObject(berlinAnswer() + ("nearest_area" to JsonArray(listOf(place)))), fetchedAt,
        )
        for (isCustom in listOf(true, false)) uiTest {
            showForecast(
                report,
                City("Hamburgg", "Germany", "Europe/Berlin", "de.webp", "+02:00", "Hamburgg", isCustom = isCustom),
            )
            onAllNodesWithText("Weather for Steinrode").assertCountEquals(if (isCustom) 1 else 0)
            // Those of the place that was found, or of the time zone.
            onAllNodesWithText(" – ", substring = true).assertCountEquals(1)
        }
    }

    @Test
    fun `an own name of the city comes first`() = uiTest {
        showForecast(city = tokyo.withLabel("Mama"))
        onNodeWithText("Mama").assertExists()
        onAllNodesWithText("Tokyo").assertCountEquals(0)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a long name of the city breaks after a hyphen`() = uiTest(Screen.Narrow, fontScale = 2f) {
        showForecast(city = tokyo.withLabel("Frankfurt-Sachsenhausen"))
        val layout = layoutsOf("Frankfurt-Sachsenhausen").single()
        val lines = List(layout.lineCount) {
            layout.layoutInput.text.substring(layout.getLineStart(it), layout.getLineEnd(it)).replace("\u200B", "")
        }
        assertEquals(listOf("Frankfurt-", "Sachsenhausen"), lines)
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

    @Test
    fun `a keyboard scrolls to the days below the edge`() = uiTest(Screen.Landscape) {
        showForecast()
        fun scrolled() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        fun press(key: Key) {
            onNode(isDialog()).performKeyInput { pressKey(key) }
            waitForIdle()
        }
        assertEquals(0f, scrolled(), 0f)
        press(Key.PageDown)
        assertTrue("${scrolled()}", scrolled() > with(density) { 100.dp.toPx() })
        press(Key.PageUp)
        assertEquals("but for rounding", 0f, scrolled(), 2f)
    }

    @Test
    fun `eight hours scroll sideways`() = uiTest {
        showForecast()
        fun hours() = onAllNodes(hasText(":00", substring = true)).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.left }
            .map { it.config[SemanticsProperties.Text].first().text }
        val first = hours()
        assertFalse("$first", "09:00" in first)
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> assertTrue(scroll(10_000f, 0f)) }
        waitForIdle()
        assertEquals(
            listOf("12:00", "15:00", "18:00", "21:00", "00:00", "03:00", "06:00", "09:00"),
            (first + hours()).distinct(),
        )
    }

    @Test
    fun `a long press on an hour describes its weather`() = uiTest {
        showForecast()
        val hour = onNode(hasText("12:00") and hasStateDescription("Overcast"))
        onAllNodes(hasText("Overcast") and hasAnyAncestor(isPopup())).assertCountEquals(0)
        hour.performTouchInput { longClick() }
        waitForIdle()
        onAllNodes(hasText("Overcast") and hasAnyAncestor(isPopup())).assertCountEquals(1)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `texts, icons and cards look like in the Flutter app`() = withDeviceZone("Europe/Berlin") {
        uiTest {
            showForecast()
            val title = TextLook(16f, colors.onSurface, FontWeight.Medium)
            val temperature = TextLook(16f, colors.onPrimaryContainer, FontWeight.SemiBold)
            val fact = TextLook(12f, colors.primary, FontWeight.SemiBold)
            assertLooks(
                "Berlin" to TextLook(28f, colors.onSurface, font = AppFont.Pacifico),
                "+20°C" to TextLook(36f, colors.onSurface),
                "Cloudy" to title,
                "60%" to TextLook(14f, colors.onPrimaryContainer, FontWeight.Medium),
                "Next hours" to title,
                "12:00" to TextLook(12f, colors.onSurface, FontWeight.Medium),
                "18°" to temperature,
                "18%" to fact,
                "3-day forecast" to title,
                "Today" to TextLook(16f, colors.onPrimaryContainer, FontWeight.Bold),
                "Overcast" to TextLook(14f, colors.onPrimaryContainer),
                "15° / 20°" to temperature,
                "UV 2" to fact,
                "Last updated 12:20" to TextLook(12f, colors.onSurfaceVariant),
            )
            assertEquals("now, hours and days", listOf(48f, 24f, 28f), looksOf("☁️").map { it.size }.distinct())

            with(picture("sections/looks-forecast", onNode(isDialog()))) {
                val chips = mapOf(
                    "Feels like +20°C" to R.drawable.ic_thermostat_rounded,
                    "60%" to R.drawable.ic_water_drop_outlined,
                    "5 km/h" to R.drawable.ic_air_rounded,
                    "UV 0 · low" to R.drawable.ic_wb_sunny_rounded,
                    "07:11 – 18:39" to R.drawable.ic_wb_twilight_rounded,
                )
                for ((text, icon) in chips) {
                    assertIcon(icon, colors.primary, boundsOf(text).squareBefore(18.dp, gap = 8.dp))
                }
                assertIcon(R.drawable.ic_umbrella_rounded, colors.primary, boundsOf("18%").squareBefore(12.dp, 2.dp))
                assertIcon(R.drawable.ic_wb_sunny_rounded, colors.primary, boundsOf("UV 2").squareBefore(12.dp, 2.dp))
                val updated = boundsOf("Last updated").squareBefore(14.dp, gap = 4.dp)
                assertIcon(R.drawable.ic_update_rounded, colors.onSurfaceVariant, updated)

                val ground = colors.surfaceContainerLow
                val hour = onNodeWithText("12:00").getBoundsInRoot()
                assertCard(hour, radius = 16.dp, colors.primaryContainer, ground)
                val (first, last) = listOf("Today", "Monday").map { onNodeWithText(it).getBoundsInRoot() }
                val days = DpRect(first.left, first.top, last.right, last.bottom)
                assertCard(days, radius = 12.dp, colors.primaryContainer, ground)
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `snow and a lost connection have icons of their own`() = uiTest {
        showForecast(reportOf(day(1, snow = 58)), isOffline = true)
        with(picture("sections/looks-forecast-snow", onNode(isDialog()))) {
            assertIcon(R.drawable.ic_ac_unit_rounded, colors.primary, boundsOf("58%").squareBefore(12.dp, gap = 2.dp))
            val updated = boundsOf("Last updated").squareBefore(14.dp, gap = 4.dp)
            assertIcon(R.drawable.ic_cloud_off_rounded, colors.onSurfaceVariant, updated)
        }
    }
}
