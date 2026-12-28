package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.util.dartRound
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * The point where the sun is directly overhead at [time]. Accurate to about a
 * degree, which is plenty for shading day and night.
 */
fun subsolarPoint(time: Instant): LatLng {
    val utc = time.atOffset(ZoneOffset.UTC)
    val yearStart = LocalDate.of(utc.year, 1, 1).atStartOfDay().toInstant(ZoneOffset.UTC)
    val minutes = (time.toEpochMilli() - yearStart.toEpochMilli()) / 60_000
    val day = minutes / 1440.0
    val declination = -23.44 * cos(2 * PI / 365 * (day + 10))
    // Equation of time in minutes: how far solar noon drifts from 12:00.
    val b = 2 * PI * (day - 81) / 364
    val equationOfTime = 9.87 * sin(2 * b) - 7.53 * cos(b) - 1.5 * sin(b)
    val hours = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
    val longitude = (-15 * (hours - 12 + equationOfTime / 60) + 540).mod(360.0) - 180
    return LatLng(declination, longitude)
}

/** Sine of the sun's elevation above the horizon at [point]. */
fun sunElevation(point: LatLng, sun: LatLng): Double {
    fun rad(degrees: Double) = degrees * PI / 180
    return sin(rad(point.latitude)) * sin(rad(sun.latitude)) +
        cos(rad(point.latitude)) * cos(rad(sun.latitude)) *
        cos(rad(point.longitude - sun.longitude))
}

enum class Daylight { Day, Twilight, Night }

/**
 * Civil twilight ends when the sun is 6° below the horizon: the sine of the
 * elevation below which it is night.
 */
val twilightLimit = -sin(6 * PI / 180)

fun daylightAt(point: LatLng, sun: LatLng): Daylight {
    val elevation = sunElevation(point, sun)
    return when {
        elevation > 0 -> Daylight.Day
        elevation > twilightLimit -> Daylight.Twilight
        else -> Daylight.Night
    }
}

/** Whether the sun is below the horizon at [point] at [time]. */
fun isNightAt(point: LatLng, time: Instant): Boolean = sunElevation(point, subsolarPoint(time)) < 0

/**
 * Sunrise and sunset of a day. One without the other is `null` on the days the
 * midnight sun or the polar night begins or ends. Without both the sun is up
 * all day ([isPolarDay]) or down all day.
 */
data class SunTimes(val sunrise: Instant?, val sunset: Instant?, val isPolarDay: Boolean)

/**
 * The sunrise before and the sunset after the highest sun at [point] on the
 * day whose [noon] is 12:00 on the clocks there. The sunset can be after
 * midnight in a northern summer.
 *
 * Follows the NOAA solar calculator, which is accurate to the minute
 * ([subsolarPoint] is not). The sun moves on between noon and its rise, so
 * each time is calculated again with the sun of the time found before.
 */
fun sunTimes(point: LatLng, noon: Instant): SunTimes {
    val rad = PI / 180
    // The upper edge of the sun, bent up by the air, is what rises and sets.
    val horizon = -0.833
    val utc = noon.atOffset(ZoneOffset.UTC)

    fun highestSun(at: Instant): Instant {
        val minutes = utc.hour * 60 + utc.minute +
            solarPosition(at).equationOfTime + 4 * point.longitude
        val untilHighest = (1440 - minutes).mod(1440.0) - 720
        return noon.plusMillis((untilHighest * 60_000).dartRound())
    }

    val highest = highestSun(highestSun(noon))
    var isPolarDay = false
    fun crossing(direction: Int): Instant? {
        var at = highest
        repeat(3) {
            val declination = solarPosition(at).declination * rad
            val latitude = point.latitude * rad
            val cosine = (sin(horizon * rad) - sin(latitude) * sin(declination)) /
                (cos(latitude) * cos(declination))
            if (abs(cosine) > 1) {
                isPolarDay = cosine < 0
                return null
            }
            val minutes = acos(cosine) / rad * 4
            at = highestSun(at).plusMillis((direction * minutes * 60_000).dartRound())
        }
        return at
    }

    val sunrise = crossing(-1)
    val sunset = crossing(1)
    return SunTimes(sunrise, sunset, isPolarDay)
}

private class SolarPosition(val declination: Double, val equationOfTime: Double)

/**
 * Declination of the sun in degrees and the equation of time in minutes, from
 * the NOAA solar calculator (after Jean Meeus, Astronomical Algorithms).
 */
private fun solarPosition(time: Instant): SolarPosition {
    val rad = PI / 180
    // Julian centuries since noon of 1 January 2000.
    val t = (time.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545) / 36525
    val meanLongitude = (280.46646 + t * (36000.76983 + t * 0.0003032)).mod(360.0) * rad
    val meanAnomaly = (357.52911 + t * (35999.05029 - 0.0001537 * t)) * rad
    val eccentricity = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
    val center = sin(meanAnomaly) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
        sin(2 * meanAnomaly) * (0.019993 - 0.000101 * t) +
        sin(3 * meanAnomaly) * 0.000289
    val node = (125.04 - 1934.136 * t) * rad
    val apparentLongitude = meanLongitude + (center - 0.00569 - 0.00478 * sin(node)) * rad
    val meanObliquity =
        23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60
    val obliquity = (meanObliquity + 0.00256 * cos(node)) * rad
    val y = tan(obliquity / 2).pow(2)
    val equationOfTime = 4 / rad * (
        y * sin(2 * meanLongitude) -
            2 * eccentricity * sin(meanAnomaly) +
            4 * eccentricity * y * sin(meanAnomaly) * cos(2 * meanLongitude) -
            0.5 * y * y * sin(4 * meanLongitude) -
            1.25 * eccentricity * eccentricity * sin(2 * meanAnomaly)
        )
    return SolarPosition(
        declination = asin(sin(obliquity) * sin(apparentLongitude)) / rad,
        equationOfTime = equationOfTime,
    )
}
