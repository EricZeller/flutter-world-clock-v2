package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.AppBar
import de.ericz.worldclockv2.ui.components.AppBarTitle
import de.ericz.worldclockv2.ui.components.AppTextField
import de.ericz.worldclockv2.ui.components.FloatingButton
import de.ericz.worldclockv2.ui.components.LocalPageActive
import de.ericz.worldclockv2.ui.components.SnackBar
import de.ericz.worldclockv2.ui.components.SnackBarHost
import de.ericz.worldclockv2.ui.components.SnackBars
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import de.ericz.worldclockv2.ui.map.WorldMap
import de.ericz.worldclockv2.ui.pageInsets
import de.ericz.worldclockv2.ui.theme.AppFont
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
    /** Called after favorites or custom cities are stored. */
    onFavoritesChanged: () -> Unit,
    /** The UTC offset of the device's time zone at an instant, by which its city is suggested. */
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
    /** Where the cities are sorted, which would hold up the page. */
    computation: CoroutineContext = Dispatchers.Default,
) {
    val container = LocalAppContainer.current
    val names = LocalPlaceNames.current
    val snackBars = rememberSnackBars()
    val screen = rememberScreen(snackBars, onFavoritesChanged)
    // The field is built anew when the layout changes and has to keep its text.
    val search = remember { TextFieldState() }
    val state = remember {
        CitiesState(
            repository = container.cities,
            names = names,
            writes = container.scope,
            screen = screen,
            query = { search.text.toString() },
            use24Hour = { container.settings.settings.value.use24Hour },
            clock = container.clock,
            deviceOffset = deviceOffset,
            computation = computation,
        )
    }
    val resources = LocalResources.current
    // The country of the device, whatever language the app is in. Asked for each time, as the page is not
    // drawn again yet when the app is resumed in another one.
    val country = { resources.configuration.locales[0].country }
    val scope = rememberCoroutineScope()
    LaunchedEffect(state) {
        state.load()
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

    val colors = MaterialTheme.colorScheme
    val isExpanded = LocalWindowInfo.current.containerDpSize.width >= splitBreakpoint
    var isScrolledUnder by remember { mutableStateOf(false) }
    // Kept while the map takes the place of the list, and when it comes beside it.
    val position = remember { ListPosition(LazyListState()) }
    PageLayout(
        appBar = {
            AppBar(
                title = {
                    AppBarTitle(stringResource(R.string.manage_cities), fontSize = 24f, font = AppFont.Pacifico)
                },
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer,
                isScrolledUnder = isScrolledUnder,
                actions = { SortMenu(onSelected = { scope.launch { state.sortBy(it) } }) },
            )
        },
        body = {
            when {
                isExpanded -> Row {
                    CityListPane(
                        state, search, position, onScroll = { isScrolledUnder = it }, Modifier.width(380.dp),
                    )
                    Spacer(
                        Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(colors.outlineVariant.copy(alpha = 0.4f)),
                    )
                    CityMap(state, Modifier.weight(1f))
                }
                state.isMapShown -> CityMap(state)
                else -> CityListPane(state, search, position, onScroll = { isScrolledUnder = it })
            }
        },
        message = { SnackBarHost(snackBars) },
        buttons = { FloatingButtons(state, isExpanded) },
        modifier = Modifier.background(colors.surfaceContainer),
    )
    OpenDialog(state)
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

/** The search, whose label counts the cities listed, above the list. */
@Composable
private fun CityListPane(
    state: CitiesState,
    search: TextFieldState,
    position: ListPosition,
    onScroll: (isScrolledUnder: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        AppTextField(
            state = search,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp),
            label = stringResource(R.string.search_hint, state.visibleCities.size.toString()),
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            leadingIconName = stringResource(R.string.search_city),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        CityList(state, position, onScroll, Modifier.weight(1f))
    }
}

/** The map opens on the first favorite and then stays where it is, so it comes once those are loaded. */
@Composable
private fun CityMap(state: CitiesState, modifier: Modifier = Modifier) {
    if (!state.isLoaded) return Spacer(modifier)
    val names = LocalPlaceNames.current
    WorldMap(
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

@Composable
private fun FloatingButtons(state: CitiesState, isExpanded: Boolean) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val isPageActive by rememberUpdatedState(LocalPageActive.current)
    Column {
        FloatingButton(
            icon = R.drawable.ic_add_location_alt_rounded,
            label = stringResource(R.string.add_custom_city),
            onClick = {
                haptics.lightImpact()
                scope.launch { state.editCustomCity(editing = null) { isPageActive } }
            },
            containerColor = colors.tertiary,
            contentColor = colors.onTertiary,
            isSmall = !isExpanded,
        )
        if (!isExpanded) {
            Spacer(Modifier.height(12.dp))
            FloatingButton(
                icon = if (state.isMapShown) R.drawable.ic_list_rounded else R.drawable.ic_map_rounded,
                label = stringResource(if (state.isMapShown) R.string.show_list else R.string.show_map),
                onClick = state::toggleMap,
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                isSmall = true,
            )
        }
    }
}

/** Each dialog has fields of its own, also if it takes the place of another one. */
@Composable
private fun OpenDialog(state: CitiesState) = key(state.dialog) {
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

/**
 * Arranges the page like Flutter's `Scaffold`. The [body] reaches to the end
 * of the screen, also behind the bar below the page, or to the keyboard. The
 * [message] lies above its end, and the [buttons] stay above both.
 */
@Composable
private fun PageLayout(
    appBar: @Composable () -> Unit,
    body: @Composable () -> Unit,
    message: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val insets = pageInsets()
    val keyboard = WindowInsets.ime
    Layout(
        contents = listOf(body, appBar, message, buttons),
        modifier = modifier.fillMaxSize(),
    ) { (bodySlot, appBarSlot, messageSlot, buttonSlot), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val bar = appBarSlot.single().measure(Constraints.fixedWidth(width))
        val space = height - keyboard.getBottom(this) - bar.height
        val content = bodySlot.single().measure(Constraints.fixed(width, space.coerceAtLeast(0)))
        val messages = messageSlot.firstOrNull()?.measure(Constraints.fixedWidth(width))
        val floating = buttonSlot.single().measure(Constraints())
        val covered = maxOf(insets.getBottom(this), messages?.height ?: 0)
        val margin = 16.dp.roundToPx()
        val right = insets.getRight(this, layoutDirection)
        layout(width, height) {
            content.place(0, bar.height)
            bar.place(0, 0)
            messages?.place(0, height - messages.height)
            floating.place(
                x = width - right - margin - floating.width,
                y = height - covered - margin - floating.height,
            )
        }
    }
}
