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
                {'weatherCode': '326', 'temp_C': '-3', 'temp_F': '27'}
              ],
              'weather': days,
            }, fetchedAt: DateTime.now()),
            isOffline: false,
          ),
        ),
        settings: await loadSettings(),
      );

  testWidgets('says for a custom city where its weather is from',
      (tester) async {
    final report = WeatherReport.fromWttr({
      'current_condition': [
        {'weatherCode': '113', 'temp_C': '7', 'temp_F': '45'}
      ],
      'nearest_area': [
        {
          'latitude': '51.5',
          'longitude': '10.5',
          'areaName': [
            {'value': 'Steinrode'}
          ],
        }
      ],
    }, fetchedAt: DateTime.now());
    for (final isCustom in [true, false]) {
      final city = City.fromJson(
          {...City.berlin.toJson(), 'name': 'Hamburgg', 'isCustom': isCustom});
      await pumpPage(
        tester,
        Scaffold(
            body:
                ForecastSheet(city: city, report: report, isOffline: false)),
        settings: await loadSettings(),
      );

      expect(find.text('Weather for Steinrode'),
          isCustom ? findsOneWidget : findsNothing);
      expect(find.text('Sunrise & sunset'), findsOneWidget,
          reason: 'of the place that was found');
    }
  });

  testWidgets('leaves out the days that are over in the city', (tester) async {
    await pumpSheet(tester, [day(-1), day(0), day(1)]);

    expect(find.text('2-day forecast'), findsOneWidget);
    expect(find.text('Today'), findsOneWidget);
    expect(find.text('Tomorrow'), findsOneWidget);
    expect(find.text('-10° / 10°'), findsOneWidget);
    expect(find.text('-11° / 9°'), findsNothing);
  });

  testWidgets('says from a UV index of 3 on that protection is needed',
      (tester) async {
    await pumpSheet(tester, [
      {...day(0), 'uvIndex': '2'},
      {...day(1), 'uvIndex': '3'},
    ]);

    expect(find.text('UV 2'), findsNothing);
    expect(find.text('UV 3'), findsOneWidget);
  });

  testWidgets('nothing runs over with a large font', (tester) async {
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await pumpSheet(tester, [day(0, snow: 100), day(1, rain: 100)]);

    expect(tester.takeException(), isNull);
  });

  testWidgets('shows no days of a forecast that is used up', (tester) async {
    await pumpSheet(tester, [day(-3), day(-2), day(-1)]);

    expect(find.byType(Card), findsNothing);
    expect(find.textContaining('forecast'), findsNothing);
  });

  testWidgets('shows the chance of snow where it is higher than that of rain',
      (tester) async {
    final semantics = tester.ensureSemantics();
    await pumpSheet(tester, [day(1, rain: 12, snow: 58), day(2, rain: 34)]);

    expect(find.byIcon(Icons.ac_unit_rounded), findsNWidgets(2),
        reason: 'for the hour and the day');
    expect(find.text('58%'), findsNWidgets(2));
    expect(find.text('12%'), findsNothing);
    expect(find.byIcon(Icons.umbrella_rounded), findsNWidgets(2));
    expect(find.text('34%'), findsNWidgets(2));
    expect(find.bySemanticsLabel(RegExp('Chance of snow 58%')), findsWidgets);
    expect(find.bySemanticsLabel(RegExp('Chance of rain 34%')), findsWidgets);
    semantics.dispose();
  });

  testWidgets(
      'narrow screen with large font, offline status and surface text color',
      (tester) async {
    tester.view.physicalSize = const Size(320, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    tester.platformDispatcher.textScaleFactorTestValue = 2;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);

    final semantics = tester.ensureSemantics();
    await pumpPage(
      tester,
      Scaffold(
        body: ForecastSheet(
          city: City.berlin,
          report: WeatherReport.fromWttr({
            'current_condition': [
              {
                'weatherCode': '326',
                'temp_C': '-3',
                'temp_F': '27',
                'weatherDesc': [
                  {'value': 'Light snow'}
                ],
              }
            ],
            'weather': [day(0, snow: 50), day(1, rain: 40)],
          }, fetchedAt: DateTime.now()),
          isOffline: true,
        ),
      ),
      settings: await loadSettings(),
    );

    expect(tester.takeException(), isNull);
    final context = tester.element(find.byType(ForecastSheet));
    final feelsLike = tester.widget<Text>(find.text('Feels like'));
    expect(feelsLike.style?.color, Theme.of(context).colorScheme.onSurface);
    expect(find.bySemanticsLabel('Connection error'), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('❄️')), findsNothing,
        reason: 'decorative weather emojis are excluded from semantics');
    semantics.dispose();
  });
}
