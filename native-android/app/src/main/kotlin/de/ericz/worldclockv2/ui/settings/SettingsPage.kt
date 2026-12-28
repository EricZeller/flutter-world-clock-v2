package de.ericz.worldclockv2.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

class SettingsPageState {
    /** Whether the settings may be left; asks to save a changed server first. */
    fun confirmLeave(): Boolean = true
}

@Composable
fun rememberSettingsPageState(): SettingsPageState = remember { SettingsPageState() }

@Composable
fun SettingsPage(state: SettingsPageState, onShowWidgetSettings: () -> Unit, onRestored: () -> Unit) {
    Text("SettingsPage $state $onShowWidgetSettings $onRestored")
}
