package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.components.SnackBar
import de.ericz.worldclockv2.ui.components.SnackBarHost
import de.ericz.worldclockv2.ui.components.SnackBars
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.map.WorldMap
import de.ericz.worldclockv2.ui.map.WorldMapState
import de.ericz.worldclockv2.ui.map.rememberWorldMapState
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The cities for a page that shows its messages in [snackBars]; for the other parameters see [CitiesState].
 */
@Composable
internal fun rememberCitiesState(
    snackBars: SnackBars,
    onFavoritesChanged: () -> Unit,
    query: () -> String = { "" },
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
    computation: CoroutineContext = Dispatchers.Default,
): CitiesState {
    val container = LocalAppContainer.current
    val names = LocalPlaceNames.current
    val screen = rememberScreen(snackBars, onFavoritesChanged)
    return remember {
        CitiesState(
            repository = container.cities,
            names = names,
            writes = container.scope,
            screen = screen,
            query = query,
            use24Hour = { container.settings.settings.value.use24Hour },
            clock = container.clock,
            deviceOffset = deviceOffset,
            computation = computation,
        )
    }
}

/** Tells the messages of the page in the language of the app. */
@Composable
private fun rememberScreen(snackBars: SnackBars, onFavoritesChanged: () -> Unit): CitiesScreen {
    val haptics = rememberHaptics()
    val texts by rememberUpdatedState(LocalResources.current)
    val names by rememberUpdatedState(LocalPlaceNames.current)
    val onChanged by rememberUpdatedState(onFavoritesChanged)
    return remember(snackBars, haptics) {
        object : CitiesScreen {
            private var tapped: SnackBar? = null

            override fun show(message: CitiesMessage) {
                snackBars.hideCurrent()
                when (message) {
                    CitiesMessage.KeepOneCity -> snackBars.show(texts.getString(R.string.keep_one_city))
                    is CitiesMessage.Tapped -> tapped = snackBars.show(
                        text = "${names.name(message.city)} · ${message.time}",
                        actionLabel =
                            texts.getString(if (message.adds) R.string.add else R.string.remove_from_favorites),
                        onAction = message.onButton,
                    )
                    is CitiesMessage.Added -> snackBars.show(
                        texts.getString(R.string.city_added_at, names.name(message.city), message.time),
                    )
                    is CitiesMessage.Removed -> snackBars.show(
                        texts.getString(R.string.city_removed_at, names.name(message.city), message.time),
                    )
                }
            }

            override fun takeBackTapped() {
                tapped?.let(snackBars::close)
                tapped = null
            }

            override fun lightImpact() = haptics.lightImpact()

            override fun onFavoritesChanged() = onChanged()
        }
    }
}

/**
 * A page with its [snackBars] above what is at the bottom of the screen. The [body] reaches down to the end
 * of the screen, also behind the bar there, or to the keyboard.
 */
@Composable
internal fun PageLayout(
    snackBars: SnackBars,
    appBar: @Composable () -> Unit,
    body: @Composable () -> Unit,
) = Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
    // Screen readers get to the end of the page before they get to its message.
    Column(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.windowInsetsPadding(WindowInsets.ime)) {
        appBar()
        body()
    }
    SnackBarHost(snackBars, Modifier.align(Alignment.BottomCenter))
}

/** Adds a city of the user's own. */
@Composable
internal fun AddCityButton(state: CitiesState) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val isPageActive by rememberUpdatedState(LocalPageActive.current)
    AppIconButton(
        icon = R.drawable.ic_add_location_alt_outlined,
        label = stringResource(R.string.add_custom_city),
        onClick = {
            haptics.lightImpact()
            scope.launch { state.editCustomCity(editing = null) { isPageActive } }
        },
    )
}

/** The map opens on the first favorite and then stays where it is, so it comes once those are loaded. */
@Composable
internal fun CityMap(
    state: CitiesState,
    modifier: Modifier = Modifier,
    map: WorldMapState = rememberWorldMapState(),
) {
    if (!state.isLoaded) return Spacer(modifier)
    val names = LocalPlaceNames.current
    WorldMap(
        state = map,
        cities = state.namedCities,
        selectedCities = state.favorites,
        highlighted = state.tappedCity,
        nameOf = remember(names) { names::name },
        zones = names.zones,
        onCityTap = state::onMapTap,
        modifier = modifier,
        isActive = LocalPageActive.current,
    )
}

/** Each dialog has fields of its own, also if it takes the place of another one. */
@Composable
internal fun OpenDialog(state: CitiesState) = key(state.dialog) {
    when (val dialog = state.dialog) {
        null -> Unit
        is CitiesDialog.Rename -> RenameCityDialog(
            city = dialog.city,
            onSave = { name ->
                state.closeDialog()
                state.rename(dialog.city, name)
            },
            onDismiss = state::closeDialog,
        )
        is CitiesDialog.CustomCity -> CustomCityDialog(
            cities = state.cities,
            countryZones = dialog.countryZones,
            editing = dialog.editing,
            onSave = { city ->
                state.closeDialog()
                state.saveCustomCity(dialog.editing, city)
            },
            onDismiss = state::closeDialog,
        )
    }
}
