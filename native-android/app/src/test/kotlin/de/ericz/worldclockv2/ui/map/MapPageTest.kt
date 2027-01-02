package de.ericz.worldclockv2.ui.map

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.PageTest
import de.ericz.worldclockv2.ui.cities.tapOnMap
import de.ericz.worldclockv2.ui.cities.window
import de.ericz.worldclockv2.ui.components.LocalPageActive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tab with the map. The Flutter app has no tests of it. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapPageTest {
    private val cairo = City(
        "Cairo", "Egypt", "Africa/Cairo", "eg.webp", "+03:00", "Cairo", latitude = 30.04, longitude = 31.24,
    )
    private var revision by mutableIntStateOf(0)
    private var changes = 0

    private fun PageTest.showMap(app: TestApp) {
        setAppContent(app) { MapPage(revision, onFavoritesChanged = { changes++ }) }
        waitForIdle()
    }

    @Test
    fun `a tapped city is added on request only`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        showMap(app)
        tapOnMap(cairo, center = City.Berlin)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()
        assertEquals("the tap alone adds nothing", listOf(City.Berlin), app.container.cities.loadFavorites())

        onNodeWithText("Add").performClick()
        waitForIdle()
        assertEquals(listOf(City.Berlin, cairo), app.container.cities.loadFavorites())
        assertEquals(1, changes)
        onNodeWithText("Cairo added · 13:20").assertIsDisplayed()
        mainClock.advanceTimeBy(4_600)
        onAllNodesWithText("Cairo added · 13:20").assertCountEquals(0)

        tapOnMap(cairo, center = City.Berlin)
        onNodeWithText("Remove").performClick()
        waitForIdle()
        assertEquals(listOf(City.Berlin), app.container.cities.loadFavorites())
        onNodeWithText("Cairo removed · 13:20").assertIsDisplayed()
    }

    @Test
    fun `the message of a tapped city goes after a while and leaves the city marked`() = uiTest {
        showMap(TestApp(this, cities = listOf(City.Berlin, cairo)))
        val before = screenshot("map/untouched", window())
        tapOnMap(cairo, center = City.Berlin)
        mainClock.advanceTimeBy(3_000)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()
        mainClock.advanceTimeBy(1_600)
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        assertFalse("still marked", screenshot("map/marked", window()).sameAs(before))
    }

    @Test
    fun `the last city stays`() = uiTest {
        showMap(TestApp(this, cities = listOf(City.Berlin, cairo)))
        tapOnMap(cairo, center = City.Berlin)
        tapOnMap(City.Berlin, center = City.Berlin)
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        onNodeWithText("Remove").performClick()
        onNodeWithText("At least one city must stay").assertIsDisplayed()
        assertEquals(0, changes)
    }

    @Test
    fun `what another tab changed is shown and takes back the tapped city`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        showMap(app)
        tapOnMap(cairo, center = City.Berlin)
        app.store { saveFavorites(listOf(City.Berlin, cairo)) }
        revision++
        waitForIdle()
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        tapOnMap(cairo, center = City.Berlin)
        onNodeWithText("Remove").assertIsDisplayed()
    }

    @Test
    fun `a city of the user's own is added as a favorite, without a message or moving the map`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        showMap(app)
        tapOnMap(cairo, center = City.Berlin)
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        val fields = onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))
        fields[0].performTextInput("Cabin")
        fields[1].performTextInput("Germany")
        waitForIdle()
        onNode(hasText("Germany") and hasClickAction() and !hasSetTextAction()).performClick()
        waitForIdle()
        onNode(hasText("Add") and hasClickAction() and hasAnyAncestor(isDialog())).assertIsEnabled().performClick()
        waitForIdle()
        assertEquals(listOf("Berlin", "Cabin"), app.container.cities.loadFavorites().map { it.name })
        assertEquals(listOf("Cabin"), app.container.cities.loadCustomCities().map { it.name })
        assertEquals(1, changes)

        onAllNodes(hasText("Cabin", substring = true)).assertCountEquals(0)
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        tapOnMap(cairo, center = City.Berlin)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()
    }

    @Test
    fun `the first view comes back on request`() = uiTest {
        val stored = favorites(tokyo, City.Berlin)
        showMap(TestApp(this, cities = listOf(City.Berlin, tokyo, newYork), preferences = stored))
        window().performTouchInput {
            // To the west, slowly enough to stay there, and closer.
            swipe(center, center + Offset(width * 0.45f, 0f), durationMillis = 2000)
            val (near, far) = Offset(width * 0.1f, 0f) to Offset(width * 0.4f, 0f)
            pinch(center - near, center - far, center + near, center + far, durationMillis = 2000)
        }
        waitForIdle()
        tapOnMap(tokyo, center = tokyo)
        onAllNodesWithText("Tokyo · 19:20").assertCountEquals(0)
        onNodeWithContentDescription("Reset map view").performClick()
        waitForIdle()
        tapOnMap(tokyo, center = tokyo)
        onNodeWithText("Tokyo · 19:20").assertIsDisplayed()
    }

    @Test
    fun `the sun stands still while another tab is shown`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin))
        var isActive by mutableStateOf(true)
        setAppContent(app) {
            CompositionLocalProvider(LocalPageActive provides isActive) {
                MapPage(revision, onFavoritesChanged = {})
            }
        }
        isActive = false
        waitForIdle()
        val hidden = screenshot("map/hidden", window())
        // Night in Europe, where it was day.
        app.elapsedMillis += 12 * 60 * 60 * 1000L
        mainClock.advanceTimeBy(61_000)
        assertTrue("stands still", screenshot("map/hidden_later", window()).sameAs(hidden))

        isActive = true
        waitForIdle()
        assertFalse("the current sun at once", screenshot("map/shown_again", window()).sameAs(hidden))
    }

    @Test
    fun `the message stays above the bar of a phone in landscape`() = uiTest(Screen.Landscape) {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        app.insets = keyboard(height = 0, navigationBar = 63)
        showMap(app)
        tapOnMap(City.Berlin, center = City.Berlin)
        val message = onAllNodesWithText("Berlin · 12:20").onFirst().fetchSemanticsNode().boundsInRoot
        val page = window().fetchSemanticsNode().boundsInRoot
        assertEquals(page.bottom - 63 - (10 + 14) * density.density, message.bottom, 2f)
    }
}
