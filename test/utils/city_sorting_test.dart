import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/city_sorting.dart';
import 'package:world_clock_v2/utils/place_names.dart';

import '../helpers/time_zones.dart';

City _city(String name, String country, String timeZone, String utc,
        {bool custom = false, String flag = ''}) =>
    City(
      name: name,
      country: country,
      timeZone: timeZone,
      flag: flag,
      utc: utc,
      weatherZone: name,
      isCustom: custom,
    );

void main() {
  setUpAll(initializeAppTimeZones);

  final tokyo = _city('Tokyo', 'Japan', 'Asia/Tokyo', '+09:00');
  final berlin = _city('Berlin', 'Germany', 'Europe/Berlin', '+02:00');
  final caracas = _city('Caracas', 'Venezuela', 'America/Caracas', '-04:00');
  final stJohns =
      _city("St. John's", 'Canada', 'America/St_Johns', '-02:30');
  final home = _city('Zuhause', '', 'Europe/Berlin', '+02:00', custom: true);
  final cities = [tokyo, berlin, caracas, stJohns, home];

  group('sortCities', () {
    test('sorts by name with custom cities first', () {
      expect(sortCities(cities, CitySort.city),
          [home, berlin, caracas, stJohns, tokyo]);
    });

    test('sorts by country', () {
      expect(sortCities(cities, CitySort.country),
          [home, stJohns, berlin, tokyo, caracas]);
    });

    test('sorts by UTC offset from west to east', () {
      expect(sortCities(cities, CitySort.utc),
          [home, caracas, stJohns, berlin, tokyo]);
    });

    test('sorts by the UTC offset of the season', () {
      final lagos = _city('Lagos', 'Nigeria', 'Africa/Lagos', '+01:00');
      final sofia = _city('Sofia', 'Bulgaria', 'Europe/Sofia', '+03:00');
      final tripoli = _city('Tripoli', 'Libya', 'Africa/Tripoli', '+02:00');
      List<City> sorted(DateTime now) => sortCities(
          [tripoli, sofia, berlin, lagos], CitySort.utc, PlaceNames.english, now);

      expect(sorted(DateTime.utc(2026, 7, 1)), [lagos, berlin, tripoli, sofia],
          reason: 'Berlin is level with Tripoli in summer');
      expect(sorted(DateTime.utc(2026, 12, 24)), [berlin, lagos, sofia, tripoli],
          reason: 'and with Lagos in winter');
    });

    test('sorts cities of the same offset or time zone by name', () {
      final bonn = _city('Bonn', 'Germany', 'Europe/Berlin', '+02:00');
      final aachen = _city('Aachen', 'Germany', 'Europe/Berlin', '+02:00');
      for (final sort in [CitySort.utc, CitySort.continent]) {
        expect(sortCities([bonn, berlin, aachen], sort),
            [aachen, berlin, bonn],
            reason: '$sort');
      }
    });

    test('sorts by time zone region', () {
      expect(sortCities(cities, CitySort.continent),
          [home, caracas, stJohns, tokyo, berlin]);
    });

    test('does not modify the input list', () {
      final input = [tokyo, berlin];
      sortCities(input, CitySort.city);
      expect(input, [tokyo, berlin]);
    });
  });

  group('filterCities', () {
    test('matches name, country, time zone and UTC case-insensitively', () {
      expect(filterCities(cities, 'tok'), [tokyo]);
      expect(filterCities(cities, 'GERMANY'), [berlin]);
      expect(filterCities(cities, 'america/'), [caracas, stJohns]);
      expect(filterCities(cities, '-04:00'), [caracas]);
    });

    test('finds the UTC offset of the season however it is written', () {
      final kolkata = _city('Kolkata', 'India', 'Asia/Kolkata', '+05:30');
      final lagos = _city('Lagos', 'Nigeria', 'Africa/Lagos', '+01:00');
      final london =
          _city('London', 'United Kingdom', 'Europe/London', '+01:00');
      final auckland =
          _city('Auckland', 'New Zealand', 'Pacific/Auckland', '+12:00');
      final all = [...cities, kolkata, lagos, london, auckland];
      List<City> find(String query, [int month = 12]) => filterCities(all,
          query, PlaceNames.english, DateTime.utc(2026, month, 24));

      for (final query in ['+1', 'UTC+1', 'utc +01:00', 'GMT+01', '+0100']) {
        expect(find(query), [berlin, home, lagos], reason: query);
      }
      expect(find('+1', 7), [lagos, london]);
      for (final query in ['-4', 'utc-4', '−4', 'UTC-04:00']) {
        expect(find(query), [caracas], reason: query);
      }
      expect(find('+5:30'), [kolkata]);
      expect(find('-3:30'), [stJohns]);
      expect(find('gmt'), [london]);
      expect(find('+1 germany'), [berlin]);
      expect(find('+13'), [auckland]);
      expect(find('UTC+1, Germany'), [berlin]);
      expect(find('Germany, UTC+1'), [berlin]);
      expect(find('GMT, London'), [london]);
      expect(find('UTC + 1, Germany'), [berlin]);
      expect(find('UTC - 4'), [caracas]);
      expect(find('UTC − 4'), [caracas]);
      expect(find('UTC -'), isEmpty);
      expect(find('UTC +'), isEmpty);
      expect(find('+0:60'), isEmpty);
      expect(find('+1:99'), isEmpty);
      expect(find('UTC+0:60'), isEmpty);
      expect(find('+0060'), isEmpty);
    });

    test('ignores punctuation and knows common abbreviations', () {
      final washington = _city('Washington, D.C.', 'United States',
          'America/New_York', '-04:00');
      final jerusalem =
          _city('Jerusalem', 'Israel', 'Asia/Jerusalem', '+03:00');
      final petersburg = _city(
          'Saint Petersburg', 'Russia', 'Europe/Moscow', '+03:00');
      final bukavu = _city('Bukavu', 'DR Congo', 'Africa/Lubumbashi', '+02:00');
      final stockholm =
          _city('Stockholm', 'Sweden', 'Europe/Stockholm', '+02:00');
      final kingston =
          _city('Kingston', 'Jamaica', 'America/Jamaica', '-05:00');
      final istanbul =
          _city('Istanbul', 'Turkey', 'Europe/Istanbul', '+03:00');
      final kyiv = _city('Kyiv', 'Ukraine', 'Europe/Kyiv', '+03:00');
      final tashkent = _city('Tashkent', 'Uzbekistan', 'Asia/Tashkent', '+05:00',
          flag: 'uz.webp');
      final sydney =
          _city('Sydney', 'Australia', 'Australia/Sydney', '+10:00');
      final all = [
        ...cities,
        washington,
        jerusalem,
        petersburg,
        bukavu,
        stockholm,
        kingston,
        istanbul,
        kyiv,
        tashkent,
        sydney,
      ];

      expect(filterCities(all, 'Washington DC'), [washington]);
      expect(filterCities(all, 'New-York'), [washington]);
      expect(filterCities(all, 'Berlin, Germany'), [berlin]);
      expect(filterCities(all, 'st petersburg'), [petersburg]);
      expect(filterCities(all, 'St. John\'s'), [stJohns]);
      expect(filterCities(all, 'st johns'), [stJohns]);
      expect(filterCities(all, 'st'),
          [stJohns, washington, petersburg, stockholm]);
      expect(filterCities(all, 'USA'), [washington]);
      expect(filterCities(all, '(USA)'), [washington]);
      expect(filterCities(all, '(St.) Johns'), [stJohns]);
      expect(filterCities(all, 'UK'), [kyiv]);
      expect(filterCities(all, '(UK)'), [kyiv]);
      expect(filterCities(all, 'us', const PlaceNames('de')),
          [washington, tashkent]);
    });

    test('returns everything for an empty query', () {
      expect(filterCities(cities, '  '), cities);
    });
  });

  group('in German', () {
    const german = PlaceNames('de');
    final vienna = _city('Vienna', 'Austria', 'Europe/Vienna', '+02:00',
        flag: 'at.webp');
    final warsaw = _city('Warsaw', 'Poland', 'Europe/Warsaw', '+02:00',
        flag: 'pl.webp');
    final munich = _city('Munich', 'Germany', 'Europe/Berlin', '+02:00',
        flag: 'de.webp');
    final berlin = _city('Berlin', 'Germany', 'Europe/Berlin', '+02:00',
        flag: 'de.webp');
    final beijing = _city('Beijing', 'China', 'Asia/Shanghai', '+08:00',
        flag: 'cn.webp');
    final saoTome = _city('São Tomé', 'Sao Tome and Principe',
        'Africa/Sao_Tome', '+00:00',
        flag: 'st.webp');
    final cities = [vienna, warsaw, munich, berlin, beijing, saoTome];

    test('cities are found by their German and English names', () {
      expect(filterCities(cities, 'deutschland', german), [munich, berlin]);
      expect(filterCities(cities, 'germany', german), [munich, berlin]);
      expect(filterCities(cities, 'München', german), [munich]);
      expect(filterCities(cities, 'muenchen', german), [munich]);
      expect(filterCities(cities, 'Peking', german), [beijing]);
      expect(filterCities(cities, 'warschau', german), [warsaw]);
      expect(filterCities(cities, 'österreich', german), [vienna]);
      expect(filterCities(cities, 'oesterreich', german), [vienna]);
    });

    test('diacritics do not matter', () {
      expect(filterCities(cities, 'sao tome', german), [saoTome]);
      expect(filterCities(cities, 'SÃO TOMÉ', german), [saoTome]);
      expect(filterCities(cities, 'sao tome', PlaceNames.english), [saoTome]);
    });

    test('English finds no German names', () {
      expect(filterCities(cities, 'deutschland'), isEmpty);
      expect(filterCities(cities, 'peking'), isEmpty);
    });

    test('sorting by country uses the German names', () {
      expect(sortCities(cities, CitySort.country, german).map((c) => c.name), [
        'Beijing', // China
        'Berlin', // Deutschland, by city within the country
        'Munich',
        'Vienna', // Österreich, sorted as O
        'Warsaw', // Polen
        'São Tomé', // São Tomé und Príncipe
      ]);
      expect(sortCities(cities, CitySort.country).map((c) => c.name), [
        'Vienna', // Austria
        'Beijing', // China
        'Berlin', // Germany
        'Munich',
        'Warsaw', // Poland
        'São Tomé', // Sao Tome and Principe
      ]);
    });
  });
}
