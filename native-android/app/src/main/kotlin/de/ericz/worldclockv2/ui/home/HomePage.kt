package de.ericz.worldclockv2.ui.home

import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.ericz.worldclockv2.model.City
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun HomePage(
    taps: MutableStateFlow<Uri?>,
    favoritesRevision: Int,
    settingsRevision: Int,
    onShowWidgetCity: (City) -> Unit,
    onShowAbout: () -> Unit,
) {
    Text("HomePage $taps $favoritesRevision $settingsRevision $onShowWidgetCity $onShowAbout")
}
