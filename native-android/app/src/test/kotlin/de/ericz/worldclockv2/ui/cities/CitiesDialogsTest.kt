package de.ericz.worldclockv2.ui.cities

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The tests of test/pages/location_page_test.dart that go through the dialogs for names and custom cities. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CitiesDialogsTest {
    private fun PageTest.click(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun PageTest.tapFavorite(name: String) {
        onNode(hasText(name) and hasContentDescription("Drag to reorder")).performClick()
        waitForIdle()
    }

    /** Types into a field of the open dialog; the search of the page behind it is a field as well. */
    private fun PageTest.enter(field: DialogField, text: String) {
        val isField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        onAllNodes(isField and hasAnyAncestor(isDialog()))[field.ordinal].performTextReplacement(text)
        waitForIdle()
    }

    private fun PageTest.enterName(name: String) = enter(DialogField.Name, name)

    // A name of the user's own

    @Test
    fun `a name of the user's own is shown for the favorite and its widget`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        app.store { saveWidgetCity(7, tokyo) }
        var changes = 0
        showCities(app) { changes++ }

        tapFavorite("Tokyo")
        enterName(" Mama ")
        click("OK")

        assertEquals(listOf("Berlin", "Mama"), favoriteNames())
        onAllNodesWithText("Tokyo, Japan, UTC+09:00", substring = true).assertCountEquals(2)
        assertTrue("in the list of all cities as well", isFavorite("Mama"))
        assertEquals(listOf(null, "Mama"), app.container.cities.loadFavorites().map { it.label })
        assertEquals("Mama", app.container.cities.loadWidgetCities()[7]!!.label)
        assertEquals(1, changes)
    }

    @Test
    fun `a name of the user's own is gone when it is empty or the one of the city`() {
        for (name in listOf("", "  ", "Tokyo")) uiTest {
            val app = TestApp(this, preferences = favorites(tokyo.withLabel("Mama")))
            showCities(app)
            tapFavorite("Mama")
            enterName(name)
            click("OK")
            onAllNodesWithText("Mama").assertCountEquals(0)
            assertNull("\"$name\"", app.container.cities.loadFavorites().single().label)
        }
    }

    @Test
    fun `a name of the user's own stays when the dialog is canceled`() = uiTest {
        val app = TestApp(this, preferences = favorites(tokyo.withLabel("Mama")))
        showCities(app)
        tapFavorite("Mama")
        onNodeWithText("Leave empty to show Tokyo.").assertIsDisplayed()
        enterName("Papa")
        click("Cancel")
        assertEquals(listOf("Mama"), favoriteNames())
        assertTrue(isFavorite("Mama"))
        assertEquals("Mama", app.container.cities.loadFavorites().single().label)
    }

    @Test
    fun `a name of the user's own finds the city as well`() = uiTest {
        showCities(TestApp(this, preferences = favorites(City.Berlin, tokyo.withLabel("Mama"))))
        for (query in listOf("mama", "tokyo")) {
            search(query)
            assertEquals(query, listOf("Mama"), listedNames())
            assertTrue(query, isFavorite("Mama"))
            onNodeWithText("Tokyo, Japan, UTC+09:00", substring = true).assertIsDisplayed()
        }
    }

    @Test
    fun `a tap on the handle is one on the favorite`() = uiTest {
        showCities(TestApp(this))
        handle(0).performClick()
        waitForIdle()
        onNodeWithText("Custom name").assertIsDisplayed()
    }

    @Test
    fun `the name of a custom city is edited with the rest of it`() = uiTest {
        val home = custom(country = "Japan", flag = "jp.webp", name = "Home")
        showCities(TestApp(this, preferences = customCities(home) + favorites(home)))
        tapFavorite("Home")
        onNodeWithText("Edit custom city").assertIsDisplayed()
    }

    // A second city tapped before the dialog of the first covers the page

    private fun PageTest.nameInDialog(): String {
        val isField = SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        return onAllNodes(isField and hasAnyAncestor(isDialog()))[DialogField.Name.ordinal]
            .fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    }

    @Test
    fun `what is entered for a custom city is not saved for another one`() = uiTest {
        val cabin = custom(country = "Germany", timeZone = "Europe/Berlin", flag = "de.webp", name = "Cabin")
        val boat = custom(country = "Japan", flag = "jp.webp", name = "Boat")
        val app = TestApp(this, preferences = customCities(cabin, boat) + favorites(cabin, boat))
        showCities(app)
        tapFavorite("Cabin")
        tapFavorite("Boat")
        assertEquals("Boat", nameInDialog())
        enterName("Hut")
        onNode((hasText("Add") or hasText("Save")) and hasClickAction()).performClick()
        waitForIdle()

        val expected = listOf("Cabin" to "Europe/Berlin", "Hut" to "Asia/Tokyo")
        assertEquals(expected, app.container.cities.loadCustomCities().map { it.name to it.timeZone })
        assertEquals(expected, app.container.cities.loadFavorites().map { it.name to it.timeZone })
    }

    @Test
    fun `a name of the user's own is not offered for another favorite`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin.withLabel("Papa"), tokyo))
        showCities(app)
        tapFavorite("Papa")
        tapFavorite("Tokyo")
        assertEquals("", nameInDialog())
        enterName("Mama")
        click("OK")
        assertEquals(listOf("Papa", "Mama"), app.container.cities.loadFavorites().map { it.label })
    }

    // Custom cities

    @Test
    fun `adds a custom city to the favorites`() = uiTest {
        val app = TestApp(this)
        showCities(app)
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        enterName("Zuhause")
        // Japan has a single time zone, which is picked with it.
        enter(DialogField.Country, "jap")
        click("Japan")
        click("Add")

        assertEquals(listOf("Berlin", "Zuhause"), favoriteNames())
        assertTrue("it is in the list as well", isFavorite("Zuhause"))
        val city = app.container.cities.loadCustomCities().single()
        assertEquals(
            listOf("Zuhause", "Asia/Tokyo", "Japan", "jp.webp"),
            listOf(city.name, city.timeZone, city.country, city.flag),
        )
        assertTrue(city.isCustom)
        assertEquals(listOf(City.Berlin, city), app.container.cities.loadFavorites())
    }

    @Test
    fun `a custom city added again replaces the equal one`() = uiTest {
        val home = custom(country = "Japan", flag = "jp.webp")
        val app = TestApp(this, preferences = customCities(home) + favorites(home))
        showCities(app)
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        enterName("Zuhause")
        enter(DialogField.Country, "jap")
        click("Japan")
        click("Add")

        assertEquals(listOf("Zuhause"), favoriteNames())
        assertEquals(listOf(home), app.container.cities.loadCustomCities())
        assertEquals(listOf(home), app.container.cities.loadFavorites())
    }

    @Test
    fun `a custom city can get a zone of its country without a city`() = uiTest {
        val madrid = bundled("Madrid", "Spain", "Europe/Madrid", "es.webp", "+02:00")
        val app = TestApp(
            this,
            cities = listOf(City.Berlin, tokyo, madrid),
            countryZones = """
                {"es": [
                    ["Europe/Madrid", 40.4, -3.6833, "Spain (mainland)"],
                    ["Africa/Ceuta", 35.8833, -5.3167, "Ceuta, Melilla"],
                    ["Atlantic/Canary", 28.1, -15.4, "Canary Islands"]
                ]}
            """,
        )
        showCities(app)
        onNodeWithContentDescription("Add custom city").performClick()
        waitForIdle()
        enterName("Zuhause")
        enter(DialogField.Country, "spain")
        click("Spain")
        enter(DialogField.TimeZone, "canary")
        click("Atlantic/Canary")
        click("Add")

        val city = app.container.cities.loadCustomCities().single()
        assertEquals("Atlantic/Canary", city.timeZone)
        assertEquals("+01:00", city.utc)
        assertEquals(28.1 to -15.4, city.latitude to city.longitude)
    }

    /** Opens the dialog of the only custom city and confirms it. */
    private fun PageTest.editCustomCity() {
        onNodeWithContentDescription("Show menu").performClick()
        waitForIdle()
        click("Edit")
        click("Save")
    }

    @Test
    fun `editing a favorite custom city keeps its place`() = uiTest {
        val before = custom(country = "Japan")
        val app = TestApp(this, preferences = customCities(before) + favorites(before, City.Berlin))
        app.store { saveWidgetCity(7, before) }
        showCities(app)
        // Saved without a flag, it gets the one of its country, so it stays equal to the old one.
        editCustomCity()
        assertEquals(listOf("Zuhause", "Berlin"), favoriteNames())
        assertEquals("jp.webp", app.container.cities.loadFavorites().first().flag)
        assertEquals("jp.webp", app.container.cities.loadWidgetCities()[7]!!.flag)
    }

    @Test
    fun `a favorite custom city whose country is renamed stays in place`() = uiTest {
        val before = custom(country = "Deutschland", timeZone = "Europe/Berlin", flag = "de.webp")
        val app = TestApp(this, preferences = customCities(before) + favorites(tokyo, before, City.Berlin))
        app.store { saveWidgetCity(7, before) }
        showCities(app)
        // The typed country becomes the bundled name, so it is no longer equal to the old one.
        editCustomCity()
        assertEquals(listOf("Tokyo", "Zuhause", "Berlin"), favoriteNames())
        assertEquals("Germany", app.container.cities.loadFavorites()[1].country)
        assertEquals("Germany", app.container.cities.loadCustomCities().single().country)
        assertEquals("Germany", app.container.cities.loadWidgetCities()[7]!!.country)
    }

    @Test
    fun `editing a custom city does not make it a favorite`() = uiTest {
        showCities(TestApp(this, preferences = customCities(custom())))
        editCustomCity()
        assertEquals(listOf("Berlin"), favoriteNames())
    }

    // Custom cities and names of the user's own

    /** Opens the dialog of a custom city by its menu and gives the city another [name]. */
    private fun PageTest.changeName(menu: SemanticsNodeInteraction, name: String) {
        menu.performClick()
        waitForIdle()
        click("Edit")
        enterName(name)
        onNode((hasText("Add") or hasText("Save")) and hasClickAction()).performClick()
        waitForIdle()
    }

    @Test
    fun `a custom city with a name of the user's own can be edited and deleted`() = uiTest {
        val cabin = custom(country = "Germany", timeZone = "Europe/Berlin", flag = "de.webp", name = "Cabin")
        val app = TestApp(
            this,
            // Only a restored backup has such a favorite.
            preferences = customCities(cabin) + favorites(City.Berlin, cabin.withLabel("Retreat")),
        )
        var revision by mutableIntStateOf(0)
        showCities(app, favoritesRevision = { revision })
        assertEquals(listOf("Berlin", "Retreat"), favoriteNames())
        changeName(onNodeWithContentDescription("Show menu"), "Chalet")
        assertEquals(listOf("Chalet"), app.container.cities.loadCustomCities().map { it.name })
        assertEquals(listOf("Berlin", "Chalet"), favoriteNames())

        val chalet = app.container.cities.loadCustomCities().single()
        app.store { saveFavorites(listOf(City.Berlin, chalet.withLabel("Alps"))) }
        revision++
        waitForIdle()
        assertEquals(listOf("Berlin", "Alps"), favoriteNames())
        onNodeWithContentDescription("Show menu").performClick()
        waitForIdle()
        click("Delete")
        assertEquals(emptyList<City>(), app.container.cities.loadCustomCities())
        assertEquals(listOf(City.Berlin), app.container.cities.loadFavorites())
        onAllNodesWithText("Alps").assertCountEquals(0)
    }

    @Test
    fun `a custom city that gets the name of a favorite updates that one in its place`() = uiTest {
        val home = custom(country = "Japan", name = "Home")
        val office = custom(country = "Japan", flag = "jp.webp", name = "Office")
        val app = TestApp(
            this,
            preferences = customCities(home, office) + favorites(home.withLabel("My Home"), City.Berlin),
        )
        showCities(app)
        // That of the last custom city, which is the one that is no favorite.
        changeName(onAllNodesWithContentDescription("Show menu").onLast(), "Home")
        val favorites = app.container.cities.loadFavorites()
        assertEquals(listOf(home, City.Berlin), favorites)
        assertEquals("jp.webp", favorites.first().flag)
        assertEquals("My Home", favorites.first().label)
        assertEquals(listOf("My Home", "Berlin"), favoriteNames())
        assertEquals("once in the list", listOf("My Home", "Berlin", "Tokyo"), listedNames())
    }

    @Test
    fun `cities of the same name in two countries have names of their own`() = uiTest {
        val india = bundled("Hyderabad", "India", "Asia/Kolkata", "in.webp", "+05:30")
        val pakistan = bundled("Hyderabad", "Pakistan", "Asia/Karachi", "pk.webp", "+05:00")
        val app = TestApp(this, cities = listOf(india, pakistan), preferences = favorites(india, pakistan))
        showCities(app)
        fun nameInList(country: String) =
            onNode(hasText(country, substring = true) and isToggleable()).fetchSemanticsNode().texts.first()

        fun rename(index: Int, name: String) {
            onAllNodes(hasContentDescription("Drag to reorder"))[index].performClick()
            waitForIdle()
            enterName(name)
            click("OK")
        }
        rename(0, "Work")
        assertEquals("Work" to "Hyderabad", nameInList("India") to nameInList("Pakistan"))
        rename(0, "")
        rename(1, "Work")
        assertEquals("Hyderabad" to "Work", nameInList("India") to nameInList("Pakistan"))
        assertEquals(listOf(null, "Work"), app.container.cities.loadFavorites().map { it.label })
    }
}
