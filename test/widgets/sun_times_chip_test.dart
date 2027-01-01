import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/widgets/sun_times_chip.dart';

import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  // 07:11 and 18:39 in Berlin.
  final sunrise = DateTime.utc(2026, 10, 3, 5, 10, 40);
  final sunset = DateTime.utc(2026, 10, 3, 16, 39, 20);

  Future<void> pumpChip(
    WidgetTester tester, {
    DateTime? sunrise,
    DateTime? sunset,
    bool isPolarDay = false,
  }) async =>
      pumpPage(
        tester,
        Center(
          child: SunTimesChip(
            times: (sunrise: sunrise, sunset: sunset, isPolarDay: isPolarDay),
            timeZone: 'Europe/Berlin',
          ),
        ),
        settings: await loadSettings(),
      );

  testWidgets('shows both times as one span', (tester) async {
    await pumpChip(tester, sunrise: sunrise, sunset: sunset);

    expect(find.text('07:11 – 18:39'), findsOneWidget);
    expect(find.byTooltip('Sunrise & sunset'), findsOneWidget);
  });

  testWidgets('follows the clock format', (tester) async {
    SharedPreferences.setMockInitialValues({'use24hr': false});
    await pumpChip(tester, sunrise: sunrise, sunset: sunset);

    expect(find.text('07:11 AM – 06:39 PM'), findsOneWidget);
  });

  testWidgets('says which time it is when the other is missing',
      (tester) async {
    await pumpChip(tester, sunrise: sunrise);
    expect(find.text('07:11'), findsOneWidget);
    expect(find.byTooltip('Sunrise'), findsOneWidget);
    expect(find.byIcon(Icons.wb_twilight_rounded), findsOneWidget);

    await pumpChip(tester, sunset: sunset);
    expect(find.text('18:39'), findsOneWidget);
    expect(find.byTooltip('Sunset'), findsOneWidget);
    expect(find.byIcon(Icons.wb_twilight_rounded), findsOneWidget);

    await pumpChip(tester, sunset: sunset, isPolarDay: true);
    expect(find.text('18:39'), findsOneWidget);
    expect(find.byTooltip('Sunset'), findsOneWidget);
    expect(find.byIcon(Icons.wb_twilight_rounded), findsOneWidget);
  });

  testWidgets('says that it is polar day or night', (tester) async {
    await pumpChip(tester, isPolarDay: true);
    expect(find.text('Polar day'), findsOneWidget);
    expect(find.byIcon(Icons.wb_sunny_rounded), findsOneWidget);

    await pumpChip(tester);
    expect(find.text('Polar night'), findsOneWidget);
    expect(find.byIcon(Icons.nights_stay_rounded), findsOneWidget);
  });
}
