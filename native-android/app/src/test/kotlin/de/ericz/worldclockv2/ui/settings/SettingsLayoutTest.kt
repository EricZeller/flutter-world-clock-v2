package de.ericz.worldclockv2.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.WithDevice
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.keyboard
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.WorldClockApp
import java.time.Instant
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The settings, those of the widgets and the choice of a widget's city are where the Flutter app has them.
 * The numbers are the bounds in pixels that a screen reader got from the Flutter app on an emulator, for
 * the same user.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsLayoutTest {
    private val bergdorf = City(
        name = "Bergdorf", country = "Australia", timeZone = "Australia/Eucla", flag = "au.webp",
        utc = "+08:45", weatherZone = "Bergdorf", isCustom = true,
    )

    private val user = favorites(
        LogicData.city("Berlin"),
        LogicData.city("Honolulu").withLabel("Mama"),
        LogicData.city("Havana"),
        LogicData.city("Kathmandu"),
        LogicData.city("Reykjavik"),
        bergdorf,
    ) + mapOf(
        CityRepository.CUSTOM_CITIES to JsonArray(listOf(bergdorf.toJson())).toString(),
        // Further down in the list.
        CityRepository.WIDGET_CITIES to JsonObject(mapOf("4" to LogicData.city("Tokyo").toJson())).toString(),
        PrefKeys.USE_CUSTOM_COLOR to true,
        PrefKeys.COLOR_INDEX to 8L,
        PrefKeys.CUSTOM_COLOR to (seedColors[8].toLong() and 0xffffffffL),
        PrefKeys.USE_FAHRENHEIT to true,
        PrefKeys.SHOW_SECONDS_LOCAL to true,
        PrefKeys.SHOW_MOON_PHASE to false,
        PrefKeys.SHOW_DAY_OF_YEAR to true,
        PrefKeys.WIDGET_OPACITY to FlutterPreferences.DOUBLE_PREFIX + "0.55",
    )

    private fun AndroidComposeUiTest<ComponentActivity>.start(
        time: String = "06:35",
        statusBar: Int = 128,
        widgetId: Int? = null,
    ) {
        val app = TestApp(
            this,
            cities = LogicData.cities,
            preferences = user,
            start = Instant.parse("2026-12-28T$time:05Z"),
        )
        app.insets = keyboard(height = 0, statusBar = statusBar, navigationBar = 63)
        setContent {
            WithDevice(app) { WorldClockApp(app.container, app.taps, widgetId, onWidgetConfigured = {}) }
        }
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.startSettings(
        tab: String,
        time: String = "06:35",
        statusBar: Int = 128,
    ) {
        start(time, statusBar)
        onNode(hasText(tab) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.scrollToEnd() {
        onNode(hasScrollAction() and hasAnyDescendant(hasSetTextAction()))
            .performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 100_000f) }
        waitForIdle()
    }

    /**
     * As large as in Flutter and in the same place, within 4 pixels (1.5 dp) at the sides, as this screen is
     * 2 pixels narrower than that of the emulator. [shift] is how far the margins of the cards above have
     * moved it: they are whole pixels here, but not in Flutter.
     */
    private fun SemanticsNodeInteraction.assertAt(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        shift: Int = 0,
    ) {
        // Buttons can be touched around what they show.
        val bounds = fetchSemanticsNode().touchBoundsInRoot
        val isThere = abs(bounds.left - left) <= 4 && abs(bounds.right - right) <= 4 &&
            abs(bounds.height - (bottom - top)) <= 3 && abs(bounds.top - top) <= 3 + shift
        assertTrue("$bounds, not $left, $top, $right, $bottom", isThere)
    }

    /** The tabs in the background are part of the tree, too. */
    private fun AndroidComposeUiTest<ComponentActivity>.shown(matcher: SemanticsMatcher) =
        onAllNodes(matcher).run { get(fetchSemanticsNodes().indices.single { get(it).isDisplayed() }) }

    private fun AndroidComposeUiTest<ComponentActivity>.shown(text: String) = shown(hasText(text))

    private fun AndroidComposeUiTest<ComponentActivity>.menuItem(text: String) =
        onNode(hasText(text) and hasAnyAncestor(isPopup()))

    private fun AndroidComposeUiTest<ComponentActivity>.secondsSwitch(index: Int) =
        onAllNodes(isToggleable() and !hasText("", substring = true))[index]

    @Test
    fun `the settings on a phone`() = uiTest {
        startSettings("Settings")
        shown(hasText("Settings") and !hasClickAction()).assertAt(434, 162, 646, 241)
        shown("Default theme").assertAt(42, 317, 1038, 464)
        shown("Custom Material color").assertAt(42, 464, 1038, 611)
        shown("Select color").assertAt(42, 611, 1038, 795)
        shown("Widget Settings").assertAt(42, 848, 1038, 995)
        secondsSwitch(0).assertAt(445, 1131, 603, 1257, shift = 1)
        secondsSwitch(1).assertAt(817, 1131, 975, 1257, shift = 1)
        shown("Use 24hr format").assertAt(42, 1278, 1038, 1425, shift = 1)
        shown("Use °F").assertAt(42, 1425, 1038, 1572, shift = 1)
        shown("Display more info on homescreen").assertAt(42, 1572, 1038, 1740, shift = 1)
        shown("Sunrise & sunset").assertAt(42, 1740, 1038, 1866, shift = 1)
        shown("Day of year").assertAt(42, 2244, 1038, 2370, shift = 1)

        scrollToEnd()
        shown("Coordinates").assertAt(42, 1224, 1038, 1350, shift = 5)
        onNode(hasSetTextAction()).assertAt(189, 1445, 828, 1592, shift = 5)
        onNodeWithContentDescription("URL saved").assertAt(859, 1455, 986, 1581, shift = 5)
        shown("Export backup").assertAt(42, 1686, 1038, 1875, shift = 1)
        shown("Import backup").assertAt(42, 1875, 1038, 2064, shift = 1)
    }

    @Test
    fun `the open menus on a phone`() = uiTest {
        startSettings("Settings")
        onNodeWithText("System", useUnmergedTree = true).performClick()
        menuItem("System").assertAt(724, 328, 1038, 454)
        menuItem("Dark").assertAt(724, 580, 1038, 706)
        menuItem("System").performClick()

        onNodeWithText("Gossamer", useUnmergedTree = true).performClick()
        menuItem("Dark Orchid").assertAt(541, 111, 1038, 237)
        menuItem("Gossamer").assertAt(541, 867, 1038, 993)
        menuItem("Smalt Blue").assertAt(541, 2127, 1038, 2253)
    }

    @Test
    fun `the settings with large letters`() = uiTest(language = "de", fontScale = 2f) {
        startSettings("Einstellungen")
        shown("Standard-Design").assertAt(42, 317, 1038, 580)
        shown("Eigene Material Farbe").assertAt(42, 580, 1038, 842)
        // Its title does not fit, but the row stays as high as it is.
        shown("Farbe wählen").assertAt(42, 842, 1038, 1026)
        shown("Widget-Einstellungen").assertAt(42, 1079, 1038, 1341)
        secondsSwitch(0).assertAt(449, 1525, 607, 1651, shift = 1)
        secondsSwitch(1).assertAt(817, 1525, 975, 1651, shift = 1)
        shown("24h-Format nutzen").assertAt(42, 1672, 1038, 1934, shift = 1)
        shown("Mehr Infos auf Startbildschirm").assertAt(42, 2086, 1038, 2349, shift = 1)
    }

    @Test
    fun `the settings on a small phone`() = uiTest(Screen.Narrow) {
        startSettings("Settings", statusBar = 90)
        shown("Default theme").assertAt(42, 279, 798, 426)
        shown("Custom Material color").assertAt(42, 426, 798, 594)
        shown("Select color").assertAt(42, 594, 798, 778)
        // The second one does not fit into the card.
        secondsSwitch(0).assertAt(383, 1114, 541, 1240, shift = 1)
        secondsSwitch(1).assertAt(632, 1114, 790, 1240, shift = 1)
        shown("Use 24hr format").assertAt(42, 1261, 798, 1408, shift = 1)
    }

    @Test
    fun `the settings beside the rail of a tablet`() = uiTest(Screen.Tablet) {
        startSettings("Settings", statusBar = 85)
        shown("Default theme").assertAt(713, 229, 2009, 341)
        shown("Select color").assertAt(713, 453, 2009, 593)
        shown("Widget Settings").assertAt(713, 633, 2009, 745)
        secondsSwitch(0).assertAt(1199, 849, 1319, 945)
        secondsSwitch(1).assertAt(1841, 849, 1961, 945)
        shown("Display more info on homescreen").assertAt(713, 1185, 2009, 1297)
        shown("Time difference").assertAt(713, 1489, 2009, 1585)
    }

    @Test
    fun `the widget settings on a phone`() = uiTest {
        startSettings("Settings")
        shown("Widget Settings").performClick()
        waitForIdle()
        shown("Widget Settings").assertAt(336, 165, 744, 238)
        shown("Preview").assertAt(474, 380, 606, 433)
        shown("Berlin").assertAt(188, 527, 390, 632)
        shown("07:35").assertAt(188, 653, 534, 834)
        shown("Mon, 28. Dec").assertAt(669, 761, 892, 813)
        shown("Widget transparency").assertAt(42, 1023, 448, 1086)
        shown("Layout").assertAt(42, 1275, 179, 1338)
        shown("Detailed").assertAt(42, 1370, 342, 1496)
        shown("Compact").assertAt(342, 1370, 641, 1496)

        shown("Compact").performClick()
        waitForIdle()
        shown("Berlin").assertAt(188, 534, 334, 610)
        shown("07:35").assertAt(717, 527, 892, 616)
        shown("Layout").assertAt(42, 1057, 179, 1120)
        shown("Compact").assertAt(342, 1152, 641, 1278)
    }

    @Test
    fun `the widget settings with large letters`() = uiTest(language = "de", fontScale = 2f) {
        startSettings("Einstellungen", time = "06:36")
        shown("Widget-Einstellungen").performClick()
        waitForIdle()
        shown("07:36").assertAt(188, 732, 473, 878)
        shown("Mo., 28. Dez.").assertAt(494, 759, 892, 857)
        shown("Detailliert").assertAt(42, 1508, 434, 1634, shift = 1)
        shown("Kompakt").assertAt(434, 1508, 825, 1634, shift = 1)
    }

    @Test
    fun `the choice of a widget's city`() = uiTest {
        start(widgetId = 4)
        shown("City for this widget").assertAt(284, 162, 796, 241)
        onNode(hasSetTextAction()).assertAt(21, 296, 1059, 443)
        shown("Mama").assertAt(0, 737, 1080, 926, shift = 1)
        shown("Reykjavik").assertAt(0, 1304, 1080, 1493, shift = 1)
        shown("Aba").assertAt(0, 1976, 1080, 2165, shift = 1)
    }

    @Test
    fun `the choice of a widget's city with large letters`() = uiTest(language = "de", fontScale = 2f) {
        start(widgetId = 4)
        onNode(hasSetTextAction()).assertAt(21, 296, 1059, 490)
        shown("Berlin").assertAt(0, 640, 1080, 897, shift = 1)
        shown("Mama").assertAt(0, 897, 1080, 1252, shift = 1)
        shown("Reykjavík").assertAt(0, 1766, 1080, 2023, shift = 1)
    }
}
