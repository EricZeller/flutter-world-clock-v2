import 'dart:async';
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
import 'package:world_clock_v2/utils/city_sun.dart';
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

    final rows = jsonDecode(widget.current['favorites'] as String) as List;
    expect([for (final row in rows) (row['name'], row['timeZone'])], [
      ('Mama', 'Asia/Tokyo'),
      ('Berlin', 'Europe/Berlin'),
      for (final zone in zones.take(3)) (zone, zone),
    ]);
    expect(rows.first['id'], tokyo.id);
    expect(rows.first['offsets']['changes'], [
      [0, 9 * 60]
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

    expect(widget.valuesOf('city_7').toSet(), {null});
    expect(widget.valuesOf('timeZone_7').toSet(), {null});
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
    final hours = [
      for (final part in parts)
        DateTime.fromMillisecondsSinceEpoch(part['from'], isUtc: true),
    ];
    // The forecast for 15:00 counts from 13:30 and so on, until that for
    // 21:00 the day after tomorrow. The sun adds some of its own.
    final afternoon = fetchedAt.add(const Duration(hours: 1, minutes: 30));
    expect(hours.first, fetchedAt);
    expect(hours, containsAllInOrder([
      for (var i = 0; i < 3 + 2 * 8; i++)
        afternoon.add(Duration(hours: 3 * i)),
    ]));
    expect(hours.last, afternoon.add(const Duration(hours: 3 * 18)));
  });

  testWidgets('the symbol in the forecast changes with the sun',
      (tester) async {
    SharedPreferences.setMockInitialValues({'useFahrenheit': true});
    final widget = HomeWidgetRecorder.install();
    final nairobi = City.fromJson({
      ...tokyo.toJson(),
      'name': 'Nairobi',
      'timeZone': 'Africa/Nairobi',
      'latitude': -1.28,
      'longitude': 36.82,
    });
    await CityRepository().saveFavorites([nairobi]);
    // The third day of the answer has a clear sky all night and morning.
    final json = jsonDecode(wttrBerlinFixture) as Map<String, dynamic>;
    json['weather'] = [json['weather'][2]];
    final today = wallClockIn('Europe/Berlin');
    final midnight =
        instantIn('Africa/Nairobi', DateTime.utc(today.year, today.month, today.day));
    await FakeWttr(body: jsonEncode(json), clock: () => midnight)
        .service
        .refresh(server: 'https://wttr.in', zone: 'Tokyo');

    await sync(tester, weather: FakeWttr(offline: true).service);

    final sun = citySunTimes(nairobi, now: midnight)!;
    for (final part in widget.weatherParts()) {
      final from = DateTime.fromMillisecondsSinceEpoch(part['from']);
      if (!'☀️🌙'.contains(part['icon'])) continue;
      final isDay = !from.isBefore(sun.sunrise!) && from.isBefore(sun.sunset!);
      expect(part['icon'], isDay ? '☀️' : '🌙', reason: '$from');
      expect(part['text'], startsWith(part['icon']));
    }
    expect(widget.weatherParts().map((part) => part['from']),
        contains(sun.sunrise!.millisecondsSinceEpoch));
    // 15 °C at midnight, 14 °C at three.
    expect(widget.weatherParts()[1]['temperature'], '57°');
  });

  testWidgets('an edited favorite does not wait for the server',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7];
    final repository = CityRepository();
    await repository.saveFavorites([City.berlin, tokyo]);
    await repository.saveWidgetCity(7, City.berlin);
    final wttr = FakeWttr()..hold = Completer();
    await sync(tester, weather: wttr.service);
    expect(widget.current['city'], 'Berlin');
    expect(widget.weather(), ('🛰️', '', 'Loading...'));

    await repository.saveFavorites([tokyo.withLabel('Mama')]);
    await repository.saveWidgetCity(7, tokyo.withLabel('Ex'));
    await tester.tap(find.text('sync'));
    await tester.pump(const Duration(seconds: 1));

    expect(widget.current['city'], 'Mama');
    expect(widget.current['city_7'], 'Mama',
        reason: 'the name of the favorite, not an older one');
    expect(widget.current['favorites'], contains('"name":"Mama"'));

    wttr.hold!.complete();
    await tester.pump(const Duration(seconds: 1));
    expect(widget.current['city'], 'Mama');
    expect(widget.weather(), ('☁️', '20°', '☁️ Cloudy +20°C'));
    expect(widget.weather(7), ('☁️', '20°', '☁️ Cloudy +20°C'));
    expect(widget.valuesOf('city'), isNot(containsAllInOrder(['Mama', 'Berlin'])),
        reason: 'the first sync does not bring back what it began with');
  });

  testWidgets('of many syncs only the last one is written', (tester) async {
    final widget = HomeWidgetRecorder.install();
    await sync(tester);
    final before = widget.updated.length;

    for (var i = 0; i < 10; i++) {
      await tester.tap(find.text('sync'));
    }
    await tester.pump(const Duration(seconds: 2));

    expect(widget.updated.length - before, lessThanOrEqualTo(4),
        reason: 'the one that was running and the last, for both kinds');
  });

  testWidgets('tells the widgets when the clocks of a city change',
      (tester) async {
    final widget = HomeWidgetRecorder.install();
    await sync(tester);

    final offsets = jsonDecode(widget.current['offsets'] as String) as Map;
    final now = DateTime.now();
    expect(offsets['until'], greaterThan(now.millisecondsSinceEpoch));
    final changes = offsets['changes'] as List;
    expect(changes.first,
        [0, utcOffsetOf('Europe/Berlin', now: now).inMinutes]);
    expect(changes.skip(1), hasLength(4));
    for (final [at as int, minutes as int] in changes.skip(1)) {
      final change = DateTime.fromMillisecondsSinceEpoch(at);
      expect(utcOffsetOf('Europe/Berlin', now: change).inMinutes, minutes);
      expect(
          utcOffsetOf('Europe/Berlin',
                  now: change.subtract(const Duration(minutes: 1)))
              .inMinutes,
          180 - minutes);
    }
  });

  testWidgets('removed widgets are forgotten', (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7];
    final repository = CityRepository();
    await repository.saveWidgetCity(7, tokyo);
    await repository.saveWidgetCity(9, City.berlin);

    await sync(tester);

    expect(await repository.loadWidgetCities(), {7: tokyo});
    expect(widget.valuesOf('city_9').toSet(), {null});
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

    expect(widget.weather(7), ('📡', '', 'Connection error'));
    expect(widget.weatherParts(7).single.containsKey('until'), isFalse);
  });

  testWidgets('loading status expires quickly so it cannot get stuck',
      (tester) async {
    final widget = HomeWidgetRecorder.install();
    final wttr = FakeWttr()..hold = Completer();

    await sync(tester, weather: wttr.service);

    final part = widget.weatherParts().single;
    expect(widget.weather(), ('🛰️', '', 'Loading...'));
    expect(
      part['until'],
      (part['from'] as int) + HomeWidgetSync.loadingDuration.inMilliseconds,
    );

    wttr.hold!.complete();
    await tester.pump(const Duration(seconds: 1));
    expect(widget.weatherParts().first.containsKey('until'), isFalse);
  });

  testWidgets('drops a stale own-name when a widget city is no longer a favorite',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [7];
    final repository = CityRepository();
    await repository.saveFavorites([City.berlin]);
    await repository.saveWidgetCity(7, tokyo.withLabel('Mama'));

    await sync(tester);

    expect(widget.current['city_7'], 'Tokyo');
  });

  testWidgets('a non-downloading sync does not discard an in-flight download',
      (tester) async {
    final widget = HomeWidgetRecorder.install();
    final wttr = FakeWttr()..hold = Completer();
    final settings = await loadSettings();

    await pumpPage(
      tester,
      Builder(
        builder: (context) => Row(
          children: [
            TextButton(
              onPressed: () => HomeWidgetSync(
                cities: context.read<CityRepository>(),
                weather: context.read<WeatherService>(),
              ).sync(context, context.read<SettingsProvider>()),
              child: const Text('sync'),
            ),
            TextButton(
              onPressed: () => HomeWidgetSync(
                cities: context.read<CityRepository>(),
                weather: context.read<WeatherService>(),
              ).sync(
                context,
                context.read<SettingsProvider>(),
                download: false,
                isLoading: false,
              ),
              child: const Text('appearance'),
            ),
          ],
        ),
      ),
      settings: settings,
      weather: wttr.service,
    );

    await tester.tap(find.text('sync'));
    await tester.pump(const Duration(seconds: 1));
    expect(widget.weather(), ('🛰️', '', 'Loading...'));

    await settings.setWidgetOpacity(0.5);
    await tester.tap(find.text('appearance'));
    await tester.pump(const Duration(seconds: 1));
    expect(widget.current['widgetOpacity'], '0.5');

    wttr.hold!.complete();
    await tester.pump(const Duration(seconds: 1));
    expect(widget.current['widgetOpacity'], '0.5');
    expect(widget.weather(), ('☁️', '20°', '☁️ Cloudy +20°C'));
  });
}
