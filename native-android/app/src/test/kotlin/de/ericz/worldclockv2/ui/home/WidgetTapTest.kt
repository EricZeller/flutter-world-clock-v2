package de.ericz.worldclockv2.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Port of test/pages/widget_tap_test.dart as far as the home page is concerned; its shell decides about the rest. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WidgetTapTest : HomePageTesting() {
    @Test
    fun `a tap that starts the app opens its city`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        app.taps.value = "worldclock://favorite/1".toUri()
        show(app)
        assertShown("Japan, UTC+09:00")
        assertNull(app.taps.value)
        assertEquals(1L, app.storedIndex)
        assertEquals("Berlin only for the widgets", setOf("/Tokyo", "/Berlin"), app.paths.toSet())
        // The favorites, their weather, and after the answer for the page.
        assertEquals("the favorites are read once", 3, app.widgets.updates)
    }

    @Test
    fun `a tap shows its city while the app shows another one`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        show(app)
        assertShown("Germany, UTC+02:00")
        fun tapWidget(uri: String) {
            app.taps.value = uri.toUri()
            waitForIdle()
            assertNull(app.taps.value)
        }
        // Also the same twice.
        repeat(2) {
            tapWidget("worldclock://favorite/1")
            assertShown("Japan, UTC+09:00")
        }
        tapWidget("worldclock://widget/7")
        assertShown("Germany, UTC+02:00")
        assertEquals(emptyList<City>(), widgetCities)
    }

    @Test
    fun `a tap leaves the overview`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo) + ("homeOverview" to true))
        show(app)
        assertShown("Berlin", "Tokyo")
        app.taps.value = "worldclock://favorite/1".toUri()
        assertShown("Tokyo", "Japan, UTC+09:00")
        assertNotShown("Berlin")
        assertEquals(false, app.stored.values["flutter.homeOverview"])
    }

    @Test
    fun `a tap on a widget with a city that is no favorite asks for a page of its own`() = uiTest {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(City.Berlin, tokyo),
        )
        val tap = "worldclock://widget/${app.widgets.place()}".toUri()
        app.store { saveWidgetCity(tap.lastPathSegment!!.toInt(), newYork) }
        val list = app.stored.values["flutter.${CityRepository.FAVORITES}"]
        app.taps.value = tap
        show(app)
        assertEquals(listOf(newYork), widgetCities)
        assertShown("Germany, UTC+02:00")
        app.taps.value = tap
        waitForIdle()
        assertEquals(listOf(newYork, newYork), widgetCities)
        assertEquals("the favorites stay", list, app.stored.values["flutter.${CityRepository.FAVORITES}"])
    }

    @Test
    fun `the page of such a city shows it with its weather`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        var backs = 0
        setAppContent(app) { WidgetCityPage(newYork, onBack = { backs++ }) }
        assertShown("World Clock v2", "New York", "United States, UTC-04:00", "☁️ Cloudy +20°C")
        assertEquals(0, count(positionOfCity))
        assertEquals("/New%20York", app.paths.first())
        assertEquals("its answer updates the widgets", "Berlin", app.widgets.current["city"])

        onNodeWithText("☁️ Cloudy +20°C").performClick()
        assertShown("Feels like +20°C")
        app.modals.dismissAll()
        waitForIdle()
        assertNotShown("Feels like")
        tap("Back")
        assertEquals(1, backs)
    }

    @Test
    fun `the page of such a city ends 32 dp above the edge`() = uiTest {
        val app = TestApp(this)
        app.size = DpSize(480.dp, 400.dp)
        setAppContent(app) { WidgetCityPage(newYork, onBack = {}) }
        repeat(3) {
            onRoot().performTouchInput { swipe(Offset(centerX, width * 0.7f), Offset(centerX, width * 0.2f), 100) }
            waitForIdle()
        }
        val pixels = onRoot().fetchSemanticsNode().size.width / 480f
        val last = onNodeWithText("Calendar week").fetchSemanticsNode().boundsInRoot
        assertEquals(400f - 32, last.bottom / pixels, 1f)
    }
}
