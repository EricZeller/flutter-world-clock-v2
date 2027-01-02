package de.ericz.worldclockv2.ui.home

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.LocalPageActive

/** The forecast of a page as it was when it was opened; a later report does not change it. */
class OpenForecast(val city: City, val report: WeatherReport, val isOffline: Boolean)

/**
 * Clock, weather and local time of one city on the home screen.
 *
 * [isActive] tells whether it is the page on screen, which alone refreshes its
 * weather in the background, and [isShown] whether its tab is shown; the
 * weather of a hidden one waits until then. Behind the overview only the
 * clocks stand still, see [LocalPageActive].
 *
 * [onScrolledUnder] is told after each move whether the page is scrolled.
 */
@Composable
fun CityPage(
    city: City,
    isActive: Boolean,
    onWeatherUpdated: () -> Unit,
    bottomPadding: Dp,
    onShowForecast: (OpenForecast) -> Unit,
    modifier: Modifier = Modifier,
    isShown: Boolean = LocalPageActive.current,
    onScrolledUnder: (Boolean) -> Unit = {},
) {
    val weather = rememberCityWeather(city, isActive, isShown, onWeatherUpdated)
    val shown by weather.shown.collectAsState()
    val scrollState = remember { ScrollState(0) }
    val currentOnScrolledUnder by rememberUpdatedState(onScrolledUnder)
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value }.collect { currentOnScrolledUnder(it > 0) }
    }
    RefreshableColumn(onRefresh = weather::refresh, modifier = modifier, scrollState = scrollState) {
        Spacer(Modifier.height(if (isLowWindow()) 0.dp else 40.dp))
        CityClock(city)
        Spacer(Modifier.height(12.dp))
        WeatherSection(
            city = city,
            report = shown.report,
            failure = shown.failure,
            isLoading = shown.isLoading,
            onClick = { shown.report?.let { onShowForecast(OpenForecast(city, it, shown.failure != null)) } },
        )
        Spacer(Modifier.height(24.dp))
        // As wide as the page, or what is below the clock in it would follow its width.
        Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
            LocalTimeSection(city, clock = LocalAppContainer.current.clock)
        }
        Spacer(Modifier.height(bottomPadding))
    }
}

@Composable
private fun rememberCityWeather(
    city: City,
    isActive: Boolean,
    isShown: Boolean,
    onWeatherUpdated: () -> Unit,
): CityWeather {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val currentOnWeatherUpdated by rememberUpdatedState(onWeatherUpdated)
    val weather = remember(container) {
        CityWeather(container.weather, scope, container.clock) { currentOnWeatherUpdated() }
    }
    val language = stringResource(R.string.language)
    // It can only be changed in the settings, so while this page is hidden.
    val server = remember(isShown, language) { container.settings.settings.value.wttrServer }
    // wttr.in translates the descriptions; English is its default.
    val request = WeatherRequest(server, city.weatherZone, language.takeUnless { it == "en" })
    LaunchedEffect(weather, request, isActive, isShown) { weather.update(request, isActive, isShown) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(weather, lifecycle) {
        weather.keepCurrent { lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) }
    }
    OnAppResumed(weather::onResume)
    return weather
}
