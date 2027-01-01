package de.ericz.worldclockv2.ui.cities

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.components.PageAppBar
import de.ericz.worldclockv2.ui.components.SearchField
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** From this width on, the list and the map are side by side. */
private val splitBreakpoint = 840.dp

/** Manages the favorite cities shown on the home screen. */
@Composable
fun CitiesPage(
    /** Incremented when another tab has changed the cities. */
    favoritesRevision: Int,
    /** Called after favorites or custom cities are stored. */
    onFavoritesChanged: () -> Unit,
    /** The UTC offset of the device's time zone at an instant, by which its city is suggested. */
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
    /** Where the cities are sorted, which would hold up the page. */
    computation: CoroutineContext = Dispatchers.Default,
) {
    val snackBars = rememberSnackBars()
    // The field is built anew when the layout changes and has to keep its text.
    val search = remember { TextFieldState() }
    val state = rememberCitiesState(
        snackBars, onFavoritesChanged, { search.text.toString() }, deviceOffset, computation,
    )
    KeepUpToDate(state, favoritesRevision)

    val isExpanded = LocalWindowInfo.current.containerDpSize.width >= splitBreakpoint
    var isScrolledUnder by remember { mutableStateOf(false) }
    // Kept when the map comes beside the list.
    val position = remember { ListPosition(LazyListState()) }
    val scope = rememberCoroutineScope()
    PageLayout(
        snackBars = snackBars,
        appBar = {
            PageAppBar(
                title = stringResource(R.string.nav_cities),
                modifier = Modifier.leavesSearch(),
                isScrolledUnder = isScrolledUnder,
                actions = {
                    SortMenu(state.sort, onSelected = { scope.launch { state.sortBy(it) } })
                    AddCityButton(state)
                },
            )
        },
    ) {
        if (isExpanded) {
            Row {
                CityListPane(
                    state,
                    search,
                    position,
                    onScroll = { isScrolledUnder = it },
                    // Screen readers get to the end of the list before they get to the map.
                    Modifier.width(380.dp).semantics { isTraversalGroup = true },
                )
                Spacer(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                )
                CityMap(state, Modifier.weight(1f).leavesSearch())
            }
        } else {
            CityListPane(state, search, position, onScroll = { isScrolledUnder = it })
        }
    }
    OpenDialog(state)
}

/** Reads the cities when another tab has changed them, and follows the clock and the place of the device. */
@Composable
private fun KeepUpToDate(state: CitiesState, favoritesRevision: Int) {
    val names = LocalPlaceNames.current
    val resources = LocalResources.current
    // The country of the device, whatever language the app is in. Asked for each time, as the page is not
    // drawn again yet when the app is resumed in another one.
    val country = { resources.configuration.locales[0].country }
    val scope = rememberCoroutineScope()
    LaunchedEffect(state, favoritesRevision) {
        if (state.isLoaded) state.reload() else state.load()
        state.suggestDeviceCity(country())
        state.prepareSearch()
    }
    LaunchedEffect(state, names) { if (names !== state.names) state.translate(names) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            state.suggestDeviceCity(country())
            state.updateOffsets()
        }
    }
    val isActive = LocalPageActive.current
    LaunchedEffect(state, isActive) { if (isActive) state.updateOffsets() }
}

/** The search above the list. */
@Composable
private fun CityListPane(
    state: CitiesState,
    search: TextFieldState,
    position: ListPosition,
    onScroll: (isScrolledUnder: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        SearchField(search, results = state.visibleCities.size)
        CityList(state, position, onScroll, Modifier.weight(1f).leavesSearch())
    }
}

/**
 * A touch here takes the focus from the search, which closes the keyboard. Belongs to all that is around the
 * field. Before Android 9 a window gives a focus that is taken from a field right back to it, and the keyboard
 * would open again, so there it is only closed.
 */
@Composable
private fun Modifier.leavesSearch(): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return pointerInput(focusManager, keyboard) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) focusManager.clearFocus() else keyboard?.hide()
        }
    }
}
