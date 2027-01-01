package de.ericz.worldclockv2.ui

import android.view.HapticFeedbackConstants.KEYBOARD_TAP
import android.view.HapticFeedbackConstants.REJECT
import android.view.HapticFeedbackConstants.VIRTUAL_KEY
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.newYork
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.about.AboutPage
import de.ericz.worldclockv2.ui.cities.cityTile
import de.ericz.worldclockv2.ui.cities.showCities
import de.ericz.worldclockv2.ui.cities.tapOnMap
import de.ericz.worldclockv2.ui.components.UiTest
import de.ericz.worldclockv2.ui.home.HomePage
import de.ericz.worldclockv2.ui.map.MapPage
import de.ericz.worldclockv2.ui.settings.FakeFileDialogs
import de.ericz.worldclockv2.ui.settings.SettingsPage
import de.ericz.worldclockv2.ui.settings.WidgetSettingsPage
import de.ericz.worldclockv2.ui.settings.rememberSettingsPageState
import de.ericz.worldclockv2.ui.widgetcity.WidgetCityPickerPage
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Which taps can be felt and how, and which cannot, as in the Flutter app. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FeltTapsTest {
    /** Checks what can be felt during [action], in dialogs as well; nothing if [constant] is `null`. */
    private fun UiTest.assertFelt(constant: Int?, place: String, action: () -> Unit) {
        waitForIdle()
        val views = onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view }
        for (view in views) view.performHapticFeedback(REJECT)
        action()
        waitForIdle()
        val felt = views.map { shadowOf(it).lastHapticFeedbackPerformed() }.filter { it != REJECT }
        assertEquals(place, listOfNotNull(constant), felt)
    }

    private fun UiTest.tap(text: String) = onNodeWithText(text).performScrollTo().performClick()

    private fun UiTest.chooseInMenu(from: String, item: String) {
        onNodeWithText(from, useUnmergedTree = true).performScrollTo().performClick()
        onNode(hasText(item) and hasAnyAncestor(isPopup())).performScrollTo().performClick()
    }

    @Test
    fun `in the settings all but the color and the dialogs`() = uiTest {
        val dialogs = FakeFileDialogs()
        setAppContent(TestApp(this, preferences = mapOf("useCustomColor" to true))) {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides dialogs) {
                SettingsPage(rememberSettingsPageState(), onShowAbout = {}, onShowWidgetSettings = {}, onRestored = {})
            }
        }
        assertFelt(VIRTUAL_KEY, "the theme") { chooseInMenu("System", "Dark") }
        assertFelt(null, "the color") { chooseInMenu("Violet Blue", "Smalt Blue") }
        assertFelt(VIRTUAL_KEY, "the row of the widget settings") { tap("Widget settings") }
        assertFelt(VIRTUAL_KEY, "a switch") { tap("Use °F") }
        assertFelt(VIRTUAL_KEY, "a check box") { tap("Moon phase") }

        val server = onNode(hasSetTextAction())
        server.performTextReplacement("https://example.org")
        assertFelt(VIRTUAL_KEY, "saving the server") {
            onNodeWithContentDescription("Save server").performScrollTo().performClick()
        }
        assertFelt(null, "the button of a dialog") { onNodeWithText("OK").performClick() }
        assertFelt(KEYBOARD_TAP, "back to the public server") {
            onNodeWithContentDescription("Reset to wttr.in").performScrollTo().performClick()
        }
        onNodeWithText("OK").performClick()

        assertFelt(VIRTUAL_KEY, "the export") { tap("Export backup") }
        runOnUiThread { dialogs.cancel() }
        assertFelt(VIRTUAL_KEY, "the import") { tap("Import backup") }
    }

    @Test
    fun `nothing in the settings of the widgets`() = uiTest {
        setAppContent(TestApp(this)) { WidgetSettingsPage(onBack = {}) }
        assertFelt(null, "the layout") { tap("Compact") }
        assertFelt(null, "the slider") {
            onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performScrollTo()
                .performTouchInput { click(centerLeft + Offset(40.dp.toPx(), 0f)) }
        }
    }

    @Test
    fun `in the cities the order and the favorites, but not the map and the names`() = uiTest {
        val cabin = City(
            name = "Cabin",
            country = "Germany",
            timeZone = "Europe/Berlin",
            flag = "de.webp",
            utc = "+02:00",
            weatherZone = "Cabin",
            isCustom = true,
        )
        val custom = mapOf(CityRepository.CUSTOM_CITIES to JsonArray(listOf(cabin.toJson())).toString())
        val cities = listOf(City.Berlin, tokyo, newYork)
        showCities(TestApp(this, cities, preferences = favorites(City.Berlin) + custom))
        assertFelt(VIRTUAL_KEY, "the order") {
            onNodeWithContentDescription("Sort by").performClick()
            onNode(hasText("Country") and hasClickAction()).performClick()
        }
        assertFelt(VIRTUAL_KEY, "a new favorite") { cityTile("Tokyo").performClick() }
        assertFelt(null, "the menu of a city of the user's own") {
            onNodeWithContentDescription("Show menu").performClick()
            onNode(hasText("Edit") and hasClickAction() and hasAnyAncestor(isPopup())).performClick()
        }
        assertFelt(null, "the button of a dialog") { onNodeWithText("Cancel").performClick() }
        assertFelt(null, "a favorite") {
            onNode(hasContentDescription("Drag to reorder") and hasText("Berlin")).performClick()
        }
        onNodeWithText("Cancel").performClick()
    }

    @Test
    fun `on the map its buttons, but not a tapped city`() = uiTest(Screen.Tablet) {
        val app = TestApp(this, listOf(City.Berlin, tokyo, newYork), preferences = favorites(City.Berlin))
        setAppContent(app) { MapPage(favoritesRevision = 0, onFavoritesChanged = {}) }
        assertFelt(null, "a city on the map") { tapOnMap(newYork, center = City.Berlin) }
        assertFelt(VIRTUAL_KEY, "a new favorite") { onNodeWithText("Add").performClick() }
        assertFelt(VIRTUAL_KEY, "the first view") {
            onNodeWithContentDescription("Reset map view").performClick()
        }
        assertFelt(VIRTUAL_KEY, "a city of the user's own") {
            onNodeWithContentDescription("Add custom city").performClick()
        }
    }

    @Test
    fun `on the home page the overview and its cities, but not swiping`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        setAppContent(app) { HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {}) }
        assertFelt(null, "swiping") { onAllNodes(isRoot()).onFirst().performTouchInput { swipeLeft() } }
        assertFelt(VIRTUAL_KEY, "the button of the overview") {
            onNodeWithContentDescription("Show all cities").performClick()
        }
        assertFelt(VIRTUAL_KEY, "a city in the overview") {
            onNode(hasText("Berlin") and hasClickAction()).performClick()
        }
    }

    @Test
    fun `a city beside the page of another one`() = uiTest {
        val app = TestApp(this, preferences = favorites(City.Berlin, tokyo))
        app.size = DpSize(1024.dp, 768.dp)
        setAppContent(app) { HomePage(app.taps, 0, 0, onShowWidgetCity = {}, onShowAbout = {}) }
        assertFelt(VIRTUAL_KEY, "in the split view") {
            onNode(hasText("Tokyo") and hasClickAction()).performClick()
        }
    }

    @Test
    fun `the city of a widget, but not a source`() {
        uiTest {
            setAppContent(TestApp(this)) { WidgetCityPickerPage(5, onDone = {}) }
            assertFelt(VIRTUAL_KEY, "the city of a widget") {
                onAllNodes(hasText("Tokyo") and hasClickAction()).onFirst().performClick()
            }
        }
        uiTest {
            setAppContent(TestApp(this)) { AboutPage(onBack = {}) }
            assertFelt(null, "a source") { tap("wttr.in") }
        }
    }
}
