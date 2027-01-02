package de.ericz.worldclockv2.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.time.SunTimes
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.components.InfoChip
import de.ericz.worldclockv2.ui.currentSettings
import java.time.Instant

/**
 * Sunrise and sunset as one span on the clocks of [timeZone], e.g. `07:11 – 18:39`. Near the poles
 * one of them can be missing, or both: then it is polar day or night.
 */
@Composable
fun SunTimesChip(times: SunTimes, timeZone: String) {
    val zones = LocalAppContainer.current.timeZones
    val use24Hour = currentSettings().use24Hour
    // To the nearest minute.
    fun format(time: Instant?): String? =
        time?.let { zones.formatTime(timeZone, it.plusSeconds(30), use24Hour, showSeconds = false) }

    val sunrise = format(times.sunrise)
    val sunset = format(times.sunset)
    if (sunrise == null && sunset == null) {
        InfoChip(
            label = stringResource(if (times.isPolarDay) R.string.polar_day else R.string.polar_night),
            icon = if (times.isPolarDay) R.drawable.ic_wb_sunny_rounded else R.drawable.ic_nights_stay_rounded,
            tooltip = stringResource(R.string.chip_sun_times),
        )
    } else {
        InfoChip(
            label = listOfNotNull(sunrise, sunset).joinToString(" – "),
            icon = if (sunrise == null) R.drawable.ic_nights_stay_rounded else R.drawable.ic_wb_twilight_rounded,
            tooltip = stringResource(
                when {
                    sunrise == null -> R.string.sunset
                    sunset == null -> R.string.sunrise
                    else -> R.string.chip_sun_times
                },
            ),
        )
    }
}
