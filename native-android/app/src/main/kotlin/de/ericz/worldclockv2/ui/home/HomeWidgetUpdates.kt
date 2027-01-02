package de.ericz.worldclockv2.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.theme.LocalWidgetColors

/** Updates the home screen widgets with the current colors, language and settings. */
@Composable
fun rememberHomeWidgetSync(): () -> Unit {
    val widgets = LocalAppContainer.current.homeWidgetSync
    val resources = LocalResources.current
    val names = LocalPlaceNames.current
    val colors = LocalWidgetColors.current
    return remember(widgets, resources, names, colors) {
        { widgets.sync(resources, names::name, colors) }
    }
}
