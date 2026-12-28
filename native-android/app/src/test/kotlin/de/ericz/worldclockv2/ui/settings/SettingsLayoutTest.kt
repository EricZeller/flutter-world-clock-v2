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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        navigationBar: Int = 63,
        widgetId: Int? = null,
    ) {
        val app = TestApp(
            this,
            cities = LogicData.cities,
            preferences = user,
            start = Instant.parse("2026-12-28T$time:05Z"),
        )
        app.insets = keyboard(height = 0, statusBar = statusBar, navigationBar = navigationBar)
        setContent {
            WithDevice(app) { WorldClockApp(app.container, app.taps, widgetId, onWidgetConfigured = {}) }
        }
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.startSettings(
        tab: String,
        time: String = "06:35",
        statusBar: Int = 128,
        navigationBar: Int = 63,
    ) {
        start(time, statusBar, navigationBar)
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

    @Test
    fun `the settings on a phone`() = uiTest {
        startSettings("Settings")
        shown(hasText("Settings") and !hasClickAction()).assertAt(434, 162, 646, 241)
        shown("Default theme").assertAt(32, 307, 1049, 454)
        shown("Custom color").assertAt(32, 454, 1049, 601)
        shown("Select color").assertAt(32, 601, 1049, 748)
        shown("Widget settings").assertAt(32, 779, 1049, 926)
        shown("Show seconds for cities").assertAt(32, 958, 1049, 1105)
        shown("Show seconds for local time").assertAt(32, 1105, 1049, 1252)
        shown("24-hour clock").assertAt(32, 1252, 1049, 1399)
        shown("Use °F").assertAt(32, 1399, 1049, 1546)
        shown("Show more information").assertAt(32, 1546, 1049, 1693)
        shown("Sunrise & sunset").assertAt(32, 1693, 1049, 1819)
        shown("Day of year").assertAt(32, 2197, 1049, 2323)

        scrollToEnd()
        shown("Coordinates").assertAt(32, 1277, 1049, 1403, shift = 5)
        onNode(hasSetTextAction()).assertAt(179, 1476, 818, 1623, shift = 5)
        onNodeWithContentDescription("Reset to wttr.in").assertAt(692, 1487, 818, 1613, shift = 5)
        onNodeWithContentDescription("Save server").assertAt(859, 1487, 985, 1613, shift = 5)
        shown("Export backup").assertAt(32, 1697, 1049, 1886, shift = 1)
        shown("Import backup").assertAt(32, 1886, 1049, 2075, shift = 1)
    }

    @Test
    fun `the open menus on a phone`() = uiTest {
        startSettings("Settings")
        onNodeWithText("System", useUnmergedTree = true).performClick()
        menuItem("System").assertAt(734, 317, 1049, 443)
        menuItem("Dark").assertAt(734, 569, 1049, 695)
        menuItem("System").performClick()

        onNodeWithText("Gossamer", useUnmergedTree = true).performClick()
        menuItem("Dark Orchid").assertAt(551, 111, 1049, 237)
        menuItem("Gossamer").assertAt(551, 867, 1049, 993)
        menuItem("Flamingo").assertAt(551, 1749, 1049, 1875)
    }

    @Test
    fun `the settings with large letters`() = uiTest(Screen.Narrow, fontScale = 2f) {
        startSettings("Settings", statusBar = 90)
        shown("Default theme").assertAt(32, 269, 809, 752)
        shown("Custom color").assertAt(32, 752, 809, 1014)
        onNodeWithText("System", useUnmergedTree = true).performClick()
        menuItem("System").assertAt(387, 447, 809, 573)
        menuItem("Dark").assertAt(387, 699, 809, 825)
        menuItem("System").performClick()

        scrollToEnd()
        shown("Export backup").assertAt(32, 454, 809, 898, shift = 1)
        shown("Import backup").assertAt(32, 898, 809, 1341, shift = 1)
    }

    @Test
    fun `the settings beside the rail`() = uiTest(Screen.Medium) {
        startSettings("Settings", statusBar = 126, navigationBar = 158)
        shown(hasText("Settings") and !hasClickAction()).assertAt(919, 160, 1132, 239)
        shown("Default theme").assertAt(244, 305, 1807, 452)
        shown("Select color").assertAt(244, 599, 1807, 746)
        shown("Widget settings").assertAt(244, 777, 1807, 924)
        shown("Show seconds for cities").assertAt(244, 956, 1807, 1103)
        shown("Show seconds for local time").assertAt(244, 1103, 1807, 1250)
        shown("Show more information").assertAt(244, 1544, 1807, 1691)
        shown("Time difference").assertAt(244, 1943, 1807, 2069)

        scrollToEnd()
        onNode(hasSetTextAction()).assertAt(391, 1543, 1576, 1690, shift = 5)
        onNodeWithContentDescription("Save server").assertAt(1618, 1553, 1744, 1679, shift = 5)
        shown("Import backup").assertAt(244, 1952, 1807, 2141, shift = 1)
    }

    @Test
    fun `the open menu beside the rail of a phone on its side`() = uiTest(Screen.Landscape) {
        startSettings("Settings", statusBar = 63)
        shown("Default theme").assertAt(445, 242, 2167, 389)
        onNodeWithText("System", useUnmergedTree = true).performClick()
        menuItem("System").assertAt(1853, 252, 2167, 378)
        menuItem("Dark").assertAt(1853, 504, 2167, 630)
        menuItem("System").performClick()
        onNodeWithText("Gossamer", useUnmergedTree = true).performClick()
        menuItem("Gossamer").assertAt(1670, 546, 2167, 672)
    }

    @Test
    fun `the widget settings on a phone`() = uiTest {
        startSettings("Settings", time = "06:36")
        shown("Widget settings").performClick()
        waitForIdle()
        shown("Widget settings").assertAt(331, 162, 749, 241)
        shown("Preview").assertAt(474, 380, 606, 433)
        shown("Berlin").assertAt(188, 527, 390, 632)
        shown("07:36").assertAt(188, 653, 539, 834)
        shown("Mon, Dec 28").assertAt(678, 761, 892, 813)
        shown("Background opacity").assertAt(42, 1023, 432, 1086)
        shown("Layout").assertAt(42, 1275, 179, 1338)
        shown("Detailed").assertAt(42, 1370, 342, 1496)
        shown("Compact").assertAt(342, 1370, 641, 1496)

        shown("Compact").performClick()
        waitForIdle()
        shown("Berlin").assertAt(188, 534, 334, 610)
        shown("07:36").assertAt(715, 527, 892, 616)
        shown("Layout").assertAt(42, 1057, 179, 1120)
        shown("Compact").assertAt(342, 1152, 641, 1278)
    }

    @Test
    fun `the widget settings on a tablet`() = uiTest(Screen.Tablet) {
        startSettings("Settings", time = "06:36", statusBar = 85, navigationBar = 121)
        shown("Widget settings").performClick()
        waitForIdle()
        shown("Berlin").assertAt(1012, 389, 1166, 469)
        shown("Mon, Dec 28").assertAt(1385, 567, 1548, 607)
        shown("Background opacity").assertAt(632, 767, 929, 815)
        shown("Layout").assertAt(632, 959, 737, 1007)
        shown("Compact").assertAt(860, 1031, 1089, 1127)
    }

    @Test
    fun `the widget settings with large letters`() = uiTest(Screen.Narrow, fontScale = 2f) {
        startSettings("Settings", time = "06:36", statusBar = 90)
        // The tab bar floats above it.
        onNodeWithText("Widget settings").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        shown("07:36").assertAt(95, 694, 334, 817)
        shown("Mon, Dec 28").assertAt(355, 699, 746, 796)
        shown("Background opacity").assertAt(42, 1006, 719, 1116)
        shown("Compact").performScrollTo().performClick()
        waitForIdle()
        shown("07:36").assertAt(481, 534, 746, 668)
        shown("Layout").assertAt(42, 1156, 281, 1266)
        // Around higher buttons, Flutter lets touch 4 dp more above and below.
        shown("Detailed").assertAt(42, 1298 + 10, 420, 1498 - 10)
        shown("Compact").assertAt(420, 1298 + 10, 798, 1498 - 10)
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
