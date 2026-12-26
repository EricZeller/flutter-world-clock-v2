import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_platform_interface.dart';
import 'package:shared_preferences_platform_interface/types.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/city_repository.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const custom = City(
    name: 'Zuhause',
    country: '',
    timeZone: 'Europe/Berlin',
    flag: '',
    utc: '+02:00',
    weatherZone: 'Zuhause',
    isCustom: true,
  );

  late CityRepository repository;

  setUp(() {
    SharedPreferences.setMockInitialValues({});
    repository = CityRepository();
  });

  test('loads the bundled cities', () async {
    final cities = await repository.loadAllCities();

    expect(cities.length, greaterThan(100));
    expect(cities, contains(City.berlin));
    expect(cities.where((city) => city.isCustom), isEmpty);
  });

  test('loads the time zones of the countries once', () async {
    final zones = await repository.loadCountryZones();

    final canada = zones['ca']!;
    final vancouver = canada.singleWhere(
      (zone) => zone.timeZone == 'America/Vancouver',
    );
    expect(vancouver.comment, 'MST - BC (most areas)');
    expect(vancouver.latitude, closeTo(49.27, 0.01));
    expect(vancouver.longitude, closeTo(-123.12, 0.01));
    expect(canada.map((zone) => zone.timeZone), contains('America/Toronto'));
    expect(zones['jp']!.single.timeZone, 'Asia/Tokyo');
    expect(zones['jp']!.single.comment, isEmpty);
    expect(identical(await repository.loadCountryZones(), zones), isTrue);
  });

  test('every bundled city has a bundled flag image', () async {
    final cities = await repository.loadAllCities();
    final missing = <String>[];
    for (final city in [City.berlin, ...cities]) {
      // assets/flags/ is bundled as a whole directory (see pubspec.yaml).
      if (city.flag.isEmpty) continue;
      if (!File('assets/flags/${city.flag}').existsSync()) {
        missing.add('${city.name} (${city.flag})');
      }
    }
    expect(missing, isEmpty);
  });

  test('every bundled flag image belongs to a bundled city', () async {
    // A flag without a city is a country the app lacks, like the
    // Philippines of issue #61 were.
    final cities = await repository.loadAllCities();
    final flags = {for (final city in cities) city.flag};
    final unused = [
      for (final file in Directory('assets/flags').listSync())
        if (file is File &&
            file.path.endsWith('.webp') &&
            !flags.contains(file.uri.pathSegments.last))
          file.uri.pathSegments.last,
    ]..sort();
    expect(unused, isEmpty);
  });

  test('maps PNG flags stored by older versions to the bundled WebP', () async {
    // Cities saved before the flags were converted to WebP reference the
    // former PNG files.
    final legacyBerlin = {...City.berlin.toJson(), 'flag': 'de.png'};
    final legacyCustom = {...custom.toJson(), 'flag': 'jp.png'};
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: jsonEncode([legacyBerlin, legacyCustom]),
      CityRepository.selectedCityKey: jsonEncode(legacyBerlin),
      CityRepository.customCitiesKey: jsonEncode([legacyCustom]),
      CityRepository.widgetCitiesKey: jsonEncode({'3': legacyCustom}),
    });

    final favorites = await repository.loadFavorites();
    expect(favorites.map((city) => city.flag), ['de.webp', 'jp.webp']);
    expect((await repository.loadSelectedCity())!.flag, 'de.webp');
    expect((await repository.loadCustomCities()).single.flag, 'jp.webp');
    expect((await repository.loadWidgetCities())[3]!.flag, 'jp.webp');
    for (final flag in ['de.webp', 'jp.webp']) {
      expect(File('assets/flags/$flag').existsSync(), isTrue);
    }

    // Saving them again stores the new file names.
    await repository.saveFavorites(favorites);
    final prefs = await SharedPreferences.getInstance();
    expect(
      prefs.getString(CityRepository.favoritesKey),
      isNot(contains('.png')),
    );
  });

  test('loads stored bundled cities with the current bundled data', () async {
    // Versions before the fix of the offsets stored Chicago at UTC-06:00.
    final chicago = (await repository.loadBundledCities()).singleWhere(
      (city) => city.name == 'Chicago',
    );
    expect(chicago.utc, '-05:00');
    final stale = {...chicago.toJson(), 'utc': '-06:00', 'flag': 'us.png'};
    final staleCustom = {...custom.toJson(), 'utc': '+05:00'};
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: jsonEncode([stale, staleCustom]),
      CityRepository.selectedCityKey: jsonEncode(stale),
      CityRepository.widgetCitiesKey: jsonEncode({
        '3': stale,
        '4': staleCustom,
      }),
    });

    final favorites = await repository.loadFavorites();
    expect(favorites.map((city) => city.utc), ['-05:00', '+05:00']);
    expect(identical(favorites.first, chicago), isTrue);
    expect(favorites.first.flag, 'us.webp');
    expect((await repository.loadSelectedCity())!.utc, '-05:00');
    final widgetCities = await repository.loadWidgetCities();
    expect(widgetCities[3]!.utc, '-05:00');
    // Custom cities are the user's own data and stay as stored.
    expect(widgetCities[4]!.utc, '+05:00');
    expect(favorites.last.isCustom, isTrue);
  });

  test('a city keeps the name the user gave it with the current data',
      () async {
    final chicago = (await repository.loadBundledCities()).singleWhere(
      (city) => city.name == 'Chicago',
    );
    final stale = {...chicago.toJson(), 'utc': '-06:00', 'label': 'Mama'};
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: jsonEncode([stale]),
      CityRepository.widgetCitiesKey: jsonEncode({'3': stale}),
    });

    for (final city in [
      (await repository.loadFavorites()).single,
      (await repository.loadWidgetCities())[3]!,
      (await repository.resolveCities([City.fromJson(stale)])).single,
    ]) {
      expect(city.label, 'Mama');
      expect(city.utc, '-05:00');
      expect(city.population, chicago.population);
    }
    expect(chicago.label, isNull);
  });

  test('keeps stored cities that are no longer bundled', () async {
    const gone = City(
      name: 'Atlantis',
      country: 'Nowhere',
      timeZone: 'Etc/UTC',
      flag: '',
      utc: '+00:00',
      weatherZone: 'Atlantis',
    );
    await repository.saveFavorites([gone]);

    final favorites = await repository.loadFavorites();
    expect(favorites.single, gone);
    expect(favorites.single.utc, '+00:00');
  });

  test('appends saved custom cities to the bundled ones', () async {
    await repository.saveCustomCities([custom]);

    final cities = await repository.loadAllCities();

    expect(cities.last, custom);
    expect(await repository.loadCustomCities(), [custom]);
  });

  test('stores and restores the selected city', () async {
    expect(await repository.loadSelectedCity(), isNull);

    await repository.saveFavorites([custom, City.berlin]);

    expect(await repository.loadSelectedCity(), custom);
  });

  test('one unreadable city does not take the others with it', () async {
    final cities =
        jsonEncode([City.berlin.toJson(), {'name': 1}, 'x', custom.toJson()]);
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: cities,
      CityRepository.customCitiesKey: cities,
      CityRepository.widgetCitiesKey: jsonEncode({
        '3': City.berlin.toJson(),
        '4': {'name': 1},
        'x': custom.toJson(),
        '5': custom.toJson(),
      }),
    });

    expect(await repository.loadFavorites(), [City.berlin, custom]);
    expect(await repository.loadCustomCities(), [City.berlin, custom]);
    expect(await repository.loadWidgetCities(), {3: City.berlin, 5: custom});
  });

  test('favorites saved while the preferences are read again stay', () async {
    SharedPreferences.setMockInitialValues({});
    await repository.saveFavorites([City.berlin]);
    final store = _SlowStore(await SharedPreferencesStorePlatform.instance
        .getAllWithParameters(GetAllParameters(
            filter: PreferencesFilter(prefix: 'flutter.'))));
    SharedPreferencesStorePlatform.instance = store;

    await Future.wait([
      repository.loadWidgetCities(),
      repository.saveFavorites([City.berlin, custom]),
    ]);

    expect(await repository.loadFavorites(), [City.berlin, custom]);
  });

  test('ignores broken stored data', () async {
    SharedPreferences.setMockInitialValues({
      CityRepository.selectedCityKey: '{not json',
      CityRepository.customCitiesKey: '[{"name": 1}]',
    });

    expect(await repository.loadSelectedCity(), isNull);
    expect(await repository.loadCustomCities(), isEmpty);
  });

  test('ignores stored values of the wrong type', () async {
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: 42,
      CityRepository.customCitiesKey: true,
      CityRepository.widgetCitiesKey: 3.14,
      CityRepository.currentIndexKey: '2',
      CityRepository.selectedCityKey: 99,
    });

    expect(await repository.loadFavorites(), [City.berlin]);
    expect(await repository.loadCustomCities(), isEmpty);
    expect(await repository.loadWidgetCities(), isEmpty);
    expect(await repository.loadCurrentIndex(), 0);
    expect(await repository.loadSelectedCity(), isNull);
  });

  group('favorites', () {
    test('start with Berlin on a fresh install', () async {
      final favorites = await repository.loadFavorites();
      expect(favorites, [City.berlin]);
      expect(favorites.single.latitude, closeTo(52.5, 0.1),
          reason: 'for the sun times without a connection');
    });

    test('take over the single city of older versions', () async {
      SharedPreferences.setMockInitialValues({
        CityRepository.selectedCityKey: jsonEncode(custom.toJson()),
      });

      expect(await repository.loadFavorites(), [custom]);
    });

    test('are stored in order and keep the first as selection', () async {
      await repository.saveFavorites([custom, City.berlin]);

      expect(await repository.loadFavorites(), [custom, City.berlin]);
      expect(await repository.loadSelectedCity(), custom);
    });

    test('ignore duplicates and fall back on broken data', () async {
      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey: jsonEncode([
          City.berlin.toJson(),
          custom.toJson(),
          City.berlin.toJson(),
        ]),
      });
      expect(await repository.loadFavorites(), [City.berlin, custom]);

      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey: '[]',
        CityRepository.selectedCityKey: jsonEncode(custom.toJson()),
      });
      expect(await repository.loadFavorites(), [custom]);
    });

    test('remember the city shown last', () async {
      expect(await repository.loadCurrentIndex(), 0);
      await repository.saveCurrentIndex(2);
      expect(await repository.loadCurrentIndex(), 2);
    });
  });

  group('widget cities', () {
    test('are stored per widget and can be removed', () async {
      expect(await repository.loadWidgetCities(), isEmpty);

      await repository.saveWidgetCity(7, custom);
      await repository.saveWidgetCity(9, City.berlin);
      await repository.saveWidgetCity(7, City.berlin);
      expect(await repository.loadWidgetCities(), {
        7: City.berlin,
        9: City.berlin,
      });

      await repository.removeWidgetCities([9, 42]);
      expect(await repository.loadWidgetCities(), {7: City.berlin});
    });

    test('follow an edited or deleted custom city', () async {
      const renamed = City(
        name: 'Daheim',
        country: '',
        timeZone: 'Asia/Tokyo',
        flag: '',
        utc: '+09:00',
        weatherZone: 'Daheim',
        isCustom: true,
      );
      await repository.saveWidgetCity(7, custom);
      await repository.saveWidgetCity(8, custom);
      await repository.saveWidgetCity(9, City.berlin);

      await repository.replaceWidgetCity(custom, renamed);
      expect(await repository.loadWidgetCities(), {
        7: renamed,
        8: renamed,
        9: City.berlin,
      });

      await repository.replaceWidgetCity(renamed, null);
      expect(await repository.loadWidgetCities(), {9: City.berlin});
    });

    test('do not lose concurrent changes', () async {
      await repository.saveWidgetCity(1, custom);

      await Future.wait([
        repository.saveWidgetCity(7, custom),
        repository.saveWidgetCity(8, City.berlin),
        repository.removeWidgetCities([1]),
        repository.replaceWidgetCity(custom, City.berlin),
      ]);

      expect(await repository.loadWidgetCities(), {
        7: City.berlin,
        8: City.berlin,
      });
    });

    test('ignore broken data', () async {
      SharedPreferences.setMockInitialValues({
        CityRepository.widgetCitiesKey: '{"x": 1}',
      });

      expect(await repository.loadWidgetCities(), isEmpty);
    });

    test('include those saved by another instance of the app', () async {
      expect(await repository.loadWidgetCities(), isEmpty);

      // Android runs the widget configuration in a second instance, which
      // writes to the platform behind this instance's cache.
      await SharedPreferencesStorePlatform.instance.setValue(
        'String',
        'flutter.${CityRepository.widgetCitiesKey}',
        jsonEncode({'5': custom.toJson()}),
      );

      expect(await repository.loadWidgetCities(), {5: custom});
    });
  });
}

/// Answers one call after the other, each after a moment, as Android does.
class _SlowStore extends InMemorySharedPreferencesStore {
  _SlowStore(super.data) : super.withData();

  Future<void> _turn = Future.value();

  Future<T> _inTurn<T>(Future<T> Function() action) {
    final result = _turn.then((_) async {
      final value = await action();
      await Future<void>.delayed(const Duration(milliseconds: 5));
      return value;
    });
    _turn = result.then((_) {});
    return result;
  }

  @override
  Future<Map<String, Object>> getAllWithParameters(
          GetAllParameters parameters) =>
      _inTurn(() => super.getAllWithParameters(parameters));

  @override
  Future<bool> setValue(String valueType, String key, Object value) =>
      _inTurn(() => super.setValue(valueType, key, value));
}
