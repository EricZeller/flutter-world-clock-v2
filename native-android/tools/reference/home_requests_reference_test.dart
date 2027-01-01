// Reference values of the Flutter app for the whole home screen: random
// sequences of what the user, the server and the time do, played with the real
// lib/pages/home/home_page.dart and the sync of the home screen widgets.
// Written to app/src/test/resources/reference/home_requests.json.
//
//   flutter test native-android/tools/reference/home_requests_reference_test.dart
//
// It runs as a copy with a clock of its own, see with_clock.dart.
import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_sync.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';

import '../../../test/helpers/fake_wttr.dart';
import '../../../test/helpers/home_widget_recorder.dart';
import '../../../test/helpers/test_app.dart';
import '../../../test/helpers/time_zones.dart';
import 'with_clock.dart';

const _isCopy = false;
const _result = 'native-android/app/src/test/resources/reference/home_requests.json';
const _servers = ['https://wttr.in', 'https://example.org'];
const _newYork = City(
  name: 'New York',
  country: 'United States',
  timeZone: 'America/New_York',
  flag: 'us.webp',
  utc: '-04:00',
  weatherZone: 'New York',
);
const _cities = {'Berlin': City.berlin, 'Tokyo': tokyo, 'New York': _newYork};

/// What the favorites are at first and when they are edited.
const _lists = ['Berlin', 'Berlin,Tokyo', 'Tokyo,New York,Berlin', 'New York,Tokyo'];

/// How long a step takes, so both apps are at the same time after it and no
/// animation is left. With this length no step begins when a request of
/// another one runs into its timeout of 15 seconds or a page looks whether its
/// weather is due.
const _step = Duration(milliseconds: 2300);

/// A page looks once in this time whether its weather is due.
const _checkInterval = Duration(seconds: 15);

/// How long before the end of a step its result is noted.
const _margin = Duration(milliseconds: 300);

/// The Flutter app waits 100 ms after it has written the data of the widgets,
/// the native app does not. That is the only difference between them here: when
/// two requests run into their timeout within that time, the Flutter app sends
/// the second one again for the next update. So it does not wait here.
final _withoutWaiting = ZoneSpecification(
  createTimer: (self, parent, zone, duration, callback) => parent.createTimer(
      zone, duration == const Duration(milliseconds: 100) ? Duration.zero : duration, callback),
);

void main() {
  if (_isCopy) return _playAll();
  test('plays with a clock of its own', () => runWithClock('home_requests_reference_test.dart'),
      timeout: const Timeout(Duration(minutes: 10)));
}

void _playAll() {
  final sequences = <List<String>>[];
  setUpAll(initializeAppTimeZones);
  for (var seed = 0; seed < 50; seed++) {
    testWidgets('sequence $seed', (tester) async {
      await runZoned(
        () async => sequences.add(await _Sequence(tester, Random(seed)).play()),
        zoneSpecification: _withoutWaiting,
      );
    });
  }
  tearDownAll(() {
    final lines = [for (final sequence in sequences) ' ${jsonEncode(sequence)}'];
    File(_result).writeAsStringSync('[\n${lines.join(',\n')}\n]\n');
  });
}

List<City> _citiesOf(String names) => [for (final name in names.split(',')) _cities[name]!];

class _Sequence {
  _Sequence(this.tester, this.random);

  final WidgetTester tester;
  final Random random;
  final cities = FakeCityRepository(_cities.values.toList());
  final favoritesEdited = ValueNotifier(0);
  final tappedCity = ValueNotifier<City?>(null);

  /// The server answers only when a step says so.
  late final wttr = FakeWttr(clock: () => now())..hold = Completer();
  late final SettingsProvider settings;
  late final HomeWidgetRecorder widgets;
  late final DateTime started;
  int settingsRevision = 0;
  bool isShown = true;
  bool isEdited = false;
  bool isServerChanged = false;
  int requests = 0;
  int updates = 0;

  Duration get elapsed => tester.binding.clock.now().difference(started);

  /// Time during which nothing happened, as on a device that sleeps.
  Duration skipped = Duration.zero;

  /// The favorite that is shown and the list, as they are stored.
  late List<City> favorites;
  int index = 0;

  Future<List<String>> play() async {
    // ignore: invalid_use_of_visible_for_testing_member
    SharedPreferences.setMockInitialValues({});
    started = tester.binding.clock.now();
    final start = DateTime(2026, 10, 3, 12);
    now = () => start.add(elapsed + skipped);
    settings = await loadSettings();
    widgets = HomeWidgetRecorder.install()..installedWidgetIds = [5];
    // That of the copy, which the recorder does not know.
    // ignore: invalid_use_of_visible_for_testing_member
    HomeWidgetSync.resetQueue();
    tester.view
      ..physicalSize = const Size(1080, 2400)
      ..devicePixelRatio = 2;
    addTearDown(tester.view.reset);

    final list = _lists[random.nextInt(_lists.length)];
    favorites = _citiesOf(list);
    index = random.nextInt(favorites.length);
    await cities.saveFavorites(favorites);
    await cities.saveCurrentIndex(index);
    final steps = <String>[];
    Future<void> step(String name, Future<void> Function() action) async {
      var end = elapsed + _step;
      if (name.startsWith('pass ')) {
        skipped += Duration(seconds: int.parse(name.substring(5))) - _checkInterval;
        end = elapsed + _checkInterval;
      }
      await action();
      Future<void> pumpUntil(Duration time) async {
        while (elapsed < time) {
          final rest = time - elapsed;
          await tester.pump(rest < const Duration(milliseconds: 40) ? rest : const Duration(milliseconds: 40));
        }
      }

      await pumpUntil(end - _margin);
      steps
        ..add(name)
        ..add(await _state());
      await pumpUntil(end);
    }

    await step('open $index $list', _build);
    for (var i = 0; i < 20; i++) {
      final next = _next();
      if (next != null) await step(next.$1, next.$2);
    }
    wttr.hold!.complete();
    wttr.hold = null;
    await tester.pumpWidget(const SizedBox());
    await tester.pump(const Duration(seconds: 40));
    return steps;
  }

  (String, Future<void> Function())? _next() {
    switch (random.nextInt(20)) {
      case < 5:
        return ('answer', () async {
          final hold = wttr.hold!;
          wttr.hold = Completer();
          hold.complete();
        });
      case 5:
        wttr.offline = !wttr.offline;
        return (wttr.offline ? 'offline' : 'online', () async {});
      case 6:
        wttr.statusCode = wttr.statusCode == 200 ? 503 : 200;
        return (wttr.statusCode == 200 ? 'repaired' : 'broken', () async {});
      case 7 || 8 || 9:
        const times = [30, 135, 1005];
        return ('pass ${times[random.nextInt(times.length)]}', () async {});
      case 10 || 11:
        isShown = !isShown;
        if (!isShown) return ('hide', _build);
        // From the settings, or from the list of cities.
        final isSettingsLeft = isServerChanged || random.nextBool();
        final wasEdited = isEdited;
        isServerChanged = isEdited = false;
        return (isSettingsLeft ? 'leave settings' : 'show', () async {
          if (isSettingsLeft) settingsRevision++;
          await _build();
          if (!wasEdited) return;
          // Whether the widgets are updated twice if both come at once is a
          // matter of milliseconds.
          await tester.pump(const Duration(milliseconds: 500));
          favoritesEdited.value++;
        });
      case 12:
        if (isShown) return null;
        isEdited = true;
        final list = _lists[random.nextInt(_lists.length)];
        return ('edit $list', () => cities.saveFavorites(_citiesOf(list)));
      case 13:
        if (isShown) return null;
        isServerChanged = true;
        final server = settings.wttrServer == _servers.first ? 1 : 0;
        return ('server $server', () => settings.setWttrServer(_servers[server]));
      case 14 || 15:
        if (!isShown || settings.homeOverview) return null;
        final isForward = random.nextBool();
        if (isForward ? index == favorites.length - 1 : index == 0) return null;
        return (isForward ? 'swipe on' : 'swipe back', () => tester.fling(
              find.byType(PageView), Offset(isForward ? -300 : 300, 0), 1000));
      case 16:
        if (!isShown) return null;
        if (!settings.homeOverview) return ('overview', () => settings.setHomeOverview(true));
        final city = favorites[random.nextInt(favorites.length)].name;
        return ('pick $city', () => tester.tap(find.text(city)));
      case 17:
        return ('resume', () async {
          tester.binding
            ..handleAppLifecycleStateChanged(AppLifecycleState.inactive)
            ..handleAppLifecycleStateChanged(AppLifecycleState.resumed);
        });
      case 18:
        if (!isShown || settings.homeOverview) return null;
        return ('pull', () => tester.fling(
              find.byType(SingleChildScrollView), const Offset(0, 400), 1000));
      default:
        if (!isShown || random.nextBool()) {
          final city = _cities.keys.elementAt(random.nextInt(_cities.length));
          return ('widget $city', () => cities.saveWidgetCity(5, _cities[city]!));
        }
        final tapped = random.nextInt(favorites.length);
        return ('tap $tapped', () async => tappedCity.value = favorites[tapped]);
    }
  }

  Future<void> _build() => tester.pumpWidget(
    MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: settings),
        Provider<CityRepository>.value(value: cities),
        Provider<WeatherService>.value(value: wttr.service),
      ],
      child: MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        locale: const Locale('en'),
        home: IndexedStack(
          index: isShown ? 0 : 1,
          children: [
            TickerMode(
              enabled: isShown,
              child: HomePage(
                embedded: true,
                reloadSignal: favoritesEdited,
                settingsRevision: settingsRevision,
                tappedCity: tappedCity,
              ),
            ),
            const SizedBox(),
          ],
        ),
      ),
    ),
  );

  /// The requests since the last step in the order of the alphabet, how often
  /// the home screen widgets were updated since then, the index of the shown
  /// city and whether the overview is shown.
  Future<String> _state() async {
    final asked = [
      for (final uri in wttr.requests.skip(requests)) '${_servers.indexOf(uri.origin)}${uri.path}',
    ]..sort();
    requests = wttr.requests.length;
    final updated = widgets.updated.where((name) => name == 'WorldClockWidgetProvider').length;
    final newUpdates = updated - updates;
    updates = updated;
    if (!isEdited) favorites = await cities.loadFavorites();
    index = await cities.loadCurrentIndex();
    return [
      asked.isEmpty ? '-' : asked.join(' '),
      newUpdates,
      index,
      settings.homeOverview ? 'overview' : 'pages',
    ].join(', ');
  }
}
