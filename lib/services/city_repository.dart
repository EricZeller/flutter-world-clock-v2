import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';

/// Loads the bundled city list and persists custom cities and the favorites.
class CityRepository {
  CityRepository({AssetBundle? bundle}) : _bundle = bundle ?? rootBundle;

  /// The single city of versions before 1.11; kept equal to the first
  /// favorite so a downgrade still finds a city.
  static const selectedCityKey = 'selectedOption';
  static const customCitiesKey = 'customCities';
  static const favoritesKey = 'favoriteCities';
  static const currentIndexKey = 'currentCityIndex';
  static const widgetCitiesKey = 'widgetCities';

  final AssetBundle _bundle;

  Future<List<City>> loadAllCities() async =>
      [...await loadBundledCities(), ...await loadCustomCities()];

  /// The cities shipped with the app. Loaded once.
  Future<List<City>> loadBundledCities() =>
      _bundledCities ??= _loadBundledCities();

  Future<List<City>> _loadBundledCities() async {
    try {
      // Cached here rather than in the bundle, which would keep the string.
      // Decoded here rather than by loadString, which hands a file this
      // big to an isolate; one that never finishes in widget tests.
      final data = await _bundle.load(citiesAsset);
      final response = utf8.decode(
        data.buffer.asUint8List(data.offsetInBytes, data.lengthInBytes),
      );
      return [
        for (final city in json.decode(response) as List)
          City.fromJson(city as Map<String, dynamic>),
      ];
    } catch (_) {
      // Try again next time.
      _bundledCities = null;
      rethrow;
    }
  }

  static const citiesAsset = 'assets/data/cities.json';
  Future<List<City>>? _bundledCities;
  Future<Map<City, City>>? _bundledByIdentity;

  /// Replaces stored copies of bundled cities by their current bundled
  /// version, so fixes to the city list (e.g. a corrected UTC offset) reach
  /// favorites and widget cities saved by older versions. They keep the name
  /// the user gave them. Custom cities and cities that are no longer bundled
  /// stay as stored.
  Future<City Function(City)> _resolver() async {
    final Map<City, City> bundled;
    try {
      bundled = await (_bundledByIdentity ??= loadBundledCities()
          .then((cities) => {for (final city in cities) city: city}));
    } catch (error) {
      _bundledByIdentity = null;
      debugPrint('Could not load $citiesAsset: $error');
      return (City city) => city;
    }
    return (City city) {
      final current = city.isCustom ? null : bundled[city];
      if (current == null) return city;
      return city.label == null ? current : current.withLabel(city.label);
    };
  }

  /// Replaces bundled cities in [cities] with their current bundled version,
  /// deduplicating while keeping order.
  Future<List<City>> resolveCities(Iterable<City> cities) async {
    final resolve = await _resolver();
    return cities.map(resolve).toSet().toList();
  }

  /// The time zones of each country by ISO code, from the tz database.
  /// Loaded once, when the first custom city dialog opens.
  Future<Map<String, List<CountryZone>>> loadCountryZones() =>
      _countryZones ??= _bundle
          .loadString(countryZonesAsset)
          .then(CountryZone.parseAll)
          .catchError((Object error) {
            // The dialog still offers the zones of the bundled cities.
            debugPrint('Could not load $countryZonesAsset: $error');
            return <String, List<CountryZone>>{};
          });

  static const countryZonesAsset = 'assets/data/country_zones.json';
  Future<Map<String, List<CountryZone>>>? _countryZones;

  static String? _readString(SharedPreferences prefs, String key) =>
      switch (prefs.get(key)) {
        final String value => value,
        _ => null,
      };

  static int? _readInt(SharedPreferences prefs, String key) =>
      switch (prefs.get(key)) {
        final int value => value,
        _ => null,
      };

  Future<List<City>> loadCustomCities() async {
    final prefs = await SharedPreferences.getInstance();
    return _decodeCities(_readString(prefs, customCitiesKey));
  }

  /// The cities of a stored list. One that cannot be read is left out, so it
  /// does not take the others with it.
  static List<City> _decodeCities(String? stored) {
    if (stored == null) return [];
    final Object? list;
    try {
      list = jsonDecode(stored);
    } on FormatException catch (e) {
      debugPrint('Could not read the stored cities: $e');
      return [];
    }
    return [
      if (list is List)
        for (final json in list) ?_decodeCity(json),
    ];
  }

  static City? _decodeCity(Object? json) {
    try {
      return City.fromJson(json as Map<String, dynamic>);
    } catch (e) {
      debugPrint('Could not read a stored city: $e');
      return null;
    }
  }

  /// Returns `false` if the platform could not store them.
  Future<bool> saveCustomCities(Iterable<City> cities) =>
      _store((prefs) => prefs.setString(
            customCitiesKey,
            jsonEncode(cities.map((city) => city.toJson()).toList()),
          ));

  /// The cities shown on the home screen, never empty. Older versions stored
  /// a single city, which becomes the first favorite.
  Future<List<City>> loadFavorites() async {
    final prefs = await SharedPreferences.getInstance();
    final favorites = await resolveCities(
      _decodeCities(_readString(prefs, favoritesKey)),
    );
    if (favorites.isNotEmpty) return favorites;
    return [await loadSelectedCity() ?? (await _resolver())(City.berlin)];
  }

  /// Returns `false` if the platform could not store them.
  Future<bool> saveFavorites(List<City> favorites) {
    assert(favorites.isNotEmpty, 'at least one city must stay');
    return _store((prefs) async {
      final stored = await prefs.setString(
        favoritesKey,
        jsonEncode(favorites.map((city) => city.toJson()).toList()),
      );
      return await prefs.setString(
              selectedCityKey, jsonEncode(favorites.first.toJson())) &&
          stored;
    });
  }

  // One after another: a reload that began before a save would bring the old
  // value back from the platform.
  Future<void> _storing = Future.value();

  Future<T> _store<T>(Future<T> Function(SharedPreferences prefs) action) {
    final result = _storing
        .then((_) async => action(await SharedPreferences.getInstance()));
    _storing = result.then((_) {}, onError: (_) {});
    return result;
  }

  /// Index of the favorite shown last on the home screen.
  Future<int> loadCurrentIndex() async {
    final prefs = await SharedPreferences.getInstance();
    return _readInt(prefs, currentIndexKey) ?? 0;
  }

  /// Returns `false` if the platform could not store it.
  Future<bool> saveCurrentIndex(int index) =>
      _store((prefs) => prefs.setInt(currentIndexKey, index));

  /// Cities of home screen widgets that were given their own city, by
  /// Android widget ID. Other widgets show the first favorite.
  Future<Map<int, City>> loadWidgetCities() async {
    final stored = await _store((prefs) async {
      // Android configures a widget in a second instance of the app, whose
      // writes this instance's cached preferences would not see.
      await prefs.reload();
      return _readString(prefs, widgetCitiesKey);
    });
    if (stored == null) return {};
    final Object? cities;
    try {
      cities = jsonDecode(stored);
    } on FormatException catch (e) {
      debugPrint('Could not read the cities of the widgets: $e');
      return {};
    }
    final resolve = await _resolver();
    return {
      if (cities is Map<String, dynamic>)
        for (final MapEntry(:key, :value) in cities.entries)
          if ((int.tryParse(key), _decodeCity(value))
              case (final id?, final city?))
            id: resolve(city),
    };
  }

  Future<void> saveWidgetCity(int widgetId, City city) =>
      _updateWidgetCities((cities) => {...cities, widgetId: city});

  Future<void> removeWidgetCities(Iterable<int> widgetIds) =>
      _updateWidgetCities(
          (cities) => cities..removeWhere((id, _) => widgetIds.contains(id)));

  /// Gives widgets that show [city] its edited version [replacement], or
  /// without one returns them to the first favorite.
  Future<void> replaceWidgetCity(City city, City? replacement) =>
      _updateWidgetCities((cities) {
        final ids = [
          for (final MapEntry(:key, :value) in cities.entries)
            if (value == city) key,
        ];
        if (ids.isEmpty) return null;
        for (final id in ids) {
          if (replacement == null) {
            cities.remove(id);
          } else {
            cities[id] = replacement;
          }
        }
        return cities;
      });

  // Changes run one after another, so concurrent changes do not read the
  // same old map and overwrite each other.
  Future<void> _widgetCitiesChange = Future.value();

  /// Stores what [update] makes of the stored widget cities; `null` keeps
  /// them unchanged.
  Future<void> _updateWidgetCities(
      Map<int, City>? Function(Map<int, City> cities) update) {
    final change = _widgetCitiesChange.then((_) async {
      final updated = update(await loadWidgetCities());
      if (updated != null) await _saveWidgetCities(updated);
    });
    _widgetCitiesChange = change.catchError((_) {});
    return change;
  }

  Future<void> _saveWidgetCities(Map<int, City> cities) =>
      _store((prefs) => prefs.setString(widgetCitiesKey, jsonEncode({
            for (final MapEntry(:key, :value) in cities.entries)
              '$key': value.toJson(),
          })));

  /// Returns the stored selection, or `null` if there is none or it is broken.
  Future<City?> loadSelectedCity() async {
    final prefs = await SharedPreferences.getInstance();
    final stored = _readString(prefs, selectedCityKey);
    if (stored == null) return null;
    try {
      final city = City.fromJson(jsonDecode(stored) as Map<String, dynamic>);
      return (await _resolver())(city);
    } catch (_) {
      return null;
    }
  }
}
