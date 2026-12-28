package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import java.time.Instant

/**
 * Sunrise and sunset in [city] on its current day, or `null` if it is not known
 * where the city is. A custom city only has the position of its time zone's
 * main city, whose sun can rise an hour earlier or later, so it needs the
 * [weatherLocation] that wttr.in found for it.
 */
fun TimeZones.citySunTimes(city: City, now: Instant, weatherLocation: LatLng? = null): SunTimes? {
    val position = if (city.isCustom || city.latitude == null || city.longitude == null) {
        weatherLocation
    } else {
        LatLng(city.latitude, city.longitude)
    }
    if (position == null) return null
    val noon = wallClock(city.timeZone, now).toLocalDate().atTime(12, 0)
    return sunTimes(position, find(city.timeZone).instantOf(noon))
}
