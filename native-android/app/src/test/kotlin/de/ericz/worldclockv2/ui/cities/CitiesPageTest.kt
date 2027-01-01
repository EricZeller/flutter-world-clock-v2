package de.ericz.worldclockv2.ui.cities

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.resourcesIn
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import java.util.Locale
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Port of test/pages/location_page_test.dart. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CitiesPageTest {
    private val cairo = City(
        name = "Cairo",
        country = "Egypt",
        timeZone = "Africa/Cairo",
        flag = "eg.webp",
        utc = "+03:00",
        weatherZone = "Cairo",
        latitude = 30.04,
        longitude = 31.24,
    )

    /** A custom city of an older version, without a country. */
    private val zuhause = City("Zuhause", "", "Asia/Tokyo", "", "+09:00", "Zuhause", isCustom = true)

    @Test
    fun `shows the stored city as favorite`() = uiTest {
        val stored = mapOf(CityRepository.SELECTED_CITY to tokyo.toJson().toString())
        showCities(TestApp(this, preferences = stored))
        assertEquals(listOf("Tokyo"), favoriteNames())
        assertTrue(isFavorite("Tokyo"))
        assertFalse(isFavorite("Berlin"))
    }

    @Test
    fun `checking cities adds and removes favorites`() = uiTest {
        val app = TestApp(this)
        var changes = 0
        showCities(app) { changes++ }
        assertEquals(listOf("Berlin"), favoriteNames())

        cityTile("Tokyo").performClick()
        assertEquals(listOf("Berlin", "Tokyo"), favoriteNames())
        assertTrue(isFavorite("Tokyo"))
        assertEquals(listOf(City.Berlin, tokyo), app.container.cities.loadFavorites())

        cityTile("Berlin").performClick()
        assertEquals(listOf("Tokyo"), favoriteNames())
        assertEquals(listOf(tokyo), app.container.cities.loadFavorites())
        assertEquals("older versions read the first favorite", tokyo, app.container.cities.loadSelectedCity())
        assertEquals(2, changes)
    }

    @Test
    fun `a city tapped on the map is added on request only`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        showCities(app)

        tapOnMap(cairo, center = City.Berlin, left = besideTheList)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()
        assertEquals("the tap alone adds nothing", listOf(City.Berlin), app.container.cities.loadFavorites())
        mainClock.advanceTimeBy(60_000)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()

        onNodeWithText("Add").performClick()
        waitForIdle()
        assertEquals(listOf(City.Berlin, cairo), app.container.cities.loadFavorites())
        onNodeWithText("Cairo added · 13:21").assertIsDisplayed()
        mainClock.advanceTimeBy(4_600)
        onAllNodesWithText("Cairo added · 13:21").assertCountEquals(0)

        tapOnMap(cairo, center = City.Berlin, left = besideTheList)
        onNodeWithText("Remove").performClick()
        waitForIdle()
        assertEquals(listOf(City.Berlin), app.container.cities.loadFavorites())
        onNodeWithText("Cairo removed · 13:21").assertIsDisplayed()
    }

    @Test
    fun `another tapped city takes the place of the one before`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        showCities(app)
        tapOnMap(cairo, center = City.Berlin, left = besideTheList)
        tapOnMap(City.Berlin, center = City.Berlin, left = besideTheList)
        onNodeWithText("Berlin · 12:20").assertIsDisplayed()
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        onNodeWithText("Remove").performClick()
        onNodeWithText("At least one city must stay").assertIsDisplayed()
    }

    @Test
    fun `what another tab changed is shown and takes back the tapped city`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, cities = listOf(City.Berlin, cairo))
        var revision by mutableIntStateOf(0)
        showCities(app, favoritesRevision = { revision })
        tapOnMap(cairo, center = City.Berlin, left = besideTheList)
        onNodeWithText("Cairo · 13:20").assertIsDisplayed()

        app.store {
            saveFavorites(listOf(cairo, City.Berlin, zuhause))
            saveCustomCities(listOf(zuhause))
        }
        revision++
        waitForIdle()
        onAllNodesWithText("Cairo · 13:20").assertCountEquals(0)
        assertEquals(listOf("Cairo", "Berlin", "Zuhause"), favoriteNames())
        assertEquals("those of the user first", listOf("Zuhause", "Berlin", "Cairo"), listedNames())
    }

    @Test
    fun `the last city cannot be removed`() = uiTest {
        showCities(TestApp(this))
        onNodeWithContentDescription("Remove").performClick()
        onNodeWithText("At least one city must stay").assertIsDisplayed()
        assertEquals(listOf("Berlin"), favoriteNames())
    }

    @Test
    fun `favorites can be removed and reordered`() = uiTest {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(City.Berlin, tokyo, newYork),
        )
        showCities(app)
        onAllNodesWithContentDescription("Remove")[1].performClick()
        waitForIdle()
        assertEquals(listOf("Berlin", "New York"), favoriteNames())

        handle(1).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, -20.dp.toPx())) }
            up()
        }
        waitForIdle()
        assertEquals(listOf("New York", "Berlin"), favoriteNames())
        assertEquals(listOf(newYork, City.Berlin), app.container.cities.loadFavorites())
    }

    /** The haptic feedback for what is done on a page with the favorites [stored]; `null` if there is none. */
    private fun feedback(vararg stored: City, action: PageTest.() -> Unit): Int? {
        var last = 0
        uiTest {
            lateinit var view: View
            setAppContent(TestApp(this, preferences = favorites(*stored))) {
                view = LocalView.current
                CitiesPage(favoritesRevision = 0, onFavoritesChanged = {}, computation = EmptyCoroutineContext)
            }
            waitForIdle()
            action()
            waitForIdle()
            last = shadowOf(view).lastHapticFeedbackPerformed()
        }
        return last.takeIf { it >= 0 }
    }

    private fun PageTest.sortBy(label: String) {
        onNodeWithContentDescription("Sort by").performClick()
        onNode(hasText(label) and hasClickAction()).performClick()
        waitForIdle()
    }

    @Test
    fun `changed favorites, another order and the button for a new city can be felt`() {
        val light = HapticFeedbackConstants.VIRTUAL_KEY
        assertEquals(light, feedback(City.Berlin) { cityTile("Tokyo").performClick() })
        assertEquals(light, feedback(City.Berlin, tokyo) { cityTile("Tokyo").performClick() })
        assertEquals(
            light,
            feedback(City.Berlin, tokyo) { onAllNodesWithContentDescription("Remove")[0].performClick() },
        )
        assertEquals(light, feedback(City.Berlin) { sortBy("Country") })
        assertEquals(
            light,
            feedback(City.Berlin) { onNodeWithContentDescription("Add custom city").performClick() },
        )
    }

    @Test
    fun `the last city and a tapped favorite cannot be felt`() {
        assertNull(feedback(City.Berlin) { onNodeWithContentDescription("Remove").performClick() })
        assertNull(feedback(City.Berlin) { handle(0).performClick() })
    }

    @Test
    fun `a long press on a button tells what it does`() = uiTest {
        showCities(TestApp(this, preferences = customCities(zuhause)))
        fun assertTells(label: String) {
            onNodeWithContentDescription(label).performTouchInput { longClick() }
            onNodeWithText(label).assertIsDisplayed()
            mainClock.advanceTimeBy(2_000)
            onAllNodesWithText(label).assertCountEquals(0)
        }
        for (label in listOf("Add custom city", "Sort by", "Show menu", "Remove")) assertTells(label)
        assertEquals("nothing else happened", listOf("Berlin"), favoriteNames())
    }

    @Test
    fun `the handle can be touched on 48 dp and tells what it is for when it is held`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        showCities(app)
        val icon = handle(1).getUnclippedBoundsInRoot()
        assertEquals("its icon is in the middle of them", 24f, icon.width.value, 0.5f)
        fun dragFrom(corner: Offset) = handle(1).performTouchInput {
            down(center + corner)
            repeat(10) { moveBy(Offset(0f, -9.dp.toPx())) }
            up()
        }
        val far = with(density) { 23.dp.toPx() }
        for (corner in listOf(Offset(-far, -far), Offset(far, -far), Offset(-far, far), Offset(far, far))) {
            val before = favoriteNames()
            dragFrom(corner)
            waitForIdle()
            assertEquals("$corner", before.reversed(), favoriteNames())
        }

        // Held in place it only tells what it is for, also if it is moved afterwards.
        handle(1).performTouchInput {
            down(center)
            advanceEventTime(600)
            move()
        }
        onNodeWithText("Drag to reorder").assertIsDisplayed()
        handle(1).performTouchInput {
            repeat(10) { moveBy(Offset(0f, -9.dp.toPx())) }
            up()
        }
        mainClock.advanceTimeBy(2_000)
        onAllNodesWithText("Drag to reorder").assertCountEquals(0)
        assertEquals(listOf("Berlin", "Tokyo"), favoriteNames())
        onAllNodes(isDialog()).assertCountEquals(0)
    }

    // The place of a tapped city

    private fun PageTest.assertStays(name: String) {
        val before = cityTile(name).top().value
        mainClock.autoAdvance = false
        cityTile(name).performClick()
        repeat(5) {
            mainClock.advanceTimeByFrame()
            assertEquals("not even one frame shows the shifted list", before, cityTile(name).top().value, 0.5f)
        }
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(before, cityTile(name).top().value, 0.5f)
    }

    @Test
    fun `the tapped city keeps its place when it becomes a favorite`() = uiTest {
        showCities(TestApp(this, cities = manyCities))
        scrollList(800.dp)
        assertStays("City 15")
        assertTrue(isFavorite("City 15"))
        assertEquals("the favorites are still out of sight", emptyList<String>(), favoriteNames())

        scrollList((-5000).dp)
        assertEquals(listOf("Berlin", "City 15"), favoriteNames())
    }

    @Test
    fun `the tapped city keeps its place when it is no favorite anymore`() = uiTest {
        val stored = favorites(City.Berlin, manyCities[3], manyCities[20], manyCities[5])
        val app = TestApp(this, cities = manyCities, preferences = stored)
        showCities(app)
        scrollList(1500.dp)
        assertStays("City 20")
        assertFalse(isFavorite("City 20"))
        assertEquals(listOf(City.Berlin, manyCities[3], manyCities[5]), app.container.cities.loadFavorites())
    }

    @Test
    fun `the tapped city keeps its place while the favorites are in sight`() = uiTest {
        val app = TestApp(this, cities = manyCities, preferences = favorites(City.Berlin, manyCities[9]))
        showCities(app)
        scrollList(50.dp)
        assertEquals(listOf("Berlin", "City 09"), favoriteNames())
        assertStays("City 02")
        assertEquals("the favorites went up", listOf("City 09", "City 02"), favoriteNames())
        assertEquals(3, app.container.cities.loadFavorites().size)
        assertStays("City 02")
        assertEquals(listOf("Berlin", "City 09"), favoriteNames())
    }

    @Test
    fun `the tapped city does not keep its place at the top of the list`() = uiTest {
        showCities(TestApp(this, cities = manyCities))
        val before = cityTile("City 03").top()
        val heading = onNodeWithText("Your cities").top()
        cityTile("City 03").performClick()
        assertEquals("the new favorite is in sight", listOf("Berlin", "City 03"), favoriteNames())
        assertEquals("it pushes the list down", before.value + 72, cityTile("City 03").top().value, 0.5f)
        assertEquals(heading, onNodeWithText("Your cities").top())
    }

    @Test
    fun `a city that cannot be removed does not hold the list later on`() = uiTest {
        showCities(TestApp(this, cities = manyCities, preferences = favorites(City.Berlin)))
        scrollList(60.dp)
        cityTile("Berlin").performClick()
        onNodeWithText("At least one city must stay").assertIsDisplayed()
        assertStays("City 02")
    }

    // The search and the order

    @Test
    fun `search filters the list`() = uiTest {
        showCities(TestApp(this))
        val field = onNode(hasSetTextAction())
        onNodeWithText("Search city or country").assertExists()
        field.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        search("japan")
        onNodeWithText("1 result").assertExists()
        onAllNodesWithText("Berlin").assertCountEquals(0)
        onNodeWithText("Tokyo").assertIsDisplayed()
        onAllNodesWithText("Your cities").assertCountEquals(0)
        onAllNodesWithText("All cities").assertCountEquals(0)
        search("nowhere")
        onNodeWithText("0 results").assertExists()
    }

    @Test
    fun `the favorites are back at the top after a search`() = uiTest {
        showCities(TestApp(this, cities = manyCities))
        val heading = onNodeWithText("Your cities").top()
        search("City 12")
        assertEquals(listOf("City 12"), listedNames())
        cityTile("City 12").performClick()
        assertTrue(isFavorite("City 12"))
        onNode(hasSetTextAction()).performTextClearance()
        waitForIdle()
        assertEquals(listOf("Berlin", "City 12"), favoriteNames())
        assertEquals(heading, onNodeWithText("Your cities").top())
    }

    /** Else a window without the focus gives it to the first field. Newer versions ignore it in Robolectric. */
    private fun useFingers() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    @Config(sdk = [24, 28])
    fun `the keyboard stays closed after the sort menu and the dialogs`() = uiTest {
        useFingers()
        showCities(TestApp(this))
        val search = onNode(hasSetTextAction() and !hasAnyAncestor(isDialog()))
        val keyboard = shadowOf(checkNotNull(activity).getSystemService(InputMethodManager::class.java))
        fun assertStaysClosed(opens: () -> Unit, closes: () -> Unit) {
            search.performClick()
            search.assertIsFocused()
            assertTrue(keyboard.isSoftInputVisible)
            opens()
            waitForIdle()
            assertFalse(keyboard.isSoftInputVisible)
            closes()
            waitForIdle()
            assertFalse(keyboard.isSoftInputVisible)
            // So the next tap is not the second one of a double tap.
            mainClock.advanceTimeBy(1_000)
        }
        fun favorite(name: String) = onNode(hasText(name) and hasContentDescription("Drag to reorder"))
        fun cancel() = onNodeWithText("Cancel").performClick()
        assertStaysClosed(
            opens = { onNodeWithContentDescription("Sort by").performClick() },
            closes = { onNodeWithText("Country").performClick() },
        )
        assertStaysClosed(opens = { onNodeWithContentDescription("Add custom city").performClick() }, closes = ::cancel)
        assertStaysClosed(opens = { favorite("Berlin").performClick() }, closes = ::cancel)
    }

    @Test
    @Config(sdk = [28])
    fun `a touch beside the search leaves it, one on it does not`() = uiTest(Screen.Tablet) {
        useFingers()
        showCities(TestApp(this, cities = manyCities))
        val search = onNode(hasSetTextAction())
        search.performClick()
        search.performTextInput("City")
        mainClock.advanceTimeBy(1_000)
        search.performClick()
        search.assertIsFocused()

        cityTile("City 01").performClick()
        search.assertIsNotFocused()
        assertTrue("the touch is one on the city as well", isFavorite("City 01"))
        search.assert(hasText("City"))

        mainClock.advanceTimeBy(1_000)
        search.performClick()
        list().performTouchInput { down(center); moveBy(Offset(0f, -100f)) }
        search.assertIsNotFocused()
        list().performTouchInput { up() }

        mainClock.advanceTimeBy(1_000)
        search.performClick()
        // The handle of the caret is a window as well, above that of the page.
        onAllNodes(isRoot()).onFirst().performTouchInput { click(centerRight - Offset(50f, 0f)) }
        search.assertIsNotFocused()
    }

    @Test
    fun `sorts all cities by what is chosen in the menu`() = uiTest {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, newYork, tokyo),
            preferences = favorites(tokyo, City.Berlin),
        )
        showCities(app)
        val stored = app.stored.all.toMap()
        assertEquals(listOf("Berlin", "New York", "Tokyo"), listedNames())
        val orders = mapOf(
            "Country" to listOf("Berlin", "Tokyo", "New York"),
            "UTC offset" to listOf("New York", "Berlin", "Tokyo"),
            "Continent" to listOf("New York", "Tokyo", "Berlin"),
            "City" to listOf("Berlin", "New York", "Tokyo"),
        )
        for ((label, names) in orders) {
            sortBy(label)
            onNodeWithContentDescription("Sort by").performClick()
            val marked = onAllNodes(isToggleable() and isOn() and hasAnyAncestor(isPopup())).fetchSemanticsNodes()
            assertEquals("the mark of the order", listOf(label), marked.flatMap { it.texts })
            onNode(hasText(label) and hasClickAction()).performClick()
            waitForIdle()
            assertEquals(label, names, listedNames())
            assertEquals(listOf("Tokyo", "Berlin"), favoriteNames())
        }
        assertEquals("the order is not kept", stored, app.stored.all)
    }

    // In German

    private val munich = City("Munich", "Germany", "Europe/Berlin", "de.webp", "+02:00", "Munich")
    private val legacy = City("Zuhause", "Atlantis", "Asia/Tokyo", "", "+09:00", "Zuhause", isCustom = true)

    private fun PageTest.showGerman() = showCities(
        TestApp(this, cities = listOf(City.Berlin, tokyo, munich), preferences = customCities(legacy)),
    )

    @Test
    fun `in German the countries are shown in German`() = uiTest(language = "de") {
        showGerman()
        onNode(hasText("Deutschland, UTC+02:00") and hasContentDescription("Zum Sortieren ziehen"))
            .assertIsDisplayed()
        onAllNodesWithText("Deutschland, UTC+02:00 \nEurope/Berlin").assertCountEquals(2)
        onNodeWithText("Japan, UTC+09:00 \nAsia/Tokyo").assertIsDisplayed()
        onNodeWithText("Atlantis, UTC+09:00 \nAsia/Tokyo").assertIsDisplayed()
        onAllNodesWithText("Germany", substring = true).assertCountEquals(0)
    }

    @Test
    fun `in German the cities are shown with their German names`() = uiTest(language = "de") {
        showGerman()
        val names = listOf("Zuhause", "Berlin", "München", "Tokio")
        assertEquals("the custom city as entered", names, listedNames())
        onAllNodesWithText("Munich").assertCountEquals(0)
    }

    @Test
    fun `in German the search finds German names`() = uiTest(language = "de") {
        showGerman()
        search("deutschland")
        onNodeWithText("2 Treffer").assertExists()
        assertEquals(listOf("Berlin", "München"), listedNames())
        search("Muenchen")
        onNodeWithText("1 Treffer").assertExists()
        search("munich")
        assertEquals("found by its English name", listOf("München"), listedNames())
        search("germany")
        onNodeWithText("2 Treffer").assertExists()
        search("atlantis")
        assertEquals(listOf("Zuhause"), listedNames())
    }

    // The city of the device's time zone

    private fun PageTest.showIn(zone: () -> String, vararg stored: City): TestApp {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(*stored),
        )
        showCities(app, zone)
        return app
    }

    private fun PageTest.assertSuggested(name: String?) {
        val shown = onAllNodes(hasText("Your time zone")).fetchSemanticsNodes().map { it.texts.first() }
        assertEquals(listOfNotNull(name), shown)
    }

    @Test
    fun `the city of the device's time zone is suggested and added on request`() = uiTest(language = "en-rDE") {
        val app = showIn({ "Europe/Berlin" }, tokyo)
        assertSuggested("Berlin")
        val card = onNodeWithText("Your time zone").getUnclippedBoundsInRoot()
        assertTrue(card.top < onNodeWithText("Your cities").top())
        assertEquals("beside the edge", 8f, card.left.value, 0.5f)
        assertEquals(8f, (window().getUnclippedBoundsInRoot().right - card.right).value, 0.5f)
        val field = onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        assertEquals("below the search", 8f, (card.top - field.bottom).value, 0.5f)

        onNodeWithContentDescription("Add").performClick()
        assertSuggested(null)
        assertEquals(listOf("Tokyo", "Berlin"), favoriteNames())
        assertTrue(isFavorite("Berlin"))
        assertEquals(listOf(tokyo, City.Berlin), app.container.cities.loadFavorites())
    }

    @Test
    fun `the suggested city is the one of the device, not of the app`() = uiTest(language = "en-rUS") {
        showIn({ "America/New_York" }, City.Berlin)
        assertSuggested("New York")
    }

    @Test
    fun `the suggested city changes when the app is opened again after a journey`() = uiTest(language = "en-rDE") {
        var zone = "America/New_York"
        val app = showIn({ zone }, tokyo)
        assertSuggested(null)
        val heading = onNodeWithText("Your cities").top()
        app.leave()
        zone = "Europe/Berlin"
        app.comeBack()
        waitForIdle()
        assertSuggested("Berlin")
        assertTrue("it is in sight and pushes the rest down", onNodeWithText("Your cities").top() > heading)
        app.leave()
        zone = "America/New_York"
        app.comeBack()
        waitForIdle()
        assertSuggested(null)
        assertEquals(heading, onNodeWithText("Your cities").top())
    }

    @Test
    fun `the suggested city follows the country of the device`() = uiTest(language = "en-rDE") {
        val app = showIn({ "Europe/Berlin" }, tokyo)
        assertSuggested("Berlin")
        app.leave()
        // The app keeps running when the language of the device changes.
        runOnUiThread {
            val resources = checkNotNull(activity).resources
            val configuration = Configuration(resources.configuration)
            configuration.setLocale(Locale.forLanguageTag("en-JP"))
            @Suppress("DEPRECATION")
            resources.updateConfiguration(configuration, resources.displayMetrics)
        }
        app.comeBack()
        waitForIdle()
        assertSuggested(null)
    }

    @Test
    fun `no city is guessed in another country than the device's`() = uiTest(language = "en-rUS") {
        showIn({ "Europe/Berlin" }, tokyo)
        assertSuggested(null)
    }

    @Test
    fun `no city is guessed in a language without a country`() = uiTest(language = "en") {
        showIn({ "Europe/Berlin" }, tokyo)
        assertSuggested(null)
    }

    @Test
    fun `no city is suggested if it is a favorite`() = uiTest(language = "en-rDE") {
        showIn({ "Europe/Berlin" }, City.Berlin, tokyo)
        assertSuggested(null)
    }

    @Test
    fun `no city is suggested once it is checked in the list`() = uiTest(language = "en-rDE") {
        showIn({ "Europe/Berlin" }, tokyo)
        cityTile("Berlin").performClick()
        assertSuggested(null)
        cityTile("Berlin").performClick()
        assertSuggested("Berlin")
    }

    @Test
    fun `no city is suggested if none matches`() = uiTest(language = "en-rDE") {
        showIn({ "Asia/Kolkata" }, tokyo)
        assertSuggested(null)
    }

    @Test
    fun `no city is suggested while searching`() = uiTest(language = "en-rDE") {
        showIn({ "Europe/Berlin" }, tokyo)
        onNode(hasSetTextAction()).performTextInput("ber")
        assertSuggested(null)
        assertEquals(listOf("Berlin"), listedNames())
        onNode(hasSetTextAction()).performTextClearance()
        assertSuggested("Berlin")
    }

    // Custom cities

    @Test
    fun `deleting the selected custom city falls back to Berlin`() = uiTest {
        val selected = mapOf(CityRepository.SELECTED_CITY to zuhause.toJson().toString())
        val app = TestApp(this, preferences = customCities(zuhause) + selected)
        app.store {
            saveWidgetCity(7, zuhause)
            saveWidgetCity(9, tokyo)
        }
        showCities(app)
        assertEquals(listOf("Zuhause"), favoriteNames())

        onNodeWithContentDescription("Show menu").performClick()
        onNode(hasText("Delete") and hasClickAction()).performClick()
        waitForIdle()

        onAllNodesWithText("Zuhause").assertCountEquals(0)
        assertEquals(listOf("Berlin"), favoriteNames())
        assertEquals(emptyList<City>(), app.container.cities.loadCustomCities())
        assertEquals(listOf(City.Berlin), app.container.cities.loadFavorites())
        assertEquals(mapOf(9 to tokyo), app.container.cities.loadWidgetCities())
    }

    @Test
    fun `screen readers can open the menu of a custom city`() = uiTest {
        showCities(TestApp(this, preferences = customCities(zuhause)))
        // What is merged into the check box is out of their reach, and not among these nodes.
        onNode(hasContentDescription("Show menu") and !isToggleable()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("Delete").assertIsDisplayed()
    }

    // The layout

    @Test
    fun `the map is beside the list from 840 dp on, else there is none`() = uiTest {
        val app = TestApp(this)
        app.size = DpSize(839.dp, 900.dp)
        showCities(app)
        assertEquals(839f, list().getUnclippedBoundsInRoot().width.value, 0.5f)
        app.size = DpSize(840.dp, 900.dp)
        waitForIdle()
        assertEquals(380f, list().getUnclippedBoundsInRoot().width.value, 0.5f)
    }

    @Test
    fun `the search stays when the layout changes`() = uiTest {
        val app = TestApp(this, cities = listOf(City.Berlin, tokyo, newYork))
        app.size = DpSize(480.dp, 840.dp)
        showCities(app)
        search("Tok")
        for (size in listOf(DpSize(1024.dp, 768.dp), DpSize(480.dp, 840.dp))) {
            app.size = size
            waitForIdle()
            onNode(hasSetTextAction() and hasText("Tok")).assertIsDisplayed()
            assertEquals(listOf("Tokyo"), listedNames())
            onNodeWithContentDescription("Add custom city").assertIsDisplayed()
        }
    }

    @Test
    fun `the list keeps its place when the map comes beside it`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, cities = manyCities)
        // On this screen both sizes have the same density.
        app.size = DpSize(480.dp, 800.dp)
        showCities(app)
        scrollList(500.dp)
        val first = listedNames()[1]
        val top = cityTile(first).top().value
        fun assertPlace(layout: String) {
            waitForIdle()
            assertEquals("$first $layout", top, cityTile(first).top().value, 1f)
        }
        app.size = DpSize(1280.dp, 800.dp)
        assertPlace("beside the map")
        app.size = DpSize(480.dp, 800.dp)
        assertPlace("without the map")
    }

    @Test
    fun `messages stay above the bar and the keyboard, where the list ends as well`() = uiTest {
        val app = TestApp(this, cities = manyCities)
        val pixels = density.density
        app.insets = keyboard(height = 0, navigationBar = (100 * pixels).toInt())
        showCities(app)
        val screen = window().getUnclippedBoundsInRoot().height.value
        assertEquals("the list goes on behind the bar", screen, list().getUnclippedBoundsInRoot().bottom.value, 0.5f)

        fun assertMessageAbove(covered: Int) {
            onNodeWithContentDescription("Remove").performClick()
            waitForIdle()
            val message = onNodeWithText("At least one city must stay").getUnclippedBoundsInRoot()
            assertEquals(screen - covered - 10 - 14, message.bottom.value, 1f)
        }
        assertMessageAbove(100)
        mainClock.advanceTimeBy(5_000)

        app.insets = keyboard(height = (300 * pixels).toInt(), navigationBar = (100 * pixels).toInt())
        waitForIdle()
        assertMessageAbove(300)
        assertEquals("the list ends there", screen - 300, list().getUnclippedBoundsInRoot().bottom.value, 0.5f)
    }

    @Test
    fun `the last cities can be scrolled out from under the bar`() = uiTest {
        val app = TestApp(this, cities = manyCities)
        val pixels = density.density
        app.insets = keyboard(height = 0, navigationBar = (100 * pixels).toInt())
        showCities(app)
        fun assertRoomBelowTheLast(room: Float) {
            waitForIdle()
            scrollList(10_000.dp)
            val last = cityTile("City 30").getUnclippedBoundsInRoot()
            assertEquals(room, (window().getUnclippedBoundsInRoot().height - last.bottom).value, 0.5f)
        }
        assertRoomBelowTheLast(100f + 24f)
        app.insets = keyboard(height = (300 * pixels).toInt(), navigationBar = (100 * pixels).toInt())
        assertRoomBelowTheLast(300f + 24f)
    }

    // Screen readers

    @Test
    fun `screen readers can move favorites and hear each once`() = uiTest {
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, newYork),
            preferences = favorites(City.Berlin, tokyo, newYork),
        )
        showCities(app)
        fun favorite(index: Int) =
            onAllNodes(hasContentDescription("Drag to reorder"))[index].fetchSemanticsNode()
        fun actions(index: Int) = favorite(index).config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move down", "Move to the end"), actions(0).map { it.label })
        assertEquals(
            listOf("Move to the start", "Move up", "Move down", "Move to the end"),
            actions(1).map { it.label },
        )
        assertEquals(listOf("Move to the start", "Move up"), actions(2).map { it.label })

        runOnUiThread { actions(0).last().action() }
        waitForIdle()
        assertEquals(listOf("Tokyo", "New York", "Berlin"), favoriteNames())
        runOnUiThread { actions(2).last().action() }
        waitForIdle()
        assertEquals(listOf("Tokyo", "Berlin", "New York"), favoriteNames())
        assertEquals(listOf(tokyo, City.Berlin, newYork), app.container.cities.loadFavorites())

        assertEquals(listOf("Tokyo", "Japan, UTC+09:00"), favorite(0).texts)
        val labels = favorite(0).config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("Drag to reorder"), labels)
        val tap = favorite(0).config[SemanticsActions.OnClick]
        assertEquals("what a tap does", "Edit", tap.label)
        assertEquals(
            listOf("Tokyo", "Japan, UTC+09:00 \nAsia/Tokyo"),
            cityTile("Tokyo").fetchSemanticsNode().texts,
        )

        runOnUiThread { checkNotNull(tap.action)() }
        waitForIdle()
        onNodeWithText("Custom name").assertIsDisplayed()
    }

    @Test
    fun `the actions that move a favorite have the names of Flutter`() {
        val names = mapOf(
            "en" to listOf("Move to the start", "Move up", "Move down", "Move to the end"),
            "de" to listOf(
                "An den Anfang verschieben",
                "Nach oben verschieben",
                "Nach unten verschieben",
                "An das Ende verschieben",
            ),
            "es" to listOf("Mover al principio", "Mover hacia arriba", "Mover hacia abajo", "Mover al final"),
            "fr" to listOf(
                "Déplacer vers le début",
                "Déplacer vers le haut",
                "Déplacer vers le bas",
                "Déplacer vers la fin",
            ),
            "pt" to listOf("Mover para o início", "Mover para cima", "Mover para baixo", "Mover para o final"),
        )
        val actions = listOf(
            R.string.reorder_to_start,
            R.string.reorder_up,
            R.string.reorder_down,
            R.string.reorder_to_end,
        )
        for ((language, expected) in names) {
            assertEquals(expected, actions.map(resourcesIn(language)::getString))
        }
    }
}
