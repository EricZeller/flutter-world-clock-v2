package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeWithVelocity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.widget.WidgetPreferences
import java.time.Duration
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals

/** The home page and what the shell around it tells it, for the tests of it. */
@OptIn(ExperimentalTestApi::class)
abstract class HomePageTesting {
    protected val phone = DpSize(480.dp, 840.dp)
    protected val rail = DpSize(700.dp, 840.dp)
    protected val tablet = DpSize(1024.dp, 768.dp)

    // What the shell tells the page.
    protected var isTabShown by mutableStateOf(true)
    protected var favoritesRevision by mutableIntStateOf(0)
    protected var settingsRevision by mutableIntStateOf(0)
    protected val widgetCities = mutableListOf<City>()

    protected fun AndroidComposeUiTest<ComponentActivity>.show(app: TestApp) {
        setAppContent(app) {
            CompositionLocalProvider(LocalPageActive provides isTabShown) {
                HomePage(app.taps, favoritesRevision, settingsRevision, { widgetCities += it }, onShowAbout = {})
            }
        }
        waitForIdle()
    }

    /** How many texts or descriptions like that are on screen; pages behind the overview are not. */
    protected fun AndroidComposeUiTest<ComponentActivity>.count(matcher: SemanticsMatcher): Int {
        val nodes = onAllNodes(matcher, useUnmergedTree = true)
        return nodes.fetchSemanticsNodes().indices.count { nodes[it].isDisplayed() }
    }

    protected fun AndroidComposeUiTest<ComponentActivity>.assertShown(vararg texts: String) {
        waitForIdle()
        for (text in texts) assertEquals(text, 1, count(hasText(text)))
    }

    protected fun AndroidComposeUiTest<ComponentActivity>.assertNotShown(vararg texts: String) {
        waitForIdle()
        for (text in texts) assertEquals(text, 0, count(hasText(text, substring = true)))
    }

    protected fun AndroidComposeUiTest<ComponentActivity>.assertPosition(index: Int, count: Int) =
        onNodeWithContentDescription("City $index of $count").assertIsDisplayed()

    protected fun AndroidComposeUiTest<ComponentActivity>.pullDown() {
        onRoot().performTouchInput {
            swipe(Offset(centerX, height * 0.3f), Offset(centerX, height * 0.8f), durationMillis = 400)
        }
        waitForIdle()
    }

    /** As `tester.fling` of the Dart tests. A harder one would swing into the page after next, there as well. */
    protected fun AndroidComposeUiTest<ComponentActivity>.fling(distance: Dp) {
        onRoot().performTouchInput {
            val start = Offset(centerX - distance.toPx() / 2, centerY)
            swipeWithVelocity(start, start + Offset(distance.toPx(), 0f), endVelocity = 1000.dp.toPx())
        }
        waitForIdle()
    }

    protected fun AndroidComposeUiTest<ComponentActivity>.swipeToNext() = fling((-300).dp)

    protected fun AndroidComposeUiTest<ComponentActivity>.swipeToPrevious() = fling(300.dp)

    protected fun AndroidComposeUiTest<ComponentActivity>.tap(description: String) {
        onNodeWithContentDescription(description).performClick()
        waitForIdle()
    }

    /** Leaves the clocks for another tab, does something there and returns. */
    protected fun AndroidComposeUiTest<ComponentActivity>.inAnotherTab(change: () -> Unit) {
        isTabShown = false
        waitForIdle()
        change()
        waitForIdle()
        isTabShown = true
        waitForIdle()
    }

    protected fun AndroidComposeUiTest<ComponentActivity>.returnToApp(app: TestApp) {
        app.leave()
        app.comeBack()
        waitForIdle()
    }

    /** Lets time pass, with the check for due weather at the end. */
    protected fun AndroidComposeUiTest<ComponentActivity>.pass(app: TestApp, time: Duration) {
        app.elapsedMillis += time.toMillis()
        mainClock.advanceTimeBy(CityWeather.CHECK_INTERVAL_MILLIS)
        waitForIdle()
    }

    protected val TestApp.paths get() = wttr.requests.map { it.path }
    protected val TestApp.hosts get() = wttr.requests.map { it.host }
    protected val TestApp.storedIndex get() = stored.values["flutter.currentCityIndex"]

    /** Stores a report of the weather [age] ago. */
    protected fun TestApp.cacheWeather(age: Duration, zone: String = "Berlin", lang: String? = null) {
        elapsedMillis -= age.toMillis()
        container.scope.launch { container.weather.refresh(WeatherRequest(Settings.DEFAULT_WTTR_SERVER, zone, lang)) }
        elapsedMillis += age.toMillis()
        wttr.requests.clear()
    }

    /** What a widget shows until the forecast begins: icon, temperature and text. */
    protected fun TestApp.widgetWeather(widgetId: Int? = null): List<String?> {
        val stored = widgets.current[WidgetPreferences.forWidget("weather", widgetId)] as String
        val part = StrictJson.parseToJsonElement(stored).jsonArray.first().jsonObject
        return listOf(part["icon"].string, part["temperature"].string, part["text"].string)
    }

    /** Answers like those of servers that send neither the UV index nor the phase of the moon. */
    protected fun withoutUvAndMoon(): FakeWttr {
        fun JsonObject.mapEach(key: String, change: (JsonObject) -> JsonObject) =
            JsonObject(this + (key to JsonArray(getValue(key).jsonArray.map { change(it.jsonObject) })))

        val answer = StrictJson.parseToJsonElement(FakeWttr().body).jsonObject
            .mapEach("current_condition") { JsonObject(it - "uvIndex") }
            .mapEach("weather") { day ->
                JsonObject(day - "uvIndex")
                    .mapEach("astronomy") { JsonObject(it - "moon_phase" - "moon_illumination") }
            }
        return FakeWttr(body = "$answer")
    }

    protected fun textLike(pattern: String) = SemanticsMatcher("text like $pattern") { node ->
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty()
        texts.any { it.text.matches(Regex(pattern)) }
    }

    /** Sunrise and sunset of a day, whatever their icon. */
    protected val sunTimes = textLike("""\d\d:\d\d – \d\d:\d\d""")

    protected val positionOfCity = SemanticsMatcher("position of the city") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            .any { it.startsWith("City ") && " of " in it }
    }

    protected val custom = "isCustom" to JsonPrimitive(true)

    protected fun place(name: String) = City(name, "", "Europe/Berlin", "", "+02:00", name, isCustom = true)
}
