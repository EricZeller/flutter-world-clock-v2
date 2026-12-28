package de.ericz.worldclockv2.ui.cities

import android.view.KeyEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPlaceNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The dialog on the screen. What it offers and saves is up to [CustomCityStateTest]. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CustomCityDialogTest {
    private var language by mutableStateOf("en")

    private fun PageTest.showDialog(
        editing: City? = null,
        cities: List<City> = LogicData.cities,
        countryZones: Map<String, List<CountryZone>> = allCountryZones,
        app: TestApp = TestApp(this),
    ): DialogResult<City> {
        val result = DialogResult<City>()
        setAppContent(app) {
            CompositionLocalProvider(LocalPlaceNames provides LogicData.placeNames(language)) {
                if (!result.isClosed) {
                    CustomCityDialog(cities, countryZones, editing, result::close, onDismiss = { result.close() })
                }
            }
        }
        waitForIdle()
        return result
    }

    @Test
    fun `a new city is entered and saved`() = uiTest {
        val result = showDialog(cities = fewCities, countryZones = emptyMap())
        onNodeWithText("Add custom city").assertExists()
        onNodeWithText("Pick a country first").assertExists()
        field(DialogField.TimeZone).assertIsNotEnabled()
        arrow(DialogField.TimeZone).assertIsNotEnabled()
        onNodeWithText("Add").assertIsNotEnabled()

        type(DialogField.Name, "Zuhause")
        type(DialogField.Country, "united")
        assertEquals(listOf("United States"), menuEntries())
        pick("United States")
        onNodeWithText("Pick a country first").assertDoesNotExist()
        field(DialogField.TimeZone).assertIsEnabled()
        onNodeWithText("Add").assertIsNotEnabled()

        tap(field(DialogField.TimeZone))
        assertEquals(listOf("America/Los Angeles", "America/New York"), menuEntries())
        pick("America/New York")
        onNodeWithText("Add").assertIsEnabled().performClick()

        waitForIdle()
        val city = checkNotNull(result.value)
        assertEquals(
            listOf("Zuhause", "United States", "us.webp", "America/New_York", "-04:00", "Zuhause, United States"),
            listOf(city.name, city.country, city.flag, city.timeZone, city.utc, city.weatherZone),
        )
        assertTrue(city.isCustom)
    }

    @Test
    fun `what does not fit is marked until it is fixed`() = uiTest {
        val editing = custom(country = "Germany", flag = "jp.webp", timeZone = "America/New_York")
        val result = showDialog(editing, fewCities, emptyMap())
        onNodeWithText("Edit custom city").assertExists()
        assertEquals("Japan", typedText(DialogField.Country))
        assertEquals("America/New York", typedText(DialogField.TimeZone))
        assertEquals("Not a time zone of this country", errorOf(DialogField.TimeZone))
        onNodeWithText("Not a time zone of this country").assertExists()
        onNodeWithText("Add").assertIsNotEnabled()

        tap(field(DialogField.TimeZone))
        assertEquals(listOf("Asia/Tokyo"), menuEntries())
        pick("Asia/Tokyo")
        onNodeWithText("Not a time zone of this country").assertDoesNotExist()
        onNodeWithText("Add").performClick()
        waitForIdle()
        assertEquals("Japan" to "Asia/Tokyo", result.value?.let { it.country to it.timeZone })
    }

    @Test
    fun `an unknown country is marked until one of the list is picked`() = uiTest {
        val editing = custom(country = "Atlantis", timeZone = "Asia/Tokyo")
        showDialog(editing, fewCities, emptyMap())
        assertEquals("Atlantis", typedText(DialogField.Country))
        assertEquals("Pick a country from the list", errorOf(DialogField.Country))
        assertEquals("Asia/Tokyo", typedText(DialogField.TimeZone))
        field(DialogField.TimeZone).assertIsNotEnabled()
        onNodeWithText("Add").assertIsNotEnabled()

        find(DialogField.Country, "jap", "Japan")
        assertNull(errorOf(DialogField.Country))
        assertEquals("Asia/Tokyo", typedText(DialogField.TimeZone))
        onNodeWithText("Add").assertIsEnabled()
    }

    @Test
    fun `the picked zone tells where it applies`() = uiTest {
        showDialog()
        find(DialogField.Country, "spain", "Spain")
        onNodeWithText("Spain (mainland)").assertExists()

        tap(field(DialogField.TimeZone))
        assertEquals(listOf("Africa/Ceuta", "Atlantic/Canary", "Europe/Madrid"), menuEntries())
        pick("Africa/Ceuta")
        assertEquals("Africa/Ceuta", typedText(DialogField.TimeZone))
        onNodeWithText("Ceuta, Melilla").assertExists()
    }

    @Test
    fun `a new app language relabels the picked country`() = uiTest {
        showDialog(cities = fewCities, countryZones = emptyMap())
        type(DialogField.Name, "Zuhause")
        find(DialogField.Country, "germ", "Germany")

        language = "de"
        waitForIdle()
        assertEquals("Deutschland", typedText(DialogField.Country))
        onNodeWithText("Add").assertIsEnabled()
        type(DialogField.Country, "frankr")
        assertEquals(listOf("Frankreich"), menuEntries())
    }

    @Test
    fun `the country menu stays below its field with the keyboard up`() = uiTest {
        showDialog()
        setDialogInsets(keyboard = 336.dp, statusBar = 48.dp, navigationBar = 24.dp)
        tap(field(DialogField.Country))

        val field = field(DialogField.Country).getUnclippedBoundsInRoot()
        val menu = menu().getUnclippedBoundsInRoot()
        assertTrue("the menu opens below the field, not over it", menu.top >= field.bottom)
        assertTrue("and ends above the keyboard", menu.bottom + 8.dp <= (914 - 336).dp)
        assertEquals("30% of the space above the keyboard", (914 - 336) * 0.3f, (menu.height + 16.dp).value, 1f)
        screenshot("dialogs/custom_countries_keyboard")
    }

    @Test
    fun `the time zone menu stays below its field with the keyboard up`() = uiTest {
        showDialog()
        setDialogInsets(keyboard = 336.dp, statusBar = 48.dp, navigationBar = 24.dp)
        find(DialogField.Country, "russia", "Russia")
        assertEquals("Russia", typedText(DialogField.Country))

        field(DialogField.TimeZone).performScrollTo()
        tap(field(DialogField.TimeZone))
        assertTrue("the zones of Russia", menuEntries().isNotEmpty())
        val field = field(DialogField.TimeZone).getUnclippedBoundsInRoot()
        val menu = menu().getUnclippedBoundsInRoot()
        assertTrue(menu.top >= field.bottom)
        assertTrue(menu.bottom + 8.dp <= (914 - 336).dp)
    }

    @Test
    fun `long lists of zones fit on a small phone`() = uiTest(Screen.Narrow) {
        showDialog()
        type(DialogField.Name, "Zuhause")
        find(DialogField.Country, "indonesia", "Indonesia")
        find(DialogField.TimeZone, "bali", "Asia/Makassar")
        val comment = "Borneo (east, south), Sulawesi/Celebes, Bali, Nusa Tengarra, Timor (west)"
        onNodeWithText(comment).assertExists()

        find(DialogField.Country, "russia", "Russia")
        tap(field(DialogField.TimeZone))
        assertTrue(menuEntries().isNotEmpty())
    }

    @Test
    fun `a tap beside the menu closes only the menu`() = uiTest {
        val result = showDialog()
        type(DialogField.Country, "germ")
        tap(onNodeWithText("Add custom city"))
        menu().assertDoesNotExist()
        assertEquals("germ", typedText(DialogField.Country))
        assertFalse(result.isClosed)

        type(DialogField.Country, "ger")
        menu().assertExists()
        tap(field(DialogField.Name))
        menu().assertDoesNotExist()
        field(DialogField.Name).assertIsFocused()
    }

    @Test
    fun `cancel needs one tap even with an open menu`() = uiTest {
        val result = showDialog()
        type(DialogField.Country, "germ")
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        assertTrue(result.isClosed)
        assertNull(result.value)
    }

    @Test
    fun `a tap beside the dialog closes it`() = uiTest {
        val result = showDialog()
        type(DialogField.Country, "germ")
        tapBesideDialog()
        assertTrue("even with an open menu", result.isClosed)
        assertNull(result.value)
    }

    @Test
    fun `back closes the menu first, then the dialog`() = uiTest {
        val app = TestApp(this)
        val result = showDialog(app = app)
        type(DialogField.Country, "germ")
        pressBack()
        menu().assertDoesNotExist()
        assertFalse(result.isClosed)
        assertTrue(app.modals.isAnyOpen)
        pressBack()
        assertTrue(result.isClosed)
        waitForIdle()
        assertFalse(app.modals.isAnyOpen)
    }

    @Test
    fun `escape closes the menu first, then the dialog`() = uiTest {
        val result = showDialog()
        type(DialogField.Country, "germ")
        press(KeyEvent.KEYCODE_ESCAPE)
        menu().assertDoesNotExist()
        assertFalse(result.isClosed)
        press(KeyEvent.KEYCODE_ESCAPE)
        assertTrue(result.isClosed)
    }

    @Test
    fun `a widget that is tapped meanwhile closes the menu and the dialog`() = uiTest {
        val app = TestApp(this)
        val result = showDialog(app = app)
        type(DialogField.Country, "germ")
        app.modals.dismissAll()
        waitForIdle()
        assertTrue(result.isClosed)
        assertFalse(app.modals.isAnyOpen)
    }

    @Test
    fun `done on the keyboard picks the highlighted entry and leaves the field`() = uiTest {
        showDialog()
        type(DialogField.Country, "ger")
        assertEquals(listOf("Algeria", "Germany", "Niger", "Nigeria", "Palau"), menuEntries())
        type(DialogField.Country, "germ")
        field(DialogField.Country).performImeAction()
        waitForIdle()
        menu().assertDoesNotExist()
        assertEquals("Germany", typedText(DialogField.Country))
        assertEquals("Europe/Berlin", typedText(DialogField.TimeZone))
        field(DialogField.Country).assert(SemanticsMatcher.expectValue(SemanticsProperties.Focused, false))
    }

    @Test
    fun `screen readers get the labels and can open the menu`() = uiTest {
        showDialog()
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.HintText, "Country")).assertExists()
        onNodeWithContentDescription("Dismiss").assertExists()
        field(DialogField.Country).performSemanticsAction(SemanticsActions.Expand)
        waitForIdle()
        assertEquals("Afghanistan", menuEntries().first())
        field(DialogField.Country).performSemanticsAction(SemanticsActions.Collapse)
        waitForIdle()
        menu().assertDoesNotExist()
        onNode(hasSetTextAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertExists()
    }
}
