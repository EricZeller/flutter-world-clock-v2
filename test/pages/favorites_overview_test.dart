import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';

import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

const _newYork = City(
  name: 'New York',
  country: 'United States',
  timeZone: 'America/New_York',
  flag: 'us.webp',
  utc: '-04:00',
  weatherZone: 'New York',
);

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  // The clock is in UTC, so the device of these tests is on UTC.
  Future<void> pumpOverview(
    WidgetTester tester,
    DateTime now, {
    List<City> cities = const [City.berlin, tokyo, _newYork],
    ValueChanged<int>? onSelected,
    Locale locale = const Locale('en'),
  }) async {
    await pumpPage(
      tester,
      Scaffold(
        body: FavoritesOverview(
          cities: cities,
          onSelected: onSelected ?? (_) {},
          clock: () => now,
        ),
      ),
      settings: await loadSettings(),
      locale: locale,
    );
  }

  Finder row(String city) =>
      find.ancestor(of: find.text(city), matching: find.byType(InkWell));

  testWidgets('lists the cities with time and difference to local time',
      (tester) async {
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 12));

    expect(
      find.descendant(of: row('Berlin'), matching: find.text('14:00:00')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: row('Berlin'), matching: find.text('Today · +02:00')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: row('Tokyo'), matching: find.text('21:00:00')),
      findsOneWidget,
    );
    expect(
      find.descendant(
          of: row('New York'), matching: find.text('Today · -04:00')),
      findsOneWidget,
    );
  });

  testWidgets('uses the clock format of the settings', (tester) async {
    SharedPreferences.setMockInitialValues(
        {'use24hr': false, 'showSeconds': false});
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 12));

    expect(find.text('02:00 PM'), findsOneWidget);
    expect(find.text('09:00 PM'), findsOneWidget);
  });

  testWidgets('says when it is another day in the city', (tester) async {
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 2));
    expect(
      find.descendant(
          of: row('New York'), matching: find.text('Yesterday · -04:00')),
      findsOneWidget,
      reason: '22:00 on the 2nd',
    );
    expect(find.text('Today · +09:00'), findsOneWidget);

    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 20));
    expect(
      find.descendant(
          of: row('Tokyo'), matching: find.text('Tomorrow · +09:00')),
      findsOneWidget,
      reason: '05:00 on the 4th',
    );
  });

  testWidgets('names the weekday of a city two days ahead', (tester) async {
    const kiritimati = City(
      name: 'Kiritimati',
      country: 'Kiribati',
      timeZone: 'Pacific/Kiritimati',
      flag: 'ki.webp',
      utc: '+14:00',
      weatherZone: 'Kiritimati',
    );
    // A device in Pago Pago, 25 hours behind: Monday 23:30 there.
    final pagoPago = tz.TZDateTime(
        tz.getLocation('Pacific/Pago_Pago'), 2026, 10, 5, 23, 30);
    await pumpOverview(tester, pagoPago, cities: [kiritimati]);

    expect(find.text('Wednesday · +25:00'), findsOneWidget);
    expect(find.text('00:30:00'), findsOneWidget);
  });

  testWidgets('shows day and night', (tester) async {
    // Midday in Europe, 21:00 in Tokyo, 08:00 in New York.
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 12));

    Finder icon(String city, IconData icon) =>
        find.descendant(of: row(city), matching: find.byIcon(icon));
    expect(icon('Berlin', Icons.light_mode_outlined), findsOneWidget);
    expect(icon('Tokyo', Icons.dark_mode_outlined), findsOneWidget);
    expect(icon('New York', Icons.light_mode_outlined), findsOneWidget);
  });

  testWidgets('shows no sun for a city of unknown position', (tester) async {
    const somewhere = City(
      name: 'Somewhere',
      country: '',
      timeZone: 'Antarctica/Troll',
      flag: '',
      utc: '+02:00',
      weatherZone: 'Somewhere',
      isCustom: true,
    );
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 12),
        cities: [somewhere]);

    expect(find.text('Somewhere'), findsOneWidget);
    expect(find.byIcon(Icons.light_mode_outlined), findsNothing);
    expect(find.byIcon(Icons.dark_mode_outlined), findsNothing);
    expect(find.byIcon(Icons.wb_twilight_outlined), findsNothing);
  });

  testWidgets('shows names and days in the app language', (tester) async {
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 2),
        locale: const Locale('de'));

    expect(find.text('Tokio'), findsOneWidget);
    expect(find.text('Gestern · -04:00'), findsOneWidget);
  });

  testWidgets('long names and long times fit on a small phone',
      (tester) async {
    SharedPreferences.setMockInitialValues({'use24hr': false});
    const acapulco = City(
      name: 'Acapulco de Juárez',
      country: 'Mexico',
      timeZone: 'America/Mexico_City',
      flag: 'mx.webp',
      utc: '-06:00',
      weatherZone: 'Acapulco',
    );
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 12),
        cities: [acapulco]);
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.text('06:00:00 AM'), findsOneWidget);
    expect(tester.getSize(find.text('Acapulco de Juárez')).width,
        greaterThan(60));
  });

  testWidgets('tapping a city selects it', (tester) async {
    final selected = <int>[];
    await pumpOverview(tester, DateTime.utc(2026, 10, 3, 12),
        onSelected: selected.add);

    await tester.tap(find.text('Tokyo'));

    expect(selected, [1]);
  });
}
