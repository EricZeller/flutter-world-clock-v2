package de.ericz.worldclockv2.ui.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun HomeMenu(onShowAbout: () -> Unit) {
    Text("HomeMenu $onShowAbout")
}
