package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import de.ericz.worldclockv2.model.City

@Composable
fun CityPage(
    city: City,
    isActive: Boolean,
    onWeatherUpdated: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Text("CityPage $city $isActive $onWeatherUpdated $bottomPadding", modifier)
}
