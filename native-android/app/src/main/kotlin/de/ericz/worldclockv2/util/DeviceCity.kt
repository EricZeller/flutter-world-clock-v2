package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.deviceTimeZoneOffset
import de.ericz.worldclockv2.time.deviceWallClock
import de.ericz.worldclockv2.time.startOfMonth
import de.ericz.worldclockv2.time.utcOffset
import java.time.Duration
import java.time.Instant

/**
 * The city of [cities] that most likely lies in the device's time zone, or
 * `null` if none is known to.
 *
 * Like the Flutter app, which only learns the UTC offset of the device and not
 * the name of its zone, this goes by the offset: a city matches if its zone has
 * that of the device ([deviceOffset]) at [now], on 1 January and on 1 July of
 * this year, which tells Berlin from Lagos and New York from Bogotá. Only the
 * cities in the country of the device's locale ([countryCode], such as `DE`)
 * count: the same offsets are shared by many countries, and guessing among them
 * would offer Havana to New York. Of the matching cities a capital is
 * preferred, then the city with the most inhabitants.
 */
fun deviceCity(
    cities: Iterable<City>,
    zones: TimeZones,
    countryCode: String?,
    now: Instant,
    deviceOffset: (Instant) -> Duration = ::deviceTimeZoneOffset,
): City? {
    if (countryCode.isNullOrEmpty()) return null
    val country = countryCode.lowercase()
    val year = deviceWallClock(now, deviceOffset).year
    val instants = listOf(now, startOfMonth(year, 1), startOfMonth(year, 7))
    val offsets = instants.map(deviceOffset)
    return cities
        .filter { CountryZone.countryCode(it.flag) == country }
        .filter { city -> instants.map { zones.utcOffset(city.timeZone, it) } == offsets }
        .maxWithOrNull(compareBy({ it.isCapital }, { it.population ?: 0 }))
}
