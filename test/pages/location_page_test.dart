import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';
import 'package:world_clock_v2/pages/location/city_tile.dart';
import 'package:world_clock_v2/pages/location/location_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';

import '../helpers/custom_city_dialog.dart';
import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

const newYork = City(
  name: 'New York',
  country: 'United States',
  timeZone: 'America/New_York',
  flag: 'us.webp',
  utc: '-04:00',
  weatherZone: 'New York',
);

void main() {
  setUpAll(initializeAppTimeZones);

  /// Whether the check box of [name] in the list of all cities is set.
  bool isFavorite(WidgetTester tester, String name) => tester
      .widget<CheckboxListTile>(find.ancestor(
        of: find.text(name).last,
        matching: find.byType(CheckboxListTile),
      ))
      .value!;

  List<String> favoriteNames(WidgetTester tester) => tester
      .widgetList<FavoriteTile>(find.byType(FavoriteTile))
      .map((tile) => tile.city.name)
      .toList();

  testWidgets('shows the stored city as favorite', (tester) async {
    SharedPreferences.setMockInitialValues({
      'selectedOption': jsonEncode(tokyo.toJson()),
    });

    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings());

    expect(favoriteNames(tester), ['Tokyo']);
    expect(isFavorite(tester, 'Tokyo'), isTrue);
    expect(isFavorite(tester, 'Berlin'), isFalse);
  });

  testWidgets('checking cities adds and removes favorites', (tester) async {
    SharedPreferences.setMockInitialValues({});
    final repository = FakeCityRepository();
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);
    expect(favoriteNames(tester), ['Berlin']);

    await tester.tap(find.text('Tokyo').last);
    await tester.pumpAndSettle();
    expect(favoriteNames(tester), ['Berlin', 'Tokyo']);
    expect(await repository.loadFavorites(), [City.berlin, tokyo]);

    await tester.tap(find.text('Berlin').last);
    await tester.pumpAndSettle();
    expect(favoriteNames(tester), ['Tokyo']);
    expect(await repository.loadFavorites(), [tokyo]);
    expect(await repository.loadSelectedCity(), tokyo,
        reason: 'older versions read the first favorite');
  });

  testWidgets('a city tapped on the map is added on request only',
      (tester) async {
    SharedPreferences.setMockInitialValues({});
    final repository = FakeCityRepository();
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);
    await tester.tap(find.byIcon(Icons.map_outlined));
    await tester.pumpAndSettle();

    tester.widget<WorldMap>(find.byType(WorldMap)).onCityTap(tokyo);
    await tester.pumpAndSettle();
    expect(find.textContaining('Tokyo · '), findsOneWidget);
    expect(await repository.loadFavorites(), [City.berlin],
        reason: 'the tap alone adds nothing');

    await tester.tap(find.text('Add'));
    await tester.pumpAndSettle();
    expect(await repository.loadFavorites(), [City.berlin, tokyo]);
    expect(find.textContaining('Tokyo added'), findsOneWidget);

    tester.widget<WorldMap>(find.byType(WorldMap)).onCityTap(tokyo);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Remove'));
    await tester.pumpAndSettle();
    expect(await repository.loadFavorites(), [City.berlin]);
  });

  testWidgets('the check button adds the city tapped on the map',
      (tester) async {
    SharedPreferences.setMockInitialValues({});
    final repository = FakeCityRepository();
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);
    await tester.tap(find.byIcon(Icons.map_outlined));
    await tester.pumpAndSettle();

    tester.widget<WorldMap>(find.byType(WorldMap)).onCityTap(tokyo);
    await tester.pumpAndSettle();
    expect(tester.widget<WorldMap>(find.byType(WorldMap)).highlighted, tokyo);

    await tester.tap(find.byIcon(Icons.check));
    await tester.pumpAndSettle();
    expect(await repository.loadFavorites(), [City.berlin, tokyo]);
  });

  testWidgets('the last city cannot be removed', (tester) async {
    SharedPreferences.setMockInitialValues({});
    final repository = FakeCityRepository();
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byTooltip('Remove'));
    await tester.pump();

    expect(find.text('At least one city must stay'), findsOneWidget);
    expect(favoriteNames(tester), ['Berlin']);
  });

  testWidgets('favorites can be removed and reordered', (tester) async {
    final repository = FakeCityRepository([City.berlin, tokyo, newYork]);
    SharedPreferences.setMockInitialValues({});
    await repository.saveFavorites([City.berlin, tokyo, newYork]);
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byTooltip('Remove').at(1));
    await tester.pumpAndSettle();
    expect(favoriteNames(tester), ['Berlin', 'New York']);

    final handle = find.byIcon(Icons.drag_handle).last;
    final gesture = await tester.startGesture(tester.getCenter(handle));
    await tester.pump(const Duration(milliseconds: 100));
    for (var i = 0; i < 10; i++) {
      await gesture.moveBy(const Offset(0, -20));
      await tester.pump();
    }
    await gesture.up();
    await tester.pumpAndSettle();

    expect(favoriteNames(tester), ['New York', 'Berlin']);
    expect(await repository.loadFavorites(), [newYork, City.berlin]);
  });

  group('the tapped city keeps its place', () {
    // Enough cities to scroll the favorites out of sight.
    final cities = [
      City.berlin,
      for (var i = 1; i <= 30; i++)
        City(
          name: 'City ${i.toString().padLeft(2, '0')}',
          country: 'Country',
          timeZone: 'Europe/Berlin',
          flag: '',
          utc: '+02:00',
          weatherZone: 'City $i',
        ),
    ];

    ScrollPosition listPosition(WidgetTester tester) => tester
        .state<ScrollableState>(find.descendant(
          of: find.byType(CustomScrollView),
          matching: find.byType(Scrollable),
        ))
        .position;

    Finder cityTile(String name) =>
        find.widgetWithText(CheckboxListTile, name);

    Future<FakeCityRepository> pumpCities(
        WidgetTester tester, List<City> favorites) async {
      SharedPreferences.setMockInitialValues({});
      final repository = FakeCityRepository(cities);
      await repository.saveFavorites(favorites);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);
      return repository;
    }

    testWidgets('when it becomes a favorite', (tester) async {
      await pumpCities(tester, [City.berlin]);
      listPosition(tester).jumpTo(800);
      await tester.pumpAndSettle();
      final before = tester.getTopLeft(cityTile('City 15'));

      await tester.tap(cityTile('City 15'));
      await tester.pump();
      expect(tester.getTopLeft(cityTile('City 15')).dy,
          moreOrLessEquals(before.dy, epsilon: 1),
          reason: 'not even a single frame shows the shifted list');
      await tester.pumpAndSettle();

      expect(tester.getTopLeft(cityTile('City 15')).dy,
          moreOrLessEquals(before.dy, epsilon: 1));
      expect(listPosition(tester).pixels, greaterThan(800));
      expect(favoriteNames(tester), isNot(contains('Berlin')),
          reason: 'the favorites are still out of sight');
      expect(isFavorite(tester, 'City 15'), isTrue);

      listPosition(tester).jumpTo(0);
      await tester.pumpAndSettle();
      expect(favoriteNames(tester), ['Berlin', 'City 15']);
    },
        // Clamping and bouncing scroll physics.
        variant: TargetPlatformVariant(
            {TargetPlatform.android, TargetPlatform.iOS}));

    testWidgets('when it is no favorite anymore', (tester) async {
      final repository = await pumpCities(
          tester, [City.berlin, cities[3], cities[20], cities[5]]);
      listPosition(tester).jumpTo(1500);
      await tester.pumpAndSettle();
      final before = tester.getTopLeft(cityTile('City 20'));

      await tester.tap(cityTile('City 20'));
      await tester.pump();
      expect(tester.getTopLeft(cityTile('City 20')).dy,
          moreOrLessEquals(before.dy, epsilon: 1));
      await tester.pumpAndSettle();

      expect(tester.getTopLeft(cityTile('City 20')).dy,
          moreOrLessEquals(before.dy, epsilon: 1));
      expect(listPosition(tester).pixels, lessThan(1500));
      expect(isFavorite(tester, 'City 20'), isFalse);
      expect(await repository.loadFavorites(),
          [City.berlin, cities[3], cities[5]]);
    });

    testWidgets('but not at the top of the list', (tester) async {
      await pumpCities(tester, [City.berlin]);
      expect(listPosition(tester).pixels, 0);
      final before = tester.getTopLeft(cityTile('City 03'));

      await tester.tap(cityTile('City 03'));
      await tester.pumpAndSettle();

      expect(listPosition(tester).pixels, 0);
      expect(favoriteNames(tester), ['Berlin', 'City 03'],
          reason: 'the new favorite is in sight');
      expect(tester.getTopLeft(cityTile('City 03')).dy, greaterThan(before.dy),
          reason: 'the new favorite pushes the list down');
    });

    testWidgets('and a tap on the status bar still scrolls to the top',
        (tester) async {
      await pumpCities(tester, [City.berlin]);
      tester.view.padding = const FakeViewPadding(top: 80);
      listPosition(tester).jumpTo(800);
      await tester.pumpAndSettle();

      // What iOS sends when the status bar is tapped.
      await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
        'flutter/status_bar',
        const JSONMethodCodec()
            .encodeMethodCall(const MethodCall('handleScrollToTop')),
        (_) {},
      );
      await tester.pumpAndSettle();

      expect(listPosition(tester).pixels, 0);
    }, variant: TargetPlatformVariant.only(TargetPlatform.iOS));
  });

  testWidgets('search filters the list', (tester) async {
    SharedPreferences.setMockInitialValues({});
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings());
    expect(find.textContaining('result'), findsNothing);

    await tester.enterText(find.byType(TextField), 'japan');
    await tester.pump();

    expect(find.text('1 result'), findsOneWidget);
    expect(find.text('Berlin'), findsNothing);
    expect(find.text('Tokyo'), findsOneWidget);
  });

  group('in German', () {
    // Munich is found by its German name, the legacy custom city shows its
    // country as it was entered.
    const munich = City(
      name: 'Munich',
      country: 'Germany',
      timeZone: 'Europe/Berlin',
      flag: 'de.webp',
      utc: '+02:00',
      weatherZone: 'Munich',
    );
    const legacy = City(
      name: 'Zuhause',
      country: 'Atlantis',
      timeZone: 'Asia/Tokyo',
      flag: '',
      utc: '+09:00',
      weatherZone: 'Zuhause',
      isCustom: true,
    );

    Future<void> pumpGerman(WidgetTester tester) async {
      SharedPreferences.setMockInitialValues({
        CityRepository.customCitiesKey: jsonEncode([legacy.toJson()]),
      });
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(),
          cities: FakeCityRepository([City.berlin, tokyo, munich]),
          locale: const Locale('de'));
    }

    testWidgets('the countries are shown in German', (tester) async {
      await pumpGerman(tester);

      expect(find.text('Deutschland, ${liveUtcOffset('Europe/Berlin')}'), findsOneWidget,
          reason: 'the favorite Berlin');
      expect(find.text('Deutschland, ${liveUtcOffset('Europe/Berlin')} \nEurope/Berlin'),
          findsNWidgets(2));
      expect(find.text('Japan, UTC+09:00 \nAsia/Tokyo'), findsOneWidget);
      expect(find.text('Atlantis, UTC+09:00 \nAsia/Tokyo'), findsOneWidget);
      expect(find.textContaining('Germany'), findsNothing);
    });

    testWidgets('the cities are shown with their German names', (
      tester,
    ) async {
      await pumpGerman(tester);

      expect(find.text('München'), findsOneWidget);
      expect(find.text('Munich'), findsNothing);
      expect(find.text('Tokio'), findsOneWidget);
      expect(find.text('Zuhause'), findsOneWidget,
          reason: 'the custom city as entered');
    });

    testWidgets('search finds German names', (tester) async {
      await pumpGerman(tester);

      await tester.enterText(find.byType(TextField), 'deutschland');
      await tester.pump();
      expect(find.text('2 Treffer'), findsOneWidget);
      expect(find.text('Berlin'), findsOneWidget);
      expect(find.text('München'), findsOneWidget);

      await tester.enterText(find.byType(TextField), 'Muenchen');
      await tester.pump();
      expect(find.text('1 Treffer'), findsOneWidget);
      expect(find.text('München'), findsOneWidget);

      await tester.enterText(find.byType(TextField), 'munich');
      await tester.pump();
      expect(find.text('München'), findsOneWidget,
          reason: 'found by its English name, shown with its German one');

      await tester.enterText(find.byType(TextField), 'germany');
      await tester.pump();
      expect(find.text('2 Treffer'), findsOneWidget,
          reason: 'the English names are found as well');

      await tester.enterText(find.byType(TextField), 'atlantis');
      await tester.pump();
      expect(find.text('Zuhause'), findsOneWidget);
    });
  });

  testWidgets('adds a custom city to the favorites', (tester) async {
    SharedPreferences.setMockInitialValues({});
    final repository = FakeCityRepository();
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byTooltip('Add custom city'));
    await tester.pumpAndSettle();
    await tester.enterText(
        find.widgetWithText(TextField, 'City name'), 'Zuhause');
    // Japan has a single time zone, which is picked with it.
    await pickCountry(tester, 'jap', 'Japan');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    expect(find.text('Zuhause'), findsNWidgets(2),
        reason: 'in the favorites and in the list');
    expect(isFavorite(tester, 'Zuhause'), isTrue);
    expect(favoriteNames(tester), ['Berlin', 'Zuhause']);
    final custom = await repository.loadCustomCities();
    expect(custom.single.name, 'Zuhause');
    expect(custom.single.timeZone, 'Asia/Tokyo');
    expect(custom.single.country, 'Japan');
    expect(custom.single.flag, 'jp.webp');
    expect(custom.single.isCustom, isTrue);
    expect(await repository.loadFavorites(), [City.berlin, custom.single]);
  });

  testWidgets('a custom city can get a zone of its country without a city',
      (tester) async {
    initializeAppTimeZones();
    SharedPreferences.setMockInitialValues({});
    const madrid = City(
      name: 'Madrid',
      country: 'Spain',
      timeZone: 'Europe/Madrid',
      flag: 'es.webp',
      utc: '+02:00',
      weatherZone: 'Madrid',
    );
    final repository = FakeCityRepository([City.berlin, tokyo, madrid], {
      'es': const [
        CountryZone(
          timeZone: 'Europe/Madrid',
          latitude: 40.4,
          longitude: -3.6833,
          comment: 'Spain (mainland)',
        ),
        CountryZone(
          timeZone: 'Africa/Ceuta',
          latitude: 35.8833,
          longitude: -5.3167,
          comment: 'Ceuta, Melilla',
        ),
        CountryZone(
          timeZone: 'Atlantic/Canary',
          latitude: 28.1,
          longitude: -15.4,
          comment: 'Canary Islands',
        ),
      ],
    });
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byTooltip('Add custom city'));
    await tester.pumpAndSettle();
    await tester.enterText(
        find.widgetWithText(TextField, 'City name'), 'Zuhause');
    await pickCountry(tester, 'spain', 'Spain');
    await pickTimeZone(tester, 'canary', 'Atlantic/Canary');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    final custom = (await repository.loadCustomCities()).single;
    expect(custom.timeZone, 'Atlantic/Canary');
    expect(custom.utc, '+01:00');
    expect((custom.latitude, custom.longitude), (28.1, -15.4));
  });

  group('a name of the user\'s own', () {
    Future<void> rename(WidgetTester tester, String city, String name) async {
      await tester.tap(find.descendant(
          of: find.byType(FavoriteTile), matching: find.text(city)));
      await tester.pumpAndSettle();
      await tester.enterText(
          find.descendant(
              of: find.byType(AlertDialog), matching: find.byType(TextField)),
          name);
      await tester.tap(find.text('OK'));
      await tester.pumpAndSettle();
    }

    testWidgets('is shown for the favorite and its widget', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final repository = FakeCityRepository();
      await repository.saveFavorites([City.berlin, tokyo]);
      await repository.saveWidgetCity(7, tokyo);
      var changes = 0;
      await pumpPage(
          tester, LocationPage(onFavoritesChanged: () => changes++),
          settings: await loadSettings(), cities: repository);

      await rename(tester, 'Tokyo', ' Mama ');

      expect(find.text('Mama'), findsNWidgets(2),
          reason: 'as a favorite and in the list of all cities');
      expect(find.text('Tokyo, Japan, UTC+09:00'), findsOneWidget);
      expect(isFavorite(tester, 'Mama'), isTrue);
      expect((await repository.loadFavorites()).map((city) => city.label),
          [null, 'Mama']);
      expect((await repository.loadWidgetCities())[7]!.label, 'Mama');
      expect(changes, 1);
    });

    testWidgets('finds the city as well', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final repository = FakeCityRepository();
      await repository.saveFavorites([City.berlin, tokyo.withLabel('Mama')]);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);

      for (final query in ['mama', 'tokyo']) {
        await tester.enterText(find.byType(TextField), query);
        await tester.pumpAndSettle();

        final tile = tester.widget<CityTile>(find.byType(CityTile));
        expect(tile.city.label, 'Mama', reason: query);
        expect(tile.isFavorite, isTrue, reason: query);
      }
    });

    testWidgets('is gone when it is empty or the one of the city',
        (tester) async {
      SharedPreferences.setMockInitialValues({});
      final repository = FakeCityRepository();
      for (final name in ['', '  ', 'Tokyo']) {
        await repository.saveFavorites([tokyo.withLabel('Mama')]);
        await pumpPage(tester, LocationPage(key: UniqueKey()),
            settings: await loadSettings(), cities: repository);

        await rename(tester, 'Mama', name);

        expect(find.text('Mama'), findsNothing);
        expect((await repository.loadFavorites()).single.label, isNull,
            reason: '"$name"');
      }
    });

    testWidgets('stays when the dialog is canceled', (tester) async {
      SharedPreferences.setMockInitialValues({});
      final repository = FakeCityRepository();
      await repository.saveFavorites([tokyo.withLabel('Mama')]);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);

      await tester.tap(find.text('Mama').first);
      await tester.pumpAndSettle();
      expect(find.text('Leave empty to show Tokyo.'), findsOneWidget);
      await tester.enterText(
          find.descendant(
              of: find.byType(AlertDialog), matching: find.byType(TextField)),
          'Papa');
      await tester.tap(find.text('Cancel'));
      await tester.pumpAndSettle();

      expect(find.text('Mama'), findsNWidgets(2));
      expect((await repository.loadFavorites()).single.label, 'Mama');
    });

    testWidgets('of a custom city is edited with the rest of it',
        (tester) async {
      final custom =
          City.fromJson({...tokyo.toJson(), 'name': 'Home', 'isCustom': true});
      SharedPreferences.setMockInitialValues({
        CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
      });
      final repository = FakeCityRepository();
      await repository.saveFavorites([custom]);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);

      await tester.tap(find.descendant(
          of: find.byType(FavoriteTile), matching: find.text('Home')));
      await tester.pumpAndSettle();

      expect(countryField, findsOneWidget);
    });
  });

  testWidgets('a custom city added again replaces the equal one',
      (tester) async {
    final custom = City.fromJson(
        {...tokyo.toJson(), 'name': 'Zuhause', 'isCustom': true});
    SharedPreferences.setMockInitialValues({
      CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
    });
    final repository = FakeCityRepository();
    await repository.saveFavorites([custom]);
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byIcon(Icons.add_location_alt_outlined));
    await tester.pumpAndSettle();
    await tester.enterText(
        find.widgetWithText(TextField, 'City name'), 'Zuhause');
    await pickCountry(tester, 'Japan');
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    expect(await repository.loadCustomCities(), hasLength(1));
    expect(await repository.loadFavorites(), [custom]);
  });

  testWidgets('editing a favorite custom city keeps its place',
      (tester) async {
    const custom = City(
      name: 'Zuhause',
      country: 'Japan',
      timeZone: 'Asia/Tokyo',
      flag: '',
      utc: '+09:00',
      weatherZone: 'Zuhause',
      isCustom: true,
    );
    SharedPreferences.setMockInitialValues({
      CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
    });
    final repository = FakeCityRepository();
    await repository.saveFavorites([custom, City.berlin]);
    await repository.saveWidgetCity(7, custom);
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    // Saved without a flag, it gets the one of its country; only the flag
    // changes, so the city stays equal to the old one.
    await tester.tap(find.byType(PopupMenuButton<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Edit'));
    await tester.pumpAndSettle();
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    expect(favoriteNames(tester), ['Zuhause', 'Berlin']);
    final favorites = await repository.loadFavorites();
    expect(favorites.first.flag, 'jp.webp');
    expect((await repository.loadWidgetCities())[7]!.flag, 'jp.webp',
        reason: 'the widget shows the edited city');
  });

  testWidgets('a favorite custom city whose country is renamed stays in place',
      (tester) async {
    const custom = City(
      name: 'Zuhause',
      country: 'Deutschland',
      timeZone: 'Europe/Berlin',
      flag: 'de.webp',
      utc: '+02:00',
      weatherZone: 'Zuhause',
      isCustom: true,
    );
    SharedPreferences.setMockInitialValues({
      CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
    });
    final repository = FakeCityRepository();
    await repository.saveFavorites([tokyo, custom, City.berlin]);
    await repository.saveWidgetCity(7, custom);
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    // The typed country becomes the bundled name, so the edited city is no
    // longer equal to the old one.
    await tester.tap(find.byType(PopupMenuButton<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Edit'));
    await tester.pumpAndSettle();
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    expect(favoriteNames(tester), ['Tokyo', 'Zuhause', 'Berlin']);
    final favorites = await repository.loadFavorites();
    expect(favorites[1].country, 'Germany');
    expect((await repository.loadCustomCities()).single.country, 'Germany');
    expect((await repository.loadWidgetCities())[7]!.country, 'Germany',
        reason: 'the widget shows the edited city');
  });

  testWidgets('editing a custom city does not make it a favorite',
      (tester) async {
    const custom = City(
      name: 'Zuhause',
      country: '',
      timeZone: 'Asia/Tokyo',
      flag: '',
      utc: '+09:00',
      weatherZone: 'Zuhause',
      isCustom: true,
    );
    SharedPreferences.setMockInitialValues({
      CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
    });
    final repository = FakeCityRepository();
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byType(PopupMenuButton<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Edit'));
    await tester.pumpAndSettle();
    await tester.tap(saveButton);
    await tester.pumpAndSettle();

    expect(favoriteNames(tester), ['Berlin']);
  });

  testWidgets('deleting the selected custom city falls back to Berlin',
      (tester) async {
    const custom = City(
      name: 'Zuhause',
      country: '',
      timeZone: 'Asia/Tokyo',
      flag: '',
      utc: '+09:00',
      weatherZone: 'Zuhause',
      isCustom: true,
    );
    SharedPreferences.setMockInitialValues({
      CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
      CityRepository.selectedCityKey: jsonEncode(custom.toJson()),
    });
    final repository = FakeCityRepository();
    await repository.saveWidgetCity(7, custom);
    await repository.saveWidgetCity(9, tokyo);
    await pumpPage(tester, const LocationPage(),
        settings: await loadSettings(), cities: repository);

    await tester.tap(find.byType(PopupMenuButton<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete'));
    await tester.pumpAndSettle();

    expect(find.text('Zuhause'), findsNothing);
    expect(favoriteNames(tester), ['Berlin']);
    expect(await repository.loadCustomCities(), isEmpty);
    expect(await repository.loadFavorites(), [City.berlin]);
    expect(await repository.loadWidgetCities(), {9: tokyo},
        reason: 'widget 7 falls back to the first favorite');
  });

  group('the city of the device\'s time zone', () {
    setUp(() {
      initializeAppTimeZones();
      SharedPreferences.setMockInitialValues({});
    });

    Future<FakeCityRepository> pumpIn(
        WidgetTester tester, String timeZone, List<City> favorites,
        {String country = 'DE'}) async {
      tester.platformDispatcher.localeTestValue = Locale('en', country);
      addTearDown(tester.platformDispatcher.clearLocaleTestValue);
      final repository = FakeCityRepository([City.berlin, tokyo, newYork]);
      await repository.saveFavorites(favorites);
      await pumpPage(tester, LocationPage(deviceOffset: offsetsOf(timeZone)),
          settings: await loadSettings(), cities: repository);
      return repository;
    }

    Finder suggestion() => find.byType(DeviceCityTile);

    testWidgets('is suggested and added on request', (tester) async {
      final repository = await pumpIn(tester, 'Europe/Berlin', [tokyo]);
      expect(tester.widget<DeviceCityTile>(suggestion()).city, City.berlin);
      expect(
        find.descendant(of: suggestion(), matching: find.text('Berlin')),
        findsOneWidget,
      );
      expect(find.text('Your time zone'), findsOneWidget);
      expect(
        tester.getTopLeft(suggestion()).dy,
        lessThan(tester.getTopLeft(find.text('Your cities')).dy),
        reason: 'above the favorites',
      );

      await tester.tap(
        find.descendant(of: suggestion(), matching: find.byTooltip('Add')),
      );
      await tester.pumpAndSettle();

      expect(suggestion(), findsNothing);
      expect(favoriteNames(tester), ['Tokyo', 'Berlin']);
      expect(isFavorite(tester, 'Berlin'), isTrue);
      expect(await repository.loadFavorites(), [tokyo, City.berlin]);
    });

    testWidgets('is the one of the device, not of the app', (tester) async {
      await pumpIn(tester, 'America/New_York', [City.berlin], country: 'US');
      expect(tester.widget<DeviceCityTile>(suggestion()).city, newYork);
    });

    testWidgets('changes when the app is opened again after a journey',
        (tester) async {
      await pumpIn(tester, 'Europe/Berlin', [tokyo]);
      expect(tester.widget<DeviceCityTile>(suggestion()).city, City.berlin);

      tester.platformDispatcher.localeTestValue = const Locale('en', 'JP');
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      expect(suggestion(), findsNothing);
    });

    testWidgets('is not guessed in another country than the device\'s',
        (tester) async {
      await pumpIn(tester, 'Europe/Berlin', [tokyo], country: 'US');
      expect(suggestion(), findsNothing);
    });

    testWidgets('is not suggested if it is a favorite', (tester) async {
      await pumpIn(tester, 'Europe/Berlin', [City.berlin, tokyo]);
      expect(suggestion(), findsNothing);
    });

    testWidgets('is not suggested once it is checked in the list',
        (tester) async {
      await pumpIn(tester, 'Europe/Berlin', [tokyo]);

      await tester.tap(find.widgetWithText(CheckboxListTile, 'Berlin'));
      await tester.pumpAndSettle();
      expect(suggestion(), findsNothing);

      await tester.tap(find.widgetWithText(CheckboxListTile, 'Berlin'));
      await tester.pumpAndSettle();
      expect(suggestion(), findsOneWidget);
    });

    testWidgets('is not suggested if no city matches', (tester) async {
      await pumpIn(tester, 'Asia/Kolkata', [tokyo]);
      expect(suggestion(), findsNothing);
    });

    testWidgets('is not suggested while searching or on the map',
        (tester) async {
      await pumpIn(tester, 'Europe/Berlin', [tokyo]);

      await tester.enterText(find.byType(TextField), 'ber');
      await tester.pump();
      expect(suggestion(), findsNothing);
      expect(find.text('Berlin'), findsOneWidget);

      await tester.enterText(find.byType(TextField), '');
      await tester.pump();
      expect(suggestion(), findsOneWidget);

      await tester.tap(find.byIcon(Icons.map_outlined));
      await tester.pumpAndSettle();
      expect(suggestion(), findsNothing);
    });
  });

  group('labeled custom cities and city tile polish', () {
    testWidgets('a labeled custom city can be edited and deleted cleanly',
        (tester) async {
      final custom = const City(
        name: 'Cabin',
        country: 'Germany',
        timeZone: 'Europe/Berlin',
        flag: 'de.webp',
        utc: '+02:00',
        weatherZone: 'Cabin, Germany',
        isCustom: true,
      );
      SharedPreferences.setMockInitialValues({
        CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
      });
      final repository = FakeCityRepository();
      // Restored favorite carries a custom label, so the tile holds a distinct
      // instance from _cities.
      await repository.saveFavorites([City.berlin, custom.withLabel('Retreat')]);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);

      await tester.tap(find.byType(PopupMenuButton<String>));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Edit'));
      await tester.pumpAndSettle();
      await tester.enterText(
          find.widgetWithText(TextField, 'City name'), 'Chalet');
      await tester.tap(saveButton);
      await tester.pumpAndSettle();

      expect(await repository.loadCustomCities(), hasLength(1));
      expect((await repository.loadCustomCities()).single.name, 'Chalet');
      expect(favoriteNames(tester), ['Berlin', 'Chalet']);

      // Re-label in storage, reload, and delete via tile menu.
      final chalet = (await repository.loadCustomCities()).single;
      await repository.saveFavorites([City.berlin, chalet.withLabel('Alps')]);
      await pumpPage(tester, LocationPage(key: UniqueKey()),
          settings: await loadSettings(), cities: repository);

      await tester.tap(find.byType(PopupMenuButton<String>));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Delete'));
      await tester.pumpAndSettle();

      expect(await repository.loadCustomCities(), isEmpty);
      expect(await repository.loadFavorites(), [City.berlin]);
      expect(find.text('Alps'), findsNothing);
    });

    testWidgets(
        'editing a non-favorite custom city into a favorite updates it in place',
        (tester) async {
      const fav = City(
        name: 'Home',
        country: 'Japan',
        timeZone: 'Asia/Tokyo',
        flag: '',
        utc: '+09:00',
        weatherZone: 'Home',
        isCustom: true,
      );
      const other = City(
        name: 'Office',
        country: 'Japan',
        timeZone: 'Asia/Tokyo',
        flag: 'jp.webp',
        utc: '+09:00',
        weatherZone: 'Office, Japan',
        isCustom: true,
      );
      SharedPreferences.setMockInitialValues({
        CityRepository.customCitiesKey:
            jsonEncode([fav.toJson(), other.toJson()]),
      });
      final repository = FakeCityRepository();
      await repository.saveFavorites([fav.withLabel('My Home'), City.berlin]);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);

      // Edit the non-favorite "Office" so it collides with "Home".
      await tester.tap(find.byType(PopupMenuButton<String>).last);
      await tester.pumpAndSettle();
      await tester.tap(find.text('Edit'));
      await tester.pumpAndSettle();
      await tester.enterText(
          find.widgetWithText(TextField, 'City name'), 'Home');
      await tester.tap(saveButton);
      await tester.pumpAndSettle();

      final favorites = await repository.loadFavorites();
      expect(favorites, [fav, City.berlin]);
      expect(favorites.first.flag, 'jp.webp');
      expect(favorites.first.label, 'My Home',
          reason: 'existing favorite label is preserved');
    });

    testWidgets('same-name cities in different countries do not share cache key',
        (tester) async {
      const hyderabadIn = City(
        name: 'Hyderabad',
        country: 'India',
        timeZone: 'Asia/Kolkata',
        flag: 'in.webp',
        utc: '+05:30',
        weatherZone: 'Hyderabad',
      );
      const hyderabadPk = City(
        name: 'Hyderabad',
        country: 'Pakistan',
        timeZone: 'Asia/Karachi',
        flag: 'pk.webp',
        utc: '+05:00',
        weatherZone: 'Hyderabad',
      );
      final repository = FakeCityRepository([hyderabadIn, hyderabadPk]);
      await repository.saveFavorites([hyderabadIn, hyderabadPk]);
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings(), cities: repository);

      // Rename the first Hyderabad (India) -> 'Work'.
      await tester.tap(find
          .descendant(
            of: find.byType(FavoriteTile),
            matching: find.text('Hyderabad'),
          )
          .first);
      await tester.pumpAndSettle();
      await tester.enterText(
          find.descendant(
            of: find.byType(AlertDialog),
            matching: find.byType(TextField),
          ),
          'Work');
      await tester.tap(find.text('OK'));
      await tester.pumpAndSettle();

      // Clear first and rename the second Hyderabad (Pakistan) -> 'Work'.
      await tester.tap(find
          .descendant(
            of: find.byType(FavoriteTile),
            matching: find.text('Work'),
          )
          .first);
      await tester.pumpAndSettle();
      await tester.enterText(
          find.descendant(
            of: find.byType(AlertDialog),
            matching: find.byType(TextField),
          ),
          '');
      await tester.tap(find.text('OK'));
      await tester.pumpAndSettle();

      await tester.tap(find
          .descendant(
            of: find.byType(FavoriteTile),
            matching: find.text('Hyderabad'),
          )
          .last);
      await tester.pumpAndSettle();
      await tester.enterText(
          find.descendant(
            of: find.byType(AlertDialog),
            matching: find.byType(TextField),
          ),
          'Work');
      await tester.tap(find.text('OK'));
      await tester.pumpAndSettle();

      final tiles = tester.widgetList<CityTile>(find.byType(CityTile)).toList();
      final pkTile = tiles.singleWhere((t) => t.city.country == 'Pakistan');
      final inTile = tiles.singleWhere((t) => t.city.country == 'India');
      expect(pkTile.city.label, 'Work');
      expect(inTile.city.label, isNull);
    });

    testWidgets('screen readers can open the menu of a custom city',
        (tester) async {
      final semantics = tester.ensureSemantics();
      const custom = City(
        name: 'Cabin',
        country: 'Germany',
        timeZone: 'Europe/Berlin',
        flag: 'de.webp',
        utc: '+02:00',
        weatherZone: 'Cabin, Germany',
        isCustom: true,
      );
      SharedPreferences.setMockInitialValues({
        CityRepository.customCitiesKey: jsonEncode([custom.toJson()]),
      });
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings());

      tester.semantics.tap(find.semantics.byPredicate(
        // One merged into the check box of the city is out of reach.
        (node) => node.tooltip == 'Show menu' && !node.isMergedIntoParent,
      ));
      await tester.pumpAndSettle();

      expect(find.text('Delete'), findsOneWidget);
      semantics.dispose();
    });

    testWidgets('the keyboard stays closed after the sort menu',
        (tester) async {
      SharedPreferences.setMockInitialValues({});
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings());
      await tester.tap(find.byType(TextField));
      await tester.pumpAndSettle();
      expect(tester.testTextInput.isVisible, isTrue);
      // Like the back button of Android, which leaves the focus.
      tester.testTextInput.hide();

      await tester.tap(find.byIcon(Icons.sort));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Country'));
      await tester.pumpAndSettle();

      expect(tester.testTextInput.isVisible, isFalse);
    });

    testWidgets('drag handle has accessible label and 48dp hit target',
        (tester) async {
      final semantics = tester.ensureSemantics();
      SharedPreferences.setMockInitialValues({});
      await pumpPage(tester, const LocationPage(),
          settings: await loadSettings());

      final listener = find.byType(ReorderableDragStartListener);
      expect(tester.getSize(listener).width, greaterThanOrEqualTo(48));
      expect(tester.getSize(listener).height, greaterThanOrEqualTo(48));
      expect(find.byTooltip('Drag to reorder'), findsOneWidget);
      expect(find.bySemanticsLabel(RegExp('Drag to reorder')), findsOneWidget);
      semantics.dispose();
    });

    testWidgets('cityFlag falls back to star icon for unknown flag asset',
        (tester) async {
      const unknownFlag = City(
        name: 'Nowhere',
        country: '',
        timeZone: 'UTC',
        flag: 'nonexistent_flag.webp',
        utc: '+00:00',
        weatherZone: 'Nowhere',
        isCustom: true,
      );
      await tester.pumpWidget(MaterialApp(home: Scaffold(body: cityFlag(unknownFlag))));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.byIcon(Icons.star_rounded), findsOneWidget);
    });
  });
}
