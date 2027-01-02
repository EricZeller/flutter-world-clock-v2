package de.ericz.worldclockv2.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.util.PlaceNames

/** The services of the app. */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("no AppContainer") }

/** The names of cities and countries in the language of the texts. */
val LocalPlaceNames = staticCompositionLocalOf<PlaceNames> { error("no PlaceNames") }

/** The current settings; what reads them follows every change. */
@Composable
fun currentSettings(): Settings {
    val settings by LocalAppContainer.current.settings.settings.collectAsState()
    return settings
}
