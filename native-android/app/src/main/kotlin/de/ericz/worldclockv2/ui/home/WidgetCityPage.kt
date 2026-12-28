package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.model.City

@Composable
fun WidgetCityPage(city: City, onBack: () -> Unit) {
    Text("WidgetCityPage $city $onBack")
}
