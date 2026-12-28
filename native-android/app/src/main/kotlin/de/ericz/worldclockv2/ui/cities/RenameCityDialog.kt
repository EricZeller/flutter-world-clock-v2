package de.ericz.worldclockv2.ui.cities

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.model.City

@Composable
fun RenameCityDialog(city: City, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    Text("RenameCityDialog $city $onSave $onDismiss")
}
