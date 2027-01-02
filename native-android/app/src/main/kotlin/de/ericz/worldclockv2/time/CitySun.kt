package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import java.time.Instant

/**
 * Where the sun of [city] is seen from, or `null` if that is not known. A
 * custom city only has the position of its time zone's main city, whose sun
 * can rise an hour earlier or later, so it needs the [weatherLocation] that
 * wttr.in found for it.
 */
private fun positionOf(city: City, weatherLocation: LatLng?): LatLng? =
    if (city.isCustom || city.latitude == null || city.longitude == null) weatherLocation
    else LatLng(city.latitude, city.longitude)

/**
 * Sunrise and sunset in [city] on the day it has there at [now], or `null` if
 * it is not known where the city is.
 */
fun TimeZones.citySunTimes(city: City, now: Instant, weatherLocation: LatLng? = null): SunTimes? {
    val position = positionOf(city, weatherLocation) ?: return null
    val noon = wallClock(city.timeZone, now).toLocalDate().atTime(12, 0)
    return sunTimes(position, find(city.timeZone).instantOf(noon))
}

/** Whether the sun is down in [city] at [time]; not if it is not known where the city is. */
fun isNightIn(city: City, time: Instant, weatherLocation: LatLng? = null): Boolean {
    val position = positionOf(city, weatherLocation)
    return position != null && isNightAt(position, time)
}
