package de.ericz.worldclockv2.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CurrentWeather
import de.ericz.worldclockv2.model.DailyForecast
import de.ericz.worldclockv2.model.HourlySlot
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.model.formatTemperature
import de.ericz.worldclockv2.time.calendarDaysBetween
import de.ericz.worldclockv2.time.citySunTimes
import de.ericz.worldclockv2.time.formatHour
import de.ericz.worldclockv2.time.isNightIn
import de.ericz.worldclockv2.time.wallClock
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.AppSheet
import de.ericz.worldclockv2.ui.components.InfoChip
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.Tooltip
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.bodyText
import de.ericz.worldclockv2.ui.theme.breakingAtHyphens
import de.ericz.worldclockv2.ui.theme.textStyle
import de.ericz.worldclockv2.util.DateNames
import de.ericz.worldclockv2.util.uvIndexText
import java.time.Instant
import java.time.LocalDate

/**
 * Current conditions, the next hours and the coming days for one city. It stays as it was opened, also
 * when the page below gets newer weather.
 */
@Composable
fun ForecastSheet(city: City, report: WeatherReport, isOffline: Boolean, onDismiss: () -> Unit) {
    val clock = LocalAppContainer.current.clock
    val now = remember { clock() }
    val shownReport = remember { report }
    val wasOffline = remember { isOffline }
    AppSheet(onDismiss) { Forecast(city, shownReport, wasOffline, now) }
}

@Composable
private fun Forecast(city: City, report: WeatherReport, isOffline: Boolean, now: Instant) {
    val zones = LocalAppContainer.current.timeZones
    val zone = zones.find(city.timeZone)
    val cityNow = zones.wallClock(city.timeZone, now)
    // By the sun of the sun times below; wttr.in has old time zones for some cities.
    fun isNight(time: Instant) = isNightIn(city, time, report.current.location)
    val hours = report.upcomingHours(cityNow)
    val days = report.upcomingDays(cityNow)
    val typography = MaterialTheme.typography
    val scroll = rememberScrollState()
    // Otherwise the finger moves the sheet.
    val canScroll by remember { derivedStateOf { scroll.maxValue > 0 } }
    // The keys of a keyboard only reach what is around the focus.
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }

    Column(
        Modifier
            .verticalScroll(scroll, enabled = canScroll)
            .focusRequester(focus)
            .focusTarget()
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    ) {
        Text(
            LocalPlaceNames.current.name(city),
            style = bodyText(28f, font = AppFont.Pacifico).breakingAtHyphens(),
        )
        // For a misspelled name wttr.in answers with some other place.
        if (city.isCustom && report.place != null) {
            Text(
                stringResource(R.string.weather_for, report.place),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = typography.bodySmall,
            )
        }
        Spacer(Modifier.height(8.dp))
        CurrentConditions(report.current, isNight(now))
        Spacer(Modifier.height(16.dp))
        Details(city, report.current, report.dayOf(cityNow), now)
        if (hours.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.next_hours), style = typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LazyRow(
                Modifier.height(hourTileHeight).clipToBounds(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { items(hours) { HourTile(it, isNight(zone.instantOf(it.time))) } }
        }
        if (days.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(pluralStringResource(R.plurals.forecast, days.size, "${days.size}"), style = typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))) {
                for (day in days) {
                    // At midday, for which its symbol stands.
                    val isNight = isNight(zone.instantOf(day.date.atTime(12, 0)))
                    DayTile(day, today = cityNow.toLocalDate(), isNight)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        LastUpdate(report, isOffline, now)
    }
}

@Composable
private fun CurrentConditions(current: CurrentWeather, isNight: Boolean) {
    val fahrenheit = currentSettings().useFahrenheit
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(current.symbol(isNight), style = bodyText(48f))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                formatTemperature(current.temperature(fahrenheit), fahrenheit),
                style = MaterialTheme.typography.displaySmall,
            )
            Text(current.description, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Details(city: City, current: CurrentWeather, today: DailyForecast?, now: Instant) {
    val fahrenheit = currentSettings().useFahrenheit
    val sunTimes = LocalAppContainer.current.timeZones.citySunTimes(city, now, current.location)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InfoChip(
            label = stringResource(
                R.string.feels_like,
                formatTemperature(current.feelsLike(fahrenheit), fahrenheit),
            ),
            icon = R.drawable.ic_thermostat_rounded,
        )
        InfoChip(
            label = "${current.humidity}%",
            icon = R.drawable.ic_water_drop_outlined,
            tooltip = stringResource(R.string.humidity),
        )
        InfoChip(
            label = if (fahrenheit) "${current.windMph} mph" else "${current.windKmph} km/h",
            icon = R.drawable.ic_air_rounded,
            tooltip = stringResource(R.string.wind),
        )
        if (current.uvIndex != null) {
            InfoChip(
                label = uvIndexText(LocalResources.current, current.uvIndex),
                icon = R.drawable.ic_wb_sunny_rounded,
                tooltip = stringResource(R.string.uv_index),
            )
        }
        if (sunTimes != null) SunTimesChip(sunTimes, city.timeZone)
        if (today != null) MoonPhaseChip(today)
    }
}

private val hourTileHeight = 112.dp

@Composable
private fun HourTile(slot: HourlySlot, isNight: Boolean) {
    val settings = currentSettings()
    val colors = MaterialTheme.colorScheme
    val forecast = slot.forecast
    Tooltip(forecast.description) {
        Column(
            Modifier
                .semantics(mergeDescendants = true) { stateDescription = forecast.description }
                .size(68.dp, hourTileHeight)
                .background(colors.primaryContainer, RoundedCornerShape(16.dp))
                .padding(vertical = 8.dp)
                .atLeast(hourTileHeight - 16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(formatHour(slot.time, settings.use24Hour), style = MaterialTheme.typography.labelMedium)
            Text(forecast.symbol(isNight), style = bodyText(24f))
            Text(
                "${forecast.temperature(settings.useFahrenheit)}°",
                color = colors.onPrimaryContainer,
                style = textStyle(TextRole.TitleMedium, weight = FontWeight.SemiBold),
            )
            RainOrSnowChance(forecast.chanceOfRain, forecast.chanceOfSnow, TextRole.BodyMedium)
        }
    }
}

@Composable
private fun DayTile(day: DailyForecast, today: LocalDate, isNight: Boolean) {
    val fahrenheit = currentSettings().useFahrenheit
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val representative = day.representative
    ListTile(
        leading = {
            Text(representative?.symbol(isNight) ?: "✨", style = textStyle(TextRole.LabelSmall, fontSize = 28f))
        },
        title = { Text(dayName(day.date, today), fontWeight = FontWeight.Bold) },
        subtitle = {
            if (representative != null) {
                Text(representative.description, overflow = TextOverflow.Ellipsis, maxLines = 1)
            }
        },
        trailing = {
            Column(
                Modifier.height(sideHeight).atLeast(sideHeight),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    "${day.min(fahrenheit)}° / ${day.max(fahrenheit)}°",
                    color = color,
                    style = textStyle(TextRole.LabelSmall, fontSize = 16f, weight = FontWeight.SemiBold),
                )
                Row {
                    RainOrSnowChance(day.chanceOfRain, day.chanceOfSnow, TextRole.LabelSmall)
                    if (day.uvIndex != null) {
                        Spacer(Modifier.width(8.dp))
                        SmallFact(
                            icon = R.drawable.ic_wb_sunny_rounded,
                            text = "UV ${day.uvIndex}",
                            description = uvIndexText(LocalResources.current, day.uvIndex),
                            role = TextRole.LabelSmall,
                        )
                    }
                }
            }
        },
        textColor = color,
    )
}

/** The most that a list tile leaves to what is at its end. */
private val sideHeight = 56.dp

/**
 * For a column that is [height] high, or higher with large fonts: what does not fit sticks out at the
 * bottom, as in Flutter. Compose would squeeze it.
 */
private fun Modifier.atLeast(height: Dp) =
    wrapContentHeight(Alignment.Top, unbounded = true).heightIn(min = height)

@Composable
private fun dayName(date: LocalDate, today: LocalDate): String = when (calendarDaysBetween(today, date)) {
    0 -> stringResource(R.string.today)
    1 -> stringResource(R.string.tomorrow)
    else -> DateNames.of(stringResource(R.string.language)).weekday(date)
}

/** The chance of rain in percent, or that of snow if it is more likely. */
@Composable
private fun RainOrSnowChance(rain: Int, snow: Int, role: TextRole) {
    val isSnow = snow > rain
    val percent = "${if (isSnow) snow else rain}%"
    SmallFact(
        icon = if (isSnow) R.drawable.ic_ac_unit_rounded else R.drawable.ic_umbrella_rounded,
        text = percent,
        description = "${stringResource(if (isSnow) R.string.chance_of_snow else R.string.chance_of_rain)} $percent",
        role = role,
    )
}

/** A [text] that needs its [description] to be understood without the [icon]. */
@Composable
private fun SmallFact(@DrawableRes icon: Int, text: String, description: String, role: TextRole) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(12.dp), tint = color)
        Spacer(Modifier.width(2.dp))
        Text(text, color = color, style = textStyle(role, fontSize = 12f, weight = FontWeight.SemiBold))
    }
}

@Composable
private fun LastUpdate(report: WeatherReport, isOffline: Boolean, now: Instant) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(if (isOffline) R.drawable.ic_cloud_off_rounded else R.drawable.ic_update_rounded),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = color,
        )
        Spacer(Modifier.width(4.dp))
        Text(lastUpdatedText(report, now), color = color, style = MaterialTheme.typography.bodySmall)
    }
}
