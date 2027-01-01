// Generates lib/data/place_names.g.dart, the names of the countries and
// cities of assets/data/cities.json in the languages of the app, from the
// Unicode CLDR (https://cldr.unicode.org), release [cldrVersion]:
//
// - countryNames: the name of each country by language and ISO code of its
//   flag (`de` for `de.webp`). English is the country of cities.json, so the
//   English app stays as it is. The other languages take the CLDR territory
//   name of the code, or of the CLDR key in [cldrKeys] where cities.json
//   uses another form of the name (`Congo (DRC)`) or another country's name
//   (Hong Kong as China).
// - cityNames: the names the bundled cities are shown with by language and
//   city name, where they differ from the English name (München for
//   Munich): the CLDR exemplar city, else the preferred name of GeoNames,
//   with [extraCityNames] first.
// - cityExonyms: other names of the bundled cities by language and city
//   name, which the search finds them by (the cities keep the names of
//   cities.json). These are the CLDR exemplar cities of the time zones
//   whose exemplar city is the bundled city (Moskau for Europe/Moscow), the
//   names of GeoNames in tool/data/city_names.json, which
//   tool/generate_cities.dart writes (München for Munich), and
//   [extraCityNames] for cities that neither knows. Names that are found
//   anyway are left out: Berlín, since the search ignores diacritics, and
//   Mexico, which is part of Mexico City.
//
// It also writes the countryNames of the other languages to
// macos/WorldClockWidget/CountryNames.swift, so the macOS widget shows the
// same names as the app (Foundation's own names differ, such as "China,
// Festland" for China).
//
// The app's Portuguese is that of Brazil, which is CLDR's `pt`.
//
// Downloads territories.json (cldr-localenames-full) and timeZoneNames.json
// (cldr-dates-full) of each language, about 330 KB in all, and the license
// from the cldr-json repository at the release tag; nothing is saved but
// the output. Run this after changing cities.json, or after updating
// [cldrVersion] to a newer release of
// https://github.com/unicode-org/cldr-json/releases:
//
//   dart run tool/generate_place_names.dart
//
// ignore_for_file: avoid_print

import 'dart:convert';
import 'dart:io';

import 'package:world_clock_v2/utils/search.dart';

/// The release (tag) of https://github.com/unicode-org/cldr-json.
const cldrVersion = '48.2.3';

const citiesPath = 'assets/data/cities.json';
const cityNamesPath = 'tool/data/city_names.json';
const outputPath = 'lib/data/place_names.g.dart';
const swiftOutputPath = 'macos/WorldClockWidget/CountryNames.swift';

/// The app's languages besides English.
const languages = ['de', 'es', 'fr', 'pt'];

/// CLDR territory keys for countries whose name in cities.json is not
/// CLDR's default English name of their code. Turkey keeps the default
/// Türkiye (TR): its variant is Türkiye in French. The Czech Republic keeps
/// the default Czechia (CZ), the usual name in the other languages
/// (Tschechien), which German users search for.
const cldrKeys = {
  'cd': 'CD-alt-variant', // Congo (DRC)
  'cg': 'CG-alt-variant', // Congo (Republic)
  'hk': 'CN', // China, like the rest of China
  'mo': 'CN', // China, like Hong Kong
  'mm': 'MM-alt-short', // Myanmar
  'ps': 'PS-alt-short', // Palestine
};

/// Exceptions to [cldrKeys] by language: CLDR's Brazilian variant of the
/// Republic of the Congo is only "Congo".
const languageKeys = {
  'pt': {'cg': 'CG'},
};

/// The ids CLDR lists the time zones of bundled cities under, where it kept
/// an older one.
const cldrZones = {
  'Asia/Ho_Chi_Minh': 'Asia/Saigon',
  'Asia/Kathmandu': 'Asia/Katmandu',
  'Asia/Kolkata': 'Asia/Calcutta',
  'Asia/Yangon': 'Asia/Rangoon',
};

/// Names of bundled cities that are no exemplar city of a CLDR time zone,
/// by language and the city's name in cities.json, with the code of its flag
/// (Barcelona|es) if another country has a city of that name; the first one
/// is shown.
/// A city's own name keeps it from a misleading GeoNames name: Myrte, the
/// plant, for Mersin in French.
const extraCityNames = {
  'de': {
    'Beijing': ['Peking'],
    'Benghazi': ['Bengasi'],
    'Kota Bharu': ['Kota Bharu'],
    'Meerut': ['Meerut'],
    'Munich': ['München'],
    'New Delhi': ['Neu-Delhi'],
    'Sulaymaniyah': ['Sulaimaniyya'],
    'Gqeberha': ['Gqeberha'],
    'Mérida': ['Mérida'],
    'Novokuznetsk': ['Nowokusnezk'],
    'Prayagraj': ['Prayagraj'],
  },
  'es': {
    'Abu Dhabi': ['Abu Dabi'],
    'Abuja': ['Abuya'],
    'Beijing': ['Pekín'],
    'Bern': ['Berna'],
    'Gold Coast': ['Gold Coast'],
    'Karbala': ['Kerbala'],
    'Lilongwe': ['Lilongüe'],
    'Munich': ['Múnich'],
    'New Delhi': ['Nueva Delhi'],
    'Nuremberg': ['Núremberg'],
    'Rotterdam': ['Róterdam'],
    'Saint-Pierre': ['San Pedro'],
    'Valletta': ['La Valeta'],
    'Funafuti': ['Funafuti'],
    'Puebla': ['Puebla'],
    'Tuxtla': ['Tuxtla Gutiérrez'],
    'Yangon': ['Rangún'],
    'Yaoundé': ['Yaundé'],
    'Bremen': ['Bremen'],
    'Kharkiv': ['Járkov'],
    'Port Louis': ['Port Louis'],
    'Prayagraj': ['Prayagraj'],
    'Pristina': ['Pristina'],
    'Sanaa': ['Saná'],
    'Toulouse': ['Toulouse'],
    'West Island': ['West Island'],
  },
  'fr': {
    'Abu Dhabi': ['Abou Dabi'],
    'Barcelona|es': ['Barcelone'],
    'Beijing': ['Pékin'],
    'Bern': ['Berne'],
    'Karbala': ['Kerbala'],
    'Kota Bharu': ['Kota Bharu'],
    'Valletta': ['La Valette'],
    'Mersin': ['Mersin'],
    'Tripoli': ['Tripoli'],
    'Almaty': ['Almaty'],
    'Manaus': ['Manaus'],
    'Panama City': ['Panama'],
  },
  'pt': {
    'Antalya': ['Antália'],
    'Beijing': ['Pequim'],
    'Bern': ['Berna'],
    'Munich': ['Munique'],
    'New Delhi': ['Nova Délhi'],
    'Benin City': ['Benin City'],
    'Macau': ['Macau'],
    'Rosario': ['Rosário'],
    "St. George's": ["Saint George's"],
    'Barranquilla': ['Barranquilla'],
    'Ciudad Guayana': ['Ciudad Guayana'],
    'Genoa': ['Gênova'],
    'Hiroshima': ['Hiroshima'],
    'Leipzig': ['Leipzig'],
    'Medellín': ['Medellín'],
    'Nuremberg': ['Nuremberg', 'Nurembergue'],
    'Ottawa': ['Ottawa'],
    'Prayagraj': ['Prayagraj'],
    'Rotterdam': ['Roterdã'],
    'Stuttgart': ['Stuttgart'],
    'Tórshavn': ['Tórshavn'],
  },
};

const _base =
    'https://raw.githubusercontent.com/unicode-org/cldr-json/$cldrVersion';

Future<void> main() async {
  final client = HttpClient();
  try {
    await generate(client);
  } finally {
    client.close();
  }
}

Future<void> generate(HttpClient client) async {
  final cities = jsonDecode(File(citiesPath).readAsStringSync()) as List;
  final english = <String, String>{};
  for (final city in cities) {
    final code = countryCode(city['flag'] as String);
    final country = city['country'] as String;
    if (english.putIfAbsent(code, () => country) != country) {
      stderr.writeln('$code is both ${english[code]} and $country');
      exit(1);
    }
  }
  final codes = english.keys.toList()..sort();
  final names = {
    for (final city in cities) ...[city['name'] as String, cityKey(city)],
  };
  for (final name in [
    for (final byCity in extraCityNames.values) ...byCity.keys,
  ]) {
    if (!names.contains(name)) {
      stderr.writeln('$name of extraCityNames is no city of $citiesPath');
      exit(1);
    }
  }

  final englishTerritories = await territories(client, 'en');
  for (final code in codes) {
    final key = cldrKeys[code] ?? code.toUpperCase();
    final cldrName = englishTerritories[key];
    if (cldrName == null) {
      stderr.writeln('CLDR has no territory $key for $code');
      exit(1);
    }
    if (cldrName != english[code]) {
      // Typography (St. Kitts & Nevis) is fine; anything else may need an
      // entry in cldrKeys.
      print(
        'Note: $code is ${english[code]} in $citiesPath, $cldrName in '
        'CLDR ($key)',
      );
    }
  }

  final geoNames =
      jsonDecode(File(cityNamesPath).readAsStringSync())
          as Map<String, dynamic>;
  final englishZones = await exemplarCities(client, 'en');
  final countryNames = <String, Map<String, String>>{
    'en': {for (final code in codes) code: english[code]!},
  };
  final cityExonyms = <String, Map<String, List<String>>>{};
  final cityNames = <String, Map<String, String>>{};
  for (final language in languages) {
    final names = await territories(client, language);
    countryNames[language] = {
      for (final code in codes)
        code:
            names[languageKeys[language]?[code] ??
                cldrKeys[code] ??
                code.toUpperCase()] ??
            names[code.toUpperCase()]!,
    };

    final zones = await exemplarCities(client, language);
    // Both by the city's key: its name and country code (Hyderabad|in),
    // since cities of different countries share names.
    final exonyms = <String, Set<String>>{};
    // The name shown: of extraCityNames, else CLDR's, else the preferred
    // one of GeoNames.
    final shown = <String, String>{};
    for (final city in cities) {
      final name = city['name'] as String;
      final key = cityKey(city);
      final timeZone = city['timeZone'] as String;
      final zone = cldrZones[timeZone] ?? timeZone;
      final exemplar = englishZones[zone] ?? zoneCity(zone);
      if (foldForSearch(exemplar) != foldForSearch(name)) continue;
      final local = zones[zone];
      if (local != null) exonyms.putIfAbsent(key, () => {}).add(local);
      // CLDR's name, which is the English one where the language has none
      // of its own (New York), not GeoNames' (New York City).
      shown[key] = local ?? name;
    }
    for (final city in cities) {
      final name = city['name'] as String;
      final key = cityKey(city);
      final extra =
          extraCityNames[language]?[key] ?? extraCityNames[language]?[name];
      if (extra != null) {
        exonyms.putIfAbsent(key, () => {}).addAll(extra);
        shown[key] = extra.first;
      }
      final names = geoNames['${city['id']}']?[language];
      if (names is List) {
        exonyms.putIfAbsent(key, () => {}).addAll(names.cast<String>());
        // Only the preferred name, never one of the others: where it is the
        // English name (Bern in German), the others are historic names,
        // nicknames or misspellings (Bundesstadt). A name told apart by its
        // region, Suzhou (Anhui), keeps it.
        final preferred = names.first as String;
        if (!name.contains(' (') && isShownName(name, preferred)) {
          shown.putIfAbsent(key, () => preferred);
        }
      }
    }
    cityNames[language] = {
      for (final key in shown.keys.toList()..sort())
        if (shown[key] != key.split('|').first) key: shown[key]!,
    };
    cityExonyms[language] = {
      for (final key in exonyms.keys.toList()..sort())
        if (neededExonyms(key.split('|').first, exonyms[key]!) case final found
            when found.isNotEmpty)
          key: found,
    };
  }

  final license = await download(client, '$_base/LICENSE');
  File(outputPath)
    ..createSync(recursive: true)
    ..writeAsStringSync(
      dartSource(countryNames, cityNames, cityExonyms, license),
    );
  File(swiftOutputPath).writeAsStringSync(
    swiftSource(countryNames, cityNames, license),
  );
  print(
    'Wrote ${codes.length} countries and '
    '${cityExonyms.values.fold(0, (sum, cities) => sum + cities.length)} '
    'city names (${File(outputPath).lengthSync()} bytes) to $outputPath, '
    'and those the macOS widget shows to $swiftOutputPath',
  );
}

/// The [exonyms] of the city [name] that the search does not find anyway:
/// not Berlín for Berlin, which it finds without the accent, and not
/// Muenchen besides München, which it finds spelled out, see
/// [searchTextOf]. Spellings with accents come first, so they are the ones
/// kept.
List<String> neededExonyms(String name, Set<String> exonyms) {
  final sorted = exonyms.toList()
    ..sort((a, b) {
      final byAccents = (foldForSearch(b) == b.toLowerCase() ? 0 : 1).compareTo(
        foldForSearch(a) == a.toLowerCase() ? 0 : 1,
      );
      return byAccents != 0 ? byAccents : compareNames(a, b);
    });
  final kept = <String>[];
  for (final exonym in sorted) {
    if (!searchTextOf([name, ...kept]).contains(foldForSearch(exonym))) {
      kept.add(exonym);
    }
  }
  return kept;
}

/// Whether a GeoNames name of the city [english] is worth showing instead
/// of the English name: not a transliteration (Āgrā, Hamhŭng), which the
/// search still finds; not the same name with other apostrophes (Ta’if);
/// not the English name without its accents (Torreon for Torreón), and not
/// the English name with the circumflexes of a transliteration (Karâchi).
bool isShownName(String english, String shown) {
  String plain(String name) => name.replaceAll(RegExp("['’‘ʻ]"), '');
  int accents(String name) => name.runes.where((rune) => rune > 0x7f).length;
  final sameLetters = foldForSearch(shown) == foldForSearch(english);
  return !RegExp('[āēīōūĀĒĪŌŪŭŬ\u1E00-\u1EFF]').hasMatch(shown) &&
      plain(shown) != plain(english) &&
      !(sameLetters && accents(shown) < accents(english)) &&
      !(sameLetters && RegExp('[âêîôûÂÊÎÔÛ]').hasMatch(shown));
}

/// `de` for the flag `de.webp`.
String countryCode(String flag) => flag.split('.').first.toLowerCase();

/// `Munich|de`, see PlaceNames.key.
String cityKey(Map<String, dynamic> city) =>
    '${city['name']}|${countryCode(city['flag'] as String)}';

/// `New York` for `America/New_York`, the English exemplar city of a zone
/// that CLDR does not list.
String zoneCity(String zone) => zone.split('/').last.replaceAll('_', ' ');

/// CLDR inserts soft hyphens into some long names (Reyk­ja­vík).
String clean(String name) => name.replaceAll('­', '').trim();

Future<String> download(HttpClient client, String url) async {
  final request = await client.getUrl(Uri.parse(url));
  final response = await request.close();
  if (response.statusCode != HttpStatus.ok) {
    stderr.writeln('$url: HTTP ${response.statusCode}');
    exit(1);
  }
  return response.transform(utf8.decoder).join();
}

/// The territory names of [language] by CLDR key, such as `DE` or
/// `CD-alt-variant`.
Future<Map<String, String>> territories(
  HttpClient client,
  String language,
) async {
  final json = jsonDecode(
    await download(
      client,
      '$_base/cldr-json/cldr-localenames-full/main/$language/territories.json',
    ),
  );
  final names =
      json['main'][language]['localeDisplayNames']['territories']
          as Map<String, dynamic>;
  return names.map((key, name) => MapEntry(key, clean(name as String)));
}

/// The exemplar cities of [language] by IANA zone id.
Future<Map<String, String>> exemplarCities(
  HttpClient client,
  String language,
) async {
  final json = jsonDecode(
    await download(
      client,
      '$_base/cldr-json/cldr-dates-full/main/$language/timeZoneNames.json',
    ),
  );
  final result = <String, String>{};
  void visit(Map<String, dynamic> node, String path) {
    for (final MapEntry(:key, :value) in node.entries) {
      if (key == 'exemplarCity' && value is String) {
        result[path] = clean(value);
      } else if (value is Map<String, dynamic>) {
        visit(value, path.isEmpty ? key : '$path/$key');
      }
    }
  }

  visit(
    json['main'][language]['dates']['timeZoneNames']['zone']
        as Map<String, dynamic>,
    '',
  );
  return result;
}

/// A Dart string literal of [text].
String literal(String text) {
  final escaped = text
      .replaceAll(r'\', r'\\')
      .replaceAll("'", r"\'")
      .replaceAll(r'$', r'\$');
  return "'$escaped'";
}

/// A Swift string literal of [text].
String swiftLiteral(String text) =>
    '"${text.replaceAll(r'\', r'\\').replaceAll('"', r'\"')}"';

/// The comment that starts both outputs, with the CLDR [license].
String header(String license) {
  final out = StringBuffer()
    ..writeln(
      '// GENERATED by tool/generate_place_names.dart from the '
      'Unicode CLDR',
    )
    ..writeln('// $cldrVersion (https://cldr.unicode.org). Do not edit; run')
    ..writeln('// `dart run tool/generate_place_names.dart` instead.')
    ..writeln('//')
    ..writeln('// The names of the cities also come from GeoNames')
    ..writeln(
      '// (https://www.geonames.org), licensed under the Creative '
      'Commons',
    )
    ..writeln(
      '// Attribution 4.0 License '
      '(https://creativecommons.org/licenses/by/4.0/).',
    )
    ..writeln('//')
    ..writeln('// The CLDR data is distributed under the following license:')
    ..writeln('//');
  for (final line in const LineSplitter().convert(license.trim())) {
    out.writeln(line.isEmpty ? '//' : '// $line');
  }
  return out.toString();
}

String dartSource(
  Map<String, Map<String, String>> countryNames,
  Map<String, Map<String, String>> cityNames,
  Map<String, Map<String, List<String>>> cityExonyms,
  String license,
) {
  final out = StringBuffer(header(license))
    ..writeln()
    ..writeln('/// The CLDR release of the names.')
    ..writeln("const cldrVersion = '$cldrVersion';")
    ..writeln()
    ..writeln(
      '/// The countries of the bundled cities by language and ISO '
      'code of their',
    )
    ..writeln('/// flag. English is the name the cities are stored with.')
    ..writeln('const countryNames = <String, Map<String, String>>{');
  for (final MapEntry(key: language, value: names) in countryNames.entries) {
    out.writeln('  ${literal(language)}: {');
    for (final MapEntry(key: code, value: name) in names.entries) {
      out.writeln('    ${literal(code)}: ${literal(name)},');
    }
    out.writeln('  },');
  }
  out
    ..writeln('};')
    ..writeln()
    ..writeln(
      '/// The names bundled cities are shown with, by language and the '
      'name the',
    )
    ..writeln(
      '/// city is stored with and the code of its flag '
      '(Munich|de), where they',
    )
    ..writeln('/// differ: München for Munich.')
    ..writeln('const cityNames = <String, Map<String, String>>{');
  for (final MapEntry(key: language, value: cities) in cityNames.entries) {
    out.writeln('  ${literal(language)}: {');
    for (final MapEntry(key: city, value: name) in cities.entries) {
      out.writeln('    ${literal(city)}: ${literal(name)},');
    }
    out.writeln('  },');
  }
  out
    ..writeln('};')
    ..writeln()
    ..writeln(
      '/// Other names of bundled cities by language and the name '
      'the city is',
    )
    ..writeln(
      '/// stored with and the code of its flag (Munich|de), '
      'which the search',
    )
    ..writeln('/// finds the city by.')
    ..writeln('const cityExonyms = <String, Map<String, List<String>>>{');
  for (final MapEntry(key: language, value: cities) in cityExonyms.entries) {
    out.writeln('  ${literal(language)}: {');
    for (final MapEntry(key: city, value: names) in cities.entries) {
      out.writeln('    ${literal(city)}: [${names.map(literal).join(', ')}],');
    }
    out.writeln('  },');
  }
  out.writeln('};');
  return out.toString();
}

/// The countryNames and cityNames of the languages besides English for the
/// macOS widget, which has the English names of cities.json itself.
String swiftSource(
  Map<String, Map<String, String>> countryNames,
  Map<String, Map<String, String>> cityNames,
  String license,
) {
  final out = StringBuffer(header(license))
    ..writeln()
    ..writeln(
      '/// The countries of the bundled cities by language and ISO '
      'code of their',
    )
    ..writeln(
      '/// flag, as the app shows them (lib/data/place_names.g.dart). '
      'English is',
    )
    ..writeln('/// the country of cities.json.')
    ..writeln('enum CountryNames {');
  _writeSwiftNames(out, countryNames);
  out
    ..writeln('}')
    ..writeln()
    ..writeln(
      '/// The bundled cities by language and the name and code of the flag '
      'they are',
    )
    ..writeln('/// stored with (Munich|de), where they differ: München for Munich.')
    ..writeln('enum CityNames {');
  _writeSwiftNames(out, cityNames);
  out.writeln('}');
  return out.toString();
}

void _writeSwiftNames(
  StringBuffer out,
  Map<String, Map<String, String>> namesByLanguage,
) {
  out.writeln('    static let byLanguage: [String: [String: String]] = [');
  for (final MapEntry(key: language, value: names) in namesByLanguage.entries) {
    if (language == 'en') continue;
    out.writeln('        ${swiftLiteral(language)}: [');
    for (final MapEntry(key: key, value: name) in names.entries) {
      out.writeln('            ${swiftLiteral(key)}: ${swiftLiteral(name)},');
    }
    out.writeln('        ],');
  }
  out.writeln('    ]');
}
