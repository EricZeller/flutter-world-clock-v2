package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.testing.withDeviceZone
import de.ericz.worldclockv2.ui.LocalPageInsets
import java.time.Instant
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home page of one user, compared with where the Flutter app 1.14.1 has its texts and buttons on an
 * emulator with the same data. The numbers are the pixels of its accessibility tree.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HomeLayoutTest {
    private val cities = listOf(
        LogicData.city("Berlin"),
        LogicData.city("Honolulu").withLabel("Mama"),
        LogicData.city("Havana"),
        LogicData.city("Kathmandu"),
        LogicData.city("Reykjavik"),
        City(
            "Bergdorf", "Australia", "Australia/Eucla", "au.webp", "+08:45", "Bergdorf, Australia",
            latitude = -31.7167, longitude = 128.8667, isCustom = true,
        ),
    )

    /** Light drizzle in Berlin at some time before, and no other report. */
    private val weather = """{"https://wttr.in|${cities[0].weatherZone}|LANGUAGE": {
        "current": {"code": 266, "description": "Light drizzle", "tempC": 5, "tempF": 41, "feelsLikeC": 1,
            "feelsLikeF": 33, "humidity": 92, "windKmph": 22, "windMph": 13, "uvIndex": 0,
            "latitude": 52.517, "longitude": 13.367},
        "days": [], "fetchedAt": "2026-12-28TTIME:00.000"}}"""

    /**
     * Shows the page as it is at 07:33:[second] in Berlin with the weather of [weatherTime] and calls [check].
     * [top] and [bottom] are what the system bars and the floating bar cover, [start] is the width of the rail.
     */
    private fun page(
        name: String,
        second: Int,
        top: Int,
        bottom: Int,
        screen: Screen = Screen.Phone,
        language: String = "en",
        isDark: Boolean = false,
        fontScale: Float = 1f,
        start: Dp = 0.dp,
        index: Int = 0,
        isOverview: Boolean = false,
        shown: List<City> = cities,
        weatherTime: String = "07:30",
        check: AndroidComposeUiTest<ComponentActivity>.() -> Unit,
    ) = withDeviceZone("Europe/Berlin") {
        uiTest(screen, language, isDark, fontScale) {
            val app = TestApp(
                this,
                cities = LogicData.cities,
                wttr = FakeWttr(offline = true),
                preferences = favorites(*shown.toTypedArray(), index = index) + mapOf(
                    CityRepository.CUSTOM_CITIES to "[${cities.last().toJson()}]",
                    WeatherService.CACHE_KEY to weather.replace("LANGUAGE", language).replace("TIME", weatherTime),
                    "useCustomColor" to true, "colorIndex" to 8L, "customColor" to 0xFF009688L,
                    "useFahrenheit" to true, "showSecondsLocal" to true, "showDayOfYear" to true,
                    "homeOverview" to isOverview,
                ),
                start = Instant.parse("2026-12-28T06:33:%02d.100Z".format(second)),
            )
            setAppContent(app) {
                CompositionLocalProvider(LocalPageInsets provides WindowInsets(top = top, bottom = bottom)) {
                    Box(Modifier.padding(start = start)) {
                        HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {})
                    }
                }
            }
            waitForIdle()
            screenshot("home/$name")
            check()
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.assertAt(
        matcher: SemanticsMatcher,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        useUnmergedTree: Boolean = true,
    ) {
        val nodes = onAllNodes(matcher, useUnmergedTree)
        val shown = nodes.fetchSemanticsNodes().filterIndexed { index, _ -> nodes[index].isDisplayed() }
        // Buttons can be touched around what they show, as in Flutter.
        val bounds = shown.single().let { if (useUnmergedTree) it.boundsInRoot else it.touchBoundsInRoot }
        val expected = Rect(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
        val isNear = listOf(
            bounds.left - expected.left, bounds.top - expected.top,
            bounds.right - expected.right, bounds.bottom - expected.bottom,
        ).all { abs(it) <= 1.2f * density.density }
        assertTrue("${matcher.description}\n is $bounds\n not $expected", isNear)
    }

    /** Scrolls to the end, where [text] has to be [bottom] pixels from the top. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertEndsAt(text: String, bottom: Int, x: Float = 0.5f) {
        repeat(4) {
            onRoot().performTouchInput {
                swipe(Offset(width * x, height * 0.6f), Offset(width * x, height * 0.2f), durationMillis = 100)
            }
            waitForIdle()
        }
        val end = onAllNodes(hasText(text)).fetchSemanticsNodes().last().boundsInRoot.bottom
        assertEquals("$text at the end", bottom.toFloat(), end, 1.2f * density.density)
    }

    /** A row of the facts at the end of the page. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertFactAt(
        label: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) = assertAt(hasText(label), left, top, right, bottom, useUnmergedTree = false)

    private fun AndroidComposeUiTest<ComponentActivity>.assertRowAt(
        city: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) = assertAt(hasText(city) and hasClickAction(), left, top, right, bottom, useUnmergedTree = false)

    @Test
    fun `phone`() = page("en-light", second = 15, top = 128, bottom = 262, index = 1) {
        assertAt(hasContentDescription("Show all cities") and hasClickAction(), 11, 139, 137, 265, false)
        assertAt(hasText("Clocks"), 453, 162, 627, 241)
        assertAt(hasContentDescription("Show menu") and hasClickAction(), 954, 139, 1080, 265, false)
        assertAt(hasText("Mama"), 329, 380, 751, 587)
        assertAt(hasText("Honolulu, United States, UTC-10:00"), 122, 650, 958, 719)
        assertAt(hasText("20:33:15"), 98, 727, 982, 1026)
        assertAt(hasText("Local time: 07:33:15"), 171, 1367, 909, 1480)
        assertFactAt("Day of year", 79, 1795, 1001, 1889)
        assertAt(hasContentDescription("City 2 of 6"), 0, 2027, 1080, 2132)
    }

    @Test
    fun `phone, another city`() = page("en-light-2", second = 19, top = 128, bottom = 262, index = 2) {
        assertAt(hasText("Havana"), 305, 380, 775, 587)
        assertAt(hasText("Cuba, UTC-04:00"), 328, 650, 752, 719)
        assertAt(hasText("02:33:19"), 101, 727, 979, 1026)
        assertAt(hasContentDescription("City 3 of 6"), 0, 2027, 1080, 2132)
    }

    @Test
    fun `phone, overview`() = page("en-light-overview", second = 23, top = 128, bottom = 262, isOverview = true) {
        assertAt(hasContentDescription("Show one city") and hasClickAction(), 11, 139, 137, 265, false)
        assertRowAt("Berlin", 0, 296, 1080, 477)
        assertRowAt("Mama", 0, 477, 1080, 658)
        assertRowAt("Havana", 0, 658, 1080, 839)
        assertRowAt("Kathmandu", 0, 839, 1080, 1021)
        assertRowAt("Reykjavik", 0, 1021, 1080, 1202)
        assertRowAt("Bergdorf", 0, 1202, 1080, 1383)
    }

    @Test
    fun `phone, dark and German`() =
        page("de-dark", 14, top = 128, bottom = 262, language = "de", isDark = true, weatherTime = "07:18") {
            assertAt(hasText("Berlin"), 343, 380, 737, 587)
            assertAt(hasText("Deutschland, UTC+01:00"), 248, 650, 832, 719)
            assertAt(hasText("07:33:14"), 102, 727, 978, 1026)
            // Below the time of the last answer, as the server cannot be reached.
            assertAt(hasText("Lokale Zeit: 07:33:14"), 161, 1417, 919, 1530)
            assertFactAt("Tag des Jahres", 79, 1845, 1001, 1939)
            assertAt(hasContentDescription("Stadt 1 von 6"), 0, 2027, 1080, 2132)
        }

    @Test
    fun `phone, dark and German, with a city that has a name of its own`() =
        page("de-dark-mama", second = 22, top = 128, bottom = 262, language = "de", isDark = true, index = 1) {
            assertAt(hasText("Mama"), 329, 380, 751, 587)
            assertAt(hasText("Honolulu, Vereinigte Staaten, UTC-10:00"), 64, 650, 1016, 719)
            assertAt(hasText("20:33:22"), 98, 727, 982, 1026)
            assertAt(hasText("Lokale Zeit: 07:33:22"), 161, 1367, 919, 1480)
            assertAt(hasContentDescription("Stadt 2 von 6"), 0, 2027, 1080, 2132)
        }

    @Test
    fun `phone with a single city, which ends above the floating bar`() =
        page("en-light-single", 7, top = 128, bottom = 262, fontScale = 2f, shown = cities.take(1)) {
            assertEndsAt("Day of year", 2400 - 262 - 63)
        }

    @Test
    fun `narrow phone with the font twice as big`() =
        page("en-320-font2", second = 11, top = 90, bottom = 276, Screen.Narrow, fontScale = 2f) {
            assertAt(hasText("Clocks"), 304, 110, 536, 217)
            assertAt(hasText("Berlin"), 205, 342, 635, 568)
            assertAt(hasText("Germany, UTC+01:00"), 63, 631, 777, 857)
            assertAt(hasText("07:33:11"), 42, 884, 798, 1144)
            assertAt(hasContentDescription("City 1 of 6"), 0, 1294, 840, 1399)
            // 16 dp of space above the dots.
            assertEndsAt("Day of year", 1294 - 42)
        }

    @Test
    fun `narrow phone with the font twice as big, where the clock shrinks more`() =
        page("en-320-font2-mama", second = 17, top = 90, bottom = 276, Screen.Narrow, fontScale = 2f, index = 1) {
            assertAt(hasText("Mama"), 189, 342, 651, 568)
            assertAt(hasText("Honolulu, United States, UTC-10:00"), 63, 631, 777, 857)
            assertAt(hasText("20:33:17"), 42, 885, 798, 1143)
        }

    @Test
    fun `narrow phone with the font twice as big, overview`() =
        page("en-320-font2-overview", 23, top = 90, bottom = 276, Screen.Narrow, fontScale = 2f, isOverview = true) {
            assertRowAt("Berlin", 0, 258, 840, 633)
            assertRowAt("Mama", 0, 633, 840, 1106)
            assertRowAt("Havana", 0, 1106, 840, 1481)
            // 32 dp above the floating bar.
            assertEndsAt("Bergdorf", 1680 - 276 - 84)
        }

    @Test
    fun `window between phone and tablet`() =
        page("en-700", second = 11, top = 126, bottom = 158, Screen.Medium, start = 81.dp) {
            assertAt(hasContentDescription("Show all cities") and hasClickAction(), 223, 137, 349, 263, false)
            assertAt(hasText("Clocks"), 939, 160, 1112, 239)
            assertAt(hasContentDescription("Show menu") and hasClickAction(), 1712, 137, 1838, 263, false)
            assertAt(hasText("Berlin"), 829, 378, 1222, 585)
            assertAt(hasText("Germany, UTC+01:00"), 774, 648, 1276, 717)
            assertAt(hasText("07:33:11"), 587, 725, 1464, 1024)
            assertAt(hasText("Local time: 07:33:11"), 656, 1365, 1395, 1478)
            assertFactAt("Day of year", 563, 1793, 1487, 1887)
            assertAt(hasContentDescription("City 1 of 6"), 213, 2094, 1838, 2199)
        }

    @Test
    fun `window between phone and tablet, overview`() =
        page("en-700-overview", 17, top = 126, bottom = 158, Screen.Medium, start = 81.dp, isOverview = true) {
            assertRowAt("Berlin", 238, 294, 1813, 475)
            assertRowAt("Mama", 238, 475, 1813, 656)
            assertRowAt("Bergdorf", 238, 1200, 1813, 1381)
        }

    @Test
    fun `phone in landscape`() =
        page("en-land", second = 11, top = 63, bottom = 63, Screen.Landscape, start = 81.dp) {
            assertAt(hasText("Clocks"), 1220, 97, 1393, 176)
            assertAt(hasContentDescription("Show menu") and hasClickAction(), 2274, 74, 2400, 200, false)
            // Flutter counts the space around the row to it.
            assertAt(hasText("Berlin") and isSelectable(), 213 + 21, 231 + 5, 1263 - 21, 423 - 5, false)
            assertAt(hasText("Mama") and isSelectable(), 213 + 21, 423 + 5, 1263 - 21, 614 - 5, false)
            assertAt(hasText("Berlin") and !hasAnyAncestor(isSelectable()), 1689, 210, 1976, 360)
            assertAt(hasText("Germany, UTC+01:00"), 1582, 360, 2084, 428)
            assertAt(hasText("07:33:11"), 1494, 428, 2171, 659)
            // 24 and 32 dp above the system bar.
            assertEndsAt("Bergdorf", 1080 - 63 - 63 - 5, x = 0.2f)
            assertEndsAt("Day of year", 1080 - 63 - 84, x = 0.7f)
        }

    @Test
    fun `phone in landscape, with a longer line below the name`() =
        page("en-land-mama", second = 17, top = 63, bottom = 63, Screen.Landscape, start = 81.dp, index = 1) {
            assertAt(hasText("Mama") and !hasAnyAncestor(isSelectable()), 1679, 210, 1986, 360)
            assertAt(hasText("Honolulu, United States, UTC-10:00"), 1415, 360, 2250, 428)
            assertAt(hasText("20:33:17"), 1492, 428, 2174, 659)
        }

    @Test
    fun `tablet`() = page("en-tablet", second = 12, top = 85, bottom = 121, Screen.Tablet, start = 81.dp) {
        fun row(city: String) = hasText(city) and isSelectable()
        assertAt(hasText("Clocks"), 1295, 111, 1427, 171)
        assertAt(hasContentDescription("Show menu") and hasClickAction(), 2464, 93, 2560, 189, false)
        assertAt(row("Berlin"), 162 + 16, 213 + 4, 962 - 16, 359 - 4, useUnmergedTree = false)
        assertAt(row("Mama"), 162 + 16, 359 + 4, 962 - 16, 505 - 4, useUnmergedTree = false)
        assertAt(row("Bergdorf"), 162 + 16, 943 + 4, 962 - 16, 1089 - 4, useUnmergedTree = false)
        assertAt(hasText("Berlin") and !hasAnyAncestor(isSelectable()), 1612, 277, 1912, 435)
        assertAt(hasText("Germany, UTC+01:00"), 1571, 483, 1953, 535)
        assertAt(hasText("07:33:12"), 1428, 541, 2096, 769)
        assertAt(hasText("Local time: 07:33:12"), 1481, 1029, 2043, 1115)
        assertFactAt("Day of year", 1410, 1355, 2114, 1427)
    }

    @Test
    fun `tablet, with a city that has a name of its own`() =
        page("en-tablet-mama", 18, top = 85, bottom = 121, Screen.Tablet, start = 81.dp, index = 1) {
            assertAt(hasText("Mama") and !hasAnyAncestor(isSelectable()), 1601, 277, 1923, 435)
            assertAt(hasText("Honolulu, United States, UTC-10:00"), 1444, 483, 2080, 535)
            assertAt(hasText("20:33:18"), 1425, 541, 2099, 769)
            assertAt(hasText("Local time: 07:33:18"), 1481, 1029, 2043, 1115)
        }
}
