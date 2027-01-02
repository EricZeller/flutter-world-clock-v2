package de.ericz.worldclockv2.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.cities.AddCityButton
import de.ericz.worldclockv2.ui.cities.CityMap
import de.ericz.worldclockv2.ui.cities.OpenDialog
import de.ericz.worldclockv2.ui.cities.PageLayout
import de.ericz.worldclockv2.ui.cities.rememberCitiesState
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.PageAppBar
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import kotlinx.coroutines.launch

/** The tab with the world map, which shows where it is day and adds and removes favorites. */
@Composable
fun MapPage(
    /** Incremented when another tab has changed the cities. */
    favoritesRevision: Int,
    /** Called after favorites or custom cities are stored. */
    onFavoritesChanged: () -> Unit,
) {
    val snackBars = rememberSnackBars()
    val state = rememberCitiesState(snackBars, onFavoritesChanged)
    val map = rememberWorldMapState()
    LaunchedEffect(state, favoritesRevision) { state.reload() }

    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    PageLayout(
        snackBars = snackBars,
        appBar = {
            PageAppBar(
                title = stringResource(R.string.nav_map),
                actions = {
                    AppIconButton(
                        icon = R.drawable.ic_center_focus_strong_outlined,
                        label = stringResource(R.string.reset_map_zoom),
                        onClick = {
                            haptics.lightImpact()
                            state.favorites.firstOrNull()?.let { first ->
                                scope.launch { map.resetView(cityPosition(first)) }
                            }
                        },
                    )
                    AddCityButton(state)
                },
            )
        },
    ) { CityMap(state, map = map) }
    OpenDialog(state)
}
