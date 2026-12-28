// Reference values of the Flutter app for when the page of a city asks the
// weather server: random sequences of what can happen to a page, played with
// the real lib/pages/home/city_page.dart. Written to
// app/src/test/resources/reference/weather_requests.json.
//
//   flutter test native-android/tools/reference/weather_requests_reference_test.dart
//
// The page takes the time from the computer, which a test cannot move on. So
// this test copies the page and itself, has the copies use [now] instead and
// runs those.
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
import 'package:world_clock_v2/pages/home/city_page.dart';
import 'package:world_clock_v2/pages/home/weather_section.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';

import '../../../test/helpers/fake_wttr.dart';
import '../../../test/helpers/test_app.dart';
import '../../../test/helpers/time_zones.dart';

const _isCopy = false;
const _folder = 'native-android/tools/reference';
const _name = 'weather_requests_reference_test.dart';
const _result = 'native-android/app/src/test/resources/reference/weather_requests.json';
const _servers = ['https://wttr.in', 'https://example.org'];

/// The time of the page and of the server.
DateTime Function() now = DateTime.now;

void main() => _isCopy ? _playAll() : _runCopies();

void _runCopies() {
  test('plays with a clock of its own', () async {
    // As deep as this folder, for the relative imports.
    final folder = Directory('.dart_tool/native/reference')..createSync(recursive: true);
    String copy(String path, Map<String, String> changes) {
      var source = File(path).readAsStringSync();
      for (final MapEntry(:key, :value) in changes.entries) {
        expect(source, contains(key));
        source = source.replaceAll(key, value);
      }
      return source;
    }

    File('${folder.path}/city_page.dart').writeAsStringSync(copy(
      'lib/pages/home/city_page.dart',
      {
        'DateTime.now()': 'now()',
        "import 'dart:async';\n": "import 'dart:async';\nimport '$_name' show now;\n",
      },
    ));
    final test = '${folder.path}/$_name';
    File(test).writeAsStringSync(copy('$_folder/$_name', {
      'const _isCopy = ' 'false;': 'const _isCopy = true;',
      "'package:world_clock_v2/pages/home/" "city_page.dart'": "'city_page.dart'",
    }));
    final run = await Process.run('flutter', ['test', test]);
    folder.deleteSync(recursive: true);
    expect(run.exitCode, 0, reason: '${run.stdout}\n${run.stderr}');
  }, timeout: const Timeout(Duration(minutes: 10)));
}

void _playAll() {
  final sequences = <List<String>>[];
  setUpAll(initializeAppTimeZones);
  for (var seed = 0; seed < 250; seed++) {
    testWidgets('sequence $seed', (tester) async {
      sequences.add(await _Sequence(tester, Random(seed)).play());
    });
  }
  tearDownAll(() {
    final lines = [for (final sequence in sequences) ' ${jsonEncode(sequence)}'];
    File(_result).writeAsStringSync('[\n${lines.join(',\n')}\n]\n');
  });
}

/// One page and what happens to it.
class _Sequence {
  _Sequence(this.tester, this.random);

  final WidgetTester tester;
  final Random random;

  late final SettingsProvider settings;
  late final FakeWttr wttr = FakeWttr(clock: () => now());
  late final DateTime start;
  bool isActive = true;
  bool isShown = true;
  String language = 'en';

  /// The page is built anew with each.
  int layout = 0;
  int updates = 0;
  int pulls = 0;
  int reported = 0;

  /// What happens and what the page shows after it, in turn.
  Future<List<String>> play() async {
    // ignore: invalid_use_of_visible_for_testing_member
    SharedPreferences.setMockInitialValues({});
    final started = tester.binding.clock.now();
    start = DateTime(2026, 10, 3, 12);
    now = () => start.add(tester.binding.clock.now().difference(started));
    settings = await loadSettings();
    // Wide enough for the font of the tests, whose letters are squares.
    tester.view
      ..physicalSize = const Size(1080, 2400)
      ..devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    // Often there is a report of some time ago already.
    final ages = [null, null, 60, 850, 895, 3600];
    final age = ages[random.nextInt(ages.length)];
    if (age != null) {
      await FakeWttr(clock: () => start.subtract(Duration(seconds: age)))
          .service
          .refresh(server: _servers.first, zone: 'Berlin');
    }
    isActive = random.nextInt(4) > 0;
    isShown = random.nextInt(5) > 0;
    wttr.offline = random.nextInt(5) == 0;
    if (random.nextInt(5) == 0) wttr.statusCode = 503;
    final initial = [
      if (age != null) 'cached $age',
      if (!isActive) 'inactive',
      if (!isShown) 'hidden',
      if (wttr.offline) 'offline',
      if (wttr.statusCode != 200) 'broken',
    ];
    await _build();
    final steps = [
      [...initial, 'open'].join(', '),
      await _state(),
    ];
    for (var i = 0; i < 22; i++) {
      final step = _next();
      if (step == null) continue;
      await step.$2();
      steps
        ..add(step.$1)
        ..add(await _state());
    }
    // Nothing may be left that waits.
    wttr.hold?.complete();
    await tester.pumpWidget(const SizedBox());
    await tester.pump(const Duration(seconds: 20));
    return steps;
  }

  (String, Future<void> Function())? _next() {
    switch (random.nextInt(16)) {
      case 0 || 1 || 2 || 3:
        const times = [7, 16, 47, 61, 119, 121, 299, 601, 899, 901, 1801];
        final seconds = times[random.nextInt(times.length)];
        return ('pass $seconds', () => tester.pump(Duration(seconds: seconds)));
      case 4 || 5:
        isShown = !isShown;
        return (isShown ? 'show' : 'hide', _build);
      case 6:
        // Only the shown tab can be swiped.
        if (!isShown) return null;
        isActive = !isActive;
        return (isActive ? 'activate' : 'deactivate', _build);
      case 7:
        // Only in the settings, so while the page is hidden. It is not told.
        if (isShown) return null;
        final server = _servers.indexOf(settings.wttrServer) == 0 ? 1 : 0;
        return ('server $server', () => settings.setWttrServer(_servers[server]));
      case 8:
        language = language == 'en' ? 'de' : 'en';
        return ('language $language', _build);
      case 9:
        wttr.offline = !wttr.offline;
        return (wttr.offline ? 'offline' : 'online', () async {});
      case 10:
        wttr.statusCode = wttr.statusCode == 200 ? 503 : 200;
        return (wttr.statusCode == 200 ? 'repaired' : 'broken', () async {});
      case 11:
        final hold = wttr.hold;
        wttr.hold = hold == null ? Completer() : null;
        return (hold == null ? 'hold' : 'answer', () async => hold?.complete());
      case 12:
        return ('resume', () async {
          tester.binding
            ..handleAppLifecycleStateChanged(AppLifecycleState.inactive)
            ..handleAppLifecycleStateChanged(AppLifecycleState.resumed);
        });
      case 13:
        if (!isShown || !isActive) return null;
        return ('pull', () async {
          pulls++;
          final page = layout;
          final indicator = tester.widget<RefreshIndicator>(find.byType(RefreshIndicator));
          unawaited(indicator.onRefresh().whenComplete(() {
            if (layout == page) pulls--;
          }));
        });
      case 14:
        layout++;
        pulls = 0;
        return ('rebuild', _build);
      default:
        // As a sync of the home screen widgets does.
        return ('widgets', () async {
          unawaited(wttr.service.current(
            server: settings.wttrServer,
            zone: 'Berlin',
            lang: language == 'en' ? null : language,
          ));
        });
    }
  }

  Future<void> _build() => tester.pumpWidget(
    MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: settings),
        Provider<WeatherService>.value(value: wttr.service),
      ],
      child: MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        locale: Locale(language),
        home: Scaffold(
          body: CityPage(
            key: ValueKey(layout),
            city: City.berlin,
            isActive: isActive,
            isShown: isShown,
            refreshGeneration: 0,
            onWeatherUpdated: () => updates++,
            onManageCities: () {},
          ),
        ),
      ),
    ),
  );

  /// The requests since the last step, by server and language, and what the
  /// page shows: the report by its language and when it was downloaded, the
  /// failure, whether it is loading, the answers so far and the refreshes
  /// that the user waits for.
  Future<String> _state() async {
    for (var i = 0; i < 5; i++) {
      await tester.pump();
    }
    final requests = [
      for (final uri in wttr.requests.skip(reported))
        '${_servers.indexOf(uri.origin)}${uri.queryParameters['lang'] ?? 'en'}',
    ];
    reported = wttr.requests.length;
    final section = tester.widget<WeatherSection>(find.byType(WeatherSection));
    final report = section.report;
    return [
      requests.isEmpty ? '-' : requests.join('+'),
      report == null
          ? '-'
          : '${report.current.description == 'Wolkig' ? 'de' : 'en'}'
              '${report.fetchedAt.difference(start).inSeconds}',
      section.failure?.name ?? '-',
      section.isLoading ? 'loading' : '-',
      updates,
      pulls,
    ].join(' ');
  }
}
