import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_sync.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

import '../helpers/fake_wttr.dart';
import '../helpers/home_widget_recorder.dart';
import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  /// Runs one sync through a page so it has a real BuildContext.
  Future<void> sync(WidgetTester tester, {WeatherService? weather}) async {
    await pumpPage(
      tester,
      Builder(
        builder: (context) => TextButton(
          onPressed: () => HomeWidgetSync(
            cities: context.read<CityRepository>(),
            weather: context.read<WeatherService>(),
          ).sync(context, context.read<SettingsProvider>()),
          child: const Text('sync'),
        ),
      ),
      settings: await loadSettings(),
      weather: weather,
    );
    await tester.tap(find.text('sync'));
    await tester.pump(const Duration(seconds: 2));
  }

  testWidgets('widgets without their own city show the first favorite',
      (tester) async {
    final widget = HomeWidgetRecorder.install();
    await CityRepository().saveFavorites([tokyo, City.berlin]);

    await sync(tester);

    expect(widget.current['city'], 'Tokyo');
    expect(widget.current['timeZone'], 'Asia/Tokyo');
    expect(widget.weather(), ('☁️', '20°', '☁️ Cloudy +20°C'));
    expect(widget.methods.last, 'updateWidget');
  });

  testWidgets('the list shows the first five favorites', (tester) async {
    final widget = HomeWidgetRecorder.install();
    const zones = ['Asia/Seoul', 'Asia/Dubai', 'Africa/Cairo', 'Asia/Kabul'];
    await CityRepository().saveFavorites([
      tokyo.withLabel('Mama'),
      City.berlin,
      for (final zone in zones)
        City.fromJson(
            {...tokyo.toJson(), 'name': zone, 'timeZone': zone, 'isCustom': true}),
    ]);

    await sync(tester);

    expect(jsonDecode(widget.current['favorites'] as String), [
      {'name': 'Mama', 'timeZone': 'Asia/Tokyo'},
      {'name': 'Berlin', 'timeZone': 'Europe/Berlin'},
      for (final zone in zones.take(3)) {'name': zone, 'timeZone': zone},
    ]);
    expect(widget.updated.toSet(),
        {'WorldClockWidgetProvider', 'WorldClockListWidgetProvider'});
  });

  testWidgets('a widget with its own city gets suffixed keys',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7, 8];
    await CityRepository().saveWidgetCity(7, tokyo);

    await sync(tester);

    expect(widget.current['city'], 'Berlin');
    expect(widget.current['city_7'], 'Tokyo');
    expect(widget.current['timeZone_7'], 'Asia/Tokyo');
    expect(widget.weather(7), ('☁️', '20°', '☁️ Cloudy +20°C'));
    expect(widget.current['city_8'], isNull,
        reason: 'widget 8 follows the first favorite');
  });

  testWidgets('a widget that lost its own city shows the first favorite',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7];

    await sync(tester);

    expect(widget.valuesOf('city_7'), [null]);
    expect(widget.valuesOf('timeZone_7'), [null]);
    expect(widget.current['city'], 'Berlin');
  });

  testWidgets('gets the forecast for while the app is closed', (tester) async {
    final widget = HomeWidgetRecorder.install();
    await CityRepository().saveFavorites([tokyo]);
    // Noon in Tokyo.
    final today = wallClockIn('Europe/Berlin');
    final fetchedAt = DateTime.utc(today.year, today.month, today.day, 3);
    await FakeWttr(clock: () => fetchedAt)
        .service
        .refresh(server: 'https://wttr.in', zone: 'Tokyo');

    await sync(tester, weather: FakeWttr(offline: true).service);

    final parts = widget.weatherParts();
    DateTime from(int index) =>
        DateTime.fromMillisecondsSinceEpoch(parts[index]['from'], isUtc: true);
    expect(from(0), fetchedAt);
    expect(from(1), fetchedAt.add(const Duration(hours: 1, minutes: 30)),
        reason: 'the forecast for 15:00 counts from 13:30');
    for (var i = 2; i < parts.length; i++) {
      expect(from(i).difference(from(i - 1)), const Duration(hours: 3));
    }
    expect(parts, hasLength(1 + 3 + 2 * 8),
        reason: 'now, 15, 18 and 21 o\'clock, and the next two days');
    expect(parts[12]['icon'], '🌙', reason: 'clear at midnight');
    expect(parts[12]['text'], '🌙 Clear +15°C');
  });

  testWidgets('removed widgets are forgotten', (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7];
    final repository = CityRepository();
    await repository.saveWidgetCity(7, tokyo);
    await repository.saveWidgetCity(9, City.berlin);

    await sync(tester);

    expect(await repository.loadWidgetCities(), {7: tokyo});
    expect(widget.valuesOf('city_9'), [null]);
  });

  testWidgets('keeps all widget cities when the installed widgets are unknown',
      (tester) async {
    HomeWidgetRecorder.install().installedWidgetIds = null;
    final repository = CityRepository();
    await repository.saveWidgetCity(9, City.berlin);

    await sync(tester);

    expect(await repository.loadWidgetCities(), {9: City.berlin});
  });

  testWidgets('shows the status when a widget city has no weather',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7];
    await CityRepository().saveWidgetCity(7, tokyo);

    await sync(tester, weather: FakeWttr(offline: true).service);

    expect(widget.weather(7), ('🛜', '', '🛜 Connection error'));
  });
}
