import 'package:flutter_test/flutter_test.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/city_sun.dart';
import 'package:world_clock_v2/utils/sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);

  const longyearbyen = (latitude: 78.22, longitude: 15.65);

  SunTimes timesOn(String date, LatLng point, String timeZone) {
    final day = DateTime.parse(date);
    return sunTimes(
        point,
        tz.TZDateTime(
            tz.getLocation(timeZone), day.year, day.month, day.day, 12));
  }

  /// The time on the clocks of [timeZone] to the nearest minute.
  String clock(DateTime time, String timeZone) => formatTimeInZone(timeZone,
      use24hr: true,
      showSeconds: false,
      now: time.add(const Duration(seconds: 30)));

  // Published by the US Naval Observatory,
  // https://aa.usno.navy.mil/data/RS_OneDay
  for (final (name, zone, latitude, longitude, days) in const [
    ('Berlin', 'Europe/Berlin', 52.52, 13.41, {
      '2026-03-20': ('06:09', '18:19'),
      '2026-06-21': ('04:43', '21:33'),
      '2026-12-21': ('08:15', '15:54'),
    }),
    ('New York', 'America/New_York', 40.71, -74.01, {
      '2026-03-20': ('06:59', '19:08'),
      '2026-06-21': ('05:25', '20:31'),
      '2026-12-21': ('07:17', '16:32'),
    }),
    ('Nairobi', 'Africa/Nairobi', -1.28, 36.82, {
      '2026-03-20': ('06:37', '18:43'),
      '2026-06-21': ('06:33', '18:36'),
      '2026-12-21': ('06:25', '18:37'),
    }),
    ('Auckland', 'Pacific/Auckland', -36.85, 174.76, {
      '2026-03-20': ('07:23', '19:33'),
      '2026-06-21': ('07:34', '17:12'),
      '2026-12-21': ('05:58', '20:40'),
    }),
    // Two hours ahead of its sun.
    ('Ürümqi', 'Asia/Urumqi', 43.8, 87.6, {
      '2026-03-20': ('06:13', '18:21'),
      '2026-06-21': ('04:28', '19:55'),
      '2026-12-21': ('07:40', '16:35'),
    }),
    // In June the sun sets after midnight.
    ('Reykjavik', 'Atlantic/Reykjavik', 64.14, -21.9, {
      '2026-03-20': ('07:28', '19:43'),
      '2026-06-21': ('02:55', '00:04'),
      '2026-12-21': ('11:22', '15:29'),
    }),
    ('Longyearbyen', 'Arctic/Longyearbyen', 78.22, 15.65, {
      '2026-03-20': ('05:52', '18:22'),
    }),
  ]) {
    test('the sun of $name matches the published times', () {
      for (final MapEntry(key: date, value: (sunrise, sunset))
          in days.entries) {
        final times =
            timesOn(date, (latitude: latitude, longitude: longitude), zone);
        for (final (time, published) in [
          (times.sunrise!, sunrise),
          (times.sunset!, sunset),
        ]) {
          expect(
              [
                for (final minute in [-1, 0, 1])
                  clock(time.add(Duration(minutes: minute)), zone)
              ],
              contains(published),
              reason: date);
        }
      }
    });
  }

  test('near the poles the sun can stay up or down all day', () {
    final summer = timesOn('2026-06-21', longyearbyen, 'Arctic/Longyearbyen');
    expect((summer.sunrise, summer.sunset), (null, null));
    expect(summer.isPolarDay, isTrue);

    final winter = timesOn('2026-12-21', longyearbyen, 'Arctic/Longyearbyen');
    expect((winter.sunrise, winter.sunset), (null, null));
    expect(winter.isPolarDay, isFalse);

    const mcMurdo = (latitude: -77.85, longitude: 166.67);
    // It keeps the time of New Zealand.
    expect(timesOn('2026-12-21', mcMurdo, 'Pacific/Auckland').isPolarDay,
        isTrue);
  });

  test('the sun still rises or sets once when the midnight sun begins', () {
    // The night before and after differ from midday by enough to tell.
    const tromso = (latitude: 69.65, longitude: 18.96);
    final begins = timesOn('2030-05-18', tromso, 'Europe/Oslo');
    expect(clock(begins.sunrise!, 'Europe/Oslo'), '00:50');
    expect(begins.sunset, isNull);
    expect(timesOn('2030-06-21', tromso, 'Europe/Oslo').isPolarDay, isTrue);

    final ends = timesOn('2027-08-24', longyearbyen, 'Arctic/Longyearbyen');
    expect(ends.sunrise, isNull);
    expect(clock(ends.sunset!, 'Arctic/Longyearbyen'),
        anyOf('00:44', '00:45'));
  });

  test('it is night from the sunset to the sunrise', () {
    const minute = Duration(minutes: 1);
    for (final (zone, point) in const [
      ('Europe/Berlin', (latitude: 52.52, longitude: 13.41)),
      ('Atlantic/Reykjavik', (latitude: 64.14, longitude: -21.9)),
      ('Africa/Nairobi', (latitude: -1.28, longitude: 36.82)),
      ('Pacific/Auckland', (latitude: -36.85, longitude: 174.76)),
    ]) {
      for (final date in ['2026-03-20', '2026-06-21', '2026-12-24']) {
        final times = timesOn(date, point, zone);
        for (final (time, nightBefore) in [
          (times.sunrise!, true),
          (times.sunset!, false),
        ]) {
          expect(isNightAt(point, time.subtract(minute)), nightBefore,
              reason: '$zone $date');
          expect(isNightAt(point, time.add(minute)), !nightBefore,
              reason: '$zone $date');
        }
      }
    }
  });

  test('the sunset follows the sunrise on every day of the year', () {
    for (final (zone, point) in [
      // Far from the sun of their time zone, on both sides of the date line.
      ('Pacific/Kiritimati', (latitude: 1.87, longitude: -157.4)),
      ('Pacific/Pago_Pago', (latitude: -14.28, longitude: -170.7)),
      ('Pacific/Apia', (latitude: -13.83, longitude: -171.77)),
      ('Asia/Kamchatka', (latitude: 53.04, longitude: 158.65)),
    ]) {
      for (var day = 0; day < 365; day++) {
        final date = DateTime.utc(2026).add(Duration(days: day));
        final times =
            timesOn(date.toIso8601String().substring(0, 10), point, zone);
        final length = times.sunset!.difference(times.sunrise!);
        expect(length.inHours, inInclusiveRange(7, 17), reason: '$zone $date');
        final sunrise = wallClockIn(zone, now: times.sunrise);
        expect(calendarDaysBetween(date, sunrise), 0, reason: '$zone $date');
      }
    }
  });

  group('citySunTimes', () {
    const munich = (latitude: 48.14, longitude: 11.58);

    test('is that of the day in the city', () {
      // Already the 22nd in Tokyo.
      const city = City(
        name: 'Tokyo',
        country: 'Japan',
        timeZone: 'Asia/Tokyo',
        flag: 'jp.webp',
        utc: '+09:00',
        weatherZone: 'Tokyo',
        latitude: 35.69,
        longitude: 139.69,
      );
      final times = citySunTimes(city, now: DateTime.utc(2026, 12, 21, 20))!;

      expect(clock(times.sunrise!, 'Asia/Tokyo'), '06:47');
      expect(wallClockIn('Asia/Tokyo', now: times.sunrise).day, 22);
    });

    test('of a custom city is that of the place of its weather', () {
      const custom = City(
        name: 'Home',
        country: 'Germany',
        timeZone: 'Europe/Berlin',
        flag: 'de.webp',
        utc: '+02:00',
        weatherZone: 'Munich',
        latitude: 52.52,
        longitude: 13.41,
        isCustom: true,
      );
      final now = DateTime.utc(2026, 12, 21, 12);

      expect(citySunTimes(custom, now: now), isNull,
          reason: 'only the position of the time zone is known');
      final times = citySunTimes(custom, weatherLocation: munich, now: now)!;
      expect(clock(times.sunrise!, 'Europe/Berlin'), '08:01');
      expect(clock(times.sunset!, 'Europe/Berlin'), '16:22');
    });

    test('tells whether it is night in the city', () {
      const mcMurdo = City(
        name: 'McMurdo',
        country: 'Antarctica',
        timeZone: 'Pacific/Auckland',
        flag: 'aq.webp',
        utc: '+12:00',
        weatherZone: 'McMurdo',
        latitude: -77.85,
        longitude: 166.67,
      );
      for (var hour = 0; hour < 24; hour++) {
        expect(isNightIn(mcMurdo, DateTime.utc(2026, 12, 21, hour)), isFalse);
        expect(isNightIn(mcMurdo, DateTime.utc(2026, 6, 21, hour)), isTrue);
      }
      final night = DateTime.utc(2026, 12, 21, 22);
      final custom = City.fromJson({...mcMurdo.toJson(), 'isCustom': true});
      expect(isNightIn(custom, night), isFalse, reason: 'its place is unknown');
      expect(isNightIn(custom, night, weatherLocation: munich), isTrue);
    });

    test('is unknown for a city without coordinates', () {
      expect(citySunTimes(tokyo), isNull);
    });
  });
}
