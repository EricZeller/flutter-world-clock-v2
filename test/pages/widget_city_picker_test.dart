import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/widget_city_picker.dart';
import 'package:world_clock_v2/pages/widget_settings.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

import '../helpers/fake_wttr.dart';
import '../helpers/home_widget_recorder.dart';
import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  bool isMarked(WidgetTester tester, String name) => tester
      .widget<ListTile>(find.ancestor(
        of: find.text(name).first,
        matching: find.byType(ListTile),
      ))
      .selected;

  testWidgets('lists the favorites first and marks the widget city',
      (tester) async {
    final repository = FakeCityRepository();
    await repository.saveFavorites([tokyo]);

    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), cities: repository);

    expect(find.text('Your cities'), findsOneWidget);
    expect(find.text('Tokyo'), findsNWidgets(2));
    expect(isMarked(tester, 'Tokyo'), isTrue,
        reason: 'a new widget shows the first favorite');
    expect(isMarked(tester, 'Berlin'), isFalse);
  });

  testWidgets('shows and finds the countries in the app language',
      (tester) async {
    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), locale: const Locale('de'));

    expect(find.text('Deutschland, ${liveUtcOffset('Europe/Berlin')}'), findsNWidgets(2),
        reason: 'Berlin is a favorite and one of all cities');

    await tester.enterText(find.byType(TextField), 'deutschland');
    await tester.pump();
    expect(find.text('Berlin'), findsOneWidget);
    expect(find.text('Tokyo'), findsNothing);
  });

  testWidgets('choosing a city saves it and ends the configuration',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [5];
    final repository = FakeCityRepository();
    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.text('Tokyo'));
    await tester.pump(const Duration(seconds: 2));

    expect(await repository.loadWidgetCities(), {5: tokyo});
    expect(widget.current['city_5'], 'Tokyo');
    expect(widget.methods.last, 'finishHomeWidgetConfigure');
  });

  testWidgets('a slow download delays the configuration only briefly',
      (tester) async {
    final widget = HomeWidgetRecorder.install()..installedWidgetIds = [5];
    final wttr = FakeWttr()..hold = Completer();
    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(),
        cities: FakeCityRepository(),
        weather: wttr.service);

    await tester.tap(find.text('Tokyo'));
    await tester.pump(const Duration(milliseconds: 100));

    expect(widget.current['city_5'], 'Tokyo',
        reason: 'the widget shows the chosen city right away');
    expect(widget.weather(5), ('🛰️', '', 'Loading...'));
    expect(find.byType(LinearProgressIndicator), findsOneWidget);
    expect(widget.methods, isNot(contains('finishHomeWidgetConfigure')));

    await tester.pump(WidgetCityPickerPage.downloadLimit);
    await tester.pump(const Duration(seconds: 1));
    expect(widget.methods.last, 'finishHomeWidgetConfigure');
    expect(widget.weatherParts(5), isEmpty,
        reason: 'the download ends along with the configuration');

    // Lets the held download finish; the progress bar keeps running, since
    // only Android closes the page.
    wttr.hold!.complete();
    await tester.pump(const Duration(seconds: 1));
  });

  testWidgets('reconfiguring marks the current city of the widget',
      (tester) async {
    final repository = FakeCityRepository();
    await repository.saveWidgetCity(5, tokyo);

    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), cities: repository);

    expect(isMarked(tester, 'Tokyo'), isTrue);
    expect(isMarked(tester, 'Berlin'), isFalse);
  });

  testWidgets('searches favorites by their custom own-name', (tester) async {
    final repository = FakeCityRepository();
    await repository.saveFavorites([City.berlin, tokyo.withLabel('Mama')]);

    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), cities: repository);

    await tester.enterText(find.byType(TextField), 'mama');
    await tester.pump();
    expect(find.text('Mama'), findsOneWidget);
    expect(find.text('Berlin'), findsNothing);
  });

  testWidgets('loads widget cities before all cities and favorites',
      (tester) async {
    final calls = <String>[];
    final repository = _RecordingCityRepository(calls);

    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), cities: repository);

    expect(calls.first, 'loadWidgetCities');
    expect(calls, containsAll(['loadAllCities', 'loadFavorites']));
  });

  testWidgets('falls back when a flag asset is missing', (tester) async {
    const missingFlag = City(
      name: 'Atlantis',
      country: 'Ocean',
      timeZone: 'Europe/Berlin',
      flag: 'does_not_exist.webp',
      utc: '+01:00',
      weatherZone: 'Atlantis',
      isCustom: true,
    );
    final repository = FakeCityRepository([City.berlin, missingFlag]);

    await pumpPage(tester, const WidgetCityPickerPage(widgetId: 5),
        settings: await loadSettings(), cities: repository);

    expect(find.text('Atlantis'), findsOneWidget);
    expect(find.byIcon(Icons.star_rounded), findsOneWidget);
  });

  testWidgets('widget settings preview respects Fahrenheit and SafeArea',
      (tester) async {
    SharedPreferences.setMockInitialValues({'useFahrenheit': true});
    await pumpPage(tester, const WidgetSettingsPage(),
        settings: await loadSettings());

    expect(find.text('☀️ 64°'), findsOneWidget);
    expect(
      find.byWidgetPredicate((w) => w is SafeArea && !w.top),
      findsOneWidget,
    );
  });
}

class _RecordingCityRepository extends FakeCityRepository {
  _RecordingCityRepository(this.calls);

  final List<String> calls;

  @override
  Future<Map<int, City>> loadWidgetCities() {
    calls.add('loadWidgetCities');
    return super.loadWidgetCities();
  }

  @override
  Future<List<City>> loadAllCities() {
    calls.add('loadAllCities');
    return super.loadAllCities();
  }

  @override
  Future<List<City>> loadFavorites() {
    calls.add('loadFavorites');
    return super.loadFavorites();
  }
}
