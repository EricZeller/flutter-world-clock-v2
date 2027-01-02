package de.ericz.worldclockv2.ui.home

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.time.SunTimes
import de.ericz.worldclockv2.time.TimeZones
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
    val (title, value) = describeSunTimes(
        LocalResources.current, times, timeZone, LocalAppContainer.current.timeZones, currentSettings().use24Hour,
    )
    InfoChip(
        label = value,
        icon = when {
            times.sunrise != null || times.sunset != null -> R.drawable.ic_wb_twilight_rounded
            times.isPolarDay -> R.drawable.ic_wb_sunny_rounded
            else -> R.drawable.ic_nights_stay_rounded
        },
        tooltip = title,
    )
}

/** What the [times] are and themselves, such as `Sunrise & sunset` and `07:11 – 18:39`. */
fun describeSunTimes(
    resources: Resources,
    times: SunTimes,
    timeZone: String,
    zones: TimeZones,
    use24Hour: Boolean,
): Pair<String, String> {
    // To the nearest minute.
    fun format(time: Instant?): String? =
        time?.let { zones.formatTime(timeZone, it.plusSeconds(30), use24Hour, showSeconds = false) }

    val sunrise = format(times.sunrise)
    val sunset = format(times.sunset)
    return when {
        sunrise != null && sunset != null -> resources.getString(R.string.chip_sun_times) to "$sunrise – $sunset"
        sunrise != null -> resources.getString(R.string.sunrise) to sunrise
        sunset != null -> resources.getString(R.string.sunset) to sunset
        else -> resources.getString(R.string.chip_sun_times) to
            resources.getString(if (times.isPolarDay) R.string.polar_day else R.string.polar_night)
    }
}
