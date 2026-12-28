package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LocalTimeSectionTest {
    /** The section on a device in Berlin or [deviceZone]. */
    private fun AndroidComposeUiTest<ComponentActivity>.showSection(
        city: City,
        now: String,
        deviceZone: String = "Europe/Berlin",
        preferences: Map<String, Any> = emptyMap(),
    ) = setAppContent(TestApp(this, preferences = preferences)) {
        LocalTimeSection(city, clock = { Instant.parse(now) }, deviceOffset = offsetsOf(deviceZone))
    }

    /** The texts of the section from top to bottom, those of a fact together. */
    private fun AndroidComposeUiTest<ComponentActivity>.texts(): List<List<String>> =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { node -> node.config[SemanticsProperties.Text].map { it.text } }

    @Test
    fun `announces a daylight saving time change`() = uiTest {
        showSection(City.Berlin, "2026-10-23T12:00:00Z")
        onNode(
            hasText("Clocks change in 2 days: -01:00") and
                hasStateDescription("Daylight saving time change in this city"),
        ).assertExists()
    }

    @Test
    fun `says tomorrow`() = uiTest {
        showSection(City.Berlin, "2026-10-24T12:00:00Z")
        onNodeWithText("Clocks change tomorrow: -01:00").assertExists()
    }

    @Test
    fun `says today, once it is the day in the city`() = uiTest {
        showSection(City.Berlin, "2026-10-24T23:00:00Z")
        onNodeWithText("Clocks change today: -01:00").assertExists()
    }

    @Test
    fun `announces that the difference to the device changes`() = uiTest {
        // The clocks change in Berlin only.
        showSection(tokyo, "2026-10-23T12:00:00Z")
        onNode(
            hasText("Time difference in 2 days: +08:00") and
                hasStateDescription("The clocks change in only one of the two places"),
        ).assertExists()
    }

    @Test
    fun `announces the difference of tomorrow in the app language`() = uiTest(language = "de") {
        showSection(tokyo, "2026-10-24T12:00:00Z")
        onNodeWithText("Zeitunterschied ab morgen: +08:00").assertExists()
    }

    @Test
    fun `announces the difference of today, once it is the day on the device`() = uiTest {
        showSection(tokyo, "2026-10-24T23:00:00Z")
        onNodeWithText("Time difference from today: +08:00").assertExists()
    }

    @Test
    fun `announces only one of both changes`() = uiTest {
        showSection(City.Berlin, "2026-10-23T12:00:00Z", deviceZone = "Asia/Tokyo")
        onNodeWithText("Time difference in 2 days: -08:00").assertExists()
        onAllNodesWithText("Clocks change", substring = true).assertCountEquals(0)
    }

    @Test
    fun `shows nothing without a change`() = uiTest {
        showSection(tokyo, "2026-10-23T12:00:00Z", deviceZone = "Asia/Seoul")
        assertEquals(listOf("Local time: 21:00", "Time difference", "Calendar week"), texts().map { it.first() })
    }

    @Test
    fun `shows nothing while the change is more than two weeks away`() = uiTest {
        showSection(City.Berlin, "2026-10-01T00:00:00Z")
        assertEquals(listOf("Local time: 02:00", "Time difference", "Calendar week"), texts().map { it.first() })
    }

    @Test
    fun `is hidden without the extra info`() = uiTest {
        showSection(City.Berlin, "2026-10-23T12:00:00Z", preferences = mapOf("spMoreInfo" to false))
        assertEquals(listOf(listOf("Local time: 14:00")), texts())
    }

    @Test
    fun `lists the info chosen in the settings in a fixed order`() = uiTest {
        showSection(
            City.Berlin,
            "2026-12-14T12:00:00Z",
            preferences = mapOf(
                "showTimeDiff" to false,
                "showCalendarWeek" to true,
                "showDayOfYear" to true,
                "showUtcOffset" to true,
                "showIanaZone" to true,
                "showCoordinates" to true,
            ),
        )
        assertEquals(
            listOf(
                listOf("Local time: 13:00"),
                listOf("Calendar week", "51"),
                listOf("Day of year", "348"),
                listOf("UTC offset", "UTC+01:00"),
                listOf("IANA time zone", "Europe/Berlin"),
                listOf("Coordinates", "52.52° N, 13.40° E"),
            ),
            texts(),
        )
    }

    @Test
    fun `shows the time difference and the week by default`() = uiTest {
        showSection(City.Berlin, "2026-12-14T12:00:00Z")
        assertEquals(
            listOf(
                listOf("Local time: 13:00"),
                listOf("Time difference", "+00:00"),
                listOf("Calendar week", "51"),
            ),
            texts(),
        )
    }

    @Test
    fun `leaves out the list when nothing is chosen for it`() = uiTest {
        showSection(
            City.Berlin,
            "2026-12-14T12:00:00Z",
            preferences = mapOf("showTimeDiff" to false, "showCalendarWeek" to false),
        )
        assertEquals(listOf(listOf("Local time: 13:00")), texts())
    }

    @Test
    fun `shows no coordinates for a custom city`() = uiTest {
        val gauting = City(
            name = "Gauting",
            country = "Germany",
            timeZone = "Europe/Berlin",
            flag = "de.webp",
            utc = "+02:00",
            weatherZone = "Gauting, Germany",
            latitude = 52.5,
            longitude = 13.37,
            isCustom = true,
        )
        showSection(gauting, "2026-12-14T12:00:00Z", preferences = mapOf("showCoordinates" to true))
        assertEquals(listOf("Local time: 13:00", "Time difference", "Calendar week"), texts().map { it.first() })
    }

    @Test
    fun `follows the clock format with its own seconds`() = uiTest {
        showSection(
            City.Berlin,
            "2026-12-14T16:05:09Z",
            preferences = mapOf("use24hr" to false, "showSecondsLocal" to true),
        )
        onNodeWithText("Local time: 05:05:09 PM").assertExists()
    }

    /** Working out the next change takes more than a clock, and nothing of it can change within a minute. */
    @Test
    fun `ticks every second, the rest every minute`() = uiTest {
        val start = Instant.parse("2026-10-25T00:58:58Z")
        val app = TestApp(this, preferences = mapOf("showSecondsLocal" to true), start = start)
        val asked = mutableListOf<Duration>()
        setAppContent(app) {
            LocalTimeSection(
                tokyo,
                deviceOffset = { instant -> offsetsOf("Europe/Berlin")(instant).also(asked::add) },
            )
        }
        onNodeWithText("Local time: 02:58:58").assertExists()
        onNodeWithText("Time difference from today: +08:00").assertExists()

        asked.clear()
        mainClock.advanceTimeBy(1000)
        onNodeWithText("Local time: 02:58:59").assertExists()
        assertTrue("${asked.size} offsets for one second", asked.size < 5)

        // The clocks in Berlin go back from 03:00 to 02:00.
        mainClock.advanceTimeBy(61_000)
        onNodeWithText("Local time: 02:00:00").assertExists()
        onNodeWithText("Time difference from today", substring = true).assertDoesNotExist()
        assertEquals(listOf("Time difference", "+08:00"), texts()[1])
    }
}
