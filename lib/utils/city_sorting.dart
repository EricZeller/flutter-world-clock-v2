import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/search.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

enum CitySort { city, country, utc, continent }

/// Sorts cities with custom cities always listed first. Names are compared
/// ignoring case and diacritics, cities and countries by their names in the
/// language of [names], UTC offsets as they are at [now].
List<City> sortCities(
  Iterable<City> cities,
  CitySort sort, [
  PlaceNames names = PlaceNames.english,
  DateTime? now,
]) {
  final instant = now ?? DateTime.now();
  final offsets = <String, Duration>{};
  Duration offset(City city) =>
      offsets[city.timeZone] ??= utcOffsetOf(city.timeZone, now: instant);
  int byName(City a, City b) =>
      compareNames(names.cityName(a), names.cityName(b));
  int compare(City a, City b) => switch (sort) {
        CitySort.city => byName(a, b),
        CitySort.country => switch (
              compareNames(names.country(a), names.country(b))) {
            0 => byName(a, b),
            final result => result,
          },
        CitySort.utc => switch (offset(a).compareTo(offset(b))) {
            0 => byName(a, b),
            final result => result,
          },
        CitySort.continent => switch (a.timeZone.compareTo(b.timeZone)) {
            0 => byName(a, b),
            final result => result,
          },
      };

  return cities.toList()
    ..sort((a, b) {
      if (a.isCustom != b.isCustom) return a.isCustom ? -1 : 1;
      return compare(a, b);
    });
}

/// Search over name, country, time zone and UTC offset that ignores case
/// and diacritics. Cities are found by their names and countries in English
/// and in the language of [names], see [PlaceNames.searchText].
List<City> filterCities(
  Iterable<City> cities,
  String query, [
  PlaceNames names = PlaceNames.english,
]) {
  if (query.trim().isEmpty) return cities.toList();
  return cities
      .where((city) => matchesSearch(names.searchText(city), query))
      .toList();
}
