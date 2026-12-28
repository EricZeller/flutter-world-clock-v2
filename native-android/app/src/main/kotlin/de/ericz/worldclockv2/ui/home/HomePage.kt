package de.ericz.worldclockv2.ui.home

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.AppBar
import de.ericz.worldclockv2.ui.components.AppBarTitle
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.components.SnackBarHost
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.pageInsets
import de.ericz.worldclockv2.ui.placedIf
import de.ericz.worldclockv2.ui.theme.LocalWidgetColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** From this width on the list of the cities is beside the shown one. */
private val splitViewWidth = 840.dp

/** Up to this width the tabs are in a bar at the bottom, which the page draws behind. */
private val railWidth = 600.dp

/**
 * The favorite cities, one page each; swipe to switch between them. The
 * overview lists all of them instead.
 *
 * [taps] holds what a tapped home screen widget opens until this page takes
 * it. A changed [favoritesRevision] has it read the favorites again, and the
 * [settingsRevision] changes when the settings were left.
 */
@Composable
fun HomePage(
    taps: MutableStateFlow<Uri?>,
    favoritesRevision: Int,
    settingsRevision: Int,
    onShowWidgetCity: (City) -> Unit,
    onShowAbout: () -> Unit,
) {
    val container = LocalAppContainer.current
    val state = remember(container, taps) {
        HomeState(container.cities, container.settings, container.homeWidgets, taps, container.scope)
    }
    val syncWidgets = keepUpToDate(state, taps, favoritesRevision, settingsRevision, onShowWidgetCity)

    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val isOverview = currentSettings().homeOverview
    val width = LocalWindowInfo.current.containerDpSize.width
    val isSplit = width >= splitViewWidth
    val isCompact = width < railWidth
    val insets = pageInsets()
    // On wider screens the page ends above the system bar instead.
    val bottomInset = if (isCompact) insets.asPaddingValues().calculateBottomPadding() else 0.dp
    // As in Flutter whatever was moved last decides, so the bar stays tinted
    // when the overview is left while it is scrolled.
    var isScrolledUnder by remember { mutableStateOf(false) }
    val snackBars = rememberSnackBars()
    val resources = LocalResources.current
    // Not in the page, so it stays open when the layout changes.
    var forecast by remember { mutableStateOf<OpenForecast?>(null) }

    val onTap = { index: Int ->
        haptics.lightImpact()
        state.jumpTo(index)
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(colors.primaryContainer)) {
            AppBar(
                title = { AppBarTitle(stringResource(R.string.app_title)) },
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                isScrolledUnder = isScrolledUnder,
                navigationIcon = {
                    if (!isSplit) {
                        OverviewButton(isOverview) {
                            haptics.lightImpact()
                            container.settings.setHomeOverview(!isOverview)
                        }
                    }
                },
                actions = {
                    HomeMenu(onShowAbout, onLinkFailed = { snackBars.show(resources.getString(R.string.link_failed, it)) })
                },
            )
            val sides =
                if (isCompact) WindowInsetsSides.Horizontal else WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
            Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(insets.only(sides))) {
                val favorites = state.favorites
                if (favorites != null && isSplit) {
                    SplitView(
                        favorites = favorites,
                        index = state.index,
                        onSelected = onTap,
                        onWeatherUpdated = syncWidgets,
                        onShowForecast = { forecast = it },
                        onScrolledUnder = { isScrolledUnder = it },
                    )
                } else if (favorites != null) {
                    SingleView(
                        favorites = favorites,
                        state = state,
                        isOverview = isOverview,
                        bottomInset = bottomInset,
                        overviewPadding = if (isCompact) bottomInset + 32.dp else 96.dp,
                        onDotTapped = onTap,
                        onSelected = { index ->
                            onTap(index)
                            container.settings.setHomeOverview(false)
                        },
                        onWeatherUpdated = syncWidgets,
                        onShowForecast = { forecast = it },
                        onScrolledUnder = { isScrolledUnder = it },
                    )
                }
            }
        }
        SnackBarHost(snackBars, Modifier.align(Alignment.BottomCenter))
    }
    forecast?.let { ForecastSheet(it.city, it.report, it.isOffline, onDismiss = { forecast = null }) }
}

/**
 * Reads the favorites when they were edited or a widget was tapped, and
 * updates the home screen widgets when something they show has changed. Of
 * two widgets tapped in a row the last one counts. Returns what updates them.
 */
@Composable
private fun keepUpToDate(
    state: HomeState,
    taps: MutableStateFlow<Uri?>,
    favoritesRevision: Int,
    settingsRevision: Int,
    onShowWidgetCity: (City) -> Unit,
): () -> Unit {
    val sync by rememberUpdatedState(rememberHomeWidgetSync())
    val showWidgetCity by rememberUpdatedState(onShowWidgetCity)
    val currentRevision by rememberUpdatedState(favoritesRevision)
    // Until the favorites are known, nothing is pushed to the widgets.
    val syncWidgets = remember(state) { { if (state.favorites != null) sync() } }

    LaunchedEffect(state) {
        // One after another, so that none misses a newer tap which the other one has taken.
        val lock = Mutex()
        suspend fun load() = lock.withLock {
            val tapped = state.load()
            syncWidgets()
            if (tapped != null && taps.value == null) showWidgetCity(tapped)
        }
        launch { snapshotFlow { currentRevision }.collect { load() } }
        // The first time, a tap that started the app is taken along.
        snapshotFlow { state.favorites }.first { it != null }
        taps.filterNotNull().collect { while (taps.value != null) load() }
    }
    // They have the colors and the language of the app and show the
    // temperature in the chosen unit.
    LaunchedEffect(LocalWidgetColors.current, stringResource(R.string.language), settingsRevision) {
        syncWidgets()
    }
    // A widget may have got its own city while the app was in the background,
    // e.g. one whose weather is not cached yet; the city pages only sync once
    // their own weather is due again.
    OnAppResumed(syncWidgets)
    return syncWidgets
}

@Composable
private fun OverviewButton(isOverview: Boolean, onClick: () -> Unit) = AppIconButton(
    icon = if (isOverview) R.drawable.ic_view_carousel_outlined else R.drawable.ic_view_agenda_outlined,
    label = stringResource(if (isOverview) R.string.show_single_city else R.string.show_overview),
    onClick = onClick,
)

/** The list of the favorites with the shown one beside it. */
@NonSkippableComposable // See City.label.
@Composable
private fun SplitView(
    favorites: List<City>,
    index: Int,
    onSelected: (Int) -> Unit,
    onWeatherUpdated: () -> Unit,
    onShowForecast: (OpenForecast) -> Unit,
    onScrolledUnder: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        FavoritesOverview(
            cities = favorites,
            onSelected = onSelected,
            modifier = Modifier.width(340.dp),
            selectedIndex = index,
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            onScrolledUnder = onScrolledUnder,
        )
        Box(
            Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        )
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            val city = favorites[index]
            key(city) {
                CityPage(
                    city = city,
                    isActive = true,
                    onWeatherUpdated = onWeatherUpdated,
                    bottomPadding = 32.dp,
                    onShowForecast = onShowForecast,
                    modifier = Modifier.widthIn(max = 600.dp),
                    onScrolledUnder = onScrolledUnder,
                )
            }
        }
    }
}

/** One page per favorite, or the overview in front of them. */
@NonSkippableComposable // See City.label.
@Composable
private fun SingleView(
    favorites: List<City>,
    state: HomeState,
    isOverview: Boolean,
    bottomInset: Dp,
    overviewPadding: Dp,
    onDotTapped: (Int) -> Unit,
    onSelected: (Int) -> Unit,
    onWeatherUpdated: () -> Unit,
    onShowForecast: (OpenForecast) -> Unit,
    onScrolledUnder: (Boolean) -> Unit,
) {
    val isShown = LocalPageActive.current
    val hasDots = !isOverview && favorites.size > 1
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // Kept while the overview is shown, so the pages keep the city
            // they were on and its weather stays current, also for the home
            // screen widgets. Their clocks stand still meanwhile.
            CompositionLocalProvider(LocalPageActive provides (isShown && !isOverview)) {
                key(state.pagerRevision) {
                    CityPager(
                        initialPage = state.index,
                        count = favorites.size,
                        onPageChanged = state::onPageChanged,
                        modifier = Modifier.fillMaxSize().placedIf(!isOverview),
                    ) { index ->
                        val city = favorites[index]
                        key(city) {
                            CityPage(
                                city = city,
                                isActive = index == state.index,
                                onWeatherUpdated = onWeatherUpdated,
                                bottomPadding = if (hasDots) 16.dp else bottomInset + 24.dp,
                                onShowForecast = onShowForecast,
                                modifier = Modifier.fillMaxSize(),
                                isShown = isShown,
                            )
                        }
                    }
                }
            }
            if (isOverview) {
                FavoritesOverview(
                    cities = favorites,
                    onSelected = onSelected,
                    contentPadding = PaddingValues(top = 8.dp, bottom = overviewPadding),
                    onScrolledUnder = onScrolledUnder,
                )
            }
        }
        // Below the pages, whose text would show through.
        if (hasDots) {
            PageDots(
                count = favorites.size,
                index = state.index,
                onSelected = onDotTapped,
                modifier = Modifier.padding(top = 12.dp, bottom = bottomInset + 16.dp),
            )
        }
    }
}
