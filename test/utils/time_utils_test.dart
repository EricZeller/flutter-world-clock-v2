import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/utils/time_utils.dart';

import '../helpers/time_zones.dart';

void main() {
  setUpAll(() async {
    initializeAppTimeZones();
    await initializeDateFormatting();
  });

  // 2026-07-01 12:34:56 UTC, during daylight saving time in Europe and the US.
  final summer = DateTime.utc(2026, 7, 1, 12, 34, 56);
  // 2026-01-15 08:05:09 UTC, standard time.
  final winter = DateTime.utc(2026, 1, 15, 8, 5, 9);

  group('formatTimeInZone', () {
    test('formats 24h time with and without seconds', () {
      expect(
        formatTimeInZone('Europe/Berlin',
            use24hr: true, showSeconds: true, now: summer),
        '14:34:56',
      );
      expect(
        formatTimeInZone('Asia/Tokyo',
            use24hr: true, showSeconds: false, now: summer),
        '21:34',
      );
    });

    test('formats 12h time', () {
      expect(
        formatTimeInZone('America/New_York',
            use24hr: false, showSeconds: false, now: summer),
        '08:34 AM',
      );
      expect(
        formatTimeInZone('Asia/Kolkata',
            use24hr: false, showSeconds: true, now: winter),
        '01:35:09 PM',
      );
    });

    test('respects daylight saving time', () {
      expect(
        formatTimeInZone('Europe/Berlin',
            use24hr: true, showSeconds: false, now: winter),
        '09:05',
      );
    });
  });

  group('differenceToLocal', () {
    test('is the zone offset minus the local offset', () {
      final local = summer.toLocal();
      expect(
        differenceToLocal('Asia/Tokyo', now: local),
        const Duration(hours: 9) - local.timeZoneOffset,
      );
      expect(
        differenceToLocal('Asia/Kolkata', now: local),
        const Duration(hours: 5, minutes: 30) - local.timeZoneOffset,
      );
    });
  });

  group('formatOffset', () {
    test('formats positive, negative and zero offsets', () {
      expect(formatOffset(const Duration(hours: 2)), '+02:00');
      expect(formatOffset(const Duration(hours: -5, minutes: -30)), '-05:30');
      expect(formatOffset(Duration.zero), '+00:00');
      expect(formatOffset(const Duration(hours: 13, minutes: 45)), '+13:45');
    });
  });

  group('listedUtcOffset', () {
    test('is the offset of 1 July, like the bundled cities list it', () {
      expect(listedUtcOffset('America/Vancouver', now: winter), '-07:00');
      expect(listedUtcOffset('Europe/Berlin', now: winter), '+02:00');
      expect(listedUtcOffset('Australia/Sydney', now: summer), '+10:00');
      expect(listedUtcOffset('Australia/Perth', now: summer), '+08:00');
      expect(listedUtcOffset('Asia/Kathmandu', now: summer), '+05:45');
      expect(listedUtcOffset('America/St_Johns', now: summer), '-02:30');
    });

    test('keeps western Canada on fixed offsets after July 2026', () {
      String offsetIn(String zone, DateTime utc) => formatOffset(
          tz.TZDateTime.from(utc, findLocation(zone)).timeZoneOffset);
      final december = DateTime.utc(2026, 12);

      expect(offsetIn('America/Vancouver', december), '-07:00');
      expect(offsetIn('America/Edmonton', december), '-06:00');
      expect(offsetIn('America/Winnipeg', december), '-05:00');
      expect(offsetIn('America/Inuvik', december), '-06:00');
      expect(offsetIn('America/Los_Angeles', december), '-08:00');
      expect(listedUtcOffset('America/Vancouver', now: december), '-07:00');
    });
  });

  group('formatUpdateTime', () {
    final now = DateTime(2026, 10, 3, 18, 0);

    test('shows only the time for today', () {
      expect(
        formatUpdateTime(DateTime(2026, 10, 3, 17, 5),
            use24hr: true, locale: 'en', now: now),
        '17:05',
      );
      expect(
        formatUpdateTime(DateTime(2026, 10, 3, 17, 5),
            use24hr: false, locale: 'en', now: now),
        '05:05 PM',
      );
    });

    test('adds the date for older updates', () {
      expect(
        formatUpdateTime(DateTime(2026, 10, 1, 9, 30),
            use24hr: true, locale: 'en', now: now),
        'Oct 1, 09:30',
      );
      expect(
        formatUpdateTime(DateTime(2026, 10, 1, 9, 30),
            use24hr: true, locale: 'de', now: now),
        '1. Okt., 09:30',
      );
    });
  });

  group('wallClockIn', () {
    test('returns the local wall-clock time of the zone', () {
      expect(wallClockIn('Asia/Tokyo', now: summer),
          DateTime.utc(2026, 7, 1, 21, 34, 56));
      expect(wallClockIn('America/New_York', now: winter),
          DateTime.utc(2026, 1, 15, 3, 5, 9));
    });
  });

  group('calendarDaysBetween', () {
    test('counts calendar days regardless of the time of day', () {
      expect(calendarDaysBetween(DateTime(2026, 10, 3, 23, 59),
          DateTime(2026, 10, 4, 0, 1)), 1);
      expect(calendarDaysBetween(DateTime(2026, 10, 3), DateTime(2026, 10, 3)),
          0);
      expect(calendarDaysBetween(DateTime(2026, 10, 3), DateTime(2026, 10, 5)),
          2);
    });

    test('is not affected by daylight saving changes of the device', () {
      // Local dates around the European spring and autumn changes.
      expect(calendarDaysBetween(DateTime(2026, 3, 28), DateTime(2026, 3, 29)),
          1);
      expect(calendarDaysBetween(DateTime(2026, 3, 29), DateTime(2026, 3, 30)),
          1);
      expect(
          calendarDaysBetween(DateTime(2026, 10, 24), DateTime(2026, 10, 25)),
          1);
    });
  });

  group('nextDifferenceChange', () {
    const minute = Duration(minutes: 1);
    final inBerlin = offsetsOf('Europe/Berlin');

    test('finds the weeks New York is only five hours behind Berlin', () {
      final spring = nextDifferenceChange('America/New_York',
          deviceOffset: inBerlin, now: DateTime.utc(2027, 3, 10, 12))!;
      expect(spring.difference, const Duration(hours: -5));
      expect(spring.at.difference(DateTime.utc(2027, 3, 14, 7)).abs(),
          lessThanOrEqualTo(minute),
          reason: 'when the clocks change in New York');

      final back = nextDifferenceChange('America/New_York',
          deviceOffset: inBerlin, now: DateTime.utc(2027, 3, 16, 12))!;
      expect(back.difference, const Duration(hours: -6));
      expect(back.at.difference(DateTime.utc(2027, 3, 28, 1)).abs(),
          lessThanOrEqualTo(minute),
          reason: 'when they change in Berlin');
    });

    test('finds a change of the clocks of the device alone', () {
      final next = nextDifferenceChange('Asia/Tokyo',
          deviceOffset: inBerlin, now: DateTime.utc(2026, 10, 23, 12))!;

      expect(next.difference, const Duration(hours: 8));
      expect(next.at.difference(DateTime.utc(2026, 10, 25, 1)).abs(),
          lessThanOrEqualTo(minute));
    });

    test('says the same all day long', () {
      // Palestine changes its clocks 26 hours before Europe, Lord Howe by
      // half an hour, half an hour before Sydney.
      for (final (zone, device, from) in [
        ('Asia/Hebron', 'Europe/Berlin', DateTime.utc(2027, 10, 26)),
        ('Australia/Lord_Howe', 'Australia/Sydney', DateTime.utc(2026, 3, 28)),
      ]) {
        final found = {
          for (var hour = 0; hour < 48; hour++)
            nextDifferenceChange(zone,
                    deviceOffset: offsetsOf(device),
                    now: from.add(Duration(hours: hour)))
                ?.difference,
        };
        expect(found, hasLength(1), reason: '$zone $found');
      }
    });

    test('is null while both change at once or neither does', () {
      for (final (zone, now) in [
        ('Europe/Athens', DateTime.utc(2027, 3, 20)),
        ('Europe/London', DateTime.utc(2026, 10, 20)),
        ('Europe/Berlin', DateTime.utc(2026, 10, 20)),
        ('Asia/Tokyo', DateTime.utc(2026, 10, 1)),
        ('Asia/Tokyo', DateTime.utc(2026, 12, 24)),
      ]) {
        expect(nextDifferenceChange(zone, deviceOffset: inBerlin, now: now),
            isNull,
            reason: '$zone $now');
      }
    });

    test('ignores the hour between two zones changing one after the other',
        () {
      // New York changes at 07:00 UTC, Chicago at 08:00.
      for (var hours = 0; hours < 15 * 24; hours++) {
        final now = DateTime.utc(2027, 3, 1).add(Duration(hours: hours));
        if (now == DateTime.utc(2027, 3, 14, 7)) continue;
        expect(
            nextDifferenceChange('America/New_York',
                deviceOffset: offsetsOf('America/Chicago'), now: now),
            isNull,
            reason: '$now');
      }
    });
  });

  group('nextOffsetChange', () {
    test('finds the end of daylight saving time in Berlin', () {
      final next = nextOffsetChange('Europe/Berlin',
          now: DateTime.utc(2026, 10, 16, 12));

      expect(next?.at, DateTime.utc(2026, 10, 25, 1));
      expect(next?.change, const Duration(hours: -1));
    });

    test('finds the start of daylight saving time in New York', () {
      final next = nextOffsetChange('America/New_York',
          now: DateTime.utc(2026, 3, 1));

      expect(next?.at, DateTime.utc(2026, 3, 8, 7));
      expect(next?.change, const Duration(hours: 1));
    });

    test('ignores changes beyond the window', () {
      final now = DateTime.utc(2026, 10, 1);

      expect(nextOffsetChange('Europe/Berlin', now: now), isNull);
      expect(
          nextOffsetChange('Europe/Berlin',
              now: now, within: const Duration(days: 30)),
          isNotNull);
    });

    test('returns null for zones without daylight saving time', () {
      expect(nextOffsetChange('Asia/Tokyo', now: DateTime.utc(2026, 10, 16)),
          isNull);
    });

    // British Columbia (tzdata 2026b), Alberta (2026c), the Northwest
    // Territories (2026d) and Manitoba (2026e) stay on their summer offsets
    // instead of falling back on 2026-11-01.
    test('announces no fall back in western Canada after July 2026', () {
      for (final zone in [
        'America/Vancouver',
        'America/Edmonton',
        'America/Winnipeg',
        'America/Inuvik',
      ]) {
        expect(nextOffsetChange(zone, now: DateTime.utc(2026, 10, 18)),
            isNull,
            reason: zone);
        expect(
            nextOffsetChange(zone,
                now: DateTime.utc(2026, 7, 2),
                within: const Duration(days: 365)),
            isNull,
            reason: zone);
      }
    });
  });

  group('isoWeekNumber', () {
    test('handles regular dates and Jan 1 / Dec 31 ISO edge cases', () {
      expect(isoWeekNumber(DateTime.utc(2026, 1, 1)), 1);
      expect(isoWeekNumber(DateTime.utc(2023, 1, 1)), 52);
      expect(isoWeekNumber(DateTime.utc(2020, 12, 31)), 53);
      expect(isoWeekNumber(DateTime.utc(2021, 1, 1)), 53);
      expect(isoWeekNumber(DateTime.utc(2021, 1, 4)), 1);
      expect(isoWeekNumber(DateTime.utc(2026, 12, 14)), 51);
    });
  });

  group('dayOfYear', () {
    test('counts 1-based days in normal and leap years', () {
      expect(dayOfYear(DateTime.utc(2026, 1, 1)), 1);
      expect(dayOfYear(DateTime.utc(2026, 3, 1)), 60);
      expect(dayOfYear(DateTime.utc(2026, 12, 31)), 365);
      expect(dayOfYear(DateTime.utc(2024, 3, 1)), 61);
      expect(dayOfYear(DateTime.utc(2024, 12, 31)), 366);
    });
  });

  group('liveUtcOffset', () {
    test('formats live UTC offset including DST and half-hour zones', () {
      expect(liveUtcOffset('Europe/Berlin', now: winter), 'UTC+01:00');
      expect(liveUtcOffset('Europe/Berlin', now: summer), 'UTC+02:00');
      expect(liveUtcOffset('America/New_York', now: winter), 'UTC-05:00');
      expect(liveUtcOffset('Asia/Kolkata', now: winter), 'UTC+05:30');
      expect(liveUtcOffset('Europe/London', now: winter), 'UTC+00:00');
    });
  });

  group('formatCoordinates', () {
    test('formats N/S and E/W with two decimal places', () {
      expect(formatCoordinates(52.52, 13.406), '52.52° N, 13.41° E');
      expect(formatCoordinates(-33.8688, 151.2093), '33.87° S, 151.21° E');
      expect(formatCoordinates(40.7128, -74.006), '40.71° N, 74.01° W');
      expect(formatCoordinates(-34.6037, -58.3816), '34.60° S, 58.38° W');
      expect(formatCoordinates(0, 0), '0.00° N, 0.00° E');
      expect(formatCoordinates(-0.001, -0.004), '0.00° N, 0.00° E');
    });
  });
}
