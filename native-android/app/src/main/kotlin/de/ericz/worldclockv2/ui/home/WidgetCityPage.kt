package de.ericz.worldclockv2.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.components.BackButton
import de.ericz.worldclockv2.ui.components.PageAppBar
import de.ericz.worldclockv2.ui.pageInsets

/** The city of a home screen widget that is no favorite, opened by a tap on the widget. */
@Composable
fun WidgetCityPage(city: City, onBack: () -> Unit) {
    var isScrolledUnder by remember { mutableStateOf(false) }
    var forecast by remember { mutableStateOf<OpenForecast?>(null) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer)) {
        PageAppBar(
            title = stringResource(R.string.nav_clocks),
            isScrolledUnder = isScrolledUnder,
            navigationIcon = { BackButton(onBack) },
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(pageInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            contentAlignment = Alignment.TopCenter,
        ) {
            CityPage(
                city = city,
                isActive = true,
                onWeatherUpdated = rememberHomeWidgetSync(),
                bottomPadding = 32.dp,
                onShowForecast = { forecast = it },
                modifier = Modifier.widthIn(max = 600.dp),
                isShown = true,
                onScrolledUnder = { isScrolledUnder = it },
            )
        }
    }
    forecast?.let { ForecastSheet(it.city, it.report, it.isOffline, onDismiss = { forecast = null }) }
}
