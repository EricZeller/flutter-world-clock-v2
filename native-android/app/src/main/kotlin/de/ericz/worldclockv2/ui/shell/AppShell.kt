package de.ericz.worldclockv2.ui.shell

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.cities.CitiesPage
import de.ericz.worldclockv2.ui.components.FloatingTabBar
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.components.TabItem
import de.ericz.worldclockv2.ui.components.TabRail
import de.ericz.worldclockv2.ui.home.HomePage
import de.ericz.worldclockv2.ui.placedIf
import de.ericz.worldclockv2.ui.settings.InterruptedExportReport
import de.ericz.worldclockv2.ui.settings.SettingsPage
import de.ericz.worldclockv2.ui.settings.SettingsPageState
import kotlinx.coroutines.flow.MutableStateFlow

/** From this width on, a rail at the side replaces the bar at the bottom. */
private val railBreakpoint = 600.dp

/**
 * The tabs with the clocks, the cities and the settings. Every tab that was
 * opened stays composed, so it keeps its search, its scroll position and its
 * weather; a hidden one stands still, see [LocalPageActive].
 */
@Composable
fun AppShell(
    state: ShellState,
    settingsState: SettingsPageState,
    taps: MutableStateFlow<Uri?>,
    onShowAbout: () -> Unit,
    onShowWidgetSettings: () -> Unit,
    onShowWidgetCity: (City) -> Unit,
) {
    // The home screen widgets show the favorites as well.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.reloadEditedFavorites() }
    // While a page is above the tabs, back closes that page.
    val isUncovered = LocalPageActive.current
    BackHandler(enabled = isUncovered && state.selected != Tab.Clocks) { state.select(Tab.Clocks) }

    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.selected) { focusManager.clearFocus() }
    InterruptedExportReport()

    // Moves between the two layouts without starting anew.
    val pages = remember {
        movableContentOf {
            Pages(state, settingsState, taps, onShowAbout, onShowWidgetSettings, onShowWidgetCity)
        }
    }
    val items = listOf(
        TabItem(R.drawable.ic_schedule_outlined, R.drawable.ic_schedule, stringResource(R.string.nav_clocks)),
        TabItem(R.drawable.ic_public_outlined, R.drawable.ic_public, stringResource(R.string.nav_cities)),
        TabItem(R.drawable.ic_settings_outlined, R.drawable.ic_settings, stringResource(R.string.nav_settings)),
    )
    val onSelected = { index: Int -> state.select(Tab.entries[index]) }

    if (LocalWindowInfo.current.containerDpSize.width >= railBreakpoint) {
        Row(Modifier.fillMaxSize()) {
            TabRail(state.selected.ordinal, onSelected, items)
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
            )
            // The rail already keeps clear of a cutout on its side.
            CompositionLocalProvider(
                LocalPageInsets provides WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Vertical + WindowInsetsSides.End,
                ),
                content = pages,
            )
        }
    } else {
        BarLayout(
            bar = { FloatingTabBar(state.selected.ordinal, onSelected, items) },
            pages = pages,
        )
    }
}

/** The pages behind the floating bar, which is gone while the keyboard is open. */
@Composable
private fun BarLayout(bar: @Composable () -> Unit, pages: @Composable () -> Unit) {
    // Not whether it is visible: one that floats takes no room.
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    val isKeyboardOpen by remember(keyboard, density) { derivedStateOf { keyboard.getBottom(density) > 0 } }
    val screen = WindowInsets.safeDrawing
    SubcomposeLayout { constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val barPlaceable =
            if (isKeyboardOpen) null else subcompose("bar", bar).firstOrNull()?.measure(loose)
        val barHeight = barPlaceable?.height ?: 0
        val pagesPlaceable = subcompose("pages") {
            CompositionLocalProvider(
                LocalPageInsets provides screen.union(WindowInsets(bottom = barHeight)),
                content = pages,
            )
        }.first().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            pagesPlaceable.place(0, 0)
            barPlaceable?.place(0, constraints.maxHeight - barHeight)
        }
    }
}

@Composable
private fun Pages(
    state: ShellState,
    settingsState: SettingsPageState,
    taps: MutableStateFlow<Uri?>,
    onShowAbout: () -> Unit,
    onShowWidgetSettings: () -> Unit,
    onShowWidgetCity: (City) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        for (tab in Tab.entries) key(tab) {
            if (tab in state.opened) {
                val isShown = tab == state.selected
                CompositionLocalProvider(LocalPageActive provides (LocalPageActive.current && isShown)) {
                    Box(Modifier.fillMaxSize().placedIf(isShown)) {
                        when (tab) {
                            Tab.Clocks -> key(state.restores) {
                                HomePage(
                                    taps = taps,
                                    favoritesRevision = state.favoritesRevision,
                                    settingsRevision = state.settingsRevision,
                                    onShowWidgetCity = onShowWidgetCity,
                                    onShowAbout = onShowAbout,
                                )
                            }
                            Tab.Cities -> key(state.restores) {
                                CitiesPage(onFavoritesChanged = state::onFavoritesChanged)
                            }
                            Tab.Settings -> SettingsPage(
                                state = settingsState,
                                onShowWidgetSettings = onShowWidgetSettings,
                                onRestored = state::onRestored,
                            )
                        }
                    }
                }
            }
        }
    }
}
