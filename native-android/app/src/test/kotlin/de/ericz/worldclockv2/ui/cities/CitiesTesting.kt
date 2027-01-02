package de.ericz.worldclockv2.ui.cities

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.seedColors
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.ui.map.MapSize
import de.ericz.worldclockv2.ui.map.MapViewer
import de.ericz.worldclockv2.ui.map.cityPosition
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.serialization.json.JsonArray

@OptIn(ExperimentalTestApi::class)
internal typealias PageTest = AndroidComposeUiTest<ComponentActivity>

/** Berlin and enough cities to scroll the favorites out of sight. */
internal val manyCities = listOf(City.Berlin) + (1..30).map {
    City("City ${"$it".padStart(2, '0')}", "Country", "Europe/Berlin", "", "+02:00", "City $it")
}

/** The preferences of a user with these custom cities. */
internal fun customCities(vararg cities: City): Map<String, Any> =
    mapOf(CityRepository.CUSTOM_CITIES to JsonArray(cities.map(City::toJson)).toString())

private val bergdorf = City(
    name = "Bergdorf",
    country = "Australia",
    timeZone = "Australia/Eucla",
    flag = "au.webp",
    utc = "+08:45",
    weatherZone = "Bergdorf, Australia",
    latitude = -31.7167,
    longitude = 128.8667,
    isCustom = true,
)

/** The cities and colors of the user whose Flutter app the reference pictures show. */
internal val userOfPictures: Map<String, Any> = favorites(
    LogicData.city("Berlin"),
    LogicData.city("Honolulu").withLabel("Mama"),
    LogicData.city("Havana"),
    LogicData.city("Kathmandu"),
    LogicData.city("Reykjavik"),
    bergdorf,
) + customCities(bergdorf) + mapOf(
    PrefKeys.USE_CUSTOM_COLOR to true,
    PrefKeys.COLOR_INDEX to 8L,
    PrefKeys.CUSTOM_COLOR to (seedColors[8].toLong() and 0xffffffffL),
)

/** Shows the page on a device in the time zone [deviceZone], by default one without any of the cities. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.showCities(
    app: TestApp,
    deviceZone: () -> String = { "Asia/Kolkata" },
    favoritesRevision: () -> Int = { 0 },
    onFavoritesChanged: () -> Unit = {},
) {
    setAppContent(app) {
        CitiesPage(
            favoritesRevision(), onFavoritesChanged, { offsetsOf(deviceZone())(it) }, EmptyCoroutineContext,
        )
    }
    waitForIdle()
}

internal val SemanticsNode.texts: List<String>
    get() = config[SemanticsProperties.Text].map { it.text }

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.favoriteNames(): List<String> =
    onAllNodes(hasContentDescription("Drag to reorder")).fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }
        .map { it.texts.first() }

/** Gives the favorite [name] a name of the user's own in the dialog for it; an empty one takes it away. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.rename(name: String, ownName: String) {
    onNode(hasText(name) and hasContentDescription("Drag to reorder")).performClick()
    waitForIdle()
    onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(ownName)
    onNode(hasText("OK") and hasClickAction()).performClick()
    waitForIdle()
}

/** The entry of [name] in the list of all cities. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.cityTile(name: String): SemanticsNodeInteraction =
    onNode(hasText(name) and isToggleable())

/** The names in the list of all cities, as far as it is in sight. The settings have check boxes as well. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.listedNames(): List<String> =
    onAllNodes(isToggleable() and hasAnyAncestor(hasScrollToIndexAction())).fetchSemanticsNodes()
        .sortedBy { it.boundsInRoot.top }
        .map { it.texts.first() }

/** Whether the check box of [name] in the list of all cities is set. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.isFavorite(name: String): Boolean =
    cityTile(name).fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On

internal fun SemanticsNodeInteraction.top(): Dp = getUnclippedBoundsInRoot().top

/** The page of a hidden tab stays composed, but has no place, so no finger and no screen reader gets there. */
internal val isPlaced = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.list(): SemanticsNodeInteraction = onNode(hasScrollToIndexAction() and isPlaced)

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.scrollList(distance: Dp) {
    val pixels = with(density) { distance.toPx() }
    list().performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> check(scrollBy(0f, pixels)) }
    waitForIdle()
}

@OptIn(ExperimentalTestApi::class)
internal fun PageTest.search(text: String) {
    onNode(hasSetTextAction()).performTextReplacement(text)
    waitForIdle()
}

/** The handle of the favorite [index], by which it is dragged. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.handle(index: Int): SemanticsNodeInteraction =
    onAllNodes(hasContentDescription("Drag to reorder"), useUnmergedTree = true)[index]

/** The window. With other insets than its own, the page is in a view within it, which is the last root. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.window(): SemanticsNodeInteraction = onAllNodes(isRoot()).onLast()

/** Where the map begins beside the list of the cities and the line that parts them. */
internal val besideTheList = (380 + 1).dp

/** The lower edge of the app bar, whose title is in the middle of its 56 dp. */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.appBarEnd(): Dp {
    val title = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and isPlaced)
        .getUnclippedBoundsInRoot()
    return title.top + title.height / 2 + 28.dp
}

/**
 * Taps on [city] on the map, which is centered on [center] and covers the page below its app bar. Returns
 * where that is.
 */
@OptIn(ExperimentalTestApi::class)
internal fun PageTest.tapOnMap(city: City, center: City, left: Dp = 0.dp): Offset {
    val page = window().getUnclippedBoundsInRoot()
    val map = DpRect(left, appBarEnd(), page.width, page.height)
    val viewer = MapViewer()
    viewer.resize(MapSize(map.width.value.toDouble(), map.height.value.toDouble()), cityPosition(center))
    val place = viewer.projection.project(cityPosition(city))
    val x = map.left + (viewer.x + place.x).toFloat().dp
    val y = map.top + (viewer.y + place.y).toFloat().dp
    val marker = with(density) { Offset(x.toPx(), y.toPx()) }
    window().performTouchInput { click(marker) }
    waitForIdle()
    return marker
}
