import 'dart:math' as math;

typedef LatLng = ({double latitude, double longitude});

/// The point where the sun is directly overhead at [time]. Accurate to about
/// a degree, which is plenty for shading day and night.
LatLng subsolarPoint(DateTime time) {
  final utc = time.toUtc();
  final day = utc.difference(DateTime.utc(utc.year)).inMinutes / 1440;
  final declination = -23.44 * math.cos(2 * math.pi / 365 * (day + 10));
  // Equation of time in minutes: how far solar noon drifts from 12:00.
  final b = 2 * math.pi * (day - 81) / 364;
  final equationOfTime =
      9.87 * math.sin(2 * b) - 7.53 * math.cos(b) - 1.5 * math.sin(b);
  final hours = utc.hour + utc.minute / 60 + utc.second / 3600;
  var longitude = -15 * (hours - 12 + equationOfTime / 60);
  longitude = (longitude + 540) % 360 - 180;
  return (latitude: declination, longitude: longitude);
}

/// Sine of the sun's elevation above the horizon at [point].
double sunElevation(LatLng point, LatLng sun) {
  double rad(double degrees) => degrees * math.pi / 180;
  return math.sin(rad(point.latitude)) * math.sin(rad(sun.latitude)) +
      math.cos(rad(point.latitude)) *
          math.cos(rad(sun.latitude)) *
          math.cos(rad(point.longitude - sun.longitude));
}

enum Daylight { day, twilight, night }

/// Civil twilight ends when the sun is 6° below the horizon: the sine of
/// the elevation below which it is night.
final twilightLimit = -math.sin(6 * math.pi / 180);

Daylight daylightAt(LatLng point, LatLng sun) {
  final elevation = sunElevation(point, sun);
  if (elevation > 0) return Daylight.day;
  if (elevation > twilightLimit) return Daylight.twilight;
  return Daylight.night;
}

/// Whether the sun is below the horizon at [point] at [time].
bool isNightAt(LatLng point, DateTime time) =>
    sunElevation(point, subsolarPoint(time)) < 0;

/// Sunrise and sunset of a day. One without the other is `null` on the days
/// the midnight sun or the polar night begins or ends. Without both the sun
/// is up all day ([isPolarDay]) or down all day.
typedef SunTimes = ({DateTime? sunrise, DateTime? sunset, bool isPolarDay});

/// The sunrise before and the sunset after the highest sun at [point] on the
/// day whose [noon] is 12:00 on the clocks there. The sunset can be after
/// midnight in a northern summer.
///
/// Follows the NOAA solar calculator, which is accurate to the minute
/// ([subsolarPoint] is not). The sun moves on between noon and its rise, so
/// each time is calculated again with the sun of the time found before.
SunTimes sunTimes(LatLng point, DateTime noon) {
  const rad = math.pi / 180;
  // The upper edge of the sun, bent up by the air, is what rises and sets.
  const horizon = -0.833;
  final utc = noon.toUtc();

  /// The highest sun next to [noon], by the equation of time at [at].
  DateTime highestSun(DateTime at) {
    final minutes = utc.hour * 60 +
        utc.minute +
        _solarPosition(at).equationOfTime +
        4 * point.longitude;
    final untilHighest = (1440 - minutes) % 1440 - 720;
    return utc.add(Duration(milliseconds: (untilHighest * 60000).round()));
  }

  final highest = highestSun(highestSun(utc));
  var isPolarDay = false;
  DateTime? crossing(int direction) {
    var at = highest;
    for (var pass = 0; pass < 3; pass++) {
      final declination = _solarPosition(at).declination * rad;
      final latitude = point.latitude * rad;
      final cosine = (math.sin(horizon * rad) -
              math.sin(latitude) * math.sin(declination)) /
          (math.cos(latitude) * math.cos(declination));
      if (cosine.abs() > 1) {
        isPolarDay = cosine < 0;
        return null;
      }
      final minutes = math.acos(cosine) / rad * 4;
      at = highestSun(at).add(
          Duration(milliseconds: (direction * minutes * 60000).round()));
    }
    return at;
  }

  return (
    sunrise: crossing(-1),
    sunset: crossing(1),
    isPolarDay: isPolarDay,
  );
}

/// Declination of the sun in degrees and the equation of time in minutes,
/// from the NOAA solar calculator (after Jean Meeus, Astronomical
/// Algorithms).
({double declination, double equationOfTime}) _solarPosition(DateTime time) {
  const rad = math.pi / 180;
  // Julian centuries since noon of 1 January 2000.
  final t = (time.millisecondsSinceEpoch / 86400000 + 2440587.5 - 2451545) /
      36525;
  final meanLongitude =
      (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360 * rad;
  final meanAnomaly = (357.52911 + t * (35999.05029 - 0.0001537 * t)) * rad;
  final eccentricity = 0.016708634 - t * (0.000042037 + 0.0000001267 * t);
  final center = math.sin(meanAnomaly) *
          (1.914602 - t * (0.004817 + 0.000014 * t)) +
      math.sin(2 * meanAnomaly) * (0.019993 - 0.000101 * t) +
      math.sin(3 * meanAnomaly) * 0.000289;
  final node = (125.04 - 1934.136 * t) * rad;
  final apparentLongitude =
      meanLongitude + (center - 0.00569 - 0.00478 * math.sin(node)) * rad;
  final meanObliquity =
      23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60;
  final obliquity = (meanObliquity + 0.00256 * math.cos(node)) * rad;
  final y = math.pow(math.tan(obliquity / 2), 2);
  final equationOfTime = 4 /
      rad *
      (y * math.sin(2 * meanLongitude) -
          2 * eccentricity * math.sin(meanAnomaly) +
          4 *
              eccentricity *
              y *
              math.sin(meanAnomaly) *
              math.cos(2 * meanLongitude) -
          0.5 * y * y * math.sin(4 * meanLongitude) -
          1.25 * eccentricity * eccentricity * math.sin(2 * meanAnomaly));
  return (
    declination:
        math.asin(math.sin(obliquity) * math.sin(apparentLongitude)) / rad,
    equationOfTime: equationOfTime,
  );
}
