import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/app.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/city_page.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';
import 'package:world_clock_v2/pages/home/forecast_sheet.dart';
import 'package:world_clock_v2/pages/home/widget_city_page.dart';
import 'package:world_clock_v2/pages/location/city_tile.dart';
import 'package:world_clock_v2/pages/settings/settings_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_service.dart';
import 'package:world_clock_v2/services/weather_service.dart';

import '../helpers/fake_wttr.dart';
import '../helpers/home_widget_recorder.dart';
import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

/// A tap on a home screen widget opens its city.
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  const newYork = City(
    name: 'New York',
    country: 'United States',
    timeZone: 'America/New_York',
    flag: 'us.webp',
    utc: '-04:00',
    weatherZone: 'New York',
  );
  late CityRepository cities;
  late FakeWttr wttr;
  late HomeWidgetRecorder widget;
  late StreamController<City> taps;

  /// Starts the app with Berlin and Tokyo as favorites.
  Future<void> startApp(WidgetTester tester, {City? tappedCity}) async {
    tester.view.physicalSize = const Size(480, 840);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);
    widget = HomeWidgetRecorder.install();
    cities = FakeCityRepository([City.berlin, tokyo, newYork]);
    wttr = FakeWttr();
    taps = StreamController.broadcast();
    addTearDown(taps.close);
    await cities.saveFavorites([City.berlin, tokyo]);
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: await loadSettings()),
          Provider<CityRepository>.value(value: cities),
          Provider<WeatherService>.value(value: wttr.service),
        ],
        child: WorldClockApp(tappedCity: tappedCity, tappedCities: taps.stream),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tapWidget(WidgetTester tester, City city) async {
    taps.add(city);
    await tester.pumpAndSettle();
  }

  Future<void> openTab(WidgetTester tester, String name) async {
    await tester.tap(find.text(name));
    await tester.pumpAndSettle();
  }

  City shownCity(WidgetTester tester) =>
      tester.widget<CityPage>(find.byType(CityPage).hitTestable()).city;

  testWidgets('which starts the app', (tester) async {
    await startApp(tester, tappedCity: tokyo);

    expect(shownCity(tester), tokyo);
    expect(await cities.loadCurrentIndex(), 1);
    expect(wttr.requests.map((uri) => uri.path).toSet(), {'/Tokyo', '/Berlin'},
        reason: 'Berlin only for the widgets that show the first favorite');
  });

  testWidgets('while the app shows another city', (tester) async {
    await startApp(tester);
    expect(shownCity(tester), City.berlin);

    await tapWidget(tester, tokyo);
    expect(shownCity(tester), tokyo);

    await tapWidget(tester, tokyo);
    expect(shownCity(tester), tokyo);
    await tapWidget(tester, City.berlin);
    expect(shownCity(tester), City.berlin);
  });

  testWidgets('from the overview, another tab and an open forecast',
      (tester) async {
    SharedPreferences.setMockInitialValues({'homeOverview': true});
    await startApp(tester);
    expect(find.byType(FavoritesOverview), findsOneWidget);
    await tapWidget(tester, tokyo);
    expect(find.byType(FavoritesOverview), findsNothing);
    expect(shownCity(tester), tokyo);

    await openTab(tester, 'Settings');
    await tapWidget(tester, City.berlin);
    expect(shownCity(tester), City.berlin);

    await tester.tap(find.textContaining('Cloudy').hitTestable());
    await tester.pumpAndSettle();
    expect(find.byType(ForecastSheet), findsOneWidget);
    await tapWidget(tester, tokyo);
    expect(find.byType(ForecastSheet), findsNothing);
    expect(shownCity(tester), tokyo);
  });

  testWidgets('on a page of its own if it is no favorite', (tester) async {
    await startApp(tester, tappedCity: newYork);

    expect(find.byType(WidgetCityPage), findsOneWidget);
    expect(shownCity(tester), newYork);
    expect(await cities.loadFavorites(), [City.berlin, tokyo]);
    expect(widget.methods.where((method) => method == 'updateWidget').length,
        greaterThan(2),
        reason: 'its weather goes to its widget as well');

    await tapWidget(tester, newYork);
    expect(find.byType(WidgetCityPage), findsOneWidget);
    await tester.tap(find.byType(BackButton));
    await tester.pumpAndSettle();
    expect(find.byType(WidgetCityPage), findsNothing);
    expect(shownCity(tester), City.berlin);
  });

  testWidgets('but does not throw away what is being entered', (tester) async {
    await startApp(tester);
    await openTab(tester, 'Cities');
    await tester.tap(find.byType(FavoriteTile).first);
    await tester.pumpAndSettle();
    final field = find.descendant(
        of: find.byType(AlertDialog), matching: find.byType(TextField));
    await tester.enterText(field, 'Oma');
    await tapWidget(tester, tokyo);
    expect(find.text('Oma'), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await tester.pumpAndSettle();

    await openTab(tester, 'Settings');
    final server = find.byType(TextField);
    await tester.ensureVisible(server);
    await tester.enterText(server, 'https://wttr.example.org');
    await tapWidget(tester, tokyo);
    expect(find.text('Unsaved changes'), findsOneWidget);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.byType(SettingsPage).hitTestable(), findsOneWidget);
    expect(find.text('https://wttr.example.org'), findsOneWidget);
  });

  testWidgets('closes a menu and the last question about the server',
      (tester) async {
    await startApp(tester);
    await openTab(tester, 'Cities');
    await tester.tap(find.byTooltip('Sort by'));
    await tester.pumpAndSettle();
    await tapWidget(tester, tokyo);
    expect(shownCity(tester), tokyo);

    await openTab(tester, 'Settings');
    await tester.ensureVisible(find.byType(TextField));
    await tester.enterText(find.byType(TextField), 'https://wttr.example.org');
    for (var i = 0; i < 3; i++) {
      await tapWidget(tester, City.berlin);
      expect(find.byType(AlertDialog), findsOneWidget);
    }
  });

  test('reaches the app through the plugin', () async {
    final cities = FakeCityRepository([City.berlin, tokyo, newYork]);
    await cities.saveFavorites([City.berlin, tokyo]);
    await cities.saveWidgetCity(42, newYork);
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    const channel = MethodChannel('home_widget');
    const events = EventChannel('home_widget/updates');
    String? launchedBy = 'worldclock://widget/42';
    messenger.setMockMethodCallHandler(
        channel,
        (call) async => call.method == 'initiallyLaunchedFromHomeWidget'
            ? launchedBy
            : null);
    messenger.setMockStreamHandler(
        events,
        MockStreamHandler.inline(onListen: (_, sink) {
          sink.success('worldclock://widget/42');
          sink.success('worldclock://widget/7');
          sink.endOfStream();
        }));
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
    addTearDown(() => messenger.setMockStreamHandler(events, null));

    expect(await HomeWidgetService.launchCity(cities), newYork);
    launchedBy = null;
    expect(await HomeWidgetService.launchCity(cities), isNull);
    expect(await HomeWidgetService.tappedCities(cities).toList(),
        [newYork, City.berlin]);
  });

  test('finds the city of the widget', () async {
    final cities = FakeCityRepository([City.berlin, tokyo, newYork]);
    await cities.saveFavorites([tokyo, City.berlin]);
    await cities.saveWidgetCity(42, newYork);
    Future<City> cityOf(String uri) =>
        HomeWidgetService.cityOfTap(Uri.parse(uri), cities);

    expect(await cityOf('worldclock://widget/42'), newYork);
    expect(await cityOf('worldclock://widget/7'), tokyo,
        reason: 'a widget without its own city shows the first favorite');
    expect(await cityOf(''), tokyo);
    Future<City> cityOfRow(City city) => cityOf(
        '${Uri(scheme: 'worldclock', host: 'city', queryParameters: {'id': city.id})}');
    expect(await cityOfRow(City.berlin), City.berlin);
    expect(await cityOfRow(newYork), newYork,
        reason: 'the list is older than the favorites');
    expect(await cityOf('worldclock://city?id='), tokyo);
  });

  test('uses current favorite label and strips stale label from non-favorites',
      () async {
    final cities = FakeCityRepository([City.berlin, tokyo, newYork]);
    await cities.saveFavorites([tokyo.withLabel('Home'), City.berlin]);
    await cities.saveWidgetCity(42, tokyo.withLabel('Old'));
    await cities.saveWidgetCity(43, newYork.withLabel('Stale'));

    final favorite = await HomeWidgetService.cityOfTap(
        Uri.parse('worldclock://widget/42'), cities);
    expect(favorite, tokyo);
    expect(favorite.label, 'Home');

    final nonFavorite = await HomeWidgetService.cityOfTap(
        Uri.parse('worldclock://widget/43'), cities);
    expect(nonFavorite, newYork);
    expect(nonFavorite.label, isNull);
  });
}
