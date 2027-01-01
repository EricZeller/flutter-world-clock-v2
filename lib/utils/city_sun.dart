import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

/// Where the sun of [city] is seen from, or `null` if that is not known. A
/// custom city only has the position of its time zone's main city, whose sun
/// can rise an hour earlier or later, so it needs the [weatherLocation] that
/// wttr.in found for it.
LatLng? _positionOf(City city, LatLng? weatherLocation) {
  final latitude = city.latitude;
  final longitude = city.longitude;
  return city.isCustom || latitude == null || longitude == null
      ? weatherLocation
      : (latitude: latitude, longitude: longitude);
}

/// Sunrise and sunset in [city] on the day it has there at [now], or `null`
/// if it is not known where the city is.
SunTimes? citySunTimes(City city, {LatLng? weatherLocation, DateTime? now}) {
  final position = _positionOf(city, weatherLocation);
  if (position == null) return null;
  final today = wallClockIn(city.timeZone, now: now);
  return sunTimes(
    position,
    tz.TZDateTime(findLocation(city.timeZone), today.year, today.month,
        today.day, 12),
  );
}

/// Whether the sun is down in [city] at [time]; not if it is not known where
/// the city is.
bool isNightIn(City city, DateTime time, {LatLng? weatherLocation}) {
  final position = _positionOf(city, weatherLocation);
  return position != null && isNightAt(position, time);
}
