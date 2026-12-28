package de.ericz.worldclockv2.ui.cities

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The tests of test/pages/app_shell_test.dart that are about the page of the cities. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CitiesInShellTest {
    private fun PageTest.showShell(app: TestApp) = setContent {
        WithDevice(app) {
            WorldClockApp(app.container, app.taps, configuredWidgetId = null, onWidgetConfigured = {})
        }
    }

    private fun PageTest.openTab(label: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun PageTest.openCities() {
        openTab("Cities")
        // They are sorted in the background.
        waitUntil(timeoutMillis = 10_000) { onAllNodes(isToggleable()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `beside the rail a checked city keeps its place`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, cities = manyCities)
        showShell(app)
        openCities()
        scrollList(400.dp)
        val before = cityTile("City 05").top().value
        cityTile("City 05").performClick()
        waitForIdle()
        assertTrue(isFavorite("City 05"))
        assertEquals(before, cityTile("City 05").top().value, 0.5f)
    }

    @Test
    fun `a city deleted beside the map does not come back`() = uiTest(Screen.Tablet) {
        val cabin = City(
            name = "Cabin",
            country = "Germany",
            timeZone = "Europe/Berlin",
            flag = "de.webp",
            utc = "+02:00",
            weatherZone = "Cabin",
            latitude = 48.0,
            longitude = 2.0,
            isCustom = true,
        )
        val stored = mapOf(CityRepository.CUSTOM_CITIES to JsonArray(listOf(cabin.toJson())).toString())
        val app = TestApp(this, cities = listOf(City.Berlin, tokyo, newYork), preferences = stored)
        showShell(app)
        openCities()
        // Beside the rail, the list and the lines that part them.
        tapOnMap(cabin, center = City.Berlin, left = (80 + 1 + 380 + 1).dp)
        onNodeWithText("Cabin · 12:20").assertIsDisplayed()
        onNodeWithText("Add").assertIsDisplayed()

        onNode(hasContentDescription("Show menu") and isPlaced).performClick()
        onNode(hasText("Delete") and hasClickAction()).performClick()
        waitForIdle()
        onAllNodesWithText("Cabin · 12:20").assertCountEquals(0)
        onAllNodesWithText("Cabin").assertCountEquals(0)
        assertEquals(listOf("Berlin"), favoriteNames())
    }
}
