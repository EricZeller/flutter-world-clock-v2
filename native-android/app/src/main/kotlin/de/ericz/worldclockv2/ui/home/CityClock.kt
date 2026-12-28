package de.ericz.worldclockv2.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.FitScaleDown
import de.ericz.worldclockv2.ui.components.rememberSecondTick
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.bodyText

/** City name, optional country/UTC line and the large clock. */
@Composable
fun CityClock(city: City) {
    val container = LocalAppContainer.current
    val settings = currentSettings()
    val names = LocalPlaceNames.current
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val now by rememberSecondTick(container.clock)
    // As wide as the page, or the lines above the clock would follow its width,
    // which changes with every digit, by a pixel.
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FitScaleDown(Modifier.padding(horizontal = 8.dp)) {
            Text(names.name(city), color = color, style = bodyText(55f, font = AppFont.Pacifico))
        }
        Spacer(Modifier.height(10.dp))
        if (settings.showMoreInfo) {
            Spacer(Modifier.height(20.dp))
            FitScaleDown {
                Text(names.details(city, now), color = color, style = bodyText(18f, letterSpacing = 2f))
            }
        }
        FitScaleDown(Modifier.height(120.dp)) {
            Text(
                text = container.timeZones.formatTime(
                    city.timeZone, now, settings.use24Hour, settings.showSeconds,
                ),
                color = color,
                style = bodyText(80f),
            )
        }
    }
}
