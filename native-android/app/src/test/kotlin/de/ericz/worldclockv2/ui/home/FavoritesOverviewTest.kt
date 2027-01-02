package de.ericz.worldclockv2.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Port of test/pages/favorites_overview_test.dart. The device of these tests is on UTC. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FavoritesOverviewTest {
    private val noon = Instant.parse("2026-10-03T12:00:00Z")

    private fun AndroidComposeUiTest<ComponentActivity>.showOverview(
        now: Instant,
        cities: List<City> = listOf(City.Berlin, tokyo, newYork),
        preferences: Map<String, Any> = emptyMap(),
        deviceOffset: (Instant) -> Duration = { Duration.ZERO },
        selectedIndex: Int? = null,
        onSelected: (Int) -> Unit = {},
    ) = setAppContent(TestApp(this, preferences = preferences)) {
        FavoritesOverview(
            cities = cities,
            onSelected = onSelected,
            selectedIndex = selectedIndex,
            clock = { now },
            deviceOffset = deviceOffset,
        )
    }

    /** A row is one node for screen readers with all of its texts. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertRow(city: String, vararg texts: String) {
        val row = texts.fold(hasText(city) and hasClickAction()) { row, text -> row and hasText(text) }
        onNode(row).assertIsDisplayed()
    }

    @Test
    fun `lists the cities with time and difference to local time`() = uiTest {
        showOverview(noon)
        assertRow("Berlin", "14:00", "Today · +02:00")
        assertRow("Tokyo", "21:00", "Today · +09:00")
        assertRow("New York", "08:00", "Today · -04:00")
    }

    @Test
    fun `uses the clock format of the settings, but never shows seconds`() {
        for (showSeconds in listOf(true, false)) uiTest {
            showOverview(noon, preferences = mapOf("use24hr" to false, "showSeconds" to showSeconds))
            assertRow("Berlin", "02:00 PM")
            assertRow("Tokyo", "09:00 PM")
        }
    }

    @Test
    fun `says that it is still yesterday in the city`() = uiTest {
        showOverview(Instant.parse("2026-10-03T02:00:00Z"))
        assertRow("New York", "22:00", "Yesterday · -04:00")
        assertRow("Tokyo", "Today · +09:00")
    }

    @Test
    fun `says that it is already tomorrow in the city`() = uiTest {
        showOverview(Instant.parse("2026-10-03T20:00:00Z"))
        assertRow("Tokyo", "05:00", "Tomorrow · +09:00")
    }

    @Test
    fun `names the weekday of a city two days ahead`() {
        val kiritimati = City("Kiritimati", "Kiribati", "Pacific/Kiritimati", "ki.webp", "+14:00", "Kiritimati")
        for ((language, day) in listOf("en" to "Wednesday", "de" to "Mittwoch")) uiTest(language = language) {
            // A device in Pago Pago, 25 hours behind: Monday 23:30 there.
            showOverview(
                Instant.parse("2026-10-06T10:30:00Z"),
                cities = listOf(kiritimati),
                deviceOffset = offsetsOf("Pacific/Pago_Pago"),
            )
            assertRow("Kiritimati", "00:30", "$day · +25:00")
        }
    }

    @Test
    fun `shows day and night`() {
        // Midday in Europe, 21:00 in Tokyo, 08:00 in New York.
        assertEquals(R.drawable.ic_light_mode_outlined, daylightIcon(City.Berlin, noon))
        assertEquals(R.drawable.ic_dark_mode_outlined, daylightIcon(tokyo, noon))
        assertEquals(R.drawable.ic_light_mode_outlined, daylightIcon(newYork, noon))
        assertEquals(
            R.drawable.ic_wb_twilight_outlined,
            daylightIcon(City.Berlin, Instant.parse("2026-10-03T05:00:00Z")),
        )
    }

    @Test
    fun `shows no sun for a city of unknown position`() = uiTest {
        val somewhere =
            City("Somewhere", "", "Antarctica/Troll", "", "+02:00", "Somewhere", isCustom = true)
        assertNull(daylightIcon(somewhere, noon))
        showOverview(noon, cities = listOf(somewhere))
        assertRow("Somewhere")
    }

    @Test
    fun `shows names and days in the app language`() = uiTest(language = "de") {
        showOverview(Instant.parse("2026-10-03T02:00:00Z"))
        assertRow("Tokio", "Heute · +09:00")
        assertRow("New York", "Gestern · -04:00")
    }

    @Test
    fun `long names and long times fit on a small phone`() = uiTest(Screen.Narrow, fontScale = 1.3f) {
        val acapulco =
            City("Acapulco de Juárez", "Mexico", "America/Mexico_City", "mx.webp", "-06:00", "Acapulco")
        showOverview(noon, cities = listOf(acapulco), preferences = mapOf("use24hr" to false))
        val name = onNodeWithText("Acapulco de Juárez", useUnmergedTree = true).getBoundsInRoot()
        val time = onNodeWithText("06:00 AM", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("${name.width}", name.width > 60.dp)
        assertTrue("$time beside $name", time.left >= name.right)
        assertTrue("${time.right}", time.right <= 304.5.dp)
        assertTrue("$time takes at most 42 %, with the icon", time.width + 28.dp * (time.width / 170.dp) <= 135.dp)
    }

    @Test
    fun `the times tick`() = uiTest {
        val app = TestApp(this, start = noon.minusSeconds(5))
        setAppContent(app) { FavoritesOverview(listOf(City.Berlin), onSelected = {}) }
        assertRow("Berlin", "13:59")
        mainClock.advanceTimeBy(6000)
        assertRow("Berlin", "14:00")
    }

    @Test
    fun `the rows are worked out once a minute only`() = uiTest {
        var questions = 0
        val offset = { _: Instant -> Duration.ZERO.also { questions++ } }
        val cities = listOf(City.Berlin, tokyo, newYork)
        var composed = 0
        val counted = object : AbstractList<City>() {
            override val size get() = cities.size
            override fun get(index: Int) = cities[index].also { composed++ }
        }
        setAppContent(TestApp(this, start = noon.plusSeconds(5))) {
            FavoritesOverview(counted, onSelected = {}, deviceOffset = offset)
        }
        waitForIdle()
        questions = 0
        composed = 0
        mainClock.advanceTimeBy(10_000)
        assertEquals(0, composed)
        // Once a second for all of them, instead of for each.
        assertTrue("$questions", questions in 1..15)
        mainClock.advanceTimeBy(60_000)
        assertTrue("$composed", composed in 3..6)
    }

    @Test
    fun `a new time zone of the device shows within a second`() = uiTest {
        var here = Duration.ZERO
        setAppContent(TestApp(this, start = noon.plusSeconds(5))) {
            FavoritesOverview(listOf(City.Berlin), onSelected = {}, deviceOffset = { here })
        }
        assertRow("Berlin", "14:00", "Today · +02:00")
        here = Duration.ofHours(-14)
        mainClock.advanceTimeBy(1000)
        assertRow("Berlin", "14:00", "Tomorrow · +16:00")
    }

    @Test
    fun `tapping a city selects it`() = uiTest {
        val selected = mutableListOf<Int>()
        showOverview(noon, onSelected = { selected += it })
        onNodeWithText("Tokyo").performClick()
        assertEquals(listOf(1), selected)
    }

    @Test
    fun `marks the city shown beside the list for screen readers`() = uiTest {
        showOverview(noon, selectedIndex = 1)
        onNodeWithText("Berlin").assertIsNotSelected()
        val row = onNodeWithText("Tokyo").assertIsSelected().fetchSemanticsNode()
        assertFalse("the icon says nothing", SemanticsProperties.ContentDescription in row.config)
    }
}
