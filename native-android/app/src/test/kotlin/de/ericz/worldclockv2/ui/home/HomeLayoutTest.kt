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

    /** Light drizzle in Berlin three minutes ago, and no other report. */
    private val weather = """{"https://wttr.in|${cities[0].weatherZone}|LANGUAGE": {
        "current": {"code": 266, "description": "Light drizzle", "tempC": 5, "tempF": 41, "feelsLikeC": 1,
            "feelsLikeF": 33, "humidity": 92, "windKmph": 22, "windMph": 13, "uvIndex": 0,
            "latitude": 52.517, "longitude": 13.367},
        "days": [], "fetchedAt": "2026-12-28T07:30:00.000"}}"""

    /**
     * Shows the page as it is at 07:33:[second] in Berlin and calls [check]. [top] and [bottom] are what the
     * system bars and the floating bar cover, [start] is the width of the rail.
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
        check: AndroidComposeUiTest<ComponentActivity>.() -> Unit,
    ) = withDeviceZone("Europe/Berlin") {
        uiTest(screen, language, isDark, fontScale) {
            val app = TestApp(
                this,
                cities = LogicData.cities,
                wttr = FakeWttr(offline = true),
                preferences = favorites(*shown.toTypedArray(), index = index) + mapOf(
                    CityRepository.CUSTOM_CITIES to "[${cities.last().toJson()}]",
                    WeatherService.CACHE_KEY to weather.replace("LANGUAGE", language),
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

    private fun AndroidComposeUiTest<ComponentActivity>.assertRowAt(
        city: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ) = assertAt(hasText(city) and hasClickAction(), left, top, right, bottom, useUnmergedTree = false)

    @Test
    fun `phone`() = page("en-light", second = 6, top = 128, bottom = 262) {
        assertAt(hasContentDescription("Show all cities") and hasClickAction(), 11, 139, 137, 265, false)
        assertAt(hasText("World Clock v2"), 350, 165, 730, 238)
        assertAt(hasText("Berlin"), 343, 380, 737, 587)
        assertAt(hasText("Germany, UTC+01:00"), 265, 666, 815, 734)
        assertAt(hasText("07:33:06"), 107, 742, 973, 1042)
        assertAt(hasText("Local time: 07:33:06"), 173, 1372, 907, 1485)
        assertAt(hasContentDescription("City 1 of 6"), 0, 2075, 1080, 2096)
    }

    @Test
    fun `phone, dark and German, with a city that has a name of its own`() =
        page("de-dark-mama", second = 10, top = 128, bottom = 262, language = "de", isDark = true, index = 1) {
            assertAt(hasText("Mama"), 329, 380, 751, 587)
            assertAt(hasText("Honolulu, Vereinigte Staaten, UTC-10:00"), 13, 666, 1067, 734)
            assertAt(hasText("20:33:10"), 137, 742, 943, 1042)
            assertAt(hasText("Lokale Zeit: 07:33:10"), 175, 1372, 905, 1485)
            assertAt(hasContentDescription("Stadt 2 von 6"), 0, 2075, 1080, 2096)
        }

    @Test
    fun `phone, overview`() = page("en-light-overview", second = 17, top = 128, bottom = 262, isOverview = true) {
        assertAt(hasContentDescription("Show one city") and hasClickAction(), 11, 139, 137, 265, false)
        assertRowAt("Berlin", 0, 296, 1080, 477)
        assertRowAt("Mama", 0, 477, 1080, 658)
        assertRowAt("Havana", 0, 658, 1080, 839)
        assertRowAt("Kathmandu", 0, 839, 1080, 1021)
        assertRowAt("Reykjavik", 0, 1021, 1080, 1202)
        assertRowAt("Bergdorf", 0, 1202, 1080, 1383)
    }

    @Test
    fun `phone with the font twice as big`() =
        page("de-font2", second = 7, top = 128, bottom = 276, language = "de", fontScale = 2f) {
            assertAt(hasText("World Clock v2"), 286, 153, 794, 250)
            assertAt(hasText("Berlin"), 325, 380, 755, 606)
            assertAt(hasText("Deutschland, UTC+01:00"), 43, 685, 1037, 797)
            assertAt(hasText("07:33:07"), 105, 800, 975, 1110)
            assertAt(hasContentDescription("Stadt 1 von 6"), 0, 2061, 1080, 2082)
            // 12 dp above the dots, and 16 dp of space below the text.
            assertEndsAt("Tag des Jahres", 2061 - 32 - 42)
        }

    @Test
    fun `phone with the font twice as big, where the line below the name shrinks`() =
        page("de-font2-mama", second = 11, top = 128, bottom = 276, language = "de", fontScale = 2f, index = 1) {
            assertAt(hasText("Mama"), 309, 380, 771, 606)
            assertAt(hasText("Honolulu, Vereinigte Staaten, UTC-10:00"), 0, 685, 1080, 760)
            assertAt(hasText("20:33:11"), 166, 762, 914, 1072)
        }

    @Test
    fun `phone with the font twice as big, overview`() =
        page("de-font2-overview", 20, top = 128, bottom = 276, language = "de", fontScale = 2f, isOverview = true) {
            assertRowAt("Berlin", 0, 296, 1080, 671)
            assertRowAt("Mama", 0, 671, 1080, 1047)
            assertRowAt("Havanna", 0, 1047, 1080, 1422)
            assertRowAt("Kathmandu", 0, 1422, 1080, 1798)
            // 32 dp above the floating bar.
            assertEndsAt("Bergdorf", 2400 - 276 - 84)
        }

    @Test
    fun `phone with a single city, which ends above the floating bar`() =
        page("de-font2-single", 7, top = 128, bottom = 276, language = "de", fontScale = 2f, shown = cities.take(1)) {
            assertEndsAt("Tag des Jahres", 2400 - 276 - 63)
        }

    @Test
    fun `narrow phone, where the clock shrinks`() =
        page("en-320", second = 7, top = 90, bottom = 262, Screen.Narrow) {
            assertAt(hasText("World Clock v2"), 230, 127, 610, 200)
            assertAt(hasText("Berlin"), 223, 342, 617, 549)
            assertAt(hasText("Germany, UTC+01:00"), 145, 628, 695, 696)
            assertAt(hasText("07:33:07"), 0, 705, 840, 1002)
            assertAt(hasContentDescription("City 1 of 6"), 0, 1355, 840, 1376)
        }

    @Test
    fun `narrow phone in French with a bigger font, overview`() =
        page("fr-320-overview", 28, top = 90, bottom = 276, Screen.Narrow, "fr", fontScale = 1.3f, isOverview = true) {
            assertRowAt("Berlin", 0, 258, 840, 612)
            assertRowAt("Mama", 0, 612, 840, 896)
            assertRowAt("La Havane", 0, 896, 840, 1250)
        }

    @Test
    fun `phone in landscape, dark and German`() =
        page("de-land-dark", 8, top = 63, bottom = 63, Screen.Landscape, "de", isDark = true, start = 97.dp) {
            assertAt(hasText("World Clock v2"), 1138, 100, 1517, 173)
            assertAt(hasContentDescription("Menü anzeigen") and hasClickAction(), 2274, 74, 2400, 200, false)
            // Flutter counts the space around the row to it.
            assertAt(hasText("Berlin") and isSelectable(), 255 + 21, 231 + 5, 1147 - 21, 423 - 5, false)
            assertAt(hasText("Mama") and isSelectable(), 255 + 21, 423 + 5, 1147 - 21, 614 - 5, false)
            assertAt(hasText("Deutschland, UTC+01:00"), 1454, 601, 2096, 669)
            assertAt(hasText("07:33:08") and !hasAnyAncestor(isSelectable()), 1342, 677, 2208, 977)
            // 24 and 32 dp above the system bar.
            assertEndsAt("Bergdorf", 1080 - 63 - 63 - 5, x = 0.2f)
            assertEndsAt("Tag des Jahres", 1080 - 63 - 84, x = 0.7f)
        }

    @Test
    fun `tablet`() = page("en-tablet", second = 6, top = 85, bottom = 121, Screen.Tablet, start = 81.dp) {
        fun row(city: String) = hasText(city) and isSelectable()
        assertAt(hasText("World Clock v2"), 1216, 113, 1506, 169)
        assertAt(row("Berlin"), 162 + 16, 213 + 4, 842 - 16, 359 - 4, useUnmergedTree = false)
        assertAt(row("Mama"), 162 + 16, 359 + 4, 842 - 16, 545 - 4, useUnmergedTree = false)
        assertAt(row("Bergdorf"), 162 + 16, 983 + 4, 842 - 16, 1129 - 4, useUnmergedTree = false)
        assertAt(hasText("Germany, UTC+01:00"), 1493, 495, 1911, 547)
    }

    @Test
    fun `tablet, dark and German`() = page(
        "de-tablet-dark", 13, top = 85, bottom = 121, Screen.Tablet, "de", isDark = true, start = 97.dp, index = 1,
    ) {
        assertAt(hasText("World Clock v2"), 1233, 113, 1522, 169)
        assertAt(
            hasText("Mama") and isSelectable(), 194 + 16, 359 + 4, 874 - 16, 505 - 4, useUnmergedTree = false,
        )
        assertAt(hasText("Honolulu, Vereinigte Staaten, UTC-10:00"), 1317, 495, 2120, 547)
        assertAt(hasText("20:33:13") and !hasAnyAncestor(isSelectable()), 1418, 553, 2018, 781)
    }
}
