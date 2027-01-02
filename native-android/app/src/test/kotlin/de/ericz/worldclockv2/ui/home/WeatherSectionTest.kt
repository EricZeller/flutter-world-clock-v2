package de.ericz.worldclockv2.ui.home

import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.SectionsReference
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.TextLook
import de.ericz.worldclockv2.testing.assertLooks
import de.ericz.worldclockv2.testing.beforeRoundCorner
import de.ericz.worldclockv2.testing.layoutsOf
import de.ericz.worldclockv2.testing.looksOf
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.resourceText
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareAfter
import de.ericz.worldclockv2.testing.squareBefore
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.ui.theme.bodyText
import de.ericz.worldclockv2.ui.theme.color.onAndroid
import java.time.Duration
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
    private lateinit var colors: ColorScheme

    private fun answer() = Json.parseToJsonElement(resourceText("/fixtures/wttr_berlin_de.json")).jsonObject

    private fun report(lang: String? = null, change: JsonObject.() -> JsonObject = { this }) =
        WeatherReport.fromWttr(answer().change(), fetchedAt, lang)

    /** The answer with [values] in place of those of the current weather. */
    private fun JsonObject.withCurrent(vararg values: Pair<String, JsonElement>): JsonObject {
        val current = getValue("current_condition").jsonArray.first().jsonObject
        return JsonObject(this + ("current_condition" to JsonArray(listOf(JsonObject(current + values)))))
    }

    /** The answer with this [change] of what it says about the moon of each day. */
    private fun JsonObject.withMoon(change: (JsonObject) -> JsonObject): JsonObject {
        val days = getValue("weather").jsonArray.map { day ->
            val astronomy = day.jsonObject.getValue("astronomy").jsonArray.map { change(it.jsonObject) }
            JsonObject(day.jsonObject + ("astronomy" to JsonArray(astronomy)))
        }
        return JsonObject(this + ("weather" to JsonArray(days)))
    }

    private fun AndroidComposeUiTest<ComponentActivity>.showWeather(
        report: WeatherReport? = null,
        failure: WeatherFailure? = null,
        isLoading: Boolean = false,
        city: City = City.Berlin,
        app: TestApp = TestApp(this),
    ) = setAppContent(app) {
        view = LocalView.current
        colors = MaterialTheme.colorScheme
        Box(Modifier.testTag("page").fillMaxSize().background(colors.primaryContainer)) {
            WeatherSection(city, report, failure, isLoading) { opened++ }
        }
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
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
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
        onNodeWithText("Loading...").assertHasNoClickAction()
        val icon = iconBefore("Loading...")
        with(picture("sections/looks-weather-loading", onNodeWithTag("page"))) {
            for (x in 0 until 20) for (y in 0 until 20) {
                assertColor(colors.primaryContainer, icon.left + x.dp, icon.top + y.dp)
            }
        }
    }

    @Test
    fun `shows a connection error without cached weather`() = uiTest {
        showWeather(failure = WeatherFailure.Network)
        onNodeWithText("Connection error").assertHasNoClickAction()
        assertHasIcon("Connection error")
        onAllNodesWithText("Last updated", substring = true).assertCountEquals(0)
    }

    @Test
    fun `shows an API error when the server rejects the city`() = uiTest {
        showWeather(failure = WeatherFailure.Server)
        onNodeWithText("Weather unavailable").assertHasNoClickAction()
        assertHasIcon("Weather unavailable")
    }

    @Test
    fun `shows outdated weather while offline`() = withDeviceZone("Europe/Berlin") {
        uiTest {
            showWeather(report(), failure = WeatherFailure.Network)
            onNodeWithText("☁️ Cloudy +20°C").assertHasClickAction()
            onNodeWithText("Last updated 12:20").assertExists()
            onNodeWithContentDescription("Connection error").assertExists()
        }
    }

    @Test
    fun `says for screen readers what failed`() = uiTest {
        showWeather(report(), failure = WeatherFailure.Server)
        onNodeWithContentDescription("Weather unavailable").assertExists()
    }

    /** Where a failure has its icon. */
    private fun AndroidComposeUiTest<ComponentActivity>.iconBefore(text: String) =
        onNodeWithText(text).getBoundsInRoot().squareBefore(20.dp, gap = 8.dp)

    private fun AndroidComposeUiTest<ComponentActivity>.assertHasIcon(text: String) =
        picture("sections/looks-weather-failed", onNodeWithTag("page"))
            .assertIcon(R.drawable.ic_cloud_off_rounded, colors.onPrimaryContainer, iconBefore(text))

    /** Also one from the future, as after the clock was set back. */
    @Test
    fun `tells how old the weather is from an hour on`() {
        val minutes = Duration.ofMinutes(1)
        for ((age, isOld) in listOf(
            Duration.ZERO to false, Duration.ofHours(1) - minutes to false,
            Duration.ofHours(1) to true, minutes.negated() to true,
        )) uiTest {
            val app = TestApp(this)
            val answer = Json.parseToJsonElement(resourceText("/fixtures/wttr_berlin_de.json")).jsonObject
            showWeather(WeatherReport.fromWttr(answer, app.now - age), isLoading = true, app = app)
            onAllNodesWithText("Last updated", substring = true).assertCountEquals(if (isOld) 1 else 0)
            // Nothing has failed.
            onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertCountEquals(0)
            if (isOld) {
                val icon = onNodeWithText("Last updated", substring = true).getBoundsInRoot().squareBefore(14.dp, 4.dp)
                picture("sections/looks-weather-old", onNodeWithTag("page"))
                    .assertIcon(R.drawable.ic_update_rounded, colors.onPrimaryContainer, icon)
            }
        }
    }

    @Test
    fun `an update of another day has its date`() = withDeviceZone("Europe/Berlin") {
        uiTest(language = "de") {
            val app = TestApp(this, start = Instant.parse("2026-10-05T10:00:00Z"))
            showWeather(report(), failure = WeatherFailure.Server, app = app)
            onNodeWithText("Zuletzt aktualisiert: 3. Okt., 12:20").assertExists()
        }
    }

    @Test
    fun `shows sunrise, sunset and the moon phase with the extra info`() = uiTest {
        showWeather(report())
        sunChips().assertCountEquals(1)
        onNode(hasText("Last quarter · 53%") and hasStateDescription("Moon phase")).assertExists()
        onNodeWithText("🌗", useUnmergedTree = true).assertExists()
        onAllNodesWithText("🌗").assertCountEquals(0)
    }

    @Test
    fun `the chips are side by side in the middle below the weather`() = uiTest {
        showWeather(report())
        val weather = onNodeWithText("☁️ Cloudy +20°C").getBoundsInRoot()
        val sun = onNodeWithText("07:11 – 18:39").getBoundsInRoot()
        val moon = onNodeWithText("Last quarter · 53%").getBoundsInRoot()
        assertEquals(10f, (sun.top - weather.bottom).value, 0.5f)
        assertEquals(8f, (moon.left - sun.right).value, 0.5f)
        assertEquals((weather.left + weather.right).value, (sun.left + moon.right).value, 1f)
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
        onAllNodesWithText("🌗", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `names only the moon phase when nobody says how much of it is lit`() = uiTest {
        showWeather(report { withMoon { JsonObject(it - "moon_illumination") } })
        onNodeWithText("Last quarter").assertExists()
    }

    @Test
    fun `hides a moon phase it does not know`() = uiTest {
        showWeather(report { withMoon { JsonObject(it + ("moon_phase" to JsonPrimitive("Blue Moon"))) } })
        sunChips().assertCountEquals(1)
        onAllNodes(hasStateDescription("Moon phase")).assertCountEquals(0)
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
    fun `shows the sun times of a custom city only with its weather`() = uiTest {
        val custom = City.fromJson(JsonObject(tokyo.toJson() + ("isCustom" to JsonPrimitive(true))))
        var report by mutableStateOf<WeatherReport?>(null)
        setAppContent(TestApp(this)) {
            WeatherSection(custom, report, WeatherFailure.Network, isLoading = false, onClick = {})
        }
        sunChips().assertCountEquals(0)
        report = report()
        waitForIdle()
        sunChips().assertCountEquals(1)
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
    fun `texts, icons and chips look like in the Flutter app`() = withDeviceZone("Europe/Berlin") {
        uiTest {
            showWeather(report(), failure = WeatherFailure.Network)
            val (weather, update, sun) = listOf("☁️ Cloudy +20°C", "Last updated 12:20", "07:11 – 18:39")
            assertLooks(
                weather to TextLook(20f, colors.onPrimaryContainer),
                update to TextLook(13f, colors.onPrimaryContainer),
                sun to TextLook(14f, colors.onPrimaryContainer, FontWeight.Medium),
            )
            assertEquals(listOf(14f), looksOf("🌗").map { it.size })
            fun bounds(text: String) = onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()
            with(picture("sections/looks-weather", onNodeWithTag("page"))) {
                val arrow = bounds(weather).squareAfter(size = 24.dp, gap = 6.dp)
                assertIcon(R.drawable.ic_expand_more_rounded, colors.primary, arrow)
                val cloud = bounds(update).squareBefore(14.dp, gap = 4.dp)
                assertIcon(R.drawable.ic_cloud_off_rounded, colors.onPrimaryContainer, cloud)
                val twilight = bounds(sun).squareBefore(18.dp, gap = 8.dp)
                assertIcon(R.drawable.ic_wb_twilight_rounded, colors.primary, twilight)
                val chip = colors.onPrimaryContainer.copy(alpha = 0.08f).compositeOver(colors.primaryContainer)
                assertCard(onNodeWithText(sun).getBoundsInRoot(), radius = 8.dp, chip, colors.primaryContainer)
            }
        }
    }

    @Test
    fun `the wave of a press has round ends`() = uiTest {
        showWeather(report())
        val line = onNodeWithText("☁️ Cloudy +20°C")
        val corner = (line.getBoundsInRoot().height / 2).beforeRoundCorner()
        line.performTouchInput { down(center) }
        val pictures = List(30) {
            // Android draws the wave, for which the clock of the test does not count.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
            picture("sections/looks-weather-pressed", line)
        }
        pictures.forEach { it.assertColor(colors.primaryContainer, corner - 1.dp, corner - 1.dp) }
        assertTrue(pictures.any { it.colorAt(corner + 2.dp, corner + 2.dp) != colors.primaryContainer })
    }

    /** The weather above the same text by itself, with the font size of the smallest screen and the largest letters. */
    @Test
    fun `the round ends of the wave do not cut off a text of several lines`() {
        val descriptions = listOf(
            "Moderate or heavy rain with thunder",
            "Light rain at times and some thunder",
            "Heavy snow and thunder nearby",
        )
        // Before Android 14 the largest font enlarges the big texts more.
        for (version in listOf(33, 35)) for (description in descriptions) onAndroid(version) {
            uiTest(Screen.Narrow, fontScale = 2f) {
                val weather = "☁️ $description +20°C"
                val answer = JsonObject(mapOf("value" to JsonPrimitive(description)))
                val report = report { withCurrent("weatherDesc" to JsonArray(listOf(answer))) }
                setAppContent(TestApp(this, preferences = mapOf("spMoreInfo" to false))) {
                    colors = MaterialTheme.colorScheme
                    Column(Modifier.testTag("page").background(colors.primaryContainer)) {
                        WeatherSection(City.Berlin, report, failure = null, isLoading = false, onClick = {})
                        Text(
                            weather,
                            Modifier.testTag("alone").width((288 - 2 * 16 - 6 - 24).dp),
                            color = colors.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                            style = bodyText(20f),
                        )
                    }
                }
                val alone = onNodeWithTag("alone").getBoundsInRoot()
                val shown = onAllNodesWithText(weather, useUnmergedTree = true).onFirst().getBoundsInRoot()
                val picture = picture("sections/looks-weather-long-$version", onNodeWithTag("page"))
                assertEquals("Android $version: $description", 0, picture.differentPixels(shown, alone))
            }
        }
    }

    @Test
    fun `long texts wrap in the middle beside their icons`() = uiTest(Screen.Narrow, "fr", fontScale = 2f) {
        val description = JsonObject(mapOf("value" to JsonPrimitive("Patchy light rain with thunder")))
        val app = TestApp(this, start = Instant.parse("2026-10-05T10:00:00Z"))
        showWeather(
            report { withCurrent("weatherDesc" to JsonArray(listOf(description))) }, WeatherFailure.Network, app = app,
        )
        val weather = "☁️ Patchy light rain with thunder +20°C"
        assertEquals("as wide as it may be", 288f, onNodeWithText(weather).getBoundsInRoot().width.value, 0.5f)
        assertEquals("no smaller than elsewhere", 20f, looksOf(weather).single().size, 0.01f)
        val layout = layoutsOf(weather).single()
        assertTrue("${layout.lineCount} lines", layout.lineCount >= 2)
        assertEquals(TextAlign.Center, layout.layoutInput.style.textAlign)

        val text = onNodeWithText(weather, useUnmergedTree = true).getBoundsInRoot()
        val arrow = text.squareAfter(size = 24.dp, gap = 6.dp)
        picture("sections/looks-weather-narrow", onNodeWithTag("page"))
            .assertIcon(R.drawable.ic_expand_more_rounded, colors.primary, arrow)

        // Unlike the weather this line has no space at its sides, also in the Flutter app.
        val updated = onNodeWithText("Dernière mise à jour", substring = true).getBoundsInRoot()
        assertTrue("$updated", updated.right <= 320.dp && updated.height > 50.dp)
        assertEquals("behind its icon", 18f, updated.left.value, 0.5f)
    }
}
