package de.ericz.worldclockv2.ui.widgetcity

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.cities.ownNames
import de.ericz.worldclockv2.ui.cities.withNames
import de.ericz.worldclockv2.ui.components.CityFlag
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.PageAppBar
import de.ericz.worldclockv2.ui.components.SearchField
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.pageInsets
import de.ericz.worldclockv2.ui.theme.LocalWidgetColors
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle
import de.ericz.worldclockv2.util.CitySort
import de.ericz.worldclockv2.util.filterCities
import de.ericz.worldclockv2.util.sortCities
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** How long fresh weather may take before the configuration ends anyway. */
private val downloadLimit = 5.seconds

/**
 * Shown when a home screen widget is added or reconfigured: picks the city this one widget shows, and
 * calls [onDone] once the widget shows it.
 */
@Composable
fun WidgetCityPickerPage(widgetId: Int, onDone: () -> Unit) {
    val container = LocalAppContainer.current
    val names = LocalPlaceNames.current
    val resources = LocalResources.current
    val widgetColors = LocalWidgetColors.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var cities by remember { mutableStateOf(emptyList<City>(), referentialEqualityPolicy()) }
    var favorites by remember { mutableStateOf(emptyList<City>(), referentialEqualityPolicy()) }
    var current by remember { mutableStateOf<City?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(container, widgetId) {
        val own = container.cities.loadWidgetCities()[widgetId]
        val all = container.cities.loadAllCities()
        val shown = container.cities.loadFavorites()
        val now = container.clock()
        val sorted = withContext(container.computation) {
            sortCities(all.withNames(shown.ownNames()), CitySort.City, names, now)
        }
        cities = sorted
        favorites = shown
        current = own ?: shown.first()
        // So the first letter typed shows its results as fast as the others.
        withContext(container.computation) { sorted.forEach(names::searchText) }
    }

    fun choose(city: City) {
        if (isSaving) return
        haptics.lightImpact()
        current = city
        isSaving = true
        // Also if the page is left meanwhile.
        val saving = container.scope.launch { container.cities.saveWidgetCity(widgetId, city) }
        scope.launch {
            saving.join()
            // Shows the chosen city at once and its weather when it is there. If that takes too long,
            // the widget no longer says that it is loading, but still gets it.
            val sync = container.homeWidgetSync.sync(resources, names::name, widgetColors)
            val isDone = withTimeoutOrNull(downloadLimit) { sync.join() } != null
            if (!isDone) container.homeWidgetSync.stopLoading().join()
            onDone()
        }
    }

    val list = rememberLazyListState()
    val search = rememberTextFieldState()
    val query = search.text.toString()
    val now = remember(cities, query) { container.clock() }
    val results = remember(cities, query, names) { filterCities(cities, query, names, now) }
    val tile = @Composable { city: City ->
        CityTile(
            flag = city.flag,
            name = names.name(city),
            details = names.details(city, now),
            isCurrent = city == current,
            onClick = { choose(city) },
        )
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
        PageAppBar(
            title = stringResource(R.string.widget_city),
            isScrolledUnder = list.canScrollBackward,
            bottom = { if (isSaving) SavingBar() },
        )
        SearchField(search, results.size)
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = list,
            contentPadding = pageInsets().only(WindowInsetsSides.Bottom).asPaddingValues(),
        ) {
            if (query.isBlank()) {
                item { Heading(stringResource(R.string.favorites)) }
                items(favorites) { tile(it) }
                item { Heading(stringResource(R.string.all_cities)) }
            }
            items(results) { tile(it) }
        }
    }
}

@Composable
private fun SavingBar() = LinearProgressIndicator(
    modifier = Modifier.fillMaxWidth().height(4.dp),
    color = MaterialTheme.colorScheme.primary,
    trackColor = MaterialTheme.colorScheme.secondaryContainer,
    strokeCap = StrokeCap.Butt,
    gapSize = 0.dp,
)

@Composable
private fun Heading(text: String) = Text(
    text = text,
    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
    color = MaterialTheme.colorScheme.primary,
    style = textStyle(TextRole.TitleSmall, weight = FontWeight.Bold),
)

@Composable
private fun CityTile(
    flag: String,
    name: String,
    details: String,
    isCurrent: Boolean,
    onClick: () -> Unit,
) = ListTile(
    title = {
        Text(name, style = textStyle(TextRole.BodyLarge, fontSize = 18f, weight = FontWeight.Bold))
    },
    subtitle = { Text(details) },
    leading = { CityFlag(flag) },
    trailing = {
        if (isCurrent) {
            Icon(
                painter = painterResource(R.drawable.ic_check_circle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    },
    selected = isCurrent,
    onClick = onClick,
)
