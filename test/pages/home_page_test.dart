import 'dart:async';
import 'dart:convert';

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/forecast_sheet.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/sun_times_chip.dart';

import '../helpers/fake_wttr.dart';
import '../helpers/home_widget_recorder.dart';
import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  /// Sunrise and sunset of today in Berlin, whatever day the tests run on.
  final sunTimes24hr = find.textContaining(RegExp(r'^\d\d:\d\d – \d\d:\d\d$'));

  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  testWidgets('shows Berlin and its weather when nothing is selected',
      (tester) async {
    final wttr = FakeWttr();

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);

    expect(find.text('Berlin'), findsOneWidget);
    expect(find.text('Germany, ${liveUtcOffset('Europe/Berlin')}'), findsOneWidget);
    expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    expect(wttr.requests.single.path, '/Berlin');
    expect(wttr.requests.single.queryParameters, {'format': 'j1'});
  });

  testWidgets('shows the stored city', (tester) async {
    SharedPreferences.setMockInitialValues({
      'selectedOption': jsonEncode(tokyo.toJson()),
    });
    final wttr = FakeWttr();

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);

    expect(find.text('Tokyo'), findsOneWidget);
    expect(find.text('Japan, UTC+09:00'), findsOneWidget);
    expect(wttr.requests.single.path, '/Tokyo');
  });

  testWidgets('shows the country in the app language', (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), locale: const Locale('de'));

    expect(find.text('Berlin'), findsOneWidget);
    expect(find.text('Deutschland, ${liveUtcOffset('Europe/Berlin')}'), findsOneWidget);
    expect(find.textContaining('Germany'), findsNothing);
  });

  testWidgets('shows sunrise and sunset with the extra info',
      (tester) async {
    await pumpPage(tester, const HomePage(), settings: await loadSettings());

    expect(sunTimes24hr, findsOneWidget);
    expect(find.text('Last quarter · 53%'), findsOneWidget);
    expect(find.text('🌗'), findsOneWidget);
  });

  testWidgets('shows sunrise and sunset without a connection', (tester) async {
    final bundled = await tester.runAsync(CityRepository().loadBundledCities);
    final repository = FakeCityRepository(bundled!);
    final custom = City.fromJson({...tokyo.toJson(), 'isCustom': true});
    await repository.saveFavorites([City.berlin, custom]);

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        cities: repository,
        weather: FakeWttr(offline: true).service);
    expect(sunTimes24hr, findsOneWidget);

    await tester.fling(find.byType(PageView), const Offset(-400, 0), 1000);
    await tester.pumpAndSettle();
    expect(find.text('Tokyo'), findsOneWidget);
    expect(find.byType(SunTimesChip), findsNothing,
        reason: 'where a custom city is, only its weather tells');
  });

  testWidgets('sun times and moon phase can be switched off',
      (tester) async {
    for (final (key, sun, moon) in [
      ('showSunTimes', false, true),
      ('showMoonPhase', true, false),
    ]) {
      SharedPreferences.setMockInitialValues({key: false});
      await pumpPage(tester, HomePage(key: UniqueKey()),
          settings: await loadSettings());

      expect(find.byType(SunTimesChip), sun ? findsOneWidget : findsNothing);
      expect(find.text('Last quarter · 53%'),
          moon ? findsOneWidget : findsNothing);
    }
  });

  testWidgets('shows the moon of the day in the city', (tester) async {
    // The answer begins with yesterday, as after midnight in the city.
    final json = jsonDecode(wttrBerlinFixture) as Map<String, dynamic>;
    final now = DateTime.now();
    await WeatherService(
      client: MockClient((_) async {
        final yesterday = wallClockIn('Europe/Berlin', now: now)
            .subtract(const Duration(days: 1));
        for (final (index, day) in (json['weather'] as List).indexed) {
          day['date'] = yesterday
              .add(Duration(days: index))
              .toIso8601String()
              .substring(0, 10);
        }
        return http.Response.bytes(utf8.encode(jsonEncode(json)), 200);
      }),
    ).refresh(server: 'https://wttr.in', zone: 'Berlin');

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: FakeWttr().service);
    expect(find.text('Waning crescent · 42%'), findsOneWidget);

    await tester.tap(find.text('☁️ Cloudy +20°C'));
    await tester.pumpAndSettle();
    expect(
        find.descendant(
            of: find.byType(ForecastSheet),
            matching: find.textContaining('Waning crescent')),
        findsOneWidget);
    expect(find.text('2-day forecast'), findsOneWidget);
  });

  testWidgets('shows the name the user gave a city', (tester) async {
    await FakeCityRepository()
        .saveFavorites([City.berlin.withLabel('Oma'), tokyo]);
    final settings = await loadSettings();
    await pumpPage(tester, const HomePage(), settings: settings);
    expect(find.text('Oma'), findsOneWidget);
    expect(find.textContaining('Berlin'), findsOneWidget,
        reason: 'only in the line below');

    await tester.tap(find.text('☁️ Cloudy +20°C'));
    await tester.pumpAndSettle();
    expect(
        find.descendant(
            of: find.byType(ForecastSheet), matching: find.text('Oma')),
        findsOneWidget);
    Navigator.pop(tester.element(find.byType(ForecastSheet)));
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('Show all cities'));
    await tester.pumpAndSettle();
    expect(find.text('Oma'), findsOneWidget);
    expect(find.text('Berlin'), findsNothing);
  });

  testWidgets('shows the moon phase in the app language', (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), locale: const Locale('de'));

    expect(find.text('Letztes Viertel · 53%'), findsOneWidget);
  });

  testWidgets('hides the moon phase when wttr.in does not send it',
      (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(body: wttrBerlinWithoutUvAndMoon).service);

    expect(sunTimes24hr, findsOneWidget);
    expect(find.textContaining('Last quarter'), findsNothing);
    expect(find.text('🌗'), findsNothing);
  });

  testWidgets('hides extra info when disabled', (tester) async {
    SharedPreferences.setMockInitialValues({'spMoreInfo': false});

    await pumpPage(tester, const HomePage(), settings: await loadSettings());

    expect(find.textContaining('Germany'), findsNothing);
    expect(find.text('Time difference'), findsNothing);
    expect(find.byType(SunTimesChip), findsNothing);
    expect(find.textContaining('Last quarter'), findsNothing);
  });

  testWidgets('uses Fahrenheit and 12h times when configured',
      (tester) async {
    SharedPreferences.setMockInitialValues(
        {'useFahrenheit': true, 'use24hr': false});

    await pumpPage(tester, const HomePage(), settings: await loadSettings());

    expect(find.text('☁️ Cloudy +68°F'), findsOneWidget);
    expect(find.textContaining(RegExp(r'^\d\d:\d\d AM – \d\d:\d\d PM$')),
        findsOneWidget);
  });

  testWidgets('requests translated weather for the app language',
      (tester) async {
    final wttr = FakeWttr();

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        weather: wttr.service,
        locale: const Locale('de'));

    expect(wttr.requests.single.queryParameters['lang'], 'de');
    expect(find.text('☁️ Wolkig +20°C'), findsOneWidget);
  });

  testWidgets('shows a loading text until weather arrives', (tester) async {
    final wttr = FakeWttr()..hold = Completer();

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);

    expect(find.text('Loading...'), findsOneWidget);
    wttr.hold!.complete();
    await tester.pumpAndSettle();
    expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
  });

  testWidgets('shows recent cached weather without downloading',
      (tester) async {
    final wttr = FakeWttr();
    await wttr.service.refresh(server: 'https://wttr.in', zone: 'Berlin');

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);

    expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    expect(wttr.requests, hasLength(1), reason: 'only the seeding request');
  });

  testWidgets('shows outdated cached weather while offline', (tester) async {
    final hourAgo = DateTime.now().subtract(const Duration(hours: 1));
    await FakeWttr(clock: () => hourAgo)
        .service
        .refresh(server: 'https://wttr.in', zone: 'Berlin');
    final wttr = FakeWttr(offline: true);

    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);

    expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    expect(find.byIcon(Icons.cloud_off_rounded), findsOneWidget);
    expect(find.textContaining('Last updated'), findsOneWidget);
  });

  testWidgets('shows a connection error without cached weather',
      (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(offline: true).service);

    expect(find.text('Connection error'), findsOneWidget);
  });

  testWidgets('shows an API error when wttr.in rejects the city',
      (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(statusCode: 500).service);

    expect(find.text('Weather unavailable'), findsOneWidget);
  });

  testWidgets('recovers when the connection comes back', (tester) async {
    final wttr = FakeWttr(offline: true);
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);
    expect(find.text('Connection error'), findsOneWidget);

    wttr.offline = false;
    await tester.fling(
        find.byType(SingleChildScrollView), const Offset(0, 400), 1000);
    await tester.pumpAndSettle();

    expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    expect(find.byIcon(Icons.cloud_off_rounded), findsNothing);
    expect(wttr.requests, hasLength(2));
  });

  testWidgets('tapping the weather opens the forecast', (tester) async {
    await pumpPage(tester, const HomePage(), settings: await loadSettings());

    await tester.tap(find.text('☁️ Cloudy +20°C'));
    await tester.pumpAndSettle();

    expect(find.byType(ForecastSheet), findsOneWidget);
    expect(find.text('Feels like'), findsOneWidget);
    expect(find.text('+20°C'), findsNWidgets(2));
    expect(find.text('60%'), findsOneWidget);
    expect(find.text('5 km/h'), findsOneWidget);
    expect(find.text('3-day forecast'), findsOneWidget);
    expect(find.text('15° / 20°'), findsOneWidget);
    expect(find.text('13° / 22°'), findsOneWidget);
  });

  testWidgets('the forecast shows the UV index and the moon phase',
      (tester) async {
    await pumpPage(tester, const HomePage(), settings: await loadSettings());

    await tester.tap(find.text('☁️ Cloudy +20°C'));
    await tester.pumpAndSettle();

    final sheet = find.byType(ForecastSheet);
    expect(find.descendant(of: sheet, matching: find.text('0 · low')),
        findsOneWidget);
    expect(
        find.descendant(
            of: sheet, matching: find.text('🌗 Last quarter · 53%')),
        findsOneWidget);
    expect(find.descendant(of: sheet, matching: find.textContaining('UV 2')),
        findsNothing,
        reason: 'the days only say it from 3 on');
  });

  testWidgets('the forecast hides the UV index and moon phase without data',
      (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(body: wttrBerlinWithoutUvAndMoon).service);

    await tester.tap(find.text('☁️ Cloudy +20°C'));
    await tester.pumpAndSettle();

    expect(find.byType(ForecastSheet), findsOneWidget);
    expect(find.text('60%'), findsOneWidget);
    expect(find.text('15° / 20°'), findsOneWidget);
    expect(find.textContaining('UV'), findsNothing);
    expect(find.byIcon(Icons.wb_sunny_rounded), findsNothing);
    expect(find.textContaining('quarter'), findsNothing);
  });

  testWidgets('weather is not tappable before it loaded', (tester) async {
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(offline: true).service);

    await tester.tap(find.text('Connection error'));
    await tester.pumpAndSettle();

    expect(find.byType(ForecastSheet), findsNothing);
  });

  testWidgets('reloads the weather after returning from settings',
      (tester) async {
    final wttr = FakeWttr();
    await pumpPage(tester, const HomePage(),
        settings: await loadSettings(), weather: wttr.service);

    await tester.tap(find.byType(FloatingActionButton));
    await tester.pumpAndSettle();
    expect(find.text('settings route'), findsOneWidget);
    tester.state<NavigatorState>(find.byType(Navigator)).pop();
    await tester.pumpAndSettle();

    expect(wttr.requests, hasLength(2));
  });

  group('home screen widget', () {
    // Each widget update waits briefly before refreshing the widget.
    Future<void> flushWidgetUpdates(WidgetTester tester) =>
        tester.pump(const Duration(seconds: 2));

    testWidgets('only receives the stored city, never the default',
        (tester) async {
      SharedPreferences.setMockInitialValues({
        'selectedOption': jsonEncode(tokyo.toJson()),
      });
      final widget = HomeWidgetRecorder.install();

      await pumpPage(tester, const HomePage(), settings: await loadSettings());
      await flushWidgetUpdates(tester);

      expect(widget.valuesOf('city'), isNotEmpty);
      expect(widget.valuesOf('city'), everyElement('Tokyo'));
      expect(widget.valuesOf('timeZone'), everyElement('Asia/Tokyo'));
      expect(widget.weather(), ('☁️', '20°', '☁️ Cloudy +20°C'));
    });

    testWidgets('does not keep the weather of the previous city',
        (tester) async {
      final wttr = FakeWttr();
      final widget = HomeWidgetRecorder.install();
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      await flushWidgetUpdates(tester);
      expect(widget.weather(), ('☁️', '20°', '☁️ Cloudy +20°C'));

      // Switch to a city without cached weather while offline.
      wttr.offline = true;
      await tester.tap(find.text('Manage cities'));
      await tester.pumpAndSettle();
      await CityRepository().saveFavorites([tokyo]);
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await tester.pumpAndSettle();
      await flushWidgetUpdates(tester);

      expect(find.text('Connection error'), findsOneWidget);
      expect(widget.current['city'], 'Tokyo');
      expect(widget.weather(), ('📡', '', 'Connection error'));
    });

    // Sends the app to the background and back, one step at a time.
    Future<void> resumeApp(WidgetTester tester) async {
      for (final state in const [
        AppLifecycleState.inactive,
        AppLifecycleState.hidden,
        AppLifecycleState.paused,
        AppLifecycleState.hidden,
        AppLifecycleState.inactive,
        AppLifecycleState.resumed,
      ]) {
        tester.binding.handleAppLifecycleStateChanged(state);
      }
      await tester.pump();
    }

    testWidgets('a city chosen in the background gets its weather on resume',
        (tester) async {
      final wttr = FakeWttr();
      final widget = HomeWidgetRecorder.install()..installedWidgetIds = [5];
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      await flushWidgetUpdates(tester);

      // Chosen in the widget configuration, which runs in its own instance.
      await CityRepository().saveWidgetCity(5, tokyo);
      await resumeApp(tester);
      await flushWidgetUpdates(tester);

      expect(widget.current['city_5'], 'Tokyo');
      expect(widget.weather(5), ('☁️', '20°', '☁️ Cloudy +20°C'));
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/Tokyo']);
    });

    testWidgets('resuming downloads weather only when it is outdated',
        (tester) async {
      final wttr = FakeWttr();
      final widget = HomeWidgetRecorder.install()..installedWidgetIds = [5];
      await CityRepository().saveWidgetCity(5, tokyo);
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      await flushWidgetUpdates(tester);
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/Tokyo']);

      await resumeApp(tester);
      await resumeApp(tester);
      await flushWidgetUpdates(tester);

      expect(wttr.requests, hasLength(2));
      expect(widget.weather(5), ('☁️', '20°', '☁️ Cloudy +20°C'));
    });

    testWidgets('resuming downloads outdated weather again', (tester) async {
      final hourAgo = DateTime.now().subtract(const Duration(hours: 1));
      await FakeWttr(clock: () => hourAgo)
          .service
          .refresh(server: 'https://wttr.in', zone: 'Tokyo');
      final wttr = FakeWttr();
      final widget = HomeWidgetRecorder.install()..installedWidgetIds = [5];
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      await flushWidgetUpdates(tester);

      await CityRepository().saveWidgetCity(5, tokyo);
      await resumeApp(tester);
      await flushWidgetUpdates(tester);

      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/Tokyo']);
      expect(widget.weather(5), ('☁️', '20°', '☁️ Cloudy +20°C'));
    });

    testWidgets('repeated resumes during a download fetch each city once',
        (tester) async {
      final wttr = FakeWttr();
      final widget = HomeWidgetRecorder.install()..installedWidgetIds = [5];
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      await flushWidgetUpdates(tester);

      wttr.hold = Completer();
      await CityRepository().saveWidgetCity(5, tokyo);
      await resumeApp(tester);
      await resumeApp(tester);
      await flushWidgetUpdates(tester);
      wttr.hold!.complete();
      await flushWidgetUpdates(tester);

      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/Tokyo']);
      expect(widget.weather(5), ('☁️', '20°', '☁️ Cloudy +20°C'));
    });
  });

  group('weather requests', () {
    testWidgets('a changed server is not answered by a running request',
        (tester) async {
      final wttr = FakeWttr()..hold = Completer();
      final settings = await loadSettings();
      await pumpPage(tester, const HomePage(),
          settings: settings, weather: wttr.service);
      expect(wttr.requests, hasLength(1));

      await tester.tap(find.byType(FloatingActionButton));
      await tester.pumpAndSettle();
      await settings.setWttrServer('https://example.org');
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await tester.pumpAndSettle();

      expect(wttr.requests, hasLength(2));
      expect(wttr.requests.last.host, 'example.org');
      wttr.hold!.complete();
      await tester.pumpAndSettle();
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });

    testWidgets('a language change while loading requests translations',
        (tester) async {
      final wttr = FakeWttr()..hold = Completer();
      final settings = await loadSettings();
      await pumpPage(tester, const HomePage(),
          settings: settings, weather: wttr.service);

      await pumpPage(tester, const HomePage(),
          settings: settings,
          weather: wttr.service,
          locale: const Locale('de'));
      wttr.hold!.complete();
      await tester.pumpAndSettle();

      expect(wttr.requests, hasLength(2));
      expect(wttr.requests.last.queryParameters['lang'], 'de');
      expect(find.text('☁️ Wolkig +20°C'), findsOneWidget);
    });

    testWidgets('an older answer does not overwrite a newer one',
        (tester) async {
      final wttr = FakeWttr()..hold = Completer();
      final settings = await loadSettings();
      await pumpPage(tester, const HomePage(),
          settings: settings, weather: wttr.service);
      final englishRequest = wttr.hold!;

      // The German request answers first, the English one afterwards.
      wttr.hold = null;
      await pumpPage(tester, const HomePage(),
          settings: settings,
          weather: wttr.service,
          locale: const Locale('de'));
      expect(find.text('☁️ Wolkig +20°C'), findsOneWidget);
      englishRequest.complete();
      await tester.pumpAndSettle();

      expect(find.text('☁️ Wolkig +20°C'), findsOneWidget);
    });

    testWidgets('an older answer does not overwrite a recent cached report',
        (tester) async {
      final wttr = FakeWttr();
      await wttr.service
          .refresh(server: 'https://wttr.in', zone: 'Berlin', lang: 'de');
      wttr.hold = Completer();
      final settings = await loadSettings();
      await pumpPage(tester, const HomePage(),
          settings: settings, weather: wttr.service);
      expect(wttr.requests, hasLength(2));

      // The German report is recent, so nothing is downloaded for it.
      await pumpPage(tester, const HomePage(),
          settings: settings,
          weather: wttr.service,
          locale: const Locale('de'));
      expect(find.text('☁️ Wolkig +20°C'), findsOneWidget);
      wttr.hold!.complete();
      await tester.pumpAndSettle();

      expect(wttr.requests, hasLength(2));
      expect(find.text('☁️ Wolkig +20°C'), findsOneWidget);
      expect(find.text('☁️ Cloudy +20°C'), findsNothing);
    });

    testWidgets('pulling down asks a server again that just failed',
        (tester) async {
      final wttr = FakeWttr(statusCode: 503);
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      expect(find.text('Weather unavailable'), findsOneWidget);
      expect(wttr.requests, hasLength(1));

      wttr.statusCode = 200;
      await tester.fling(
          find.byType(SingleChildScrollView), const Offset(0, 400), 1000);
      await tester.pumpAndSettle();
      expect(wttr.requests, hasLength(2));
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });

    testWidgets('a server that failed is asked again after two minutes',
        (tester) async {
      var now = DateTime.now();
      final wttr = FakeWttr(clock: () => now, statusCode: 503);
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      expect(find.text('Weather unavailable'), findsOneWidget);
      wttr.statusCode = 200;

      now = now.add(const Duration(minutes: 1));
      await tester.pump(const Duration(seconds: 15));
      expect(wttr.requests, hasLength(1));
      now = now.add(const Duration(minutes: 1));
      await tester.pump(const Duration(seconds: 15));
      await tester.pumpAndSettle();
      expect(wttr.requests, hasLength(2));
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });

    testWidgets('a server that is too slow is not asked twice in a row',
        (tester) async {
      HomeWidgetRecorder.install();
      final wttr = FakeWttr()..hold = Completer();
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);

      // The page gives up and has the widgets updated.
      await tester.pump(const Duration(seconds: 16));
      await tester.pump(const Duration(seconds: 5));
      expect(find.text('Connection error'), findsOneWidget);
      expect(wttr.requests, hasLength(1));
      wttr.hold!.complete();
      await tester.pump(const Duration(seconds: 1));
    });

    testWidgets('a page shown again tells of an error it missed',
        (tester) async {
      HomeWidgetRecorder.install();
      final repository = FakeCityRepository();
      final wttr = FakeWttr();
      final reload = ValueNotifier(0);
      final isShown = ValueNotifier(true);
      addTearDown(reload.dispose);
      addTearDown(isShown.dispose);
      await pumpPage(
        tester,
        ValueListenableBuilder(
          valueListenable: isShown,
          builder: (context, enabled, child) =>
              TickerMode(enabled: enabled, child: child!),
          child: HomePage(embedded: true, reloadSignal: reload),
        ),
        settings: await loadSettings(),
        cities: repository,
        weather: wttr.service,
      );

      isShown.value = false;
      wttr.statusCode = 503;
      await repository.saveFavorites([tokyo]);
      reload.value++;
      await tester.pump(const Duration(seconds: 1));
      await tester.pump(const Duration(seconds: 1));
      expect(wttr.requests.last.path, '/Tokyo', reason: 'for the widgets');
      isShown.value = true;
      await tester.pumpAndSettle();

      expect(find.text('Loading...'), findsNothing);
      expect(find.text('Weather unavailable'), findsOneWidget);
    });

    testWidgets('old weather says so while the new one is loading',
        (tester) async {
      final yesterday = DateTime.now().subtract(const Duration(days: 1));
      await FakeWttr(clock: () => yesterday)
          .service
          .refresh(server: 'https://wttr.in', zone: 'Berlin');
      final wttr = FakeWttr()..hold = Completer();
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);

      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
      expect(find.textContaining('Last updated'), findsOneWidget);
      wttr.hold!.complete();
      await tester.pumpAndSettle();
      expect(find.textContaining('Last updated'), findsNothing);
    });

    testWidgets('changing to a server that just failed asks it at once',
        (tester) async {
      final wttr = FakeWttr(statusCode: 503);
      final settings = await loadSettings();
      await pumpPage(tester, const HomePage(),
          settings: settings, weather: wttr.service);
      Future<void> changeServer(String server) async {
        await tester.tap(find.byType(FloatingActionButton));
        await tester.pumpAndSettle();
        await settings.setWttrServer(server);
        tester.state<NavigatorState>(find.byType(Navigator)).pop();
        await tester.pumpAndSettle();
      }

      await changeServer('https://example.org');
      expect(wttr.requests.last.host, 'example.org');
      wttr.statusCode = 200;
      await changeServer('https://wttr.in');
      expect(wttr.requests.last.host, 'wttr.in');
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });

    Future<void> returnToApp(WidgetTester tester) async {
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
    }

    testWidgets('returning to the app during a retry does not start another',
        (tester) async {
      final wttr = FakeWttr(offline: true);
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      wttr
        ..offline = false
        ..hold = Completer();
      await returnToApp(tester);
      await returnToApp(tester);
      final requests = wttr.requests.length;
      wttr.hold!.complete();
      await tester.pumpAndSettle();
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);

      await tester.pump(const Duration(seconds: 15));
      expect(wttr.requests, hasLength(requests));
    });

    testWidgets('returning to the app retries at once, but not a failing server',
        (tester) async {
      var now = DateTime.now();
      final wttr = FakeWttr(clock: () => now, offline: true);
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);

      expect(find.text('Connection error'), findsOneWidget);
      wttr
        ..offline = false
        ..statusCode = 503;
      await returnToApp(tester);
      expect(find.text('Weather unavailable'), findsOneWidget);

      wttr.statusCode = 200;
      final requests = wttr.requests.length;
      await returnToApp(tester);
      expect(wttr.requests, hasLength(requests));
      expect(find.text('Weather unavailable'), findsOneWidget);

      // The retry is made up for when the server may be asked again.
      now = now.add(WeatherService.retryInterval);
      await tester.pump(const Duration(seconds: 15));
      await tester.pumpAndSettle();
      expect(wttr.requests, hasLength(requests + 1));
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });
  });

  group('multiple cities', () {
    const newYork = City(
      name: 'New York',
      country: 'United States',
      timeZone: 'America/New_York',
      flag: 'us.png',
      utc: '-04:00',
      weatherZone: 'New York',
    );

    Future<void> storeFavorites(List<City> favorites, {int index = 0}) async {
      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey:
            jsonEncode(favorites.map((city) => city.toJson()).toList()),
        CityRepository.currentIndexKey: index,
      });
    }

    testWidgets('migrates the single city of older versions', (tester) async {
      SharedPreferences.setMockInitialValues({
        'selectedOption': jsonEncode(tokyo.toJson()),
      });

      await pumpPage(tester, const HomePage(), settings: await loadSettings());

      expect(find.text('Tokyo'), findsOneWidget);
      expect(find.bySemanticsLabel(RegExp('City 1 of')), findsNothing,
          reason: 'no page dots for a single city');
    });

    testWidgets('swiping shows the next city and loads its weather',
        (tester) async {
      await storeFavorites([City.berlin, tokyo, newYork]);
      final wttr = FakeWttr();
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      expect(find.text('Berlin'), findsOneWidget);
      expect(find.bySemanticsLabel('City 1 of 3'), findsOneWidget);

      await tester.fling(find.byType(PageView), const Offset(-300, 0), 1000);
      await tester.pumpAndSettle();

      expect(find.text('Tokyo'), findsOneWidget);
      expect(find.bySemanticsLabel('City 2 of 3'), findsOneWidget);
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/Tokyo']);
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getInt(CityRepository.currentIndexKey), 1);
    });

    testWidgets('the mouse and the dots change the city as well',
        (tester) async {
      await FakeCityRepository().saveFavorites([City.berlin, tokyo]);
      await pumpPage(tester, const HomePage(), settings: await loadSettings());

      await tester.fling(find.byType(PageView), const Offset(-400, 0), 1000,
          deviceKind: PointerDeviceKind.mouse);
      await tester.pumpAndSettle();
      expect(find.text('Tokyo'), findsOneWidget);

      await tester.tap(find.byType(AnimatedContainer).first);
      await tester.pumpAndSettle();
      expect(find.text('Berlin'), findsOneWidget);
      expect(await CityRepository().loadCurrentIndex(), 0);
    });

    testWidgets('the overview lists all cities and opens the tapped one',
        (tester) async {
      await storeFavorites([City.berlin, tokyo, newYork]);
      final wttr = FakeWttr();
      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);
      expect(find.text('Tokyo'), findsNothing);

      await tester.tap(find.byTooltip('Show all cities'));
      await tester.pumpAndSettle();

      expect(find.text('Berlin'), findsOneWidget);
      expect(find.text('Tokyo'), findsOneWidget);
      expect(find.text('New York'), findsOneWidget);
      expect(find.bySemanticsLabel(RegExp('City 1 of')), findsNothing);
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin'],
          reason: 'the overview downloads no weather');
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getBool('homeOverview'), isTrue);

      await tester.tap(find.text('New York'));
      await tester.pumpAndSettle();

      expect(find.text('New York'), findsOneWidget);
      expect(find.text('Berlin'), findsNothing);
      expect(find.bySemanticsLabel('City 3 of 3'), findsOneWidget);
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/New%20York']);
      expect(prefs.getInt(CityRepository.currentIndexKey), 2);
      expect(prefs.getBool('homeOverview'), isFalse);
    });

    testWidgets('opens the overview when it was shown last', (tester) async {
      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey:
            jsonEncode([City.berlin.toJson(), tokyo.toJson()]),
        CityRepository.currentIndexKey: 1,
        'homeOverview': true,
      });

      await pumpPage(tester, const HomePage(), settings: await loadSettings());

      expect(find.text('Berlin'), findsOneWidget);
      expect(find.text('Tokyo'), findsOneWidget);

      await tester.tap(find.byTooltip('Show one city'));
      await tester.pumpAndSettle();

      expect(find.text('Tokyo'), findsOneWidget);
      expect(find.text('Berlin'), findsNothing);
      expect(find.bySemanticsLabel('City 2 of 2'), findsOneWidget);
    });

    testWidgets('opens the city shown last', (tester) async {
      await storeFavorites([City.berlin, tokyo, newYork], index: 2);

      await pumpPage(tester, const HomePage(), settings: await loadSettings());

      expect(find.text('New York'), findsOneWidget);
      expect(find.bySemanticsLabel('City 3 of 3'), findsOneWidget);
    });

    testWidgets('the widget shows the first city, not the one on screen',
        (tester) async {
      await storeFavorites([tokyo, City.berlin], index: 1);
      final widget = HomeWidgetRecorder.install();

      await pumpPage(tester, const HomePage(), settings: await loadSettings());
      await tester.pump(const Duration(seconds: 2));

      expect(find.text('Berlin'), findsOneWidget);
      expect(widget.valuesOf('city'), everyElement('Tokyo'));
    });

    testWidgets('keeps showing the same city after the list changed',
        (tester) async {
      await storeFavorites([City.berlin, tokyo], index: 1);
      await pumpPage(tester, const HomePage(), settings: await loadSettings());
      expect(find.text('Tokyo'), findsOneWidget);

      await tester.tap(find.text('Manage cities'));
      await tester.pumpAndSettle();
      await CityRepository().saveFavorites([newYork, tokyo, City.berlin]);
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await tester.pumpAndSettle();

      expect(find.text('Tokyo'), findsOneWidget);
      expect(find.bySemanticsLabel('City 2 of 3'), findsOneWidget);
    });

    testWidgets('shows the position as text when the dots do not fit',
        (tester) async {
      City custom(int i) => City(
            name: 'Place $i',
            country: '',
            timeZone: 'Europe/Berlin',
            flag: '',
            utc: '+02:00',
            weatherZone: 'Place $i',
            isCustom: true,
          );
      // The test screen is 540 dp wide, room for 33 dots.
      Future<void> show(int count) async {
        await storeFavorites([for (var i = 0; i < count; i++) custom(i)],
            index: 2);
        await pumpPage(tester, const SizedBox(), settings: await loadSettings());
        await pumpPage(tester, const HomePage(),
            settings: await loadSettings());
      }

      await show(40);
      expect(tester.takeException(), isNull);
      expect(find.text('3 / 40'), findsOneWidget);
      expect(find.bySemanticsLabel('City 3 of 40'), findsOneWidget);

      // Dots as long as they fit.
      await show(30);
      expect(tester.takeException(), isNull);
      expect(find.text('3 / 30'), findsNothing);
      expect(find.bySemanticsLabel('City 3 of 30'), findsOneWidget);
    });

    testWidgets('remembers the shown city after it moved further back',
        (tester) async {
      City custom(String name) => City(
            name: name,
            country: '',
            timeZone: 'Europe/Berlin',
            flag: '',
            utc: '+02:00',
            weatherZone: name,
            isCustom: true,
          );
      await storeFavorites([City.berlin, tokyo], index: 1);
      await pumpPage(tester, const HomePage(), settings: await loadSettings());
      expect(find.text('Tokyo'), findsOneWidget);

      await tester.tap(find.text('Manage cities'));
      await tester.pumpAndSettle();
      await CityRepository().saveFavorites(
          [newYork, custom('A'), custom('B'), City.berlin, tokyo]);
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await tester.pumpAndSettle();

      expect(find.text('Tokyo'), findsOneWidget);
      expect(find.bySemanticsLabel('City 5 of 5'), findsOneWidget);
      // The next start opens the same city.
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getInt(CityRepository.currentIndexKey), 4);
    });
  });

  group('cached weather', () {
    Future<void> storeFavorites(List<City> favorites) async {
      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey:
            jsonEncode(favorites.map((city) => city.toJson()).toList()),
      });
    }

    testWidgets('other cities load from a new server once they are shown',
        (tester) async {
      await storeFavorites([City.berlin, tokyo]);
      final wttr = FakeWttr();
      final settings = await loadSettings();
      await pumpPage(tester, const HomePage(),
          settings: settings, weather: wttr.service);
      Future<void> swipe(double dx) async {
        await tester.fling(find.byType(PageView), Offset(dx, 0), 1000);
        await tester.pumpAndSettle();
      }

      // Tokyo is cached from the default server.
      await swipe(-300);
      await swipe(300);
      expect(wttr.requests.map((uri) => '${uri.host}${uri.path}'),
          ['wttr.in/Berlin', 'wttr.in/Tokyo']);

      await tester.tap(find.byType(FloatingActionButton));
      await tester.pumpAndSettle();
      await settings.setWttrServer('https://example.org');
      tester.state<NavigatorState>(find.byType(Navigator)).pop();
      await tester.pumpAndSettle();
      await swipe(-300);

      expect(wttr.requests.map((uri) => '${uri.host}${uri.path}').skip(2),
          ['example.org/Berlin', 'example.org/Tokyo']);
    });

    testWidgets('a recent report in another language is not reused',
        (tester) async {
      SharedPreferences.setMockInitialValues({});
      final wttr = FakeWttr();
      await wttr.service
          .refresh(server: 'https://wttr.in', zone: 'Berlin', lang: 'de');

      await pumpPage(tester, const HomePage(),
          settings: await loadSettings(), weather: wttr.service);

      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
      expect(wttr.requests.last.queryParameters['lang'], isNull);
    });
  });

  group('accessibility and interactions', () {
    testWidgets('weather omits forecast tap hint while offline without cache',
        (tester) async {
      final semantics = tester.ensureSemantics();
      await pumpPage(
        tester,
        const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(offline: true).service,
      );

      final node = tester.getSemantics(find.text('Connection error'));
      expect(node.getSemanticsData().hasAction(SemanticsAction.tap), isFalse);
      semantics.dispose();
    });

    testWidgets('offline cached weather exposes connection error semantics',
        (tester) async {
      final semantics = tester.ensureSemantics();
      final hourAgo = DateTime.now().subtract(const Duration(hours: 1));
      await FakeWttr(clock: () => hourAgo)
          .service
          .refresh(server: 'https://wttr.in', zone: 'Berlin');

      await pumpPage(
        tester,
        const HomePage(),
        settings: await loadSettings(),
        weather: FakeWttr(offline: true).service,
      );

      expect(find.bySemanticsLabel('Connection error'), findsOneWidget);
      semantics.dispose();
    });

    testWidgets('page dots have a tall touch target and tappedCity updates',
        (tester) async {
      await FakeCityRepository().saveFavorites([City.berlin, tokyo]);
      final firstNotifier = ValueNotifier<City?>(null);
      final secondNotifier = ValueNotifier<City?>(null);
      addTearDown(firstNotifier.dispose);
      addTearDown(secondNotifier.dispose);
      final settings = await loadSettings();

      await pumpPage(
        tester,
        HomePage(tappedCity: firstNotifier),
        settings: settings,
      );

      final dotTarget = find.ancestor(
        of: find.byType(AnimatedContainer).first,
        matching: find.byType(GestureDetector),
      );
      expect(tester.getSize(dotTarget).height, greaterThanOrEqualTo(40));

      // Swap tappedCity notifier and verify the new one is listened to.
      await pumpPage(
        tester,
        HomePage(tappedCity: secondNotifier),
        settings: settings,
      );
      secondNotifier.value = tokyo;
      await tester.pumpAndSettle();

      expect(find.text('Tokyo'), findsOneWidget);
    });
  });
}
