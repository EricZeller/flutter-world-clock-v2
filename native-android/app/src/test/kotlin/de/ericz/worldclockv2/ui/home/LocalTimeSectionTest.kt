package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.TextLook
import de.ericz.worldclockv2.testing.assertLooks
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareBefore
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.testing.withDeviceZone
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LocalTimeSectionTest {
    private lateinit var colors: ColorScheme

    /** The section on a device in Berlin or [deviceZone]. */
    private fun AndroidComposeUiTest<ComponentActivity>.showSection(
        city: City,
        now: String,
        deviceZone: String = "Europe/Berlin",
        preferences: Map<String, Any> = emptyMap(),
    ) = setAppContent(TestApp(this, preferences = preferences)) {
        colors = MaterialTheme.colorScheme
        Box(Modifier.testTag("page").fillMaxSize().background(colors.primaryContainer)) {
            Box(Modifier.testTag("section")) {
                LocalTimeSection(city, clock = { Instant.parse(now) }, deviceOffset = offsetsOf(deviceZone))
            }
        }
    }

    private fun AndroidComposeUiTest<ComponentActivity>.assertShowsOnly(time: String) {
        assertEquals(listOf(listOf(time)), texts())
        val height = onNodeWithTag("section").getBoundsInRoot().height
        assertEquals("no divider", onNodeWithText(time).getBoundsInRoot().height, height)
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
            hasText("Clocks go back 1 h in 2 days") and
                hasStateDescription("Daylight saving time change in this city"),
        ).assertExists()
    }

    @Test
    fun `says in which direction and by how much the clocks change`() {
        // By half an hour on Lord Howe Island.
        val island = City("Lord Howe", "Australia", "Australia/Lord_Howe", "au.webp", "+10:30", "Lord Howe")
        for ((city, now, text) in listOf(
            Triple(City.Berlin, "2027-03-26T12:00:00Z", "Clocks go forward 1 h in 2 days"),
            Triple(City.Berlin, "2027-03-27T12:00:00Z", "Clocks go forward 1 h tomorrow"),
            Triple(island, "2027-04-01T12:00:00Z", "Clocks go back 30 min in 2 days"),
        )) uiTest {
            showSection(city, now, preferences = mapOf("showTimeDiff" to false))
            onNodeWithText(text).assertExists()
        }
        uiTest(language = "de") {
            showSection(City.Berlin, "2027-03-27T23:30:00Z")
            onNodeWithText("Heute wird die Uhr um 1 h vorgestellt").assertExists()
        }
    }

    @Test
    fun `says tomorrow`() = uiTest {
        showSection(City.Berlin, "2026-10-24T12:00:00Z")
        onNodeWithText("Clocks go back 1 h tomorrow").assertExists()
    }

    @Test
    fun `says today, once it is the day on the device`() = uiTest {
        showSection(City.Berlin, "2026-10-24T23:00:00Z")
        onNodeWithText("Clocks go back 1 h today").assertExists()
    }

    /** On the Azores from 01:00 to 23:00 of the day before, so for an hour the change is yesterday by their date. */
    @Test
    fun `says today in the night in which the clocks here are put back`() {
        val azores = "Atlantic/Azores"
        uiTest {
            showSection(tokyo, "2026-10-25T00:30:00Z", deviceZone = azores)
            onNodeWithText("Time difference from today: +10:00").assertExists()
        }
        uiTest {
            showSection(City.Berlin, "2026-10-25T00:30:00Z", azores, mapOf("showTimeDiff" to false))
            onNodeWithText("Clocks go back 1 h today").assertExists()
        }
    }

    @Test
    fun `counts the days until the clocks change by the date here`() = uiTest {
        // Friday evening in London, Saturday in Athens; the clocks change on Sunday in both.
        val athens = City("Athens", "Greece", "Europe/Athens", "gr.webp", "+03:00", "Athens")
        showSection(athens, "2026-10-23T22:00:00Z", deviceZone = "Europe/London")
        onNodeWithText("Clocks go back 1 h in 2 days").assertExists()
    }

    @Test
    fun `without the time difference only the clocks there count`() {
        val preferences = mapOf("showTimeDiff" to false)
        uiTest {
            showSection(City.Berlin, "2026-10-23T12:00:00Z", deviceZone = "Asia/Tokyo", preferences)
            onNodeWithText("Clocks go back 1 h in 2 days").assertExists()
        }
        uiTest {
            showSection(tokyo, "2026-10-23T12:00:00Z", preferences = preferences)
            assertEquals(listOf("Local time: 14:00", "Calendar week"), texts().map { it.first() })
        }
    }

    @Test
    fun `compares with the time zone of the device`() = withDeviceZone("Asia/Kathmandu") {
        uiTest {
            setAppContent(TestApp(this)) { LocalTimeSection(tokyo) }
            assertEquals(listOf("Local time: 16:05", "+03:15"), texts().take(2).map { it.last() })
        }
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
        onAllNodesWithText("Clocks go", substring = true).assertCountEquals(0)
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
    fun `is hidden without the extra info`() {
        for (city in listOf(City.Berlin, tokyo)) uiTest {
            showSection(city, "2026-10-23T12:00:00Z", preferences = mapOf("spMoreInfo" to false))
            assertShowsOnly("Local time: 14:00")
        }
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
        assertShowsOnly("Local time: 13:00")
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `texts, icon and divider look like in the Flutter app`() = uiTest {
        showSection(City.Berlin, "2026-10-23T12:00:00Z")
        val (time, change, week) = listOf("Local time: 14:00", "Clocks go back 1 h in 2 days", "Calendar week")
        assertLooks(
            time to TextLook(30f, colors.primary),
            change to TextLook(14f, colors.onPrimaryContainer, FontWeight.Medium),
            week to TextLook(16f, colors.onPrimaryContainer),
            "43" to TextLook(16f, colors.onPrimaryContainer, FontWeight.SemiBold),
        )
        val chip = onNodeWithText(change).getBoundsInRoot()
        assertEquals(12f, (chip.top - onNodeWithText(time).getBoundsInRoot().bottom).value, 0.5f)
        with(picture("sections/looks-local-time", onNodeWithTag("page"))) {
            val label = onNodeWithText(change, useUnmergedTree = true).getBoundsInRoot()
            assertIcon(R.drawable.ic_more_time_rounded, colors.primary, label.squareBefore(18.dp, gap = 8.dp))
            val facts = onNodeWithText("Time difference").getBoundsInRoot()
            assertDivider(colors.primary, chip.bottom, facts.top, height = 48.dp, indent = 30.dp)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a long announcement wraps and keeps away from the edges`() = uiTest(Screen.Narrow, fontScale = 2f) {
        showSection(tokyo, "2026-10-23T12:00:00Z")
        val chip = onNodeWithText("Time difference in 2 days: +08:00").getBoundsInRoot()
        assertTrue("$chip", chip.left >= 15.9.dp && chip.right <= 304.1.dp && chip.height > 60.dp)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the time wraps in the middle and keeps away from the edges`() =
        uiTest(Screen.Narrow, language = "de", fontScale = 2f) {
            val preferences = mapOf("use24hr" to false, "showSecondsLocal" to true, "spMoreInfo" to false)
            showSection(City.Berlin, "2026-12-14T16:05:09Z", preferences = preferences)
            screenshot("sections/local-time-narrow", onNodeWithTag("page"))
            val time = onNodeWithText("Lokale Zeit: 05:05:09 PM").getBoundsInRoot()
            assertTrue("$time", time.left >= 15.9.dp && time.right <= 304.1.dp && time.height > 80.dp)
            assertEquals("in the middle", 320f, (time.left + time.right).value, 1f)
        }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `the time stays where it is while the seconds pass`() = uiTest {
        // The digits of 09 and 11 differ a lot in width.
        val start = Instant.parse("2026-12-14T09:10:09Z")
        val app = TestApp(this, preferences = mapOf("showSecondsLocal" to true), start = start)
        setAppContent(app) { LocalTimeSection(tokyo, deviceOffset = offsetsOf("Europe/Berlin")) }
        val before = onNodeWithText("Local time: 10:10:09").getBoundsInRoot()
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        assertEquals(before, onNodeWithText("Local time: 10:10:11").getBoundsInRoot())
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

    @Test
    fun `follows another time zone of the device with the next second`() = uiTest {
        var deviceZone = "Europe/Berlin"
        setAppContent(TestApp(this, start = Instant.parse("2026-12-14T12:00:10Z"))) {
            LocalTimeSection(tokyo, deviceOffset = { offsetsOf(deviceZone)(it) })
        }
        assertEquals(listOf("Local time: 13:00", "+08:00"), texts().take(2).map { it.last() })

        deviceZone = "America/New_York"
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertEquals(listOf("Local time: 07:00", "+14:00"), texts().take(2).map { it.last() })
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
