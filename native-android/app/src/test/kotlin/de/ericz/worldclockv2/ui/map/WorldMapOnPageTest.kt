package de.ericz.worldclockv2.ui.map

import android.content.Context
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.CitiesPage
import de.ericz.worldclockv2.ui.cities.PageTest
import de.ericz.worldclockv2.ui.cities.appBarEnd
import de.ericz.worldclockv2.ui.cities.besideTheList
import de.ericz.worldclockv2.ui.cities.favoriteNames
import de.ericz.worldclockv2.ui.cities.rename
import de.ericz.worldclockv2.ui.cities.showCities
import de.ericz.worldclockv2.ui.cities.tapOnMap
import de.ericz.worldclockv2.ui.cities.window
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the pages make of the map: where it opens and how its cities are called. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldMapOnPageTest {
    @Test
    fun `opens on the first favorite once it is known`() = uiTest {
        val stored = favorites(tokyo, City.Berlin)
        val cities = listOf(City.Berlin, tokyo)
        val app = TestApp(this, cities = cities, preferences = stored, hasSlowStorage = true)
        setAppContent(app) { MapPage(favoritesRevision = 0, onFavoritesChanged = {}) }
        waitForIdle()
        tapOnMap(tokyo, center = tokyo)
        onNodeWithText("Tokyo · 19:20").assertIsDisplayed()
    }

    @Test
    fun `opens on the first favorite beside the list as well, once it is known`() = uiTest(Screen.Tablet) {
        val stored = favorites(tokyo, City.Berlin)
        val app = TestApp(this, cities = listOf(City.Berlin, tokyo), preferences = stored)
        val loading = HeldDispatcher(isHeld = true)
        setAppContent(app) { CitiesPage(favoritesRevision = 0, onFavoritesChanged = {}, computation = loading) }
        waitForIdle()
        assertEquals("not loaded yet", listOf("Berlin"), favoriteNames())

        runOnIdle { loading.isHeld = false }
        waitForIdle()
        assertEquals(listOf("Tokyo", "Berlin"), favoriteNames())
        tapOnMap(tokyo, center = tokyo, left = besideTheList)
        onNodeWithText("Tokyo · 19:20").assertIsDisplayed()
    }

    @Test
    fun `the message of a tapped city beside the list goes after a while and leaves the city marked`() = uiTest(Screen.Tablet) {
        val cairo = LogicData.city("Cairo")
        showCities(TestApp(this, cities = listOf(City.Berlin, cairo)))
        val before = screenshot("map/beside_untouched", window())
        tapOnMap(cairo, center = City.Berlin, left = besideTheList)
        mainClock.advanceTimeBy(3_000)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()
        mainClock.advanceTimeBy(1_600)
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        assertFalse("still marked", screenshot("map/beside_marked", window()).sameAs(before))
    }

    @Test
    fun `calls a city as the user does`() = uiTest(language = "de") {
        val cologne = LogicData.city("Cologne")
        val stored = favorites(cologne.withLabel("Mama und Papa"))
        setAppContent(TestApp(this, cities = listOf(cologne), preferences = stored)) {
            MapPage(favoritesRevision = 0, onFavoritesChanged = {})
        }
        waitForIdle()

        assertMapSays("Mama und Papa", at = cologne)
    }

    /** Beside the list the map stays as it is, and to it the city is the same whatever it is called. */
    @Test
    fun `a new name is on the map at once and goes again`() = uiTest(Screen.Tablet) {
        val cologne = LogicData.city("Cologne")
        showCities(TestApp(this, cities = listOf(cologne), preferences = favorites(cologne)))
        assertMapSays("Cologne", at = cologne, left = besideTheList)
        rename("Cologne", "Mama und Papa")
        assertMapSays("Mama und Papa", at = cologne, left = besideTheList)
        rename("Mama und Papa", "")
        assertMapSays("Cologne", at = cologne, left = besideTheList)
    }

    /** Checks how long the only label on the map is, which has the city [at] in its middle. */
    private fun PageTest.assertMapSays(name: String, at: City, left: Dp = 0.dp) {
        // It ends where its bubble does, the last dark pixel beside the marker.
        val page = window().getUnclippedBoundsInRoot()
        val top = appBarEnd()
        val viewer = MapViewer()
        val size = MapSize((page.width - left).value.toDouble(), (page.height - top).value.toDouble())
        viewer.resize(size, cityPosition(at))
        val marker = viewer.projection.project(cityPosition(at))
        val label = with(density) { (left + (viewer.x + marker.x + 8).toFloat().dp).toPx() }
        val row = with(density) { (top + (viewer.y + marker.y).toFloat().dp).toPx() }.roundToInt()
        val picture = window().captureToImage().toPixelMap()
        val end = (label.roundToInt() until picture.width).last { picture[it, row].red < 0.4f } + 1

        val fonts = createFontFamilyResolver(ApplicationProvider.getApplicationContext<Context>())
        val measurer = TextMeasurer(fonts, LocaleList.current, density, LayoutDirection.Ltr)
        val expected = LabelLayouts(measurer, density).of(name, isSelected = true)
        assertEquals(name, with(density) { expected.size.width + 10.dp.toPx() }, end - label, 2f)
    }
}
