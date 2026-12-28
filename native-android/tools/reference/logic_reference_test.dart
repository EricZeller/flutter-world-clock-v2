// Writes the reference values of times, places, search and sun:
//
//   flutter test native-android/tools/reference/logic_reference_test.dart
//
// See reference.dart.
//
// ignore_for_file: implementation_imports

import 'dart:convert';
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/intl.dart';
import 'package:timezone/src/tzdb.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';
import 'package:world_clock_v2/utils/city_sorting.dart';
import 'package:world_clock_v2/utils/city_sun.dart';
import 'package:world_clock_v2/utils/device_city.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/search.dart';
import 'package:world_clock_v2/utils/sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

import 'reference.dart';

const languages = ['en', 'de', 'es', 'fr', 'pt'];

const citiesAsset = 'assets/data/cities.json';
const placeNamesSource = 'lib/data/place_names.g.dart';

final winter = DateTime.utc(2026, 1, 15, 8, 5, 9);
final summer = DateTime.utc(2026, 7, 1, 12, 34, 56);

/// Zones a device can be in: with and without daylight saving time on both
/// halves of the world, with half hours, with a summer time that is the
/// standard time (Dublin, Casablanca) and on both sides of the date line.
const deviceZones = [
  'Europe/Berlin', 'Europe/London', 'Europe/Dublin', 'Africa/Casablanca', //
  'America/New_York', 'America/Vancouver', 'America/St_Johns', //
  'America/Santiago', 'Asia/Kolkata', 'Asia/Tokyo', 'Australia/Lord_Howe', //
  'Australia/Sydney', 'Pacific/Chatham', 'Pacific/Kiritimati', //
  'Pacific/Pago_Pago',
];

/// Zones with offsets of 30 and 45 minutes, at the date line and with rules
/// that differ from those of their neighbours.
const sampleZones = [
  'America/Havana', 'America/New_York', 'America/St_Johns', //
  'America/Vancouver', 'Africa/Casablanca', 'Asia/Kathmandu', 'Asia/Kolkata',
  'Asia/Tehran', 'Australia/Eucla', 'Australia/Lord_Howe', 'Europe/Berlin', //
  'Europe/Dublin', 'Pacific/Apia', 'Pacific/Chatham', 'Pacific/Kiritimati', //
  'Pacific/Marquesas', 'Pacific/Pago_Pago',
];

void main() {
  final bundled = [
    for (final city in jsonDecode(File(citiesAsset).readAsStringSync()) as List)
      City.fromJson(city as Map<String, dynamic>),
  ];

  setUpAll(() async {
    tz.initializeDatabase(File(timeZoneAsset).readAsBytesSync());
    // Brings the date formats: the running app has them from Flutter, not from
    // the package intl.
    await GlobalMaterialLocalizations.delegate.load(const Locale('en'));
  });

  test('numbers and JSON', () {
    writeReference('logic_dart', {
      'json': [
        for (final source in _jsonSources) [source, _read(source)],
      ],
      'round': [
        for (final value in _roundedNumbers) [_bits(value), '${value.round()}'],
      ],
      'text': [
        for (final value in _writtenNumbers()) [_bits(value), '$value'],
      ],
    });
  });

  test('time zones', () {
    final lines = LineGroups('logic_zones/zones');
    for (final zone in _zoneNames) {
      _zoneLines(zone, 1900, 2100).forEach((line) => lines.add(zone, line));
    }
    final synthetic = tz.LocationDatabase();
    _syntheticZones.forEach(synthetic.add);
    writeReference(
      'logic_zones',
      {
        'samples': {
          for (final zone in sampleZones)
            zone: _zoneLines(zone, 2026, 2027).toList(),
          // Skipped 30 December 2011.
          'Pacific/Apia 2011': _zoneLines('Pacific/Apia', 2011, 2011).toList(),
        },
        'zones': lines.toJson(),
        'synthetic': {
          'data': base64Encode(tzdbSerialize(synthetic)),
          'rules': {
            for (final zone in _syntheticZones)
              zone.name: [
                for (final at in _syntheticInstants) '${zone.timeZone(at)}',
              ],
          },
        },
      },
      inputs: const [timeZoneAsset],
    );
  });

  test('clocks and dates', () {
    final days = LineGroups('logic_time/weeks and days');
    for (
      var day = DateTime.utc(1900);
      day.year <= 2100;
      day = day.add(const Duration(days: 1))
    ) {
      days.add(
        '${day.year}',
        '${_date(day)} ${isoWeekNumber(day)} ${dayOfYear(day)}',
      );
    }
    final differences = LineGroups('logic_time/differences');
    for (final device in deviceZones) {
      for (final instant in _seasons) {
        final now = tz.TZDateTime.from(instant, tz.getLocation(device));
        for (final zone in _zoneNames) {
          final difference = differenceToLocal(zone, now: now);
          differences.add(
            device,
            '${_seconds(instant)} $zone ${formatOffset(difference)}',
          );
        }
      }
    }
    writeReference(
      'logic_time',
      {
        'clocks': {
          for (var minute = 0; minute < 1440; minute += 29)
            _clock(minute): _clockTexts(
              DateTime.utc(2026, 12, 24, 0, minute, minute % 60),
            ),
        },
        'offsets': {
          for (final seconds in _offsetSeconds)
            '$seconds': formatOffset(Duration(seconds: seconds)),
        },
        'listed offsets': {
          for (final zone in _zoneNames)
            zone: [
              for (var year = 2025; year <= 2028; year++)
                listedUtcOffset(zone, now: DateTime.utc(year, 12, 24)),
            ],
        },
        'coordinates': [
          for (final (latitude, longitude) in _coordinates())
            [latitude, longitude, formatCoordinates(latitude, longitude)],
        ],
        'days between': [
          for (final (from, to) in _datePairs)
            [from, to, calendarDaysBetween(_parse(from), _parse(to))],
        ],
        'update times': {
          for (final language in languages)
            language: [
              for (final (time, now) in _updateTimes)
                [
                  time,
                  now,
                  for (final use24hr in [true, false])
                    formatUpdateTime(
                      _parse(time),
                      use24hr: use24hr,
                      locale: language,
                      now: _parse(now),
                    ),
                ],
            ],
        },
        'weeks and days': days.toJson(),
        'differences': differences.toJson(),
      },
      inputs: const [timeZoneAsset],
    );
  });

  test('changes of offsets and differences', () {
    final offsets = LineGroups('logic_changes/offsets');
    for (final zone in _zoneNames) {
      for (final (now, within) in _offsetChangeQuestions(zone)) {
        final next = nextOffsetChange(zone, now: now, within: within);
        if (next == null) continue;
        offsets.add(
          zone,
          '${now.millisecondsSinceEpoch} ${within.inDays} '
          '${next.at.millisecondsSinceEpoch} ${next.change.inSeconds}',
        );
      }
    }
    final starts = LineGroups('logic_changes/starts');
    for (final zone in _zoneNames) {
      for (final now in [winter, summer]) {
        for (final (:at, :offset) in offsetChanges(
          zone,
          now: now,
          within: const Duration(days: 730),
        )) {
          starts.add(
            zone,
            '${now.millisecondsSinceEpoch} ${at.millisecondsSinceEpoch} ${offset.inSeconds}',
          );
        }
      }
    }
    final differences = LineGroups('logic_changes/differences');
    final samples = <String>[];
    for (final device in deviceZones) {
      for (final zone in _zoneNames) {
        for (
          var now = DateTime.utc(2026, 1, 3, 5, 7, 11, 130);
          now.year < 2028;
          now = now.add(const Duration(days: 9, hours: 7))
        ) {
          final next = nextDifferenceChange(
            zone,
            deviceOffset: _offsetsOf(device),
            now: now,
          );
          if (next == null) continue;
          final line =
              '${now.millisecondsSinceEpoch} $zone '
              '${next.at.microsecondsSinceEpoch} ${next.difference.inSeconds}';
          differences.add(device, line);
          if (device == 'Europe/Berlin' && sampleZones.contains(zone)) {
            samples.add(line);
          }
        }
      }
    }
    writeReference(
      'logic_changes',
      {
        'differences to Berlin': samples,
        'offsets': offsets.toJson(),
        'starts': starts.toJson(),
        'differences': differences.toJson(),
      },
      inputs: const [timeZoneAsset],
    );
  });

  test('names of days', () {
    writeReference('logic_dates', {
      for (final language in languages)
        language: {
          for (
            var day = DateTime.utc(2026, 12, 21);
            day.year < 2028;
            day = day.add(const Duration(days: 9))
          )
            _date(day): [
              DateFormat.EEEE(language).format(day),
              DateFormat.MMMd(language).format(day),
              DateFormat('EEE, d. MMM', language).format(day),
            ],
        },
    });
  });

  test('search', () {
    final order = LineGroups('logic_search/order');
    for (final language in languages) {
      final names = PlaceNames(language);
      final sorted = {
        for (final city in bundled) ...[
          city.name, names.name(city), names.country(city), //
          ...names.otherNames(city),
        ],
      }.toList()..sort(compareNames);
      for (final name in sorted) {
        order.add(language, name);
      }
    }
    String character(int code) => String.fromCharCode(code);
    final codes = [
      for (var code = 0; code <= 0x10ffff; code++)
        if (code < 0xd800 || code > 0xdfff) code,
    ];
    writeReference(
      'logic_search',
      {
        // Every character that does not stay as it is.
        'folded': {
          for (final code in codes)
            if (foldForSearch(character(code)) != character(code))
              code.toRadixString(16): foldForSearch(character(code)),
        },
        'folded the German way': {
          for (final code in codes)
            if (foldForSearch(character(code), german: true) case final folded
                when folded != foldForSearch(character(code)))
              code.toRadixString(16): folded,
        },
        'texts': [
          for (final text in _texts)
            [
              text,
              foldForSearch(text),
              foldForSearch(text, german: true),
              searchTextOf([text, '', 'Köln']),
            ],
        ],
        'matches': [
          for (final parts in _searchedTexts)
            for (final query in _wordQueries)
              [parts, query, matchesSearch(searchTextOf(parts), query)],
        ],
        'order': order.toJson(),
      },
      inputs: const [citiesAsset, placeNamesSource],
    );
  });

  test('names of the cities', () {
    Iterable<String> describe(City city) sync* {
      yield '${city.timeZone} ${utcOffsetOf(city.timeZone, now: winter).inSeconds} '
          '${utcOffsetOf(city.timeZone, now: summer).inSeconds}';
      for (final language in languages) {
        final names = PlaceNames(language);
        yield [
          language, names.name(city), names.cityName(city), //
          names.country(city), ...names.otherNames(city),
        ].join('|');
        for (final now in [winter, summer]) {
          yield names.details(city, now: now);
        }
        yield names.searchText(city);
      }
    }

    final lines = LineGroups('logic_cities/cities');
    for (final city in bundled) {
      describe(city).forEach((line) => lines.add(_id(city), line));
    }
    writeReference(
      'logic_cities',
      {
        'samples': {
          for (final city in bundled)
            if (_sampleCities.contains(_id(city)))
              _id(city): describe(city).toList(),
        },
        'other cities': [
          for (final city in _otherCities)
            [city.toJson(), describe(city).toList()],
        ],
        'cities': lines.toJson(),
      },
      inputs: const [timeZoneAsset, citiesAsset, placeNamesSource],
    );
  });

  test('sorted and found cities', () {
    // Custom cities come after the bundled ones, like in the app.
    final cities = [...bundled, ..._otherCities.where((city) => city.isCustom)];
    // By identity, since some of the custom cities are equal.
    final position = Map<City, int>.identity();
    for (final (index, city) in cities.indexed) {
      position[city] = index;
    }
    List<int?> positions(List<City> cities) => [
      for (final city in cities) position[city],
    ];
    writeReference(
      'logic_sorting',
      {
        // The names decide completely, except between cities with the same one.
        for (final (name, sort, now, compared) in [
          ('city', CitySort.city, winter, languages),
          ('country', CitySort.country, winter, languages),
          ('utc in winter', CitySort.utc, winter, ['en', 'de']),
          ('utc in summer', CitySort.utc, summer, ['en', 'de']),
          ('continent', CitySort.continent, winter, ['en', 'de']),
        ])
          name: {
            for (final language in compared)
              language: positions(
                sortCities(cities, sort, PlaceNames(language), now),
              ),
          },
        for (final language in languages)
          'found in $language': {
            for (final query in _cityQueries)
              query: positions(
                filterCities(cities, query, PlaceNames(language), winter),
              ),
          },
        'offsets in summer': {
          for (final query in _offsetQueries)
            query: positions(
              filterCities(cities, query, PlaceNames.english, summer),
            ),
        },
      },
      inputs: const [timeZoneAsset, citiesAsset, placeNamesSource],
    );
  });

  test('sun', () {
    /// Sunrise and sunset in milliseconds from [from] on.
    List<Object?> times(SunTimes? times, DateTime from) => [
      times!.sunrise?.difference(from).inMilliseconds,
      times.sunset?.difference(from).inMilliseconds,
      if (times.sunrise == null || times.sunset == null) times.isPolarDay,
    ];
    writeReference(
      'logic_sun',
      {
        'subsolar points': [
          for (
            var now = DateTime.utc(1999, 12, 31, 23, 59, 59);
            now.year < 2040;
            now = now.add(const Duration(days: 47, hours: 5, seconds: 3601))
          )
            if (subsolarPoint(now) case final sun)
              [
                now.millisecondsSinceEpoch,
                for (final degrees in [sun.latitude, sun.longitude])
                  num.parse(degrees.toStringAsFixed(10)),
              ],
        ],
        // D for day, T for twilight and N for night, city by city.
        'daylight': {
          for (var hour = 0; hour < 8760; hour += 487)
            if (DateTime.utc(2026, 1, 1, hour) case final now)
              '${now.millisecondsSinceEpoch}': [
                for (final city in bundled)
                  switch (daylightAt(_position(city), subsolarPoint(now))) {
                    Daylight.day => 'D',
                    Daylight.twilight => 'T',
                    Daylight.night => 'N',
                  },
              ].join(),
        },
        // N for night and D for day, city by city.
        'nights': {
          for (var hour = 0; hour < 8760; hour += 1461)
            if (DateTime.utc(2026, 1, 1, hour) case final now)
              '${now.millisecondsSinceEpoch}': [
                for (final city in bundled) isNightIn(city, now) ? 'N' : 'D',
              ].join(),
        },
        'days': [for (final day in _sunDays) day.millisecondsSinceEpoch],
        'cities': {
          for (final city in bundled)
            _id(city): [
              for (final day in _sunDays)
                times(citySunTimes(city, now: day), day),
            ],
        },
        // A year in the far north and south, with the days on which the polar
        // day and night begin and end.
        'polar years': {
          for (final (name, zone, point) in _polarPlaces)
            name: [
              zone, point.latitude, point.longitude, //
              [
                for (var day = 1; day <= 365; day++)
                  if (tz.TZDateTime(tz.getLocation(zone), 2026, 1, day, 12)
                      case final noon)
                    times(sunTimes(point, noon), noon),
              ],
            ],
        },
        // All days of a year on which the sun only rises or only sets, by
        // latitude, longitude and day.
        'one of both': {
          for (final latitude in _polarLatitudes)
            for (var longitude = -180; longitude < 180; longitude += 20)
              for (var day = 1; day <= 365; day++)
                if (_solarNoon(day, longitude) case final noon)
                  if (sunTimes((
                        latitude: latitude,
                        longitude: longitude.toDouble(),
                      ), noon)
                      case final sun
                      when (sun.sunrise == null) != (sun.sunset == null))
                    '$latitude $longitude $day': times(sun, noon),
        },
      },
      inputs: const [timeZoneAsset, citiesAsset],
    );
  });

  test('city of the device', () {
    final byCountry = <String, List<City>>{};
    for (final city in bundled) {
      byCountry
          .putIfAbsent(CountryZone.countryCode(city.flag), () => [])
          .add(city);
    }
    final lines = LineGroups('logic_device_city/zones');
    for (final zone in _zoneNames) {
      final offsets = _offsetsOf(zone);
      for (final instant in _deviceInstants) {
        // The app takes the time of the device, which has its year.
        final now = tz.TZDateTime.from(instant, tz.getLocation(zone));
        for (final MapEntry(key: code, value: cities) in byCountry.entries) {
          final city = deviceCity(
            cities,
            countryCode: code.toUpperCase(),
            now: now,
            deviceOffset: offsets,
          );
          if (city == null) continue;
          lines.add(zone, '${_seconds(instant)} $code ${city.name}');
        }
      }
    }
    writeReference(
      'logic_device_city',
      {
        'samples': [
          for (final (zone, code) in _devices)
            [
              zone,
              code,
              deviceCity(
                bundled,
                countryCode: code,
                now: winter,
                deviceOffset: _offsetsOf(zone),
              )?.name,
            ],
        ],
        'zones': lines.toJson(),
      },
      inputs: const [timeZoneAsset, citiesAsset],
    );
  });
}

/// Tells the bundled cities apart in the files.
String _id(City city) => '${city.name}|${CountryZone.countryCode(city.flag)}';

LatLng _position(City city) =>
    (latitude: city.latitude!, longitude: city.longitude!);

const _texts = [
  '', ' ', 'Berlin', 'São Tomé', 'ZÜRICH', 'Zürich', 'Österreich', 'Köln', //
  'KÖLN', 'Straße', 'STRASSE', 'ẞ', 'Œuvre Æther', 'Þórshöfn', 'Reykjavík', //
  'İstanbul', 'ISPARTA', 'Diyarbakır', 'Đà Nẵng Huế', 'Lǚliáng', 'Łódź', //
  "N'Djamena", 'N\u2019Djaména', 'Nuku\u02bbalofa', 'America/New_York', //
  'UTC+05:30', 'UTC-04:00', 'Reyk\u00adja\u00advík', 'Sa\u0303o Tome\u0301', //
  'Zu\u0308rich', 'a\u0300\u036fb\u0370', 'ΑΘΗΝΑΣ', 'Αθήνας', 'ΟΔΟΣ ΟΔΟΣ', //
  'МОСКВА', 'Київ', '東京', 'القاهرة', '😀 \u{10400}', 'a\ud83d', 'tab\there', //
  'no\u00a0break', 'Port-au-Prince', 'ǅ ǈ Ǆ', '①ⅣⓐⒶ', 'Å Å K', 'ﬁn ŉ', //
  'Washington, D.C.', "St. John's", 'Saint-Étienne', 'a,b', 'a, b', '-', '.', //
  '...', ',.-', 'Sankt-Peterburg, UTC-03:00', '–', '۔', '，', //
  'Kingston (Jamaica)', '(USA)', '(St.) Johns', 'a(b)c', '()', '[a]', '（a）',
];

const _searchedTexts = [
  ['São Tomé', 'Sao Tome and Principe', 'Africa/Sao_Tome', 'UTC+00:00'],
  ['Munich', 'München', 'Germany', 'Deutschland', 'Europe/Berlin', 'UTC+01:00'],
  ['Port-au-Prince', 'Haiti', 'America/Port-au-Prince', 'UTC-05:00'],
  ['Washington, D.C.', 'United States', 'America/New_York'],
  ['Jerusalem', 'Israel', 'Asia/Jerusalem'],
  ['Saint Petersburg', 'Sankt Petersburg', 'Russia', 'Europe/Moscow'],
  ["St. John's", 'Antigua and Barbuda', 'America/Antigua'],
  ['Stockholm', 'Schweden', 'Europe/Stockholm'],
  ['Dubai', 'United Arab Emirates', 'Asia/Dubai'],
  ['UK', 'United Kingdom'],
  ['Kyiv', 'Kiew', 'Ukraine', 'Europe/Kiev'],
  ['Bukavu', 'Demokratische Republik Kongo', 'Africa/Lubumbashi'],
  ['Tashkent', 'Taschkent', 'Usbekistan', 'Asia/Tashkent'],
  ['Brussels', 'Brüssel', 'Belgium', 'Belgien', 'Europe/Brussels'],
  ['Kingston (Jamaica)', 'America/Jamaica'],
  <String>[],
];

const _wordQueries = [
  '', '  ', 'sao tome', 'SÃO', 'tomé sao', 'münchen', 'munchen', 'Muenchen', //
  'muenchen munich', 'munich haiti', 'port au prince', 'haiti  port ', 'utc', //
  '+01:00', '-05', 'europe/', 'new_york', 'port_au', 'a', 'zz', '\tport', //
  "'", //
  'usa', 'USA', 'us', 'U.S.', 'u.s.a.', 'uk', 'UAE', 'st', 'St.', 'st johns', //
  'st petersburg', 'saint', 'usa washington', 'dc', 'D.C.', 'New-York', //
  'washington, d.c.', 'port-au-prince', 'port,haiti', '-', '.', ',', ' , ', //
  'united states', 'arab', 'st.stockholm', 'uk uk', //
  '(USA)', '(UK)', '(St.) Johns', 'uae)', '(', ')', '()', 'u(s)a', 'us(a)', //
  'sto', 'ukr', 'usb', 'bruessel', 'brussel', 'kingston jamaica', '(jam', //
  '[usa]', 'st-', 'st,', 'uk/',
];

/// Cities with names in several languages, with diacritics, of countries that
/// are listed under the name of another one, and namesakes.
const _sampleCities = {
  'Berlin|de', 'Munich|de', 'Cologne|de', 'Vienna|at', 'Hong Kong|hk', //
  'São Tomé|st', 'Hyderabad|in', 'Hyderabad|pk', 'Kyiv|ua', 'Łódź|pl', //
  'New York|us', 'Longyearbyen|sj', 'Kathmandu|np', 'Pristina|xk',
};

/// Cities as users make them, also with older versions of the app.
final _otherCities = [
  for (final (name, country, flag, zone, label) in const [
    ('Munich', 'Germany', 'de.webp', 'Europe/Berlin', null),
    ('Munich', 'Bayern', 'de.webp', 'Europe/Berlin', null),
    ('Munich', 'Germany', 'at.webp', 'Europe/Berlin', null),
    ('Zuhause', 'Atlantis', 'xx.webp', 'Europe/Berlin', null),
    ('Zuhause', 'Germany', '', 'Europe/Berlin', null),
    ('Zuhause', '', '', 'Pacific/Chatham', null),
    ('zuhause', '', 'de.webp', 'Asia/Kathmandu', null),
    ('Übersee', 'Österreich', 'AT.png', 'America/St_Johns', null),
    ('Oma', 'Germany', 'DE.webp', 'Europe/Berlin', 'Oma & Opa'),
    ('Oma', 'United States', 'us', 'America/New_York', null),
  ])
    City(
      name: name,
      country: country,
      timeZone: zone,
      flag: flag,
      utc: '+02:00',
      weatherZone: name,
      isCustom: true,
      label: label,
    ),
  for (final (name, country, flag, label) in const [
    ('Munich', 'Germany', 'de.webp', 'Oma'),
    ('Munich', 'Germany', 'de.webp', null),
    ('Munich', 'Germany', 'xx.webp', null),
    ('Atlantis', 'Greece', 'gr.webp', 'Zürich'),
  ])
    City(
      name: name,
      country: country,
      timeZone: 'Europe/Berlin',
      flag: flag,
      utc: '+02:00',
      weatherZone: name,
      label: label,
    ),
];

const _cityQueries = [
  'berlin', 'BERLIN', 'münchen', 'munchen', 'muenchen', 'munich', 'monaco', //
  'köln', 'koeln', 'koln', 'colonia', 'cologne', 'wien', 'vienne', 'viena', //
  'peking', 'pékin', 'beijing', 'moskau', 'mosca', 'londres', 'london', //
  'deutschland', 'germany', 'alemania', 'alemanha', 'allemagne', //
  'österreich', 'oesterreich', 'osterreich', 'autriche', 'united', //
  'united states', 'states united', 'usa', 'vereinigte', 'estados unidos', //
  'são', 'sao', 'sao paulo', 'paulo sao', 'san', 'santiago', 'saint', 'st', //
  "n'djamena", 'ndjamena', 'nukualofa', 'reykjavik', 'lodz', 'łódź', //
  'da nang', 'thanh hoa', 'ürümqi', 'uerumqi', 'urumqi', 'hyderabad', //
  'america/', 'america/new_york', 'new york', 'york new', 'new_york', //
  'europe', 'asia', 'pacific/', 'argentina', 'indiana', //
  'utc', 'utc+01:00', 'utc-05:00', '+01:00', '+05:30', '+05:45', '-04:00', //
  '-03:30', '-02:30', '+14', '05', ':30', ':45', '+13:45', '-', //
  'zuhause', 'oma', 'opa', 'bayern', 'atlantis', 'uebersee', 'a', 'e', 'x', //
  'zz', 'q', 'ß', 'æ', '東京', '_', '/', ',', '.', "'", '1', //
  'de', 'in', 'ch', 'port au', 'port-au-prince', 'port spain', '   berlin  ', //
  'us', 'uk', 'uae', 'u.s.a.', 'washington dc', 'washington, d.c.', //
  'new-york', //
  'berlin, germany', "st. john's", 'st johns', 'st petersburg', 'oma & opa', //
  'gmt', 'gmt+1', '+1 deutschland', 'deutschland utc', 'utc berlin', //
  '-5 new', //
  '(usa)', '(uk)', '(st.) john', 'saint, st', 'ukr', 'usb', 'uk uk', 'us st', //
  'brüssel', 'bruessel', 'brussel', 'brussels', 'bruxelles', 'bruselas', //
  'genf', 'nizza', 'mailand', 'warschau', 'münchen (de', //
  'utc+1, deutschland', //
  'deutschland, utc + 1', 'gmt, london', 'utc -', '+0:60 berlin',
];

/// Offsets as they could be written, some of them wrong.
const _offsetQueries = [
  'utc', 'UTC', 'gmt', 'Gmt ', ' utc', 'utcx', 'xutc', 'utc utc', 'utc+', //
  '+', '+1', '-1', '+01', '+1:00', '+01:00', '+0100', '+100', '+10', '+010', //
  '+1:0', '+1:000', '+1:', '+001', '+5:30', '+530', '+0530', '+5.30', '+05', //
  'utc+1', 'UTC +1', 'utc  +1', 'utc+ 1', 'gmt-4', 'GMT -04:00', '−4', //
  'utc−04:00', '–4', '1', '01:00', '5:30', '+13', '+14', '-11', '-12', '+99', //
  '+0', '-0', '-00:00', '+1 europe', 'europe +1', 'eur+1ope', '+1europe', //
  'berlin +2', '+2 berlin', '+1 berlin', '+1 +2', '-4 new york', 'st -2:30', //
  '+5:75', '+٥', 'utc\t+1', '\u00a0+1', //
  'UTC+1, Germany', 'Germany, UTC+1', 'Germany,UTC+1', 'GMT, London', 'utc,', //
  ',utc', 'UTC + 1, Germany', 'UTC + 1', 'UTC - 4', 'UTC \u2212 4', //
  'gmt  - 4', //
  'UTC -', 'UTC +', 'utc - x', 'gmt - 4:30', '+ 1', '- 4', '+0:60', '+1:99', //
  'UTC+0:60', '+0060', '+1:59', '+1:60', '+1,', ',+1', 'a,+1,b', '+1,+2', //
  '+1:75 +2', 'st, +2', '(+1)', '+1)', 'utc(+1', 'utc\u2003+\u20031', '+1.',
];

/// The seasons, days on which the clocks change, and leap days, each at an
/// hour at which the date differs around the world.
final _sunDays = [
  DateTime.utc(2026, 3, 20, 9),
  DateTime.utc(2026, 3, 29, 1),
  DateTime.utc(2026, 6, 21, 21),
  DateTime.utc(2026, 9, 23, 3),
  DateTime.utc(2026, 11, 1, 6, 30),
  DateTime.utc(2026, 12, 21, 20),
  DateTime.utc(2028, 2, 29, 15),
];

const _polarPlaces = [
  ('Longyearbyen', 'Arctic/Longyearbyen', (latitude: 78.22, longitude: 15.65)),
  ('Tromsø', 'Europe/Oslo', (latitude: 69.65, longitude: 18.96)),
  ('McMurdo', 'Pacific/Auckland', (latitude: -77.85, longitude: 166.67)),
];

const _polarLatitudes = [
  -88.5, -80.0, -72.25, -67.0, 66.6, 67.4, 70.0, 75.5, 83.0, 89.0, //
];

/// 12:00 on the [day] of 2026 by the mean sun at [longitude].
DateTime _solarNoon(int day, int longitude) =>
    DateTime.utc(2026, 1, day, 12).subtract(Duration(minutes: 4 * longitude));

/// In both seasons, and when the year depends on the zone.
final _deviceInstants = [
  winter,
  summer,
  DateTime.utc(2026, 12, 31, 12, 30),
  DateTime.utc(2027, 1, 1, 0, 30),
];

const _devices = [
  ('Europe/Berlin', 'DE'), ('Europe/Berlin', 'de'), ('Europe/Berlin', 'AT'), //
  ('Europe/Berlin', 'US'), ('Europe/Berlin', ''), ('Europe/Berlin', null), //
  ('Europe/Berlin', 'XX'), ('Europe/Berlin', 'FR'), ('Africa/Lagos', 'NG'), //
  ('Africa/Lagos', 'DE'), ('America/New_York', 'US'), ('America/Chicago', 'US'),
  ('America/Denver', 'US'), ('America/Phoenix', 'US'), //
  ('America/Los_Angeles', 'US'), ('America/Anchorage', 'US'), //
  ('Pacific/Honolulu', 'US'), ('America/Toronto', 'CA'), //
  ('America/Vancouver', 'CA'), ('America/Edmonton', 'CA'), //
  ('America/Winnipeg', 'CA'), ('America/Halifax', 'CA'), //
  ('America/St_Johns', 'CA'), ('America/Bogota', 'CO'), //
  ('America/Sao_Paulo', 'BR'), ('America/Manaus', 'BR'), //
  ('Australia/Sydney', 'AU'), ('Australia/Brisbane', 'AU'), //
  ('Australia/Adelaide', 'AU'), ('Australia/Perth', 'AU'), //
  ('Pacific/Auckland', 'NZ'), ('Pacific/Chatham', 'NZ'), //
  ('Asia/Kolkata', 'IN'), ('Asia/Kathmandu', 'NP'), ('Asia/Shanghai', 'CN'), //
  ('Asia/Shanghai', 'HK'), ('Europe/Moscow', 'RU'), ('Asia/Novosibirsk', 'RU'),
  ('Atlantic/Canary', 'ES'), ('Atlantic/Azores', 'PT'), //
  ('Europe/Lisbon', 'PT'), ('Europe/London', 'GB'), ('Asia/Tokyo', 'JP'), //
  ('Pacific/Kiritimati', 'KI'), ('Pacific/Pago_Pago', 'AS'), //
  ('Pacific/Apia', 'WS'), ('America/Mexico_City', 'MX'), //
  ('America/Tijuana', 'MX'), ('Africa/Casablanca', 'MA'), //
];

List<String> get _zoneNames =>
    tz.timeZoneDatabase.locations.keys.toList()..sort();

Duration Function(DateTime instant) _offsetsOf(String timeZone) =>
    (instant) => utcOffsetOf(timeZone, now: instant);

DateTime _instant(int milliseconds) =>
    DateTime.fromMillisecondsSinceEpoch(milliseconds, isUtc: true);

int _seconds(DateTime instant) => instant.millisecondsSinceEpoch ~/ 1000;

/// What the clocks of [zone] show from [firstYear] to [lastYear]: twice a
/// year and around every change, and when they show a given time.
Iterable<String> _zoneLines(String zone, int firstYear, int lastYear) sync* {
  final location = tz.getLocation(zone);
  String shown(int at) {
    final rule = location.timeZone(at);
    return '$at ${rule.offset.inSeconds} ${rule.isDst ? 1 : 0} '
        '${rule.abbreviation} '
        '${wallClockIn(zone, now: _instant(at)).toIso8601String().substring(0, 19)}';
  }

  String found(int localTime) {
    final local = _instant(localTime);
    final time = tz.TZDateTime(
      location,
      local.year,
      local.month,
      local.day,
      local.hour,
      local.minute,
      local.second,
      local.millisecond,
    );
    return '$localTime at ${time.millisecondsSinceEpoch}';
  }

  for (var year = firstYear; year <= lastYear; year++) {
    for (final month in const [1, 7]) {
      yield shown(DateTime.utc(year, month).millisecondsSinceEpoch);
      yield found(DateTime.utc(year, month, 1, 12).millisecondsSinceEpoch);
    }
  }
  final first = DateTime.utc(firstYear).millisecondsSinceEpoch;
  final end = DateTime.utc(lastYear + 1).millisecondsSinceEpoch;
  for (final at in location.transitionAt) {
    if (at < first || at >= end) continue;
    yield shown(at - 1);
    yield shown(at);
    yield shown(at + 1);
    final before = at + location.timeZone(at - 1).offset.inMilliseconds;
    final after = at + location.timeZone(at).offset.inMilliseconds;
    // The hour the clocks skip or show twice.
    final from = min(before, after);
    final to = max(before, after);
    for (final local in [
      from - 3600000, from - 1, from, from + 1, (from + to) ~/ 2, //
      to - 1, to, to + 1, to + 3600000,
    ]) {
      yield found(local);
    }
  }
}

const _hour = Duration(hours: 1);
const _standard = tz.TimeZone(_hour, isDst: false, abbreviation: 'STD');
const _summer = tz.TimeZone(
  Duration(hours: 2),
  isDst: true,
  abbreviation: 'DST',
);
const _local = tz.TimeZone(
  Duration(seconds: -968),
  isDst: false,
  abbreviation: 'LMT',
);

/// Zones for each way to find the rule before the first change, which no zone
/// of the app needs: they all start at the beginning of time.
final _syntheticZones = [
  tz.Location('Test/NoRules', const [], const [], const []),
  tz.Location('Test/NoChanges', const [], const [], const [_local]),
  tz.Location('Test/FirstRuleUnused', const [0, 1000000], const [2, 1], const [
    _local,
    _standard,
    _summer,
  ]),
  tz.Location(
    'Test/StandardBeforeSummer',
    const [0, 1000000, 2000000],
    const [2, 1, 0],
    const [_local, _standard, _summer],
  ),
  tz.Location(
    'Test/SummerFirst',
    const [0, 1000000, 2000000],
    const [0, 2, 1],
    const [_summer, _local, _standard],
  ),
  tz.Location('Test/OnlySummer', const [0], const [0], const [_summer]),
];

const _syntheticInstants = [-1, 0, 999999, 1000000, 1999999, 2000000];

/// Both seasons and both sides of the clock changes of 2026, to the second.
final _seasons = [
  DateTime.utc(2026, 1, 15, 8, 5, 9),
  DateTime.utc(2026, 3, 8, 6, 59, 59),
  DateTime.utc(2026, 3, 29, 1),
  DateTime.utc(2026, 7, 1, 12, 34, 56),
  DateTime.utc(2026, 10, 25, 0, 59, 59),
  DateTime.utc(2026, 11, 1, 6),
  DateTime.utc(2026, 12, 31, 23, 59, 59),
];

String _clock(int minute) =>
    '${'${minute ~/ 60}'.padLeft(2, '0')}:'
    '${'${minute % 60}'.padLeft(2, '0')}:${'${minute % 60}'.padLeft(2, '0')}';

/// A time in each clock format, the last two are those of the hourly forecast.
List<String> _clockTexts(DateTime time) => [
  for (final use24hr in [true, false])
    for (final showSeconds in [true, false])
      clockFormat(use24hr: use24hr, showSeconds: showSeconds).format(time),
  DateFormat('HH:mm').format(time),
  DateFormat('h a').format(time),
];

const _offsetSeconds = [
  0, 1, -1, 30, -30, 59, -59, 60, -60, 75, -75, 968, -968, 3599, -3599, //
  3600, -3600, 5400, -5400, 7200, -9000, 12600, -12600, 16200, 19800, 20700, //
  31500, 34200, 37800, 45900, 49500, 50400, -39600, -43200, 86400, -86400, //
  90000, -90000, 93600, -93600,
];

Iterable<(double, double)> _coordinates() sync* {
  yield* const [
    (0, 0), (-0.0, -0.0), (-0.001, -0.004), (0.004, 0.005), (-0.005, -0.006), //
    (1.005, 1.015), (-1.005, -1.015), (52.52, 13.406), (-33.8688, 151.2093), //
    (89.994, 179.994), (89.995, 179.995), (-90, -180), (90, 180), (5, -5), //
    (0.1, -0.1), (12.345, -12.355),
  ];
  final random = _Numbers();
  for (var i = 0; i < 100; i++) {
    yield (
      random.next(180000000) / 1000000 - 90,
      random.next(360000000) / 1000000 - 180,
    );
  }
}

/// [text] such as `2026-12-24 17:05` as a time without the device's zone.
DateTime _parse(String text) => DateTime.parse('${text}Z');

String _date(DateTime day) => day.toIso8601String().substring(0, 10);

const _datePairs = [
  ('2026-10-03 23:59', '2026-10-04 00:01'), //
  ('2026-10-03 00:00', '2026-10-03 23:59'),
  ('2026-10-04 00:01', '2026-10-03 23:59'),
  ('2026-03-28 12:00', '2026-03-29 12:00'),
  ('2026-03-29 12:00', '2026-03-30 00:00'),
  ('2026-10-24 23:00', '2026-10-26 01:00'),
  ('2026-12-31 23:59', '2027-01-01 00:00'),
  ('2024-02-28 10:00', '2024-03-01 09:00'),
  ('2023-02-28 10:00', '2023-03-01 09:00'),
  ('2100-02-28 10:00', '2100-03-01 09:00'),
  ('2026-01-01 00:00', '2027-01-01 00:00'),
  ('2027-01-01 00:00', '2026-01-01 00:00'),
  ('1969-12-31 23:00', '1970-01-02 01:00'),
  ('1900-01-01 00:00', '2100-12-31 23:59'),
];

/// Times and the time they are read at: on the same day, and in every month.
final _updateTimes = [
  ('2026-10-03 17:05', '2026-10-03 18:00'),
  ('2026-10-03 00:00', '2026-10-03 23:59'),
  ('2026-10-03 23:59', '2026-10-04 00:00'),
  ('2025-10-03 17:05', '2026-10-03 17:05'),
  ('2026-09-03 17:05', '2026-10-03 17:05'),
  for (var month = 1; month <= 12; month++)
    (
      '2026-${'$month'.padLeft(2, '0')}-${'${month * 2}'.padLeft(2, '0')} '
          '${'${month * 2 - 2}'.padLeft(2, '0')}:07',
      '2027-01-01 00:00',
    ),
];

/// When and how far ahead the next change of [zone] is asked for: all year
/// round, and to the millisecond around the earliest and the last answer.
Iterable<(DateTime, Duration)> _offsetChangeQuestions(String zone) sync* {
  const twoWeeks = Duration(days: 14);
  for (
    var now = DateTime.utc(2026, 1, 2, 3, 4, 5, 6);
    now.year < 2028;
    now = now.add(const Duration(days: 11, hours: 5))
  ) {
    yield (now, twoWeeks);
    yield (now, const Duration(days: 365));
  }
  final first = DateTime.utc(2025).millisecondsSinceEpoch;
  final end = DateTime.utc(2030).millisecondsSinceEpoch;
  for (final at in tz.getLocation(zone).transitionAt) {
    if (at < first || at >= end) continue;
    for (final before in [twoWeeks.inMilliseconds, 0]) {
      for (final difference in [-1, 0, 1]) {
        yield (_instant(at - before + difference), twoWeeks);
      }
    }
  }
}

/// The type and the value `jsonDecode` reads, or `null` if it throws.
List<String>? _read(String source) {
  try {
    return switch (jsonDecode(source)) {
      final int value => ['int', '$value'],
      final double value => ['double', _bits(value)],
      final String value => ['String', value],
      final bool value => ['bool', '$value'],
      null => ['Null', 'null'],
      final value => ['other', jsonEncode(value)],
    };
  } on FormatException {
    return null;
  }
}

/// The 64 bits of [value], which JSON numbers do not keep exactly.
String _bits(double value) => [
  for (final byte in (ByteData(8)..setFloat64(0, value)).buffer.asUint8List())
    byte.toRadixString(16).padLeft(2, '0'),
].join();

const _jsonSources = [
  // Numbers.
  '0', '-0', '-0.0', '1', '-1', '4.0', '1e3', '1E3', '1e+5', '1.5e-7', //
  '9223372036854775807', '9223372036854775808', '-9223372036854775808',
  '-9223372036854775809', '1234567890123456789', '99999999999999999999',
  '1e400', '-1e400', '1e-400', '52.52437', '1.7976931348623157e308', //
  // What other parsers accept as a number.
  '01', '-01', '00', '+1', '.5', '1.', '1.e5', '1e', '1e+', '-', '- 1', //
  'NaN', 'Infinity', '-Infinity', '0x10', '1f', '1d', '1L', '1_000', '１',
  // Words.
  'true', 'false', 'null', 'True', 'TRUE', 'nul', 'abc', 'nullx', 'true1', //
  // Texts.
  '""', '"a"', '"4"', '"true"', '"null"', r'"\n\t\"\\\/\b\f\r"', //
  r'"\u00e4"', r'"\ud83d\ude00"', r'"\ud83d"', r'"\u12"', r'"\x"', r'''"\'"''',
  '"a\nb"', '"a\tb"', '"\u0000"', '"\u001f"', '"\u007f"', '"\u2028"', //
  '"unterminated', '"a"b', "'a'", 'a"b"', //
  // Lists and objects.
  '[]', '[1]', '[1,2]', ' [ 1 , 2 ] ', '[1,]', '[,1]', '[1,,2]', '[1 2]', //
  '[1}', '[', ']', '[]]', '[[1]', '[abc]', '[1,01]', '[[1],{"a":[+1]}]',
  '{}', '{"a":1}', '{"a":1,"b":[true,null]}', ' { "a" : 1 } ', '{"a":1,}', //
  '{,"a":1}', '{"a" 1}', '{"a":}', '{"a"}', '{a:1}', "{'a':1}", '{1:2}',
  '{null:1}', '{"a":1 "b":2}', '{"a":1]', '{', '}', '{"a":1,"a":2}', //
  '{"a":NaN}', '{"a":abc}', '{"a":"b\nc"}', '{"a\nb":1}', '{"a":1}}',
  // Around the value.
  '', ' ', '1 ', ' 1', '\t\r\n1\n', '\u00a01', '\u000b1', '\u000c1', //
  '\ufeff1', '1 2', '1,', '/* a */ 1', '1 // a', '# a\n1',
];

const _roundedNumbers = [
  0.0, -0.0, 0.4, 0.5, 0.6, 1.4, 1.5, 2.5, 3.5, -0.4, -0.5, -0.6, -1.5, //
  -2.5, 0.49999999999999994, -0.49999999999999994, 0.5000000000000001, //
  1.4999999999999998, 5251.5, 5252.499999999999, -10050.5, 86399999.5, //
  4503599627370495.5, 4503599627370496.0, 4503599627370497.0, //
  -4503599627370497.0, 9007199254740991.0, 9007199254740992.0, //
];

/// Numbers that are written with few or many digits, with and without an
/// exponent.
Iterable<double> _writtenNumbers() sync* {
  yield* const [
    0.0, -0.0, 0.1, 0.8, 0.30000000000000004, 1.0, -1.0, 100.0, 52.52, //
    -33.87, 1e-5, 1.5e-5, 1e-6, 1.5e-6, 9.999999e-7, 1e-7, -1.5e-7, 123456789.0,
    1e15, 1e16, 1e17, 123456789012345680.0, 1e20, 1.5e20, 1e21, 1.5e21, //
    1e22, 1e23, 2e-3, 2e23, 8.41e21, 5e-324, 2.2250738585072014e-308, //
    1.7976931348623157e308, double.infinity, double.negativeInfinity, //
    double.nan,
  ];
  // The next smaller double is closer than the next bigger one.
  for (var exponent = -80; exponent <= 80; exponent += 4) {
    yield pow(2.0, exponent).toDouble();
  }
  final random = _Numbers();
  for (var i = 0; i < 300; i++) {
    yield random.next(18000000) / 100000 - 90;
    yield random.next(1 << 31) / random.next(1 << 31) * pow(10, i % 30 - 9);
    yield (ByteData(8)
          ..setUint16(0, random.next(0x7ff0))
          ..setUint16(2, random.next(1 << 16))
          ..setUint32(4, random.next(1 << 31)))
        .getFloat64(0);
  }
}

/// Numbers without a pattern that are the same with every version of Dart.
class _Numbers {
  int _state = 1;

  /// From 0 to [limit] - 1.
  int next(int limit) {
    _state = (_state * 6364136223846793005 + 1442695040888963407) & _mask;
    return (_state >> 16) % limit;
  }

  static const _mask = 0x7fffffffffffffff;
}
