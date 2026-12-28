package de.ericz.worldclockv2.ui.cities

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.picture
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.squareBefore
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.theme.ThemeExtras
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
        onContent: @Composable () -> Unit = {},
    ): DialogResult<City> {
        val result = DialogResult<City>()
        setAppContent(app) {
            onContent()
            CompositionLocalProvider(LocalPlaceNames provides LogicData.placeNames(language)) {
                if (!result.isClosed) {
                    CustomCityDialog(cities, countryZones, editing, result::close, { result.close() })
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
            listOf("Zuhause", "United States", "us.webp", "America/New_York", "-04:00"),
            listOf(city.name, city.country, city.flag, city.timeZone, city.utc),
        )
        assertEquals("Zuhause, United States", city.weatherZone)
        assertTrue(city.isCustom)
    }

    @Test
    fun `the icons and corners are those of the Flutter app`() {
        for (editing in listOf(null, custom(country = "Japan", flag = "jp.webp"))) uiTest {
            lateinit var colors: ColorScheme
            var iconColor = Color.Unspecified
            showDialog(editing) {
                colors = MaterialTheme.colorScheme
                iconColor = ThemeExtras.iconColor
            }
            val picture = picture("dialogs/custom_${editing?.name ?: "new"}", onNode(isDialog()))
            val (icon, text) =
                if (editing == null) R.drawable.ic_add_location_alt_outlined to "Add custom city"
                else R.drawable.ic_edit_location_alt_outlined to "Edit custom city"
            val title = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
            picture.assertIcon(icon, iconColor, at = title.squareBefore(24.dp, gap = 12.dp))

            fun assertFieldIcon(field: DialogField, icon: Int, color: Color, height: Dp) {
                val bounds = field(field).getUnclippedBoundsInRoot()
                // In the middle of 48 dp at the start of the box, which the text below is not a part of.
                val (left, top) = bounds.left + 12.dp to bounds.top + (height - 24.dp) / 2
                picture.assertIcon(icon, color, DpRect(left, top, left + 24.dp, top + 24.dp))
            }
            val usual = colors.onSurfaceVariant
            val disabled = colors.onSurface.copy(alpha = 0.38f)
            assertFieldIcon(DialogField.Name, R.drawable.ic_location_city_rounded, usual, 56.dp)
            // The flag of the country is in its place otherwise.
            if (editing == null) {
                assertFieldIcon(DialogField.Country, R.drawable.ic_public_rounded, usual, 64.dp)
            }
            val zoneColor = if (editing == null) disabled else usual
            assertFieldIcon(DialogField.TimeZone, R.drawable.ic_schedule_rounded, zoneColor, 64.dp)

            val field = field(DialogField.Name).getUnclippedBoundsInRoot()
            val bottom = onNodeWithText("Cancel").getUnclippedBoundsInRoot().bottom + 28.dp
            val card = DpRect(field.left - 24.dp, title.top - 24.dp, field.right + 24.dp, bottom)
            picture.assertCard(card, radius = 28.dp, colors.surfaceContainerHigh, ground = Color.Black)
        }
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
        onNodeWithText("Save").assertIsNotEnabled()

        tap(field(DialogField.TimeZone))
        assertEquals(listOf("Asia/Tokyo"), menuEntries())
        pick("Asia/Tokyo")
        onNodeWithText("Not a time zone of this country").assertDoesNotExist()
        onNodeWithText("Save").performClick()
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
        onNodeWithText("Save").assertIsNotEnabled()

        find(DialogField.Country, "jap", "Japan")
        assertNull(errorOf(DialogField.Country))
        assertEquals("Asia/Tokyo", typedText(DialogField.TimeZone))
        onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun `typing over the picked country takes it back and its time zones with it`() = uiTest {
        showDialog()
        find(DialogField.Country, "germ", "Germany")
        field(DialogField.TimeZone).assertIsEnabled()

        type(DialogField.Country, "Germa")
        field(DialogField.TimeZone).assertIsNotEnabled()
        onNodeWithText("Pick a country first").assertExists()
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
        val height = (menu.height + 16.dp).value
        assertEquals("30% of the space above the keyboard", (914 - 336) * 0.3f, height, 1f)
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
    fun `the menu is at most 300 dp high`() = uiTestOn("w800dp-h1280dp") {
        showDialog()
        tap(field(DialogField.Country))
        assertEquals(300f, (menu().getUnclippedBoundsInRoot().height + 16.dp).value, 1f)
    }

    @Test
    fun `the text stays in view above the keyboard and while typing`() = uiTest(Screen.Narrow) {
        showDialog()
        focusDialog()
        setDialogInsets(keyboard = 0.dp, statusBar = 34.dp, navigationBar = 24.dp)
        tap(field(DialogField.Country))
        // As in the Flutter app: with 20 dp above the text or 39 dp below it, whichever is nearer.
        fun assertFieldAt(expected: Float, case: String) =
            assertEquals(case, expected, field(DialogField.Country).getUnclippedBoundsInRoot().top.value, 1f)
        setDialogInsets(keyboard = 283.dp, statusBar = 34.dp, navigationBar = 24.dp)
        assertFieldAt(154.4f, "above a keyboard that comes in one step, as before Android 11")
        assertTrue("which does not close the menu", menuEntries().isNotEmpty())

        type(DialogField.Country, "a")
        assertFieldAt(154.4f, "it is there already")
        scrollDialog(50.dp)
        menu().assertDoesNotExist()
        type(DialogField.Country, "au")
        assertFieldAt(146.4f, "typed when it was above")
        scrollDialog((-100).dp)
        type(DialogField.Country, "aus")
        assertFieldAt(154.4f, "typed when it was below")
    }

    @Test
    fun `long lists of zones fit on a small phone`() = uiTestOn("w320dp-h568dp") {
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
    fun `flags are 28 dp wide in the menu and fill 24 dp in the field`() = uiTest {
        showDialog()
        type(DialogField.Country, "germ")
        /** From where to where there is red, which is in the middle of the flag. */
        fun redPart(node: SemanticsNodeInteraction, picture: Bitmap): List<Float> = with(density) {
            val bounds = node.getUnclippedBoundsInRoot()
            val left = bounds.left.roundToPx()
            val y = ((bounds.top + bounds.bottom) / 2).roundToPx()
            val red = (left..left + 56.dp.roundToPx()).filter { x ->
                val color = Color(picture.getPixel(x, y))
                color.red > 0.6f && color.green < 0.3f && color.blue < 0.3f
            }
            listOf(red.first() - left, red.last() + 1 - left).map { it.toDp().value }
        }
        val menuPicture = screenshot("dialogs/custom_countries", onNode(isDialog()))
        val inMenu = redPart(entry("Germany"), menuPicture)
        assertEquals(12f, inMenu[0], 0.8f)
        assertEquals(40f, inMenu[1], 0.8f)

        pick("Germany")
        val fieldPicture = screenshot("dialogs/custom_picked", onNode(isDialog()))
        val inField = redPart(field(DialogField.Country), fieldPicture)
        assertEquals(12f, inField[0], 0.8f)
        assertEquals(36f, inField[1], 0.8f)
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
    fun `a hardware keyboard goes through the menu`() = uiTest {
        showDialog()
        type(DialogField.Country, "china")
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("China (Hong Kong)", typedText(DialogField.Country))
        press(KeyEvent.KEYCODE_ENTER)
        menu().assertDoesNotExist()
        assertEquals("China (Hong Kong)", typedText(DialogField.Country))
        assertEquals("Asia/Hong Kong", typedText(DialogField.TimeZone))
    }

    @Test
    fun `the up and down keys select text with shift and leave the menu alone with ctrl`() = uiTest {
        showDialog()
        find(DialogField.Country, "germ", "Germany")
        tap(field(DialogField.Country))
        fun assertSelected(expected: TextRange) {
            assertEquals("Germany", typedText(DialogField.Country))
            field(DialogField.TimeZone).assertIsEnabled()
            field(DialogField.Country).assertIsFocused()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, expected))
        }
        val country = field(DialogField.Country).fetchSemanticsNode()
        val before = country.config[SemanticsProperties.TextSelectionRange]
        for (key in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) {
            for (ctrl in listOf(KeyEvent.META_CTRL_ON, KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON)) {
                press(key, ctrl)
                assertSelected(before)
            }
        }
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.META_ALT_ON)
        assertSelected(TextRange(7))
        press(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.META_SHIFT_ON)
        assertSelected(TextRange(7, 0))
        menu().assertExists()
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
