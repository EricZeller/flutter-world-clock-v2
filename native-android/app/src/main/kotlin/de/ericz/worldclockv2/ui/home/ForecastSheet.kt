package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.WeatherReport

@Composable
fun ForecastSheet(city: City, report: WeatherReport, isOffline: Boolean, onDismiss: () -> Unit) {
    Text("ForecastSheet $city $report $isOffline $onDismiss")
}
