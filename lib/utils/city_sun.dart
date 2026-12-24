import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

/// Sunrise and sunset in [city] on its current day, or `null` if it is not
/// known where the city is. A custom city only has the position of its time
/// zone's main city, whose sun can rise an hour earlier or later, so it needs
/// the [weatherLocation] that wttr.in found for it.
SunTimes? citySunTimes(City city, {LatLng? weatherLocation, DateTime? now}) {
  final latitude = city.latitude;
  final longitude = city.longitude;
  final position = city.isCustom || latitude == null || longitude == null
      ? weatherLocation
      : (latitude: latitude, longitude: longitude);
  if (position == null) return null;
  final today = wallClockIn(city.timeZone, now: now);
  return sunTimes(
    position,
    tz.TZDateTime(findLocation(city.timeZone), today.year, today.month,
        today.day, 12),
  );
}
