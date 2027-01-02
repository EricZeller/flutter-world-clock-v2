package de.ericz.worldclockv2.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.formatClock
import de.ericz.worldclockv2.time.wallClock
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.FitScaleDown
import de.ericz.worldclockv2.ui.components.rememberSecondTick
import de.ericz.worldclockv2.ui.home.rememberMinute
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import de.ericz.worldclockv2.ui.theme.bodyText
import de.ericz.worldclockv2.util.DateNames

/** The widget of [city] as on a home screen, with made up weather. */
@Composable
internal fun WidgetPreview(city: City, settings: Settings) {
    val colors = MaterialTheme.colorScheme
    val isDark = ThemeExtras.isDark
    val background =
        if (isDark) listOf(Color(0xFF263238), Color(0xFF455A64))
        else listOf(colors.primary.copy(alpha = 0.2f), colors.primary.copy(alpha = 0.1f))
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(background))
            .padding(vertical = 40.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.widget_preview),
            // White is only readable on the dark background.
            color = if (isDark) Color(0xB3FFFFFF) else colors.onSurfaceVariant,
            style = bodyText(),
        )
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .widthIn(max = 300.dp)
                .fillMaxWidth()
                .background(
                    color = colors.primaryContainer.copy(alpha = settings.widgetOpacity.toFloat()),
                    shape = RoundedCornerShape(24.dp),
                )
                .padding(16.dp),
        ) { Widget(city, settings) }
    }
}

@Composable
private fun Widget(city: City, settings: Settings) {
    val container = LocalAppContainer.current
    val name = LocalPlaceNames.current.name(city)
    val now by rememberSecondTick(container.clock).rememberMinute()
    val time = container.timeZones.wallClock(city.timeZone, now)
    val clock = formatClock(time, settings.use24Hour, showSeconds = false)
    // In the language of the app, like in the widgets.
    val dateNames = DateNames.of(stringResource(R.string.language))
    when (settings.widgetLayout) {
        WidgetLayout.Detailed -> DetailedWidget(
            name = name,
            weather = if (settings.useFahrenheit) "☀️ 64°" else "☀️ 18°",
            clock = clock,
            date = dateNames.weekdayMonthAndDay(time.toLocalDate()),
        )
        WidgetLayout.Compact -> CompactWidget(name, clock)
    }
}

@Composable
private fun DetailedWidget(name: String, weather: String, clock: String, date: String) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CityName(name, fontSize = 28f, Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Text(weather, color = color, style = bodyText(fontSize = 16f, weight = FontWeight.Bold))
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            // Shrinks like the real widget, e.g. for "10:57 AM".
            FitScaleDown(Modifier.weight(1f, fill = false), Alignment.BottomStart) {
                Text(clock, color = color, style = bodyText(fontSize = 48f, weight = FontWeight.Bold))
            }
            Spacer(Modifier.width(8.dp))
            Text(date, Modifier.padding(bottom = 8.dp), color = color.copy(alpha = 0.8f), style = bodyText())
        }
    }
}

@Composable
private fun CompactWidget(name: String, clock: String) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    CityName(name, fontSize = 20f, Modifier.weight(1f, fill = false))
    Spacer(Modifier.width(8.dp))
    Text(
        text = clock,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        style = bodyText(fontSize = 24f, weight = FontWeight.Bold),
    )
}

@Composable
private fun CityName(name: String, fontSize: Float, modifier: Modifier) =
    FitScaleDown(modifier, Alignment.CenterStart) {
        Text(
            text = name,
            color = MaterialTheme.colorScheme.primary,
            style = bodyText(fontSize = fontSize, font = AppFont.Pacifico),
        )
    }
