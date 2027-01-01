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

/// Search over name, country, time zone and UTC offset at [now] that ignores
/// case and diacritics. Cities are found by their names and countries in
/// English and in the language of [names], see [PlaceNames.searchText], and
/// by offsets such as `+1`, `UTC-05:00` or `gmt+5:30`.
List<City> filterCities(
  Iterable<City> cities,
  String query, [
  PlaceNames names = PlaceNames.english,
  DateTime? now,
]) {
  if (query.trim().isEmpty) return cities.toList();
  final match = _offsetInQuery.firstMatch(query);
  final offset = match == null ? null : _offsetOf(match);
  final text = offset == null
      ? query
      : query.replaceRange(match!.start, match.end, ' ');
  final instant = offset == null ? null : (now ?? DateTime.now());
  final offsets = <String, Duration>{};
  return cities
      .where((city) =>
          (offset == null ||
              (offsets[city.timeZone] ??=
                      utcOffsetOf(city.timeZone, now: instant)) ==
                  offset) &&
          matchesSearch(names.searchText(city), text))
      .toList();
}

final _offsetInQuery = RegExp(
  r'(?<=^|\s|,)(?:(?:utc|gmt)\s*(?<sign1>[+\-\u2212])\s*|(?<sign2>[+\-\u2212]))'
  r'(?<hours>\d{1,2})(?::?(?<minutes>\d{2}))?(?=\s|,|$)'
  r'|(?<=^|\s|,)(?:utc|gmt)(?!\s*[+\-\u2212])(?=\s|,|$)',
  caseSensitive: false,
);

/// The offset in a match of [_offsetInQuery]; UTC alone is none, and an
/// invalid minute count (60 or more) is rejected.
Duration? _offsetOf(RegExpMatch match) {
  final minutes = int.parse(match.namedGroup('minutes') ?? '0');
  if (minutes >= 60) return null;
  final offset = Duration(
    hours: int.parse(match.namedGroup('hours') ?? '0'),
    minutes: minutes,
  );
  final sign = match.namedGroup('sign1') ?? match.namedGroup('sign2');
  return sign == null || sign == '+' ? offset : -offset;
}
