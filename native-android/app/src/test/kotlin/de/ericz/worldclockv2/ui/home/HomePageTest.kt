package de.ericz.worldclockv2.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Port of test/pages/home_page_test.dart and of what test/pages/app_shell_test.dart tests of the home page:
 * what it shows of one and of several cities. For the rest see [HomeWeatherTest] and [WidgetTapTest].
 */
@OptIn(ExperimentalTestApi::class)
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
        show(TestApp(this))
        assertShown("Berlin", "Deutschland, UTC+02:00")
        assertNotShown("Germany")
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
        assertEquals(1, count(textLike("""\d\d:\d\d AM – \d\d:\d\d PM""")))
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
        assertShown("🛰️ Loading...")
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
        assertShown("🛜 Connection error")
        onNodeWithText("🛜 Connection error").performClick()
        assertNotShown("Feels like")
    }

    @Test
    fun `shows an API error when wttr_in rejects the city`() = uiTest {
        show(TestApp(this, wttr = FakeWttr(status = 500)))
        assertShown("🛜 Couldn't connect to API")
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
        assertShown("Feels like +20°C", "60%", "5 km/h", "3-day forecast", "15° / 20°", "13° / 22°")
        assertShown("UV 0 · low")
        assertEquals("on the page and in the forecast", 2, count(hasText("Last quarter · 53%")))
        assertEquals(2, count(hasText("UV 2")))
        assertEquals(1, count(hasText("UV 1")))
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
        assertShown("Feels like +20°C")

        // In another layout, as when a phone is turned, with another report.
        app.wttr.offline = true
        app.size = tablet
        assertShown("Feels like +20°C")
        assertEquals("the time of its report", 1, count(hasText("Last updated", substring = true)))
        pass(app, Duration.ofMinutes(15))
        assertEquals("also on the page after a failure", 2, count(hasText("Last updated", substring = true)))
        assertShown("Feels like +20°C")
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
            onAllNodes(textLike("""12:\d\d:\d\d"""), useUnmergedTree = true).fetchSemanticsNodes()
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
        assertTrue("$row $page", row.right <= 340.dp && page.left > 341.dp)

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

    // The app bar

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
