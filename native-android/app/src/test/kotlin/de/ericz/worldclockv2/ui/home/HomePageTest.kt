package de.ericz.worldclockv2.ui.home

import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.cities.isPlaced
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Port of test/pages/home_page_test.dart and of what test/pages/app_shell_test.dart tests of the home page:
 * what it shows of one and of several cities. For the rest see [HomeWeatherTest] and [WidgetTapTest].
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomePageTest : HomePageTesting() {
    // One city

    @Test
    fun `shows Berlin and its weather when nothing is selected`() = uiTest {
        val app = TestApp(this)
        show(app)
        assertShown("Berlin", "Germany, UTC+02:00", "☁️ Cloudy +20°C")
        assertEquals(listOf("https://wttr.in/Berlin?format=j1"), app.wttr.requests.map { "$it" })
        assertEquals("no dots for a single city", 0, count(positionOfCity))
    }

    @Test
    fun `until the favorites are known the page is empty and the widgets are left alone`() = uiTest {
        val app = TestApp(this, preferences = favorites(tokyo, City.Berlin, index = 1))
        val dispatcher = UnconfinedTestDispatcher(mainClock.scheduler)
        val slow = object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                CoroutineScope(dispatcher).launch {
                    delay(1000)
                    block.run()
                }
            }
        }
        val container = AppContainer(
            context = ApplicationProvider.getApplicationContext(),
            http = app.wttr,
            clock = { app.now },
            preferences = app.stored,
            scope = CoroutineScope(dispatcher),
            storage = slow,
        )
        setAppContent(app) {
            CompositionLocalProvider(LocalAppContainer provides container) {
                HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {})
            }
        }
        onNodeWithText("Clocks").assertIsDisplayed()
        assertEquals(0, count(hasText("Berlin")) + count(hasText("Tokyo")) + count(positionOfCity))
        assertEquals(0, app.widgets.updates)
        assertEquals(emptyList<String>(), app.paths)

        mainClock.advanceTimeBy(10_000)
        assertShown("Berlin")
        assertPosition(2, 2)
    }

    @Test
    fun `shows the stored city`() = uiTest {
        val app = TestApp(this, preferences = mapOf(CityRepository.SELECTED_CITY to "${tokyo.toJson()}"))
        show(app)
        assertShown("Tokyo", "Japan, UTC+09:00")
        assertEquals(listOf("/Tokyo"), app.paths)
        assertEquals("no dots for a single city", 0, count(positionOfCity))
    }

    @Test
    fun `shows the country in the app language`() = uiTest(language = "de") {
        show(TestApp(this, preferences = favorites(City.Berlin, tokyo)))
        assertShown("Berlin", "Deutschland, UTC+02:00")
        assertNotShown("Germany")
        swipeToNext()
        assertShown("Tokio", "Japan, UTC+09:00")
    }

    @Test
    fun `shows sunrise, sunset and moon with the extra info`() = uiTest {
        show(TestApp(this))
        assertEquals(1, count(sunTimes))
        assertShown("Last quarter · 53%", "🌗")
    }

    @Test
    fun `shows sunrise and sunset without a connection`() = uiTest {
        // With their coordinates, as the app brings them along.
        val app = TestApp(
            this,
            cities = listOf(LogicData.city("Berlin"), LogicData.city("Tokyo")),
            wttr = FakeWttr(offline = true),
            preferences = favorites(City.Berlin, City.fromJson(JsonObject(tokyo.toJson() + custom))),
        )
        show(app)
        assertEquals(1, count(sunTimes))

        swipeToNext()
        assertShown("Tokyo")
        assertEquals("where a custom city is, only its weather tells", 0, count(sunTimes))
    }

    @Test
    fun `shows the moon phase in the app language`() = uiTest(language = "de") {
        show(TestApp(this))
        assertShown("Letztes Viertel · 53%")
    }

    @Test
    fun `shows the moon of the day in the city`() = uiTest {
        // The answer begins with yesterday, as after midnight in the city.
        show(TestApp(this, wttr = FakeWttr(today = LocalDate.of(2026, 10, 2))))
        assertShown("Waning crescent · 42%")
        onNodeWithText("☁️ Cloudy +20°C").performClick()
        assertShown("2-day forecast")
        assertShown("Waning crescent · 42%", "🌘 Waning crescent · 42%")
    }

    @Test
    fun `shows the name the user gave a city`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin.withLabel("Oma"), tokyo))
        show(app)
        assertShown("Oma", "Berlin, Germany, UTC+02:00")
        assertEquals("only in the line below", 0, count(hasText("Berlin")))
        onNodeWithText("☁️ Cloudy +20°C").performClick()
        waitForIdle()
        assertEquals("on the page and in the forecast", 2, count(hasText("Oma")))
        app.modals.dismissAll()
        waitForIdle()
        tap("Show all cities")
        assertShown("Oma")
        assertEquals(0, count(hasText("Berlin")))
    }

    @Test
    fun `hides the moon phase when wttr_in does not send it`() = uiTest {
        show(TestApp(this, wttr = withoutUvAndMoon()))
        assertEquals(1, count(sunTimes))
        assertNotShown("Last quarter", "🌗")
    }

    @Test
    fun `hides extra info when disabled`() = uiTest {
        show(TestApp(this, preferences = mapOf("spMoreInfo" to false)))
        assertShown("Berlin")
        assertNotShown("Germany", "Time difference", "Last quarter")
        assertEquals(0, count(sunTimes))
    }

    @Test
    fun `uses Fahrenheit and 12h times when configured`() = uiTest {
        show(TestApp(this, preferences = mapOf("useFahrenheit" to true, "use24hr" to false)))
        assertShown("☁️ Cloudy +68°F", "12:20:30 PM")
        assertEquals("the small PM is read with the time", 0, onAllNodes(hasText("PM")).fetchSemanticsNodes().size)
        assertEquals(1, count(textLike("""\d\d:\d\d AM – \d\d:\d\d PM""")))
    }

    @Test
    fun `the clock leaves out the seconds when they are not wanted`() = uiTest {
        show(TestApp(this, preferences = mapOf("showSeconds" to false)))
        assertShown("12:20")
        assertEquals(0, count(textLike("""\d\d:\d\d:\d\d""")))
    }

    @Test
    fun `requests translated weather for the app language`() = uiTest(language = "de") {
        val app = TestApp(this)
        show(app)
        assertEquals(listOf("format=j1&lang=de"), app.wttr.requests.map { it.query })
        assertShown("☁️ Wolkig +20°C")
    }

    @Test
    fun `shows a loading text until weather arrives`() = uiTest {
        val app = TestApp(this)
        app.wttr.hold = CompletableDeferred()
        show(app)
        assertShown("Loading...")
        app.wttr.hold!!.complete(Unit)
        assertShown("☁️ Cloudy +20°C")
    }

    @Test
    fun `shows recent cached weather without downloading`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ZERO)
        show(app)
        assertShown("☁️ Cloudy +20°C")
        assertEquals(emptyList<String>(), app.paths)
    }

    @Test
    fun `shows outdated cached weather while offline`() = uiTest {
        val app = TestApp(this)
        app.cacheWeather(Duration.ofHours(1))
        app.wttr.offline = true
        show(app)
        assertShown("☁️ Cloudy +20°C")
        assertEquals(1, count(hasText("Last updated", substring = true)))
    }

    @Test
    fun `shows a connection error without cached weather`() = uiTest {
        show(TestApp(this, wttr = FakeWttr(offline = true)))
        assertShown("Connection error")
        onNodeWithText("Connection error").performClick()
        assertNotShown("Feels like")
    }

    @Test
    fun `shows an API error when wttr_in rejects the city`() = uiTest {
        show(TestApp(this, wttr = FakeWttr(status = 500)))
        assertShown("Weather unavailable")
    }

    @Test
    fun `a long name shrinks and stays in one line`() = uiTest {
        val city = City.Berlin.withLabel("Großmutter in Kalifornien")
        show(TestApp(this, preferences = favorites(city)))
        val name = onNodeWithText("Großmutter in Kalifornien").getBoundsInRoot()
        val screen = onRoot().getBoundsInRoot().width
        assertEquals("as wide as the page without its padding", screen.value - 32, name.width.value, 1f)
        assertTrue("${name.height} instead of 79 dp", name.height < 60.dp)
    }

    @Test
    fun `nothing moves aside when the digits of the clocks change`() = uiTest {
        // The clocks change soon, and nothing as wide as the page is below the local time.
        val app = TestApp(
            this,
            preferences = favorites(City.Berlin, tokyo) +
                mapOf("showSecondsLocal" to true, "showTimeDiff" to false, "showCalendarWeek" to false),
            start = Instant.parse("2026-10-20T10:20:30Z"),
        )
        show(app)
        for (city in listOf("Berlin", "Tokyo")) {
            val places = List(12) {
                mainClock.advanceTimeBy(1000)
                waitForIdle()
                val texts = onAllNodes(textLike(".*"), useUnmergedTree = true)
                texts.fetchSemanticsNodes().filterIndexed { index, _ -> texts[index].isDisplayed() }
                    .associate { it.config[SemanticsProperties.Text].first().text to it.boundsInRoot.left }
                    .mapKeys { (text) -> text.replace(Regex("""(?<=\d\d:\d\d):\d\d"""), "") }
            }
            assertTrue("${places.first().keys}", places.first().size >= 5 && city in places.first())
            assertEquals(places.take(1), places.distinct())
            swipeToNext()
        }
    }

    @Test
    fun `the clock ticks`() = uiTest {
        val app = TestApp(this)
        show(app)
        val before = app.now.epochSecond
        mainClock.advanceTimeBy(3000)
        val seconds = 30 + app.now.epochSecond - before
        assertTrue("$seconds", seconds in 33..34)
        assertShown("12:20:$seconds")
    }

    // The forecast

    @Test
    fun `tapping the weather opens the forecast`() = uiTest {
        show(TestApp(this))
        onNodeWithText("☁️ Cloudy +20°C").performClick()
        assertShown("Feels like", "60%", "5 km/h", "3-day forecast", "15° / 20°", "13° / 22°")
        assertEquals("now and what it feels like", 2, count(hasText("+20°C")))
        assertShown("0 · low", "🌗 Last quarter · 53%")
        // The days only say it from 3 on.
        assertNotShown("UV 2")
    }

    @Test
    fun `the forecast hides the UV index and moon phase without data`() = uiTest {
        show(TestApp(this, wttr = withoutUvAndMoon()))
        onNodeWithText("☁️ Cloudy +20°C").performClick()
        assertShown("60%", "15° / 20°")
        assertNotShown("UV", "quarter")
    }

    @Test
    fun `an open forecast stays open and as it is`() = uiTest {
        val app = TestApp(this)
        app.size = phone
        show(app)
        onNodeWithText("☁️ Cloudy +20°C").performClick()
        assertShown("Feels like")

        // In another layout, as when a phone is turned, with another report.
        app.wttr.offline = true
        app.size = tablet
        assertShown("Feels like")
        assertEquals("the time of its report", 1, count(hasText("Last updated", substring = true)))
        pass(app, Duration.ofMinutes(15))
        assertEquals("also on the page after a failure", 2, count(hasText("Last updated", substring = true)))
        assertShown("Feels like")
    }

    // Several cities

    @Test
    fun `swiping shows the next city and loads its weather`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork))
        show(app)
        assertShown("Berlin")
        assertPosition(1, 3)

        swipeToNext()
        assertShown("Tokyo", "Japan, UTC+09:00")
        assertNotShown("Berlin")
        assertPosition(2, 3)
        assertEquals("not that of the city after it", listOf("/Berlin", "/Tokyo"), app.paths)
        assertEquals(1L, app.storedIndex)

        swipeToPrevious()
        assertShown("Berlin")
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
        assertEquals(0L, app.storedIndex)
    }

    @Test
    fun `the overview lists all cities and opens the tapped one`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork))
        show(app)
        assertNotShown("Tokyo")

        tap("Show all cities")
        assertShown("Berlin", "Tokyo", "New York")
        assertEquals(0, count(positionOfCity))
        assertEquals("the overview downloads no weather", listOf("/Berlin"), app.paths)
        assertEquals(true, app.stored.values["flutter.homeOverview"])

        onNodeWithText("New York").performClick()
        assertShown("New York", "United States, UTC-04:00")
        assertNotShown("Berlin")
        assertPosition(3, 3)
        assertEquals(listOf("/Berlin", "/New%20York"), app.paths)
        assertEquals(2L, app.storedIndex)
        assertEquals(false, app.stored.values["flutter.homeOverview"])
    }

    @Test
    fun `opens the overview when it was shown last`() = uiTest {
        val app = TestApp(
            this,
            preferences = favorites(City.Berlin, tokyo, index = 1) + ("homeOverview" to true),
        )
        show(app)
        assertShown("Berlin", "Tokyo")

        tap("Show one city")
        assertShown("Tokyo")
        assertNotShown("Berlin")
        assertPosition(2, 2)
    }

    @Test
    fun `behind the overview the weather stays current but the clocks stand still`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        app.cacheWeather(Duration.ofMinutes(14))
        show(app)
        tap("Show all cities")
        assertEquals(0, app.wttr.requests.size)
        pass(app, Duration.ofMinutes(2))
        assertEquals(listOf("/Berlin"), app.paths)

        val hidden = onNodeWithText("Germany, UTC+02:00").assertExists()
        assertTrue(!hidden.isDisplayed())
        assertEquals(
            "the time when the overview was opened, and that in the overview",
            listOf(20, 22),
            onAllNodes(textLike("""12:\d\d(:\d\d)?"""), useUnmergedTree = true).fetchSemanticsNodes()
                .map { it.config[SemanticsProperties.Text].first().text }
                .map { it.substring(3, 5).toInt() }.sorted(),
        )
    }

    @Test
    fun `opens the city shown last`() = uiTest {
        show(TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork, index = 2)))
        assertShown("New York")
        assertPosition(3, 3)
    }

    @Test
    fun `a stored index beyond the list opens the last city`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, index = 7))
        show(app)
        assertShown("Tokyo")
        assertEquals(1L, app.storedIndex)
    }

    @Test
    fun `keeps showing the same city after the list changed`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, index = 1))
        show(app)
        assertShown("Tokyo")
        inAnotherTab {
            app.store { saveFavorites(listOf(newYork, tokyo, City.Berlin)) }
            favoritesRevision++
        }
        assertShown("Tokyo")
        assertPosition(2, 3)
        assertEquals("New York only for the widgets", setOf("/Tokyo", "/Berlin", "/New%20York"), app.paths.toSet())
        assertEquals(3, app.wttr.requests.size)
    }

    @Test
    fun `goes to the stored place when the shown city is no favorite any more`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork, index = 2))
        show(app)
        assertShown("New York")
        inAnotherTab {
            app.store { saveFavorites(listOf(City.Berlin, tokyo)) }
            favoritesRevision++
        }
        assertShown("Tokyo")
        assertPosition(2, 2)
        assertEquals(1L, app.storedIndex)
    }

    @Test
    fun `remembers the shown city after it moved further back`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, index = 1))
        show(app)
        inAnotherTab {
            app.store { saveFavorites(listOf(newYork, place("A"), place("B"), City.Berlin, tokyo)) }
            favoritesRevision++
        }
        assertShown("Tokyo")
        assertPosition(5, 5)
        // The next start opens the same city.
        assertEquals(4L, app.storedIndex)
    }

    // The Dart test does it with the mouse as well, which is for the desktop.
    @Test
    fun `the dots change the city as well`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork, index = 1))
        show(app)
        val content = activity!!.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val view = shadowOf(content.getChildAt(0))
        fun tapAt(fromMiddle: Int) {
            onNode(positionOfCity).performTouchInput { click(Offset(centerX + fromMiddle.dp.toPx(), centerY)) }
            waitForIdle()
        }
        // The dots take 16, 26 and 16 dp, the wide one is that of the shown city.
        tapAt(-21)
        assertShown("Berlin", "Germany, UTC+02:00")
        assertPosition(1, 3)
        assertEquals(0L, app.storedIndex)
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, view.lastHapticFeedbackPerformed())

        tapAt(21)
        assertPosition(3, 3)
        assertEquals(2L, app.storedIndex)
        // Compose also takes a finger beside a small target for one on it.
        tapAt(-31)
        assertPosition(1, 3)
    }

    @Test
    fun `the dots can be hit from 16 dp above to 16 dp below them`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        show(app)
        val dots = onNode(positionOfCity)
        assertEquals(40f, dots.getBoundsInRoot().height.value, 0.5f)
        // The dots take 26 and 16 dp, or the other way round.
        dots.performTouchInput { click(Offset(centerX + 13.dp.toPx(), 1.dp.toPx())) }
        waitForIdle()
        assertPosition(2, 2)
        dots.performTouchInput { click(Offset(centerX - 13.dp.toPx(), height - 1.dp.toPx())) }
        waitForIdle()
        assertPosition(1, 2)
    }

    @Test
    fun `shows the position as text when the dots do not fit`() {
        // Room for 33 dots.
        for (count in listOf(40, 34, 33, 30)) uiTest {
            val app = TestApp(this, preferences = favorites(*Array(count) { place("Place $it") }, index = 2))
            app.size = DpSize(540.dp, 1200.dp)
            show(app)
            assertPosition(3, count)
            // The dots say it only to screen readers.
            val texts = onAllNodes(hasText("3 / $count"), useUnmergedTree = true).fetchSemanticsNodes().size
            assertEquals("$count cities", if (count > 33) 1 else 0, texts)
            assertEquals("said only once", 0, onAllNodes(hasText("3 / $count")).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun `other cities load from a new server once they are shown`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        show(app)
        swipeToNext()
        swipeToPrevious()
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
        inAnotherTab {
            app.container.settings.setWttrServer("https://example.org")
            settingsRevision++
        }
        swipeToNext()
        assertEquals(
            listOf("example.org/Berlin", "example.org/Tokyo"),
            app.wttr.requests.map { it.host + it.path }.drop(2),
        )
    }

    @Test
    fun `beside the rail the overview is 600 dp wide and ends 96 dp above the edge`() = uiTest {
        val list = favorites(*Array(14) { place("Place $it") }) + ("homeOverview" to true)
        val app = TestApp(this, preferences = list)
        app.size = rail
        show(app)
        // The size of the window leaves a few pixels around the page.
        val root = onRoot().fetchSemanticsNode().size
        fun row(city: String) = onNode(hasText(city) and hasClickAction()).fetchSemanticsNode()
        val pixel = row("Place 0").layoutInfo.density.density
        val first = row("Place 0").boundsInRoot
        assertEquals("8 dp below the app bar", 56f + 8, first.top / pixel, 2f)
        assertEquals("in the middle", root.width / 2f, first.center.x, 2f)
        assertEquals(600f, first.width / pixel, 1f)
        repeat(3) {
            onRoot().performTouchInput { swipe(Offset(centerX, width * 0.9f), Offset(centerX, width * 0.3f), 100) }
            waitForIdle()
        }
        assertEquals(96f, (root.height - row("Place 13").boundsInRoot.bottom) / pixel, 2.5f)
    }

    @Test
    fun `the overview leaves its room at the end from 600 dp on`() {
        for ((width, room) in listOf(599.dp to 32f, 600.dp to 96f)) uiTest {
            val list = favorites(*Array(14) { place("Place $it") }) + ("homeOverview" to true)
            val app = TestApp(this, preferences = list)
            app.size = DpSize(width, 840.dp)
            show(app)
            onNode(hasScrollToIndexAction() and isPlaced).performScrollToIndex(13)
            waitForIdle()
            val last = onNode(hasText("Place 13") and hasClickAction()).fetchSemanticsNode()
            val end = onRoot().fetchSemanticsNode().size.height - last.boundsInRoot.bottom
            assertEquals("at $width", room, end / last.layoutInfo.density.density, 2.5f)
        }
    }

    // The list beside the city

    @Test
    fun `wide screens show the list beside the city`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork) + ("homeOverview" to true))
        app.size = tablet
        show(app)
        onNodeWithContentDescription("Show all cities").assertDoesNotExist()
        onNodeWithContentDescription("Show one city").assertDoesNotExist()
        assertShown("Germany, UTC+02:00")
        assertEquals("in the list and on the page", 2, count(hasText("Berlin")))
        val row = onNode(hasText("Berlin") and isSelectable()).assertIsSelected().getBoundsInRoot()
        val page = onNodeWithText("Germany, UTC+02:00").getBoundsInRoot()
        assertTrue("$row $page", row.right <= 400.dp && page.left > 401.dp)

        onNode(hasText("Tokyo") and isSelectable()).performClick()
        assertShown("Japan, UTC+09:00")
        assertNotShown("Germany")
        onNode(hasText("Tokyo") and isSelectable()).assertIsSelected()
        assertEquals(listOf("/Berlin", "/Tokyo"), app.paths)
        assertEquals(1L, app.storedIndex)
    }

    @Test
    fun `the shown city stays when the layout changes`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork))
        app.size = phone
        show(app)
        swipeToNext()
        for (size in listOf(tablet, phone, rail, tablet)) {
            app.size = size
            assertShown("Japan, UTC+09:00")
        }
        onNode(hasText("New York") and isSelectable()).performClick()
        assertShown("United States, UTC-04:00")
        app.size = phone
        assertShown("United States, UTC-04:00")
        assertPosition(3, 3)
    }

    @Test
    fun `the shown city stays when one before it is removed`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork, index = 1))
        app.size = tablet
        show(app)
        inAnotherTab {
            app.store { saveFavorites(listOf(tokyo, newYork)) }
            favoritesRevision++
        }
        assertShown("Japan, UTC+09:00")
        app.size = phone
        assertShown("Japan, UTC+09:00")
        assertPosition(1, 2)
    }

    @Test
    fun `the keyboard does not reach the pages behind the overview`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo) + ("homeOverview" to true))
        lateinit var focus: FocusManager
        lateinit var input: InputModeManager
        setAppContent(app) {
            focus = LocalFocusManager.current
            input = LocalInputModeManager.current
            HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {})
        }
        waitForIdle()
        fun reached() = List(10) {
            focus.moveFocus(FocusDirection.Next)
            waitForIdle()
            val node = onAllNodes(isFocused()).fetchSemanticsNodes().singleOrNull()
            node?.config?.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        }.flatten()
        input.requestInputMode(InputMode.Keyboard)
        val inOverview = reached()
        assertTrue("$inOverview", "Tokyo" in inOverview)
        assertTrue("$inOverview", inOverview.none { "Cloudy" in it })

        app.container.settings.setHomeOverview(false)
        waitForIdle()
        val onPage = reached()
        assertTrue("$onPage", onPage.any { "Cloudy" in it })
    }

    @Test
    fun `the overview button and a chosen city can be felt`() {
        val list = favorites(City.Berlin, tokyo)
        val taps = listOf<Triple<DpSize, Map<String, Any>, SemanticsMatcher>>(
            Triple(phone, list, hasContentDescription("Show all cities")),
            Triple(phone, list + ("homeOverview" to true), hasContentDescription("Show one city")),
            Triple(phone, list + ("homeOverview" to true), hasText("Tokyo") and hasClickAction()),
            Triple(tablet, list, hasText("Tokyo") and isSelectable()),
        )
        for ((size, preferences, button) in taps) uiTest {
            val app = TestApp(this, preferences = preferences)
            app.size = size
            show(app)
            val content = activity!!.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
            val view = shadowOf(content.getChildAt(0))
            assertEquals(-1, view.lastHapticFeedbackPerformed())
            onNode(button).performClick()
            waitForIdle()
            assertEquals(button.description, HapticFeedbackConstants.VIRTUAL_KEY, view.lastHapticFeedbackPerformed())
        }
    }

    // The app bar

    @Test
    fun `a long press on the buttons of the app bar tells what they do`() = uiTest {
        show(TestApp(this, preferences = favorites(City.Berlin, tokyo)))
        fun assertTooltip(label: String) {
            assertNotShown(label)
            onNodeWithContentDescription(label).performTouchInput { longClick() }
            mainClock.advanceTimeBy(300)
            assertEquals(label, 1, count(hasText(label)))
            // It is gone after a while.
            mainClock.advanceTimeBy(5_000)
            assertNotShown(label)
        }
        assertTooltip("Show all cities")
        assertTooltip("Show menu")
        assertNotShown("Tokyo", "About")
        tap("Show all cities")
        assertTooltip("Show one city")
        assertShown("Tokyo")
    }

    @Test
    fun `the menu leads to the page about the app and that back to the clocks`() = uiTest {
        val app = TestApp(this)
        setContent {
            WithDevice(app) {
                WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
            }
        }
        tap("Show menu")
        onNode(hasText("About") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithText("About").assertIsDisplayed()
        tap("Back")
        onNodeWithText("About").assertDoesNotExist()
        assertShown("Germany, UTC+02:00")
    }

    @Test
    fun `shows the address of a link that no app can open`() = uiTest {
        show(TestApp(this))
        shadowOf(activity!!.application).checkActivities(true)
        tap("Show menu")
        onNodeWithText("Report a bug").performClick()
        assertShown("Could not open https://github.com/EricZeller/flutter-world-clock-v2/issues")
    }

    @Test
    fun `screen readers hear the entries of the menu once`() = uiTest {
        show(TestApp(this))
        tap("Show menu")
        for (entry in listOf("About", "Source code", "Report a bug")) {
            onNode(hasText(entry) and hasClickAction()).assertIsDisplayed().assertContentDescriptionEquals()
        }
    }

    @Test
    fun `the app bar is tinted while something is scrolled under it, but not by the pages`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, newYork, place("A"), place("B")))
        app.size = DpSize(480.dp, 400.dp)
        show(app)
        fun bar() = onRoot().captureToImage().toPixelMap()[20, 20]
        fun scroll(x: Float, isUp: Boolean) {
            onRoot().performTouchInput {
                // The page takes the upper part of the screen.
                val bottom = width * (app.size!!.height / app.size!!.width)
                val low = Offset(width * x, bottom * 0.85f)
                val high = Offset(width * x, bottom * 0.35f)
                swipe(if (isUp) low else high, if (isUp) high else low, durationMillis = 300)
            }
            waitForIdle()
        }
        val plain = bar()
        scroll(x = 0.5f, isUp = true)
        assertEquals("not by a page of the pager", plain, bar())

        tap("Show all cities")
        assertEquals(plain, bar())
        scroll(x = 0.5f, isUp = true)
        val tinted = bar()
        assertNotEquals(plain, tinted)
        // As in the Flutter app: nothing else was scrolled since.
        tap("Show one city")
        assertEquals(tinted, bar())

        app.size = DpSize(1024.dp, 400.dp)
        waitForIdle()
        assertEquals(plain, bar())
        scroll(x = 0.8f, isUp = true)
        assertEquals("by the page beside the list", tinted, bar())
        repeat(3) { scroll(x = 0.8f, isUp = false) }
        assertEquals(plain, bar())
        scroll(x = 0.1f, isUp = true)
        assertEquals("by the list", tinted, bar())
    }
}
