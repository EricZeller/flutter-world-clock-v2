package de.ericz.worldclockv2.ui.home

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.DailyForecast
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.time.citySunTimes
import de.ericz.worldclockv2.time.formatUpdateTime
import de.ericz.worldclockv2.time.isNightIn
import de.ericz.worldclockv2.time.wallClock
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.InfoChip
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.rememberSecondTick
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.theme.bodyText
import de.ericz.worldclockv2.util.DateNames
import de.ericz.worldclockv2.util.moonPhaseText
import de.ericz.worldclockv2.util.weatherStatusText
import java.time.Duration
import java.time.Instant

/** After this the age of a report is shown while a newer one is loading. */
private val currentFor = Duration.ofHours(1)

/** Weather summary on the home screen. Tapping it opens the forecast. */
@Composable
fun WeatherSection(
    city: City,
    report: WeatherReport?,
    failure: WeatherFailure?,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    val settings = currentSettings()
    val container = LocalAppContainer.current
    val zones = container.timeZones
    // Offline the report stays the same, but not whether it is night and which day it is.
    val now by rememberSecondTick(container.clock).rememberMinute()
    val today = report?.dayOf(zones.wallClock(city.timeZone, now))
    val sunTimes = if (settings.showSunTimes) zones.citySunTimes(city, now, report?.current?.location) else null
    val moonDay = today?.takeIf { settings.showMoonPhase && it.moonPhase != null }
    // By the clock itself, as the minute began before a report that was just downloaded.
    val isOld = remember(report, now) { report?.isYoungerThan(currentFor, container.clock()) == false }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        WeatherLine(
            text = report?.summary(settings.useFahrenheit, night = isNightIn(city, now, report.current.location))
                ?: weatherStatusText(LocalResources.current, failure, isLoading),
            hasFailed = report == null && failure != null,
            onClick = if (report == null) null else onClick,
        )
        if (report != null && (failure != null || isOld)) AgeLine(report, failure, now)
        if (settings.showMoreInfo && (sunTimes != null || moonDay != null)) {
            FlowRow(
                Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (sunTimes != null) SunTimesChip(sunTimes, city.timeZone)
                if (moonDay != null) MoonPhaseChip(moonDay)
            }
        }
    }
}

@Composable
private fun WeatherLine(text: String, hasFailed: Boolean, onClick: (() -> Unit)?) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val showForecast = stringResource(R.string.show_forecast)
    val haptics = rememberHaptics()
    val touches = remember { MutableInteractionSource() }
    var line = Modifier.padding(horizontal = 16.dp)
    if (onClick != null) {
        line = line.clickable(touches, indication = null, onClickLabel = showForecast, role = Role.Button) {
            haptics.lightImpact()
            onClick()
        }
    }
    Box(line) {
        // Only the wave has round ends. They would cut off the first and the last line of a longer text.
        Spacer(Modifier.matchParentSize().clip(CircleShape).indication(touches, LocalIndication.current))
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (hasFailed) {
                Icon(
                    painterResource(R.drawable.ic_cloud_off_rounded),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = color,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text,
                modifier = Modifier.weight(1f, fill = false),
                color = color,
                textAlign = TextAlign.Center,
                style = bodyText(20f),
            )
            if (onClick != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    painterResource(R.drawable.ic_expand_more_rounded),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Tells how old the weather is while there is no newer one, and why if that failed. */
@Composable
private fun AgeLine(report: WeatherReport, failure: WeatherFailure?, now: Instant) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(if (failure != null) R.drawable.ic_cloud_off_rounded else R.drawable.ic_update_rounded),
            contentDescription = failure?.let { weatherStatusText(LocalResources.current, it, isLoading = false) },
            modifier = Modifier.size(14.dp),
            tint = color,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            lastUpdatedText(report, now),
            modifier = Modifier.weight(1f, fill = false),
            color = color,
            style = bodyText(13f),
        )
    }
}

/** E.g. `Last updated 09:30`, with the date in front of the time if it was not today. */
@Composable
internal fun lastUpdatedText(report: WeatherReport, now: Instant): String = stringResource(
    R.string.last_updated,
    formatUpdateTime(
        report.fetchedAt,
        now,
        currentSettings().use24Hour,
        DateNames.of(stringResource(R.string.language)),
    ),
)

/** The moon on [day], e.g. `Last quarter · 53%`. Nothing if the server did not send it. */
@Composable
private fun MoonPhaseChip(day: DailyForecast) {
    val phase = day.moonPhase ?: return
    InfoChip(
        label = moonPhaseText(LocalResources.current, phase, day.moonIllumination),
        symbol = phase.symbol,
        tooltip = stringResource(R.string.moon_phase),
    )
}
