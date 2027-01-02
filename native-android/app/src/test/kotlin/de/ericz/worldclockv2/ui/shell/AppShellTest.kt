package de.ericz.worldclockv2.ui.shell

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.BackupService
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.cities.besideTheList
import de.ericz.worldclockv2.ui.cities.isPlaced
import de.ericz.worldclockv2.ui.cities.tapOnMap
import de.ericz.worldclockv2.ui.components.screenEdges
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private typealias UiTest = AndroidComposeUiTest<ComponentActivity>

private val phone = DpSize(480.dp, 840.dp)
private val low = DpSize(480.dp, 480.dp)
private val rail = DpSize(700.dp, 840.dp)
private val tablet = DpSize(1024.dp, 768.dp)

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppShellTest {
    private val cities = listOf(City.Berlin, tokyo, newYork)

    private fun UiTest.startShell(app: TestApp, size: DpSize = phone): ShellState {
        app.size = size
        lateinit var shell: ShellState
        setAppContent(app) {
            val settings = rememberSettingsPageState()
            shell = remember { ShellState(settings::confirmLeave) }
            AppShell(shell, settings, app.taps, onShowAbout = {}, onShowWidgetSettings = {}, onShowWidgetCity = {})
        }
        waitForIdle()
        return shell
    }

    // At the bottom of a phone, at the side of wider windows

    @Test
    fun `a phone has the bar and switches tabs`() = uiTest {
        startShell(TestApp(this))
        assertTrue(tab("Clocks").getUnclippedBoundsInRoot().top > 700.dp)
        assertTrue(tab("Cities").getUnclippedBoundsInRoot().left > tab("Clocks").getUnclippedBoundsInRoot().left)
        shown("Berlin").assertIsDisplayed()
        assertTitle("Clocks")
        onNodeWithText("Your cities").assertDoesNotExist()
        onNodeWithText("Default theme").assertDoesNotExist()

        openTab("Map")
        assertTitle("Map")
        onNodeWithContentDescription("Reset map view").assertIsDisplayed()

        openTab("Cities")
        assertTitle("Cities")
        shown("Your cities").assertIsDisplayed()

        openTab("Settings")
        assertTitle("Settings")
        shown("Default theme").assertIsDisplayed()

        openTab("Clocks")
        shown("Berlin").assertIsDisplayed()
    }

    @Test
    fun `all four tabs fit on narrow phones`() {
        for ((width, fontScale) in listOf(320 to 1f, 360 to 1f, 400 to 1f, 320 to 2f)) uiTest(fontScale = fontScale) {
            startShell(TestApp(this), DpSize(width.dp, 700.dp))
            var end = 0.dp
            for (label in listOf("Clocks", "Map", "Cities", "Settings")) {
                val bounds = tab(label).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue("$label at $width dp", bounds.left >= end && bounds.right <= width.dp)
                end = bounds.right
            }
        }
    }

    @Test
    fun `the rail replaces the bar from 600 dp on`() = uiTest {
        val app = TestApp(this)
        startShell(app, DpSize(599.dp, 840.dp))
        fun bounds(label: String) = tab(label).getUnclippedBoundsInRoot()
        assertTrue("the bar", bounds("Clocks").top > 700.dp && bounds("Cities").left >= bounds("Clocks").right)
        resize(app, DpSize(600.dp, 840.dp))
        assertTrue("the rail", bounds("Clocks").right < 120.dp && bounds("Cities").top >= bounds("Clocks").bottom)
    }

    @Test
    fun `a tablet has the rail, the favorites beside the city and the list beside the map`() = uiTest {
        val app = TestApp(this, cities, preferences = favorites(City.Berlin, tokyo, newYork))
        startShell(app, tablet)
        val clocks = tab("Clocks").getUnclippedBoundsInRoot()
        assertTrue(clocks.right < 120.dp)
        assertTrue(tab("Cities").getUnclippedBoundsInRoot().top >= clocks.bottom)
        onNodeWithContentDescription("Show all cities").assertDoesNotExist()
        onNodeWithContentDescription("Show one city").assertDoesNotExist()
        assertEquals("in the list and as the page", 2, countShown("Berlin"))
        assertEquals(1, countShown("Tokyo"))

        shown("Tokyo").performClick()
        assertEquals(1, countShown("Berlin"))
        assertEquals(2, countShown("Tokyo"))

        openTab("Cities")
        val search = onNode(hasSetTextAction()).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("room for the map", search.right <= clocks.right + besideTheList)
        onNodeWithContentDescription("Add custom city").assertIsDisplayed()
    }

    @Test
    fun `tabs are built when they are opened and a hidden one stands still`() = uiTest {
        val app = TestApp(this)
        val shell = startShell(app)
        assertEquals(setOf(Tab.Clocks), shell.opened)
        shown("12:20:30").assertIsDisplayed()

        openTab("Cities")
        assertEquals(setOf(Tab.Clocks, Tab.Cities), shell.opened)
        mainClock.advanceTimeBy(5000)
        waitForIdle()
        assertEquals(0, countShown("12:20:30"))
        assertEquals("the time when it was left", 1, onAllNodesWithText("12:20:30").fetchSemanticsNodes().size)

        openTab("Clocks")
        onAllNodesWithText("12:20:30").assertCountEquals(0)
        assertEquals(setOf(Tab.Clocks, Tab.Cities), shell.opened)
    }

    @Test
    fun `the bar makes room for the keyboard`() = uiTest {
        val app = TestApp(this)
        app.insets = keyboard(0)
        startShell(app)
        openTab("Cities")
        fun endOfMessage(): Dp {
            onNodeWithContentDescription("Remove").performClick()
            waitForIdle()
            return shown("At least one city must stay").getUnclippedBoundsInRoot().bottom
        }
        val before = endOfMessage()

        app.insets = keyboard(height = with(density) { 300.dp.roundToPx() })
        waitForIdle()
        onAllNodes(isTab).assertCountEquals(0)
        val above = endOfMessage()
        assertTrue(above <= 540.dp)
        assertTrue("without the room for the bar", before - above < 300.dp)

        app.insets = keyboard(0)
        waitForIdle()
        tab("Cities").assertIsDisplayed()
    }

    @Test
    fun `a keyboard that floats takes no room from the bar`() = uiTest {
        val app = TestApp(this)
        app.insets = WindowInsetsCompat.Builder().setVisible(WindowInsetsCompat.Type.ime(), true).build()
        startShell(app)
        openTab("Cities")
        tab("Cities").assertIsDisplayed()
    }

    @Test
    fun `back leads to the clocks and from there out of the app`() = uiTest {
        val shell = startShell(TestApp(this))
        assertFalse(back().hasEnabledCallbacks())
        for (label in listOf("Map", "Cities", "Settings")) {
            openTab(label)
            assertTrue(back().hasEnabledCallbacks())
            runOnUiThread { back().onBackPressed() }
            waitForIdle()
            assertEquals(Tab.Clocks, shell.selected)
            assertFalse(back().hasEnabledCallbacks())
        }
    }

    @Test
    fun `the lens can be dragged to another tab, but not away from an unsaved server`() = uiTest {
        val shell = startShell(TestApp(this))
        dragLens(from = "Clocks", to = "Settings")
        assertEquals(Tab.Settings, shell.selected)
        assertTitle("Settings")

        typeServer("https://wttr.example.org")
        dragLens(from = "Settings", to = "Clocks")
        onNodeWithText("Unsaved changes").assertIsDisplayed()
        onNodeWithText("OK").performClick()
        assertEquals(Tab.Settings, shell.selected)
        tab("Settings").assertIsSelected()
        tab("Clocks").assertIsNotSelected()

        saveServer()
        dragLens(from = "Settings", to = "Map")
        assertEquals(Tab.Map, shell.selected)
    }

    private fun UiTest.dragLens(from: String, to: String) {
        val (start, end) = listOf(from, to).map { tab(it).fetchSemanticsNode().boundsInRoot.center }
        onRoot().performTouchInput { swipe(start, end) }
        waitForIdle()
    }

    // What is scrolled

    @Test
    fun `every tab stays where it was scrolled to`() = uiTest {
        val app = TestApp(this, places, preferences = favorites(places[0], places[1]))
        startShell(app, low)
        val tabs = listOf("Clocks", "Cities", "Settings")
        val positions = tabs.map { label ->
            openTab(label)
            scroll(60.dp)
        }
        assertTrue("$positions", positions.all { it > 0 })
        assertEquals(positions, tabs.map { label ->
            openTab(label)
            scrolled()
        })
    }

    @Test
    fun `a city stays where it was scrolled to behind the overview`() = uiTest {
        startShell(TestApp(this, places, preferences = favorites(*places.toTypedArray())), low)
        onRoot().performTouchInput { swipeLeft() }
        waitForIdle()
        val position = scroll(50.dp)
        assertTrue("$position", position > 0)

        onNodeWithContentDescription("Show all cities").performClick()
        waitForIdle()
        assertEquals("the overview starts at its top", 0f, scrolled(), 0f)
        assertTrue(scroll(150.dp) > 0)
        onNodeWithContentDescription("Show one city").performClick()
        waitForIdle()
        onNodeWithContentDescription("City 2 of 15").assertIsDisplayed()
        assertEquals(position, scrolled(), 0f)
    }

    private val places = (1..15).map { City("Place $it", "Germany", "Europe/Berlin", "", "+02:00", "Place $it") }

    private fun UiTest.scrollable() =
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and isPlaced)

    private fun UiTest.scrolled(): Float =
        scrollable().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    /** Returns the new position. */
    private fun UiTest.scroll(distance: Dp): Float {
        val pixels = with(density) { distance.toPx() }
        scrollable().performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> scrollBy(0f, pixels) }
        waitForIdle()
        return scrolled()
    }

    // The shown city

    @Test
    fun `an added favorite is on the clocks`() = uiTest {
        startShell(TestApp(this))
        openTab("Cities")
        onAllNodesWithText("Tokyo", substring = true).onLast().performClick()
        openTab("Clocks")
        onNodeWithContentDescription("City 1 of 2").assertIsDisplayed()
    }

    @Test
    fun `the shown city stays when the layout changes`() = uiTest {
        val app = TestApp(this, cities, preferences = favorites(City.Berlin, tokyo, newYork))
        startShell(app)
        onRoot().performTouchInput { swipeLeft() }
        waitForIdle()
        onNodeWithContentDescription("City 2 of 3").assertIsDisplayed()
        shown("Tokyo").assertIsDisplayed()

        resize(app, tablet)
        assertEquals(2, countShown("Tokyo"))
        resize(app, phone)
        shown("Tokyo").assertIsDisplayed()

        resize(app, tablet)
        shown("New York").performClick()
        assertEquals(2, countShown("New York"))
        resize(app, phone)
        shown("New York").assertIsDisplayed()
        onNodeWithContentDescription("City 3 of 3").assertIsDisplayed()
    }

    @Test
    fun `the next city is shown whole if the phone is turned during the swipe`() = uiTest {
        val app = TestApp(this, cities, preferences = favorites(City.Berlin, tokyo, newYork))
        startShell(app)
        mainClock.autoAdvance = false
        onRoot().performTouchInput {
            swipe(Offset(width * 0.7f, centerY), Offset(width * 0.5f, centerY), durationMillis = 100)
        }
        mainClock.advanceTimeBy(80)
        onNodeWithContentDescription("City 1 of 3").assertExists()
        for (city in listOf("Berlin", "Tokyo")) onNodeWithText(city).assertExists()

        app.size = rail
        mainClock.autoAdvance = true
        waitForIdle()
        onNodeWithContentDescription("City 2 of 3").assertIsDisplayed()
        shown("Tokyo").assertIsDisplayed()
        onNodeWithText("Berlin").assertDoesNotExist()
    }

    @Test
    fun `the shown city stays when a city before it is removed`() = uiTest {
        val app = TestApp(this, cities, preferences = favorites(City.Berlin, tokyo, newYork, index = 1))
        startShell(app, tablet)
        assertEquals(2, countShown("Tokyo"))
        openTab("Cities")
        onAllNodesWithContentDescription("Remove").onFirst().performClick()
        openTab("Clocks")
        assertEquals(2, countShown("Tokyo"))
        resize(app, phone)
        shown("Tokyo").assertIsDisplayed()
        onNodeWithContentDescription("City 1 of 2").assertIsDisplayed()
    }

    @Test
    fun `the shown city is the one of a restored backup`() = uiTest {
        val app = TestApp(this, cities, preferences = favorites(City.Berlin, tokyo))
        val shell = startShell(app)
        // The search belongs to the old list of cities.
        openTab("Cities")
        onNode(hasSetTextAction()).performTextReplacement("New")
        openTab("Settings")

        app.store {
            saveFavorites(listOf(newYork, City.Berlin, tokyo))
            saveCurrentIndex(2)
        }
        runOnUiThread { shell.onRestored() }
        waitForIdle()
        assertEquals("without leaving the settings first", "New York", app.widgets.current["city"])

        openTab("Cities")
        onNode(hasSetTextAction() and hasText("New")).assertDoesNotExist()
        onAllNodesWithContentDescription("Remove").assertCountEquals(3)
        openTab("Clocks")
        shown("Tokyo").assertIsDisplayed()
        onNodeWithContentDescription("City 3 of 3").assertIsDisplayed()
    }

    @Test
    fun `leaving the app from the cities updates the widgets`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        startShell(app)
        assertEquals("Berlin", app.widgets.current["city"])
        openTab("Cities")
        onAllNodesWithContentDescription("Remove").onFirst().performClick()
        assertEquals("Berlin", app.widgets.current["city"])
        runOnUiThread { app.leave() }
        waitForIdle()
        assertEquals("Tokyo", app.widgets.current["city"])
    }

    // Weather requests

    @Test
    fun `editing the favorites costs no request`() = uiTest {
        val app = TestApp(this, cities, preferences = favorites(City.Berlin))
        startShell(app)
        assertEquals(1, app.wttr.requests.size)
        openTab("Cities")
        onAllNodesWithText("Tokyo", substring = true).onLast().performClick()
        onAllNodesWithText("New York", substring = true).onLast().performClick()
        openTab("Clocks")
        onNodeWithContentDescription("City 1 of 3").assertIsDisplayed()
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `resizing the window or the keyboard costs no request and no update`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(status = 503), preferences = favorites(City.Berlin, tokyo))
        app.insets = keyboard(0)
        startShell(app)
        val requests = app.wttr.requests.size
        val updates = app.widgets.updates
        for (width in 490 until 590 step 20) resize(app, DpSize(width.dp, 840.dp))
        app.insets = keyboard(300)
        waitForIdle()
        assertEquals(requests, app.wttr.requests.size)
        assertEquals(updates, app.widgets.updates)
    }

    /** Stores a report of [city] that is due after five seconds. */
    private suspend fun TestApp.cacheReport(city: City) {
        elapsedMillis = -WeatherService.REFRESH_INTERVAL.toMillis() + 5000
        container.weather.refresh(WeatherRequest("https://wttr.in", city.weatherZone))
        elapsedMillis = 0
        wttr.requests.clear()
    }

    private fun UiTest.waitUntilDue(app: TestApp) {
        app.elapsedMillis += 5100
        mainClock.advanceTimeBy(15_000)
        waitForIdle()
    }

    @Test
    fun `due weather waits until the clocks are shown again`() {
        for (size in listOf(phone, tablet)) uiTest {
            val app = TestApp(this)
            app.cacheReport(City.Berlin)
            startShell(app, size)
            openTab("Cities")
            waitUntilDue(app)
            assertEquals(0, app.wttr.requests.size)
            openTab("Clocks")
            assertEquals(1, app.wttr.requests.size)
        }
    }

    @Test
    fun `due weather waits as well if the hidden page is built anew`() = uiTest {
        val app = TestApp(this)
        app.cacheReport(City.Berlin)
        startShell(app, rail)
        openTab("Cities")
        waitUntilDue(app)
        resize(app, tablet)
        assertEquals(0, app.wttr.requests.size)
        openTab("Clocks")
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `returning to the app keeps the widgets current in any tab`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo, index = 1))
        app.cacheReport(City.Berlin)
        app.cacheReport(tokyo)
        startShell(app)
        openTab("Cities")
        waitUntilDue(app)
        assertEquals(0, app.wttr.requests.size)

        val updates = app.widgets.updates
        leaveAndComeBack(app)
        assertTrue(app.widgets.updates > updates)
        assertEquals(listOf("/Berlin"), app.wttr.requests.map { it.path })
        openTab("Clocks")
        assertEquals(listOf("/Berlin", "/Tokyo"), app.wttr.requests.map { it.path })
    }

    @Test
    fun `a report the widgets got meanwhile is not downloaded again`() = uiTest {
        val app = TestApp(this)
        app.cacheReport(City.Berlin)
        startShell(app)
        openTab("Cities")
        waitUntilDue(app)
        leaveAndComeBack(app)
        assertEquals(1, app.wttr.requests.size)
        openTab("Clocks")
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `leaving the settings costs no request and updates the widgets`() = uiTest {
        val app = TestApp(this)
        startShell(app)
        assertEquals(1, app.wttr.requests.size)
        assertTrue("20°" in "${app.widgets.current["weather"]}")
        openTab("Settings")
        onNodeWithText("Use °F").performScrollTo().performClick()
        openTab("Clocks")
        shown("☁️ Cloudy +68°F").assertIsDisplayed()
        assertTrue("68°" in "${app.widgets.current["weather"]}")
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `a server changed in the settings is asked once`() = uiTest {
        val app = TestApp(this)
        startShell(app)
        openTab("Settings")
        typeServer("https://wttr.example.org")
        saveServer()
        openTab("Clocks")
        assertEquals(listOf("wttr.in", "wttr.example.org"), app.wttr.requests.map { it.host })
        shown("☁️ Cloudy +20°C").assertIsDisplayed()
    }

    @Test
    fun `a lost connection is tried again when the clocks are shown`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(offline = true))
        startShell(app)
        shown("Connection error").assertIsDisplayed()
        openTab("Settings")
        app.wttr.offline = false
        openTab("Clocks")
        shown("☁️ Cloudy +20°C").assertIsDisplayed()
    }

    @Test
    fun `another layout does not ask a server that just failed`() = uiTest {
        val app = TestApp(this, wttr = FakeWttr(status = 429))
        startShell(app)
        assertEquals(1, app.wttr.requests.size)
        for (size in listOf(rail, tablet, rail, phone, tablet)) {
            resize(app, size)
            shown("Weather unavailable").assertIsDisplayed()
        }
        assertEquals(1, app.wttr.requests.size)

        app.elapsedMillis += WeatherService.RETRY_INTERVAL.toMillis()
        app.wttr.status = 200
        resize(app, phone)
        assertEquals(2, app.wttr.requests.size)
        shown("☁️ Cloudy +20°C").assertIsDisplayed()
    }

    // The settings and the search

    @Test
    fun `an unsaved server keeps the settings open`() = uiTest {
        val shell = startShell(TestApp(this))
        openTab("Settings")
        typeServer("https://wttr.example.org")
        tab("Clocks").performClick()
        onNodeWithText("Unsaved changes").assertIsDisplayed()
        onNodeWithText("OK").performClick()
        assertEquals(Tab.Settings, shell.selected)

        runOnUiThread { back().onBackPressed() }
        onNodeWithText("Unsaved changes").assertIsDisplayed()
        onNodeWithText("OK").performClick()
        assertEquals(Tab.Settings, shell.selected)

        saveServer()
        openTab("Clocks")
        shown("Berlin").assertIsDisplayed()
    }

    private fun UiTest.typeServer(url: String) {
        // Out from under the bar.
        onNodeWithText("Import backup").performScrollTo()
        onNode(hasSetTextAction()).performTextReplacement(url)
    }

    private fun UiTest.saveServer() {
        onNodeWithContentDescription("Save server").performClick()
        onNodeWithText("OK").performClick()
    }

    @Test
    fun `the search keeps its text when the layout changes`() = uiTest {
        val app = TestApp(this, cities)
        startShell(app)
        openTab("Cities")
        onNode(hasSetTextAction()).performTextReplacement("Tok")
        resize(app, tablet)
        onNode(hasSetTextAction() and hasText("Tok")).assertIsDisplayed()
        assertEquals(0, countShown("New York"))
    }

    @Test
    fun `tells once that the last export was interrupted`() = uiTest {
        val app = TestApp(this, preferences = mapOf(BackupService.EXPORT_PENDING to true))
        startShell(app)
        onNodeWithText("closed during the last export", substring = true).assertIsDisplayed()
        onNodeWithText("OK").performClick()
        onNodeWithText("closed during the last export", substring = true).assertDoesNotExist()
        assertFalse(app.stored.contains("flutter.${BackupService.EXPORT_PENDING}"))
    }

    // Nothing covers anything

    @Test
    fun `nothing covers anything on a phone`() {
        for ((scale, inset) in listOf(1f to 0, 1f to 48, 2f to 24)) uiTest(fontScale = scale) {
            val app = TestApp(this, cities, preferences = favorites(City.Berlin, tokyo))
            app.insets = keyboard(0, navigationBar = with(density) { inset.dp.roundToPx() })
            startShell(app)
            val bar = tab("Clocks").getUnclippedBoundsInRoot()
            assertTrue(bar.bottom <= phone.height - inset.dp)
            val dots = onNodeWithContentDescription("City 1 of 2").getUnclippedBoundsInRoot()
            assertTrue(dots.bottom < bar.top)
            assertTrue(scrollable().getUnclippedBoundsInRoot().bottom <= dots.top)

            openTab("Cities")
            assertTrue(onNodeWithContentDescription("Add custom city").getUnclippedBoundsInRoot().bottom < bar.top)

            // A message belongs to its tab.
            openTab("Map")
            tapOnMap(City.Berlin, center = City.Berlin)
            val message = shown("Berlin · 12:20").assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(message.bottom < bar.top)
            assertTrue(title().getUnclippedBoundsInRoot().bottom < message.top)
            openTab("Clocks")
            assertEquals(0, countShown("Berlin · 12:20"))
        }
    }

    @Test
    fun `the rail scrolls above the keyboard of a landscape phone`() = uiTest {
        val app = TestApp(this)
        app.insets = keyboard(0)
        val shell = startShell(app, DpSize(800.dp, 360.dp))
        openTab("Cities")
        app.insets = keyboard(height = with(density) { 220.dp.roundToPx() })
        waitForIdle()
        tab("Settings").performScrollTo().performClick()
        assertEquals(Tab.Settings, shell.selected)
    }

    @Test
    fun `a cutout moves the pages beside the rail only once`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        app.insets = screenEdges(cutout = with(density) { 40.dp.roundToPx() })
        startShell(app, tablet)
        val rail = tab("Clocks").getUnclippedBoundsInRoot()
        assertTrue(rail.left >= 40.dp)
        val list = onNode(hasText("Tokyo", substring = true)).getUnclippedBoundsInRoot()
        assertTrue("${list.left} beside a rail that ends at ${rail.right}", list.left - rail.right < 40.dp)
    }

    private fun UiTest.title() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and isPlaced)

    private fun UiTest.assertTitle(title: String) {
        title().assertTextEquals(title)
    }

    private fun UiTest.leaveAndComeBack(app: TestApp) {
        runOnUiThread {
            app.leave()
            app.comeBack()
        }
        waitForIdle()
    }

    private fun UiTest.resize(app: TestApp, size: DpSize) {
        app.size = size
        waitForIdle()
    }

    private fun UiTest.back() = activity!!.onBackPressedDispatcher
}

private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

@OptIn(ExperimentalTestApi::class)
internal fun UiTest.tab(label: String): SemanticsNodeInteraction = onNode(isTab and hasText(label))

@OptIn(ExperimentalTestApi::class)
internal fun UiTest.openTab(label: String) {
    tab(label).performClick()
    waitForIdle()
    if (label == "Cities") waitForCities()
}

/**
 * They are sorted in another thread, for which no test waits by itself. Until then only Berlin is there.
 * The switches of the settings, which stay when they are hidden, do not count.
 */
@OptIn(ExperimentalTestApi::class)
internal fun UiTest.waitForCities() {
    waitUntil(timeoutMillis = 30_000) { onAllNodes(isToggleable() and isPlaced).fetchSemanticsNodes().isNotEmpty() }
    waitForIdle()
}

/** The first node with [text] that can be seen; pages of other tabs have it too. */
@OptIn(ExperimentalTestApi::class)
internal fun UiTest.shown(text: String): SemanticsNodeInteraction {
    val nodes = onAllNodesWithText(text)
    return nodes.displayed().firstOrNull() ?: nodes.onFirst()
}

@OptIn(ExperimentalTestApi::class)
internal fun UiTest.countShown(text: String): Int = onAllNodesWithText(text).displayed().size

private fun SemanticsNodeInteractionCollection.displayed(): List<SemanticsNodeInteraction> =
    fetchSemanticsNodes(atLeastOneRootRequired = false).indices.map(::get).filter { it.isDisplayed() }
