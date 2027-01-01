import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/local_time_section.dart';
import 'package:world_clock_v2/utils/device_city.dart';
import 'package:world_clock_v2/widgets/fact_list.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';

import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  /// The section on a device in Berlin or [deviceZone].
  Future<void> pumpSection(
    WidgetTester tester,
    City city,
    DateTime now, {
    String deviceZone = 'Europe/Berlin',
    Locale locale = const Locale('en'),
  }) async {
    await pumpPage(
      tester,
      Scaffold(
        body: LocalTimeSection(
          city: city,
          clock: () => now,
          deviceOffset: offsetsOf(deviceZone),
        ),
      ),
      settings: await loadSettings(),
      locale: locale,
    );
  }

  test('compares with the time zone of the device', () {
    expect(const LocalTimeSection(city: tokyo).deviceOffset,
        deviceTimeZoneOffset);
  });

  testWidgets('announces a daylight saving time change', (tester) async {
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 10, 23, 12));

    expect(find.text('Clocks go back 1 h in 2 days'), findsOneWidget);
  });

  testWidgets('says tomorrow and today', (tester) async {
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 10, 24, 12));
    expect(find.text('Clocks go back 1 h tomorrow'), findsOneWidget);

    await pumpSection(tester, City.berlin, DateTime.utc(2026, 10, 24, 23));
    expect(find.text('Clocks go back 1 h today'), findsOneWidget,
        reason: 'already the 25th in Berlin');
  });

  testWidgets('announces that the difference to the device changes',
      (tester) async {
    await pumpSection(tester, tokyo, DateTime.utc(2026, 10, 23, 12));
    expect(find.text('Time difference in 2 days: +08:00'),
        findsOneWidget,
        reason: 'the clocks change in Berlin only');
    expect(find.byTooltip('The clocks change in only one of the two places'),
        findsOneWidget);

    await pumpSection(tester, tokyo, DateTime.utc(2026, 10, 24, 12),
        locale: const Locale('de'));
    expect(find.text('Zeitunterschied ab morgen: +08:00'),
        findsOneWidget);

    // Already the 25th in Berlin.
    await pumpSection(tester, tokyo, DateTime.utc(2026, 10, 24, 23));
    expect(find.text('Time difference from today: +08:00'),
        findsOneWidget);
  });

  testWidgets('counts the days until the clocks change by the date here',
      (tester) async {
    // Friday evening in London, Saturday in Athens; the clocks change on
    // Sunday in both.
    const athens = City(
      name: 'Athens',
      country: 'Greece',
      timeZone: 'Europe/Athens',
      flag: 'gr.webp',
      utc: '+03:00',
      weatherZone: 'Athens',
    );
    await pumpSection(tester, athens, DateTime.utc(2026, 10, 23, 22),
        deviceZone: 'Europe/London');

    expect(find.text('Clocks go back 1 h in 2 days'), findsOneWidget);
  });

  testWidgets('without the time difference only the clocks there count',
      (tester) async {
    SharedPreferences.setMockInitialValues({'showTimeDiff': false});
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 10, 23, 12),
        deviceZone: 'Asia/Tokyo');
    expect(find.text('Clocks go back 1 h in 2 days'), findsOneWidget);

    await pumpSection(tester, tokyo, DateTime.utc(2026, 10, 23, 12));
    expect(find.byIcon(Icons.more_time_rounded), findsNothing);
  });

  testWidgets('announces only one of both changes', (tester) async {
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 10, 23, 12),
        deviceZone: 'Asia/Tokyo');

    expect(find.byIcon(Icons.more_time_rounded), findsOneWidget);
    expect(find.text('Time difference in 2 days: -08:00'),
        findsOneWidget);
  });

  testWidgets('shows nothing without a change', (tester) async {
    await pumpSection(tester, tokyo, DateTime.utc(2026, 10, 23, 12),
        deviceZone: 'Asia/Seoul');
    expect(find.byIcon(Icons.more_time_rounded), findsNothing);

    await pumpSection(tester, City.berlin, DateTime.utc(2026, 10, 1));
    expect(find.byIcon(Icons.more_time_rounded), findsNothing);
  });

  testWidgets('is hidden without the extra info', (tester) async {
    SharedPreferences.setMockInitialValues({'spMoreInfo': false});
    for (final city in [City.berlin, tokyo]) {
      await pumpSection(tester, city, DateTime.utc(2026, 10, 23, 12));

      expect(find.byIcon(Icons.more_time_rounded), findsNothing);
      expect(find.byType(FactList), findsNothing);
    }
  });

  testWidgets('lists the info chosen in the settings in a fixed order',
      (tester) async {
    SharedPreferences.setMockInitialValues({
      'showTimeDiff': false,
      'showCalendarWeek': true,
      'showDayOfYear': true,
      'showUtcOffset': true,
      'showIanaZone': true,
      'showCoordinates': true,
    });
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 12, 14, 12));

    expect(find.byType(InfoChip), findsNothing);
    expect(tester.widget<FactList>(find.byType(FactList)).facts, [
      ('Calendar week', '51'),
      ('Day of year', '348'),
      ('UTC offset', 'UTC+01:00'),
      ('IANA time zone', 'Europe/Berlin'),
      ('Coordinates', '52.52° N, 13.40° E'),
    ]);
  });

  testWidgets('shows the time difference and the week by default',
      (tester) async {
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 12, 14, 12));

    expect(find.text('Time difference'), findsOneWidget);
    expect(find.text('Calendar week'), findsOneWidget);
    expect(find.text('51'), findsOneWidget);
    expect(find.text('Day of year'), findsNothing);
  });

  testWidgets('leaves out the list when nothing is chosen for it',
      (tester) async {
    SharedPreferences.setMockInitialValues(
        {'showTimeDiff': false, 'showCalendarWeek': false});
    await pumpSection(tester, City.berlin, DateTime.utc(2026, 12, 14, 12));

    expect(find.byType(FactList), findsNothing);
    expect(find.byType(Divider), findsNothing);
  });

  testWidgets('shows no coordinates for a custom city', (tester) async {
    SharedPreferences.setMockInitialValues({'showCoordinates': true});
    const gauting = City(
      name: 'Gauting',
      country: 'Germany',
      timeZone: 'Europe/Berlin',
      flag: 'de.webp',
      utc: '+02:00',
      weatherZone: 'Gauting, Germany',
      latitude: 52.5,
      longitude: 13.37,
      isCustom: true,
    );
    await pumpSection(tester, gauting, DateTime.utc(2026, 12, 14, 12));

    expect(find.text('Calendar week'), findsOneWidget);
    expect(find.text('Coordinates'), findsNothing);
  });

  testWidgets('shows today instead of -1 days during post-midnight fall-back',
      (tester) async {
    // Device falls back at 01:00 UTC from +00:00 to -01:00, so at 00:30 UTC
    // the device date is Oct 25 while the instant of the change maps to
    // Oct 24 23:00 (-1 calendar days).
    final transition = DateTime.utc(2026, 10, 25, 1);
    Duration fallingBackOffset(DateTime instant) =>
        instant.isBefore(transition) ? Duration.zero : const Duration(hours: -1);

    await pumpPage(
      tester,
      Scaffold(
        body: LocalTimeSection(
          city: tokyo,
          clock: () => DateTime.utc(2026, 10, 25, 0, 30),
          deviceOffset: fallingBackOffset,
        ),
      ),
      settings: await loadSettings(),
    );
    expect(find.text('Time difference from today: +10:00'), findsOneWidget);

    SharedPreferences.setMockInitialValues({'showTimeDiff': false});
    await pumpPage(
      tester,
      Scaffold(
        body: LocalTimeSection(
          city: City.berlin,
          clock: () => DateTime.utc(2026, 10, 25, 0, 30),
          deviceOffset: fallingBackOffset,
        ),
      ),
      settings: await loadSettings(),
    );
    expect(find.text('Clocks go back 1 h today'), findsOneWidget);
  });
}
