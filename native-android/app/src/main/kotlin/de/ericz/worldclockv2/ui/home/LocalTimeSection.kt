package de.ericz.worldclockv2.ui.home

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.calendarDaysBetween
import de.ericz.worldclockv2.time.dayOfYear
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.time.deviceWallClock
import de.ericz.worldclockv2.time.differenceToLocal
import de.ericz.worldclockv2.time.formatClock
import de.ericz.worldclockv2.time.formatCoordinates
import de.ericz.worldclockv2.time.formatOffset
import de.ericz.worldclockv2.time.isoWeekNumber
import de.ericz.worldclockv2.time.liveUtcOffset
import de.ericz.worldclockv2.time.nextDifferenceChange
import de.ericz.worldclockv2.time.nextOffsetChange
import de.ericz.worldclockv2.time.wallClock
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.FactList
import de.ericz.worldclockv2.ui.components.InfoChip
import de.ericz.worldclockv2.ui.components.SteadyTime
import de.ericz.worldclockv2.ui.components.rememberSecondTick
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.map.cityPosition
import de.ericz.worldclockv2.ui.theme.bodyText
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Local device time and the difference to the selected city. [deviceOffset] is the UTC offset of the
 * device's time zone at an instant.
 */
@Composable
fun LocalTimeSection(
    city: City,
    clock: () -> Instant = LocalAppContainer.current.clock,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
) {
    val second = rememberSecondTick(clock)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        DeviceClock(second, deviceOffset)
        if (currentSettings().showMoreInfo) MoreInfo(city, second, deviceOffset)
    }
}

/**
 * The start of the minute. Offsets, days and everything else besides the seconds of a clock only
 * change then, so what is worked out from it needs no update every second.
 */
@Composable
internal fun State<Instant>.rememberMinute(): State<Instant> =
    remember(this) { derivedStateOf { value.truncatedTo(ChronoUnit.MINUTES) } }

@Composable
private fun DeviceClock(second: State<Instant>, deviceOffset: (Instant) -> Duration) {
    val settings = currentSettings()
    val time = deviceWallClock(second.value, deviceOffset)
    SteadyTime(
        stringResource(R.string.local_time, formatClock(time, settings.use24Hour, settings.showSecondsLocal)),
        style = bodyText(30f),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun MoreInfo(city: City, second: State<Instant>, deviceOffset: (Instant) -> Duration) {
    val now by second.rememberMinute()
    // Followed on its own, as the device can get another time zone at any second.
    val offsetHere by remember(second, deviceOffset) { derivedStateOf { deviceOffset(second.value) } }
    val resources = LocalResources.current
    val zones = LocalAppContainer.current.timeZones
    val settings = currentSettings()
    val differenceChange =
        if (settings.showTimeDiff) zones.differenceChangeText(resources, city, now, deviceOffset) else null
    // Of interest on its own when the clocks here change along, or without the time difference.
    val change = differenceChange ?: zones.offsetChangeText(resources, city, now, deviceOffset)
    val facts = zones.facts(resources, settings, city, now, offsetHere)

    if (change != null) {
        InfoChip(
            label = change,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
            icon = R.drawable.ic_more_time_rounded,
            tooltip = stringResource(
                if (differenceChange == null) R.string.offset_change_tooltip else R.string.difference_change_tooltip,
            ),
        )
    }
    if (facts.isNotEmpty()) {
        HorizontalDivider(
            Modifier.padding(horizontal = 30.dp, vertical = 23.dp),
            thickness = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        FactList(facts, Modifier.padding(horizontal = 30.dp))
    }
}

/**
 * E.g. "Time difference in 3 days: -05:00", or `null` if it stays the same for the next two weeks.
 */
private fun TimeZones.differenceChangeText(
    resources: Resources,
    city: City,
    now: Instant,
    deviceOffset: (Instant) -> Duration,
): String? {
    val next = nextDifferenceChange(city.timeZone, now, deviceOffset) ?: return null
    val difference = formatOffset(next.difference)
    val days = daysUntil(next.at, now, deviceOffset)
    return when {
        days <= 0 -> resources.getString(R.string.difference_change_today, difference)
        days == 1 -> resources.getString(R.string.difference_change_tomorrow, difference)
        else -> resources.getString(R.string.difference_change_in_days, "$days", difference)
    }
}

/**
 * E.g. "Clocks go forward 1 h in 3 days", or `null` without a change in the next two weeks.
 */
private fun TimeZones.offsetChangeText(
    resources: Resources,
    city: City,
    now: Instant,
    deviceOffset: (Instant) -> Duration,
): String? {
    val next = nextOffsetChange(city.timeZone, now) ?: return null
    val isForward = !next.change.isNegative
    val minutes = next.change.abs().toMinutes()
    val amount = if (minutes % 60 == 0L) "${minutes / 60} h" else "$minutes min"
    fun text(@StringRes forward: Int, @StringRes back: Int, vararg values: String) =
        resources.getString(if (isForward) forward else back, *values)
    val days = daysUntil(next.at, now, deviceOffset)
    return when {
        days <= 0 -> text(R.string.offset_change_today_forward, R.string.offset_change_today_other, amount)
        days == 1 -> text(R.string.offset_change_tomorrow_forward, R.string.offset_change_tomorrow_other, amount)
        else -> text(
            R.string.offset_change_in_days_forward, R.string.offset_change_in_days_other, amount, "$days",
        )
    }
}

/**
 * How many days from [now] on [instant] is by the date of the device, which the city can be a day ahead
 * of or behind. In the night in which the clocks here are put back, that can be yesterday.
 */
private fun daysUntil(instant: Instant, now: Instant, deviceOffset: (Instant) -> Duration): Int {
    fun dayHere(time: Instant) = deviceWallClock(time, deviceOffset).toLocalDate()
    return calendarDaysBetween(dayHere(now), dayHere(instant))
}

/** The extra info chosen in the settings, in the order they list it. */
private fun TimeZones.facts(
    resources: Resources,
    settings: Settings,
    city: City,
    now: Instant,
    offsetHere: Duration,
): List<Pair<String, String>> = buildList {
    val cityDate = wallClock(city.timeZone, now).toLocalDate()
    fun fact(@StringRes label: Int, value: String) = add(resources.getString(label) to value)
    if (settings.showTimeDiff) {
        fact(R.string.chip_time_diff, formatOffset(differenceToLocal(city.timeZone, now) { offsetHere }))
    }
    if (settings.showCalendarWeek) fact(R.string.chip_calendar_week, "${isoWeekNumber(cityDate)}")
    if (settings.showDayOfYear) fact(R.string.chip_day_of_year, "${dayOfYear(cityDate)}")
    if (settings.showUtcOffset) fact(R.string.chip_utc_offset, liveUtcOffset(city.timeZone, now))
    if (settings.showIanaZone) fact(R.string.chip_iana_zone, city.timeZone)
    // A custom city only knows the main location of its time zone.
    if (settings.showCoordinates && !city.isCustom) {
        val position = cityPosition(city)
        fact(R.string.chip_coordinates, formatCoordinates(position.latitude, position.longitude))
    }
}
