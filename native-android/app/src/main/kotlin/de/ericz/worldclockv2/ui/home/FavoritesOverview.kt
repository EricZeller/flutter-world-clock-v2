package de.ericz.worldclockv2.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.Daylight
import de.ericz.worldclockv2.time.calendarDaysBetween
import de.ericz.worldclockv2.time.daylightAt
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.time.deviceWallClock
import de.ericz.worldclockv2.time.differenceToLocal
import de.ericz.worldclockv2.time.formatOffset
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.time.subsolarPoint
import de.ericz.worldclockv2.time.wallClock
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.CityFlag
import de.ericz.worldclockv2.ui.components.FitScaleDown
import de.ericz.worldclockv2.ui.components.rememberSecondTick
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.map.cityPosition
import de.ericz.worldclockv2.ui.map.timeZoneCoordinates
import de.ericz.worldclockv2.ui.theme.bodyText
import de.ericz.worldclockv2.util.DateNames
import java.time.Duration
import java.time.Instant

/** Wider rows only move the time away from the name. */
private val maxRowWidth = 600.dp

/**
 * All favorite cities at a glance: their time, whether that is today for the
 * device, the difference to the local time and day or night. Tapping a city
 * selects it; with a [selectedIndex] the list marks the one that is shown
 * beside it.
 *
 * [onScrolledUnder] is told after each move whether the list is scrolled.
 */
@NonSkippableComposable // See City.label.
@Composable
fun FavoritesOverview(
    cities: List<City>,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedIndex: Int? = null,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 96.dp),
    clock: () -> Instant = LocalAppContainer.current.clock,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
    onScrolledUnder: (Boolean) -> Unit = {},
) {
    val list = remember { LazyListState() }
    val currentOnScrolledUnder by rememberUpdatedState(onScrolledUnder)
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
            .collect { (item, offset) -> currentOnScrolledUnder(item > 0 || offset > 0) }
    }
    val colors = MaterialTheme.colorScheme
    val second = rememberSecondTick(clock)
    val now by second.rememberMinute()
    // Followed on its own, as the device can get another time zone at any second.
    val offsetHere by remember(second, deviceOffset) { derivedStateOf { deviceOffset(second.value) } }
    BoxWithConstraints(modifier) {
        val rowWidth = minOf(maxWidth, maxRowWidth)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = list,
            contentPadding = contentPadding,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(cities.size) { index ->
                val onClick = { onSelected(index) }
                val isSelected = index == selectedIndex
                CityRow(
                    city = cities[index],
                    now = now,
                    deviceOffset = { offsetHere },
                    color = if (isSelected) colors.onPrimary else colors.onPrimaryContainer,
                    // A long time with large fonts shrinks instead of pushing
                    // the name off a small screen.
                    maxTimeWidth = rowWidth * 0.42f,
                    modifier = if (selectedIndex == null) {
                        Modifier
                            .width(rowWidth)
                            .clickable(onClick = onClick)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    } else {
                        Modifier
                            .width(rowWidth)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) colors.primary else Color.Transparent)
                            .selectable(isSelected, onClick = onClick)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    },
                )
            }
        }
    }
}

@Composable
private fun CityRow(
    city: City,
    now: Instant,
    deviceOffset: (Instant) -> Duration,
    color: Color,
    maxTimeWidth: Dp,
    modifier: Modifier,
) {
    val zones = LocalAppContainer.current.timeZones
    val settings = currentSettings()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CityFlag(city)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = LocalPlaceNames.current.name(city),
                color = color,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = bodyText(20f, FontWeight.Bold),
            )
            val difference = formatOffset(zones.differenceToLocal(city.timeZone, now, deviceOffset))
            Text("${dayLabel(city, now, deviceOffset)} · $difference", color = color, style = bodyText())
        }
        Spacer(Modifier.width(12.dp))
        FitScaleDown(Modifier.widthIn(max = maxTimeWidth)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                daylightIcon(city, now)?.let { icon ->
                    Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = color)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    // Seconds would leave no room for the names.
                    text = zones.formatTime(city.timeZone, now, settings.use24Hour, showSeconds = false),
                    color = color,
                    style = bodyText(24f),
                )
            }
        }
    }
}

/**
 * Today, or the day before or after, as the date in [city] differs from that
 * of the device. Two days apart, as between Pago Pago and Kiritimati around
 * midnight, it is the weekday.
 */
@Composable
private fun dayLabel(city: City, now: Instant, deviceOffset: (Instant) -> Duration): String {
    val cityDate = LocalAppContainer.current.timeZones.wallClock(city.timeZone, now).toLocalDate()
    return when (calendarDaysBetween(deviceWallClock(now, deviceOffset).toLocalDate(), cityDate)) {
        -1 -> stringResource(R.string.yesterday)
        0 -> stringResource(R.string.today)
        1 -> stringResource(R.string.tomorrow)
        else -> DateNames.of(stringResource(R.string.language)).weekday(cityDate)
    }
}

/**
 * Sun or moon for [city], or `null` when its position is unknown: a custom
 * city of an older version in a time zone without coordinates.
 */
@DrawableRes
internal fun daylightIcon(city: City, now: Instant): Int? {
    if (city.latitude == null && city.timeZone !in timeZoneCoordinates) return null
    return when (daylightAt(cityPosition(city), subsolarPoint(now))) {
        Daylight.Day -> R.drawable.ic_light_mode_outlined
        Daylight.Twilight -> R.drawable.ic_wb_twilight_outlined
        Daylight.Night -> R.drawable.ic_dark_mode_outlined
    }
}
