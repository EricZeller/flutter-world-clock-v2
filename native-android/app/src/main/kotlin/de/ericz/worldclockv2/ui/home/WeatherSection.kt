package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport

@Composable
fun WeatherSection(
    city: City,
    report: WeatherReport?,
    failure: WeatherFailure?,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    Text("WeatherSection $city $report $failure $isLoading $onClick")
}
