package de.ericz.worldclockv2.ui.cities

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone

@Composable
fun CustomCityDialog(
    cities: List<City>,
    countryZones: Map<String, List<CountryZone>>,
    editing: City?,
    onSave: (City) -> Unit,
    onDismiss: () -> Unit,
) {
    Text("CustomCityDialog ${cities.size} ${countryZones.size} $editing $onSave $onDismiss")
}
