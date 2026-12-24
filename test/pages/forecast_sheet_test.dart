import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/pages/home/forecast_sheet.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  /// A day of the forecast, counted from today in Berlin.
  Map<String, Object> day(int offset, {int rain = 0, int snow = 0}) {
    final date = wallClockIn('Europe/Berlin').add(Duration(days: offset));
    return {
      'date': date.toIso8601String().substring(0, 10),
      'mintempC': '${offset - 10}',
      'maxtempC': '${offset + 10}',
      'hourly': [
        {
          'time': '1200',
          'weatherCode': '326',
          'chanceofrain': '$rain',
          'chanceofsnow': '$snow',
        },
      ],
    };
  }

  Future<void> pumpSheet(
          WidgetTester tester, List<Map<String, Object>> days) async =>
      pumpPage(
        tester,
        Scaffold(
          body: ForecastSheet(
            city: City.berlin,
            report: WeatherReport.fromWttr({
              'current_condition': [
                {'weatherCode': '326'}
              ],
              'weather': days,
            }, fetchedAt: DateTime.now()),
            isOffline: false,
          ),
        ),
        settings: await loadSettings(),
      );

  testWidgets('shows the chance of snow where it is higher than that of rain',
      (tester) async {
    final semantics = tester.ensureSemantics();
    await pumpSheet(tester, [day(1, rain: 12, snow: 58), day(2, rain: 34)]);

    final tiles = find.byType(ListTile);
    expect(
        find.descendant(of: tiles.first, matching: find.text('58%')),
        findsOneWidget);
    expect(
        find.descendant(
            of: tiles.first, matching: find.byIcon(Icons.ac_unit_rounded)),
        findsOneWidget);
    expect(find.text('12%'), findsNothing);
    expect(
        find.descendant(
            of: tiles.last, matching: find.byIcon(Icons.umbrella_rounded)),
        findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('Chance of snow 58%')), findsWidgets);
    expect(find.bySemanticsLabel(RegExp('Chance of rain 34%')), findsWidgets);
    semantics.dispose();
  });
}
