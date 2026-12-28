// Reference values of the Flutter app for the data layer of the native app:
// what its Dart code makes of JSON, times, weather and backups. Written to
// app/src/test/resources/reference/data_*.json, which the Kotlin tests read.
//
//   flutter test native-android/tools/reference/data_reference_test.dart
//
// The values do not depend on the time or the time zone of the computer. Times
// without an offset, which do, are only read in `local_times.dart`.
import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_platform_interface.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/services/home_widget_sync.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/weather_symbols.dart';

import '../../../test/helpers/fake_wttr.dart';
import '../../../test/helpers/home_widget_recorder.dart';
import '../../../test/helpers/test_app.dart';
import '../../../test/helpers/time_zones.dart';

const _folder = 'native-android/app/src/test/resources/reference';

void _write(String name, Object json) => File('$_folder/$name.json')
    .writeAsStringSync('${const JsonEncoder.withIndent(' ').convert(json)}\n');

void _emptyPreferences() {
  // This is a test as well, although not in the folder of the tests.
  // ignore: invalid_use_of_visible_for_testing_member
  SharedPreferences.setMockInitialValues({});
}

/// The result of [read], or `null` if it throws.
T? _orNull<T>(T Function() read) {
  try {
    return read();
  } catch (_) {
    return null;
  }
}

void main() {
  test('formats', () {
    _write('data_formats', {
      'json': [
        for (final source in [..._jsonSamples, ..._mutatedJson()])
          {'source': source, 'value': _jsonValue(source)},
      ],
      'times': [
        for (final text in _times)
          {
            'text': text,
            if (DateTime.tryParse(text) case final time?) ...{
              'iso': time.toIso8601String(),
              'isUtc': time.isUtc,
            },
          },
      ],
      'localTimes': {
        for (final zone in _deviceZones) zone: _localTimes(zone),
      },
      'doubles': [for (final value in _doubles()) '$value'],
      'utf8': [
        for (final bytes in _byteSamples)
          {'bytes': bytes, 'text': _orNull(() => utf8.decode(bytes))},
      ],
      'urls': [
        for (final zone in _zones)
          for (final lang in [null, 'de'])
            {
              'zone': zone,
              'lang': lang,
              'url': '${WeatherService.buildUri('https://wttr.in', zone, lang: lang)}',
            },
      ],
    });
  });

  test('backups', () {
    File('$_folder/data_backup_flutter.json')
        .writeAsStringSync(_backup(appVersion: '1.15.0').toJsonString());
    File('$_folder/data_backup_flutter_plain.json')
        .writeAsStringSync(_plainBackup.toJsonString());
    _write('data_backup', {
      'cases': [
        for (final (name, source) in _backupSources())
          {'name': name, 'source': source, ..._restored(source)},
      ],
    });
  });

  // The native app wrote this file from the same values, see BackupTest.kt.
  test('a backup of the native app is read and written alike', () {
    final source = utf8.decode(
      File('$_folder/data_backup_native.json').readAsBytesSync(),
    );
    final backup = AppBackup.fromJsonString(source);
    expect(jsonEncode(backup.toJson()), jsonEncode(_backup(appVersion: '2.0.0').toJson()));
    expect(backup.toJsonString(), source);
    expect(backup.favorites, _backup(appVersion: '').favorites);
    expect(backup.favorites[2].label, 'Oma "Lotti"\n👵🏽');
    expect(backup.settings.themeMode, ThemeMode.dark);
  });

  test('preferences', () async {
    _write('data_preferences', {
      'settings': await _stored(_changeSettings),
      'restored settings': await _stored(
        () => SettingsProvider().applyBackup(_backup(appVersion: '').settings),
      ),
      'cities': await _stored(_changeCities),
    });
  });

  testWidgets('widgets', (tester) async {
    initializeAppTimeZones();
    _write('data_widgets', {
      'syncs': [
        for (final sync in _widgetSyncs) await _syncWidgets(tester, sync),
      ],
    });
  });

  test('weather', () async {
    _write('data_weather', {
      'stored': await _storedCaches(),
      'symbols': {
        for (var code = 100; code < 420; code++)
          '$code': [weatherSymbol(code), weatherSymbol(code, night: true)],
      },
      'temperatures': [
        for (final value in [-40, -1, 0, 1, 18, 104])
          [value, formatTemperature(value, fahrenheit: false), formatTemperature(value, fahrenheit: true)],
      ],
      'answers': [
        for (final (name, lang, source) in _answers()) _answer(name, lang, source),
      ],
      'cached': [
        for (final (name, source) in _cachedReports())
          {
            'name': name,
            'source': source,
            'report': _orNull(() => _report(WeatherReport.fromJson(jsonDecode(source)))),
          },
      ],
    });
  });
}

/// How `jsonDecode` reads [source]: the value as Dart encodes it again, or
/// `null` if it is no JSON.
String? _jsonValue(String source) {
  final Object? value;
  try {
    value = jsonDecode(source);
  } on FormatException {
    return null;
  }
  return jsonEncode(value);
}

const _jsonSamples = [
  'hello', '{"a": hello}', '[01]', '[1.]', '[.5]', '[+1]', '[-]', '[NaN]',
  '[Infinity]', '[1e]', '[True]', '["a\tb"]', '["a\nb"]', '["a\u0000b"]',
  '[1,]', '{"a":1,}', '[1 2]', '[]x', ' [ ] ', '\uFEFF[]', "{'a':1}", '{a:1}',
  r'["\x"]', r'["\u12G4"]', r'["\u12"]', '[1]//c', '[-0]', '[-0.0]', '[1E5]',
  '[1e+2]', '[1.50]', '[1e-7]', '[123456789012]', '[9223372036854775807]',
  '[9223372036854775808]', '[-9223372036854775808]', '[12345678901234567890]',
  '{"a":1,"a":2}', '{"a":hello,"a":2}', '', ' ', 'nul', '[nul]', 'null',
  'true', '"text"', '12', r'["\ud800"]', r'["\ud83d\ude00"]', r'["\/"]',
  r'["\a"]', r'["\b\f\n\r\t\"\\"]', '[0x10]', '[1d]', '[tru]', '[true]',
  '[truee]', '[null]', '[\u00a01]', '[\u000c1]', '["a\u007f"]', '"a', '["a]',
  '{"a"}', '{"a":}', '{1:2}', '{"a" 1}', r'[1\]', r'[a\"b]', '[-a]', '["a\\',
  '{"a":[1,{"b":null}],"c":"ä😀"}', '{"":""}', '[[[[]]]]', '[}', '{]', ',',
  '[1"a"]', '["a"1]', '["a""b"]', '{"a":1 "b":2}', '[1:2]', '{"a","b"}',
];

/// Valid JSON with random mistakes in it.
Iterable<String> _mutatedJson() sync* {
  const sources = [
    '{"name":"Berlin","latitude":52.5,"isCustom":false,"label":null}',
    '[{"from":1790000000000,"icon":"☀️"},{"from":-1.5e3,"text":"a\\n\\u00e4"}]',
    '{"data":{"favorites":[],"index":0},"ok":true}',
  ];
  final random = Random(20261228);
  const inserted = '{}[]:,"\\ \n\t0123456789.eE+-truefalsn/ub\u0001ä';
  for (var i = 0; i < 450; i++) {
    var text = sources[i % sources.length];
    for (var change = 0; change <= random.nextInt(2); change++) {
      final at = random.nextInt(text.length);
      final char = inserted[random.nextInt(inserted.length)];
      text = switch (random.nextInt(3)) {
        0 => text.substring(0, at) + text.substring(at + 1),
        1 => text.substring(0, at) + char + text.substring(at),
        _ => text.substring(0, at) + char + text.substring(at + 1),
      };
    }
    // Half a symbol cannot be written to the file.
    if (text.runes.any((rune) => rune >= 0xd800 && rune < 0xe000)) continue;
    yield text;
  }
}

const _times = [
  '2026-06-15', '20260615', '2026-06-15T17:20:00.000',
  '2026-06-15T17:20:01.234567', '2026-06-15 17:20:01.2', '2026-06-15T17',
  '2026-06-15T17:20', '2026-06-15T172001', '2026-06-15T17:20:01,5',
  '2026-06-15T17:20:01.123456789', '2026-06-15T17:20:00.000Z',
  '2026-06-15T17:20:00z', '2026-06-15T17:20:00 Z', '2026-06-15T17:20:00+02:00',
  '2026-06-15T17:20:00-0530', '2026-06-15T17:20:00 +02', '2026-06-15T23:59:60',
  '2026-06-15T25:61:00', '2026-13-01', '2026-00-10', '2026-06-31',
  '2026-01-00', '+2026-06-15', '-0001-01-15', '0000-01-15', '012026-06-15',
  '2026-6-15', '26-06-15', '2026-06-15T', '2026-06-15T1:20', '2026-06-15Z',
  '2026-06-15\n', ' 2026-06-15', '2026-06-15 ', '', 'today', '2026/06/15',
  '2026-06-15T17:20:00.', '2026-06-15T17:20:00+2', '٢٠٢٦-06-15',
];

/// Time zones of devices: with an offset of zero, a change at midnight and one
/// of half an hour among them.
const _deviceZones = [
  'Europe/Berlin', 'Europe/London', 'America/New_York', 'Asia/Beirut', //
  'Australia/Lord_Howe',
];

/// The instants of local times in [zone]. A process has only one local time
/// zone, so another one is started for it.
Object _localTimes(String zone) {
  final result = Process.runSync(
    'dart',
    ['native-android/tools/reference/local_times.dart'],
    environment: {'TZ': zone},
  );
  if (result.exitCode != 0) throw StateError('${result.stderr}');
  return jsonDecode(result.stdout as String);
}

/// Coordinates and numbers at which the notation changes. Java before version
/// 19 writes a few numbers far outside of these with needless digits.
Iterable<double> _doubles() sync* {
  yield* [
    0, -0.0, 1, -1, 0.1, 0.65, 0.8, 52.52, 13.405, 100, 1e6, 1e7, 12345678.9, //
    1e20, 1e21, 1.5e21, 1.7976931348623157e308, 0.001, 0.0005, -0.00012, 1e-5,
    1e-6, 9.99e-7, 1e-7, -1.5e-7, 2e-3, 1 / 3,
  ];
  final random = Random(1);
  for (var i = 0; i < 300; i++) {
    final digits = 1 + i % 7;
    final value = random.nextDouble() * pow(10, random.nextInt(4)) / 1000 * 180;
    yield double.parse((value - 90).toStringAsFixed(digits));
  }
}

const _byteSamples = [
  <int>[],
  [0x5b, 0x5d],
  [0xef, 0xbb, 0xbf, 0x5b, 0x5d],
  [0xef, 0xbb, 0xbf, 0xef, 0xbb, 0xbf, 0x5b, 0x5d],
  [0x61, 0xef, 0xbb, 0xbf],
  [0xef, 0xbb],
  [0xff, 0xfe, 0x00],
  [0xc3, 0xa4],
  [0xc3],
  [0xc3, 0x28],
  [0xc0, 0x80],
  [0xe2, 0x82, 0xac],
  [0xe2, 0x82],
  [0xf0, 0x9f, 0x98, 0x80],
  [0xf0, 0x9f, 0x98],
  [0xed, 0xa0, 0x80],
  [0xf4, 0x90, 0x80, 0x80],
  [0xf8, 0x88, 0x80, 0x80, 0x80],
  [0x80],
  [0x61, 0x00, 0x62],
];

const _zones = [
  'Berlin', 'São Paulo', 'Washington, D.C.', '17.38,78.46', '-33.87,151.21',
  'Zürich', 'Ålesund', "N'Djamena", 'Saint-Étienne', 'München/Süd', 'A&B=C',
  'Köln?', '#1', '100%', 'a+b', '東京', 'Москва', 'Oma 👵', '(Test)*!~_.-',
  '"quoted"', r'back\slash', 'a|b', '<x>', '[y]', '{z}', '^`', ' leading',
  'tab\there', '~moon', ':help', '@github', 'e\u0301',
];

/// What [change] stores, with the types that the plugin gets the values in.
Future<Map<String, Object?>> _stored(Future<void> Function() change) async {
  _emptyPreferences();
  final store = _TypedStore();
  SharedPreferencesStorePlatform.instance = store;
  await change();
  return store.values;
}

class _TypedStore extends InMemorySharedPreferencesStore {
  _TypedStore() : super.empty();

  final values = <String, List<Object>>{};

  @override
  Future<bool> setValue(String valueType, String key, Object value) {
    values[key] = [valueType, value];
    return super.setValue(valueType, key, value);
  }
}

Future<void> _changeSettings() async {
  final settings = SettingsProvider();
  await settings.load();
  await settings.setThemeMode(ThemeMode.dark);
  await settings.setUse24hr(false);
  await settings.setShowSeconds(false);
  await settings.setShowSecondsLocal(true);
  await settings.setShowMoreInfo(false);
  await settings.setShowSunTimes(false);
  await settings.setShowMoonPhase(false);
  await settings.setShowTimeDiff(false);
  await settings.setShowCalendarWeek(false);
  await settings.setShowUtcOffset(true);
  await settings.setShowIanaZone(true);
  await settings.setShowDayOfYear(true);
  await settings.setShowCoordinates(true);
  await settings.setUseFahrenheit(true);
  await settings.setUseCustomColor(true);
  await settings.setColorIndex(18);
  await settings.setWttrServer('https://weather.example.org');
  await settings.setWidgetOpacity(0.1 + 0.2);
  await settings.setWidgetLayout('compact');
  await settings.setHomeOverview(true);
}

Future<void> _changeCities() async {
  final bundled = _bundledCities();
  City city(String name) => bundled.firstWhere((city) => city.name == name);
  final village = _backup(appVersion: '').customCities.single;
  final cities = FakeCityRepository(bundled);
  await cities.saveCustomCities([village]);
  await cities.saveFavorites([city('New York'), city('Munich').withLabel('Oma "Lotti"\n👵🏽'), village]);
  await cities.saveCurrentIndex(2);
  await cities.saveWidgetCity(7, city('Tokyo'));
  await cities.saveWidgetCity(12, village);
  await cities.saveWidgetCity(9, city('Berlin'));
  await cities.removeWidgetCities([9]);
  await cities.replaceWidgetCity(village, city('Oslo').withLabel('Süd'));
}

List<City> _bundledCities() => [
      for (final city in jsonDecode(File('assets/data/cities.json').readAsStringSync()) as List)
        City.fromJson(city),
    ];

typedef _WidgetSync = ({
  String name,
  String language,

  /// The first day of the forecast.
  String day,

  /// When the weather is downloaded, in UTC.
  String now,

  /// Names of bundled cities, with a name of the user after a colon.
  List<String> favorites,
  Map<int, String> widgets,
  bool fahrenheit,
});

const _widgetSyncs = <_WidgetSync>[
  (
    name: 'favorites and widgets with their own city',
    language: 'en',
    day: '2026-10-03',
    now: '2026-10-03T15:20:00.123Z',
    favorites: ['New York', 'Munich', 'Tokyo:Oma "Lotti"', 'Kathmandu', 'Sydney', 'Cairo', 'Berlin'],
    widgets: {7: 'Tokyo', 12: 'Adelaide:Tante'},
    fahrenheit: false,
  ),
  (
    name: 'German while the clocks are set back',
    language: 'de',
    day: '2026-10-24',
    now: '2026-10-24T21:59:59.999Z',
    favorites: ['Munich', 'Rome'],
    widgets: {7: 'London'},
    fahrenheit: false,
  ),
  (
    name: 'French while the clocks are set ahead',
    language: 'fr',
    day: '2026-03-28',
    now: '2026-03-28T05:00:00Z',
    favorites: ['Brussels'],
    widgets: {7: 'New York'},
    fahrenheit: true,
  ),
  (
    name: 'Spanish while New York sets its clocks back',
    language: 'es',
    day: '2026-10-31',
    now: '2026-10-31T12:00:00Z',
    favorites: ['New York'],
    widgets: {},
    fahrenheit: true,
  ),
  (
    name: 'Portuguese with a forecast that is over',
    language: 'pt',
    day: '2026-01-01',
    now: '2026-01-09T12:00:00Z',
    favorites: ['Lisbon'],
    widgets: {7: 'Auckland'},
    fahrenheit: false,
  ),
];

/// What the app hands to the home screen widgets.
Future<Map<String, Object?>> _syncWidgets(WidgetTester tester, _WidgetSync sync) async {
  final bundled = _bundledCities();
  final repository = FakeCityRepository(bundled);
  final widgets = HomeWidgetRecorder.install()
    ..installedWidgetIds = [5, ...sync.widgets.keys];
  _emptyPreferences();
  City city(String text) {
    final [name, ...label] = text.split(':');
    final city = bundled.firstWhere((city) => city.name == name);
    return label.isEmpty ? city : city.withLabel(label.single);
  }

  await repository.saveFavorites(sync.favorites.map(city).toList());
  for (final MapEntry(:key, :value) in sync.widgets.entries) {
    await repository.saveWidgetCity(key, city(value));
  }
  final settings = await loadSettings();
  await settings.setUseFahrenheit(sync.fahrenheit);
  await settings.setWidgetOpacity(0.35);
  await settings.setWidgetLayout('compact');
  await settings.setUse24hr(false);

  final answer = _edited((json) {
    for (final (index, day) in (json['weather'] as List).indexed) {
      day['date'] = DateTime.parse('${sync.day}T00:00:00Z')
          .add(Duration(days: index))
          .toIso8601String()
          .substring(0, 10);
    }
  });
  late int background, primary, secondary;
  await pumpPage(
    tester,
    Builder(
      key: UniqueKey(),
      builder: (context) {
        final colors = Theme.of(context).colorScheme;
        background = colors.primaryContainer.toARGB32();
        primary = colors.onPrimaryContainer.toARGB32();
        secondary = colors.primary.toARGB32();
        return TextButton(
          onPressed: () => HomeWidgetSync(
            cities: repository,
            weather: WeatherService(
              clock: () => DateTime.parse(sync.now),
              client: MockClient((_) async => http.Response.bytes(utf8.encode(answer), 200)),
            ),
          ).sync(context, settings),
          child: const Text('sync'),
        );
      },
    ),
    settings: settings,
    cities: repository,
    locale: Locale(sync.language),
  );
  await tester.tap(find.text('sync'));
  await tester.pump(const Duration(seconds: 2));
  return {
    'name': sync.name,
    'language': sync.language,
    'day': sync.day,
    'now': sync.now,
    'favorites': sync.favorites,
    'widgets': {
      for (final MapEntry(:key, :value) in sync.widgets.entries) '$key': value,
    },
    'fahrenheit': sync.fahrenheit,
    'colors': [background, primary, secondary],
    'written': _withoutOffsets(widgets.current),
  };
}

/// [written] without the offsets of the next two years, which begin with the
/// present time. The native widgets read the time zones of the app instead.
Map<String, Object?> _withoutOffsets(Map<String, Object?> written) => {
      for (final MapEntry(:key, :value) in written.entries)
        if (!key.startsWith('offsets'))
          key: key == 'favorites'
              ? jsonEncode([
                  for (final row in jsonDecode(value as String) as List)
                    (row as Map)..remove('offsets'),
                ])
              : value,
    };

/// A backup with everything that is written in a way of its own: texts with
/// quotation marks, line breaks and symbols, numbers with an exponent in
/// Kotlin, missing values and a time with microseconds.
AppBackup _backup({required String appVersion}) {
  const village = City(
    name: r'Dörfchen / "Süd" \ 1',
    country: '',
    timeZone: 'Europe/London',
    flag: '',
    utc: '+01:00',
    weatherZone: 'Dörfchen',
    latitude: 51.4778,
    longitude: -0.0005,
    isCustom: true,
  );
  const tokyo = City(
    name: 'Tokyo',
    country: 'Japan',
    timeZone: 'Asia/Tokyo',
    flag: 'jp.webp',
    utc: '+09:00',
    weatherZone: '35.69,139.69',
    latitude: 35.6895,
    longitude: 139.0,
    population: 9733276,
    isCapital: true,
  );
  const paris = City(
    name: 'Paris',
    country: 'France',
    timeZone: 'Europe/Paris',
    flag: 'fr.webp',
    utc: '+02:00',
    weatherZone: '48.86,2.35',
    latitude: 48.85341,
    longitude: 2.3488,
  );
  return AppBackup(
    appVersion: appVersion,
    exportedAt: DateTime.utc(2026, 12, 14, 10, 30, 5, 6, 7),
    favorites: [City.berlin, tokyo, paris.withLabel('Oma "Lotti"\n👵🏽'), village],
    currentCityIndex: 1,
    customCities: const [village],
    settings: const BackupSettings(
      themeMode: ThemeMode.dark,
      useCustomColor: true,
      colorIndex: 2,
      use24hr: false,
      showSeconds: false,
      showSecondsLocal: true,
      showMoreInfo: false,
      showSunTimes: false,
      showMoonPhase: false,
      showTimeDiff: false,
      showCalendarWeek: false,
      showUtcOffset: true,
      showIanaZone: true,
      showDayOfYear: true,
      showCoordinates: true,
      useFahrenheit: true,
      homeOverview: true,
      wttrServer: 'https://weather.example.org',
      widgetOpacity: 0.35,
      widgetLayout: 'compact',
    ),
  );
}

/// A backup of someone who changed nothing and has no city of their own.
final _plainBackup = AppBackup(
  appVersion: '1.14.0',
  exportedAt: DateTime.utc(2026, 12, 14, 10, 30),
  favorites: const [City.berlin],
  currentCityIndex: 0,
  customCities: const [],
  settings: const BackupSettings(),
);

/// What becomes of the text of a backup file: the backup as it would be
/// written again, or the error.
Map<String, Object?> _restored(String source) {
  try {
    return {'backup': jsonEncode(AppBackup.fromJsonString(source).toJson())};
  } on BackupException catch (e) {
    return {
      'error': e.error.name,
      'schemaVersion': ?e.schemaVersion,
    };
  }
}

/// Name and text of files that a user could choose.
Iterable<(String, String)> _backupSources() sync* {
  String edited(void Function(Map<String, dynamic> json, Map<String, dynamic> data) edit) {
    final json = jsonDecode(jsonEncode(_plainBackup.toJson())) as Map<String, dynamic>;
    edit(json, json['data'] as Map<String, dynamic>);
    return jsonEncode(json);
  }

  yield ('everything', _backup(appVersion: '1.15.0').toJsonString());
  for (final (name, source) in [
    ('empty', ''), ('no JSON', '{broken'), ('a list', '[1, 2, 3]'), ('a text', '"backup"'), //
    ('null', 'null'), ('an empty object', '{}'), ('a word that is no JSON', '{"format": backup}'),
    ('a line break in a text', '{"format": "de.ericz.worldclockv2.backup\n"}'),
  ]) {
    yield (name, source);
  }

  Map<String, dynamic> city(Map<String, Object?> changes) =>
      {...City.berlin.toJson(), ...changes};
  for (final (name, edit) in <(String, void Function(Map<String, dynamic>, Map<String, dynamic>))>[
    ('unchanged', (json, data) {}),
    ('another format', (json, data) => json['format'] = 'other.app'),
    ('a format as a number', (json, data) => json['format'] = 1),
    ('no format', (json, data) => json.remove('format')),
    ('version 0', (json, data) => json['schemaVersion'] = 0),
    ('version -1', (json, data) => json['schemaVersion'] = -1),
    ('version 1.0', (json, data) => json['schemaVersion'] = 1.0),
    ('version as a text', (json, data) => json['schemaVersion'] = '1'),
    ('no version', (json, data) => json.remove('schemaVersion')),
    ('version 2', (json, data) => json['schemaVersion'] = 2),
    ('version 99 without data', (json, data) => json
      ..['schemaVersion'] = 99
      ..remove('data')),
    ('a huge version', (json, data) => json['schemaVersion'] = 9007199254740993),
    ('no data', (json, data) => json.remove('data')),
    ('data as a list', (json, data) => json['data'] = <Object?>[]),
    ('no app version', (json, data) => json.remove('appVersion')),
    ('app version as a number', (json, data) => json['appVersion'] = 2),
    ('no time', (json, data) => json.remove('exportedAt')),
    ('an unreadable time', (json, data) => json['exportedAt'] = 'yesterday'),
    ('a time as a number', (json, data) => json['exportedAt'] = 1790000000),
    ('a time with an offset', (json, data) => json['exportedAt'] = '2026-12-14T10:30:00.5+02:00'),
    ('unknown keys', (json, data) {
      json['futureRootField'] = {'enabled': true};
      data['groups'] = ['Work', 'Family'];
      data['settings']['analogClock'] = true;
      data['favorites'][0]['altitude'] = 34;
    }),
    ('only favorites', (json, data) => data
      ..remove('currentCityIndex')
      ..remove('customCities')
      ..remove('settings')),
    ('nulls', (json, data) => data
      ..['currentCityIndex'] = null
      ..['customCities'] = null
      ..['settings'] = null),
    ('no favorites', (json, data) => data.remove('favorites')),
    ('favorites are null', (json, data) => data['favorites'] = null),
    ('favorites are empty', (json, data) => data['favorites'] = <Object?>[]),
    ('favorites are an object', (json, data) => data['favorites'] = <String, Object?>{}),
    ('a favorite is a text', (json, data) => data['favorites'] = ['Berlin']),
    ('a favorite is null', (json, data) => data['favorites'] = [null]),
    ('custom cities are a text', (json, data) => data['customCities'] = 'none'),
    ('a custom city is a number', (json, data) => data['customCities'] = [1]),
    ('settings are a list', (json, data) => data['settings'] = <Object?>[]),
    ('settings are empty', (json, data) => data['settings'] = <String, Object?>{}),
    ('an index too high', (json, data) => data['currentCityIndex'] = 99),
    ('an index too low', (json, data) => data['currentCityIndex'] = -1),
    ('a huge index', (json, data) => data['currentCityIndex'] = 9007199254740993),
    ('an index as a double', (json, data) => data
      ..['favorites'] = [city({}), city({'name': 'Potsdam'})]
      ..['currentCityIndex'] = 1.0),
    ('the second city', (json, data) => data
      ..['favorites'] = [city({}), city({'name': 'Potsdam'})]
      ..['currentCityIndex'] = 1),
    ('duplicates', (json, data) => data
      ..['favorites'] = [
        city({'flag': 'de.png'}),
        city({'label': 'Oma'}),
        city({'name': 'Potsdam'}),
      ]
      ..['currentCityIndex'] = 2),
    for (final index in [0, 1, 3, 4, 99])
      ('city $index after duplicates', (json, data) => data
        ..['favorites'] = [
          for (final name in ['A', 'A', 'B', 'A', 'C']) city({'name': name}),
        ]
        ..['currentCityIndex'] = index),
    ('custom favorites missing from the custom cities', (json, data) => data
      ..['favorites'] = [
        city({}),
        city({'name': 'A', 'isCustom': true}),
        city({'name': 'B', 'isCustom': true}),
      ]
      ..['customCities'] = [
        city({'name': 'B', 'isCustom': true, 'utc': '+05:00'}),
        city({'name': 'C'}),
      ]),
    ('equal custom cities', (json, data) => data['customCities'] = [
        city({'name': 'A', 'isCustom': true}),
        city({'name': 'A', 'isCustom': true, 'utc': '+05:00'}),
      ]),
    ('a custom city as the only favorite', (json, data) =>
        data['favorites'] = [city({'name': 'A', 'isCustom': true})]),
    ('an unknown time zone', (json, data) => data['favorites'] = [city({'timeZone': 'Europe/Kyiv'})]),
    for (final field in ['name', 'country', 'timeZone', 'flag', 'utc', 'weatherZone']) ...[
      ('an empty $field', (json, data) => data['favorites'] = [city({field: ''})]),
      ('a blank $field', (json, data) => data['favorites'] = [city({field: ' \n'})]),
      ('$field with 300 characters', (json, data) => data['favorites'] = [city({field: 'x' * 300})]),
      ('$field with 301 characters', (json, data) => data['favorites'] = [city({field: 'x' * 301})]),
      ('$field with 151 symbols', (json, data) => data['favorites'] = [city({field: '👵' * 151})]),
      ('no $field', (json, data) => data['favorites'][0].remove(field)),
      ('$field as a number', (json, data) => data['favorites'] = [city({field: 1})]),
    ],
    for (final flag in ['../secret.webp', 'sub/de.webp', r'sub\de.webp', '..', 'de.png', '.png', 'DE.PNG'])
      ('flag $flag', (json, data) => data['favorites'] = [city({'flag': flag})]),
    for (final (latitude, longitude) in [
      (90, 180), (-90.0, -180.0), (90.0001, 0), (-91, 13.4), (52.5, 180.5), (52.5, -181), //
      ('52', 13), (null, 200), (52.5, null), (0, -0.0004), (true, 1),
    ])
      ('at $latitude, $longitude', (json, data) =>
          data['favorites'] = [city({'latitude': latitude, 'longitude': longitude})]),
    ('a population with a fraction', (json, data) => data['favorites'] = [city({'population': 12.7})]),
    ('a population as a text', (json, data) => data['favorites'] = [city({'population': '12'})]),
    ('capital and custom as texts', (json, data) =>
        data['favorites'] = [city({'capital': 'true', 'isCustom': 1})]),
    ('a label', (json, data) => data['favorites'] = [city({'label': 'Oma'})]),
    ('an empty label', (json, data) => data['favorites'] = [city({'label': ''})]),
    ('a blank label', (json, data) => data['favorites'] = [city({'label': ' \t'})]),
    ('a label with 300 characters', (json, data) => data['favorites'] = [city({'label': 'x' * 300})]),
    ('a label with 301 characters', (json, data) => data['favorites'] = [city({'label': 'x' * 301})]),
    ('a label as a number', (json, data) => data['favorites'] = [city({'label': 1})]),
    ('a label that is null', (json, data) => data['favorites'] = [city({'label': null})]),
    for (final theme in ['dark', 'LIGHT', 'System', 'unknown', '', 1, null])
      ('theme $theme', (json, data) => data['settings']['themeMode'] = theme),
    for (final index in [0, 18, 19, -1, 4.0, '4', null])
      ('color $index', (json, data) => data['settings']['colorIndex'] = index),
    for (final server in [
      'https://weather.example.org', 'http://weather.example.org', 'not-a-valid-url', //
      'https://wttr.in/', 'https://wttr.in\n', 'https://localhost', 1, null, //
      'https://wttr.in:8443', 'http://192.168.1.10:8002', 'https://wttr.in:', //
      'https://wttr.in:123456', 'https://wttr.in:8443/', ' https://wttr.in', //
      'https://wttr:8002', 'https://[::1]:8002', 'http://[2001:db8::1]', 'https://wttr.in:0', //
      'https://wttr.in:65535', 'https://wttr.in:65536', 'https://user@wttr.in', //
      'https://999.1.1.1', 'HTTPS://WTTR.IN', 'https://-bad.example.org', 'https://wttr.in?x',
    ])
      ('server $server', (json, data) => data['settings']['wttrServer'] = server),
    ('a server with 2048 characters', (json, data) =>
        data['settings']['wttrServer'] = 'https://${'a' * 2036}.org'),
    ('a server with 2049 characters', (json, data) =>
        data['settings']['wttrServer'] = 'https://${'a' * 2037}.org'),
    for (final opacity in [0, 0.0, 0.05, 0.1, 0.11, 1, 5.0, -0.1, '0.5', null])
      ('opacity $opacity', (json, data) => data['settings']['widget']['opacity'] = opacity),
    for (final layout in ['compact', 'detailed', 'huge', 'Compact', 1, null])
      ('layout $layout', (json, data) => data['settings']['widget']['layout'] = layout),
    ('widget as a text', (json, data) => data['settings']['widget'] = 'compact'),
    ('no widget', (json, data) => data['settings'].remove('widget')),
    ('switches of another type', (json, data) => (data['settings'] as Map<String, dynamic>).addAll({
          'use24hr': 'false', 'showSeconds': 0, 'showSecondsLocal': 'true', 'showMoreInfo': null, //
          'useCustomColor': 1, 'homeOverview': 'yes', 'useFahrenheit': 1.0,
        })),
    ('all switches turned', (json, data) {
      final settings = data['settings'] as Map<String, dynamic>;
      settings.updateAll((key, value) => value is bool ? !value : value);
    }),
  ]) {
    yield (name, edited(edit));
  }
  for (final opacity in ['1e999', '-1e999']) {
    yield ('an opacity of $opacity', edited((json, data) => data['settings']['widget']['opacity'] = 0.25)
        .replaceFirst('"opacity":0.25', '"opacity":$opacity'));
  }
  yield ('an infinite latitude', edited((json, data) => data['favorites'] = [city({'latitude': 0.25})])
      .replaceFirst('"latitude":0.25', '"latitude":1e999'));
}

/// The text of the weather cache after each of three downloads.
Future<List<String>> _storedCaches() async {
  _emptyPreferences();
  var now = DateTime.utc(2026, 10, 3, 12);
  final service = WeatherService(
    clock: () => now,
    client: MockClient(
      (_) async => http.Response.bytes(utf8.encode(wttrBerlinFixture), 200),
    ),
  );
  final stored = <String>[];
  for (final (zone, lang, time) in [
    ('Berlin', 'de', now),
    ('São Paulo', null, DateTime.utc(2026, 10, 3, 12, 1)),
    ('Berlin', 'de', DateTime.utc(2026, 10, 3, 12, 2, 0, 0, 5)),
  ]) {
    now = time;
    await service.refresh(server: 'https://wttr.in', zone: zone, lang: lang);
    final prefs = await SharedPreferences.getInstance();
    stored.add(prefs.getString(WeatherService.cacheKey)!);
  }
  return stored;
}

/// What the model makes of an answer of the server.
Map<String, Object?> _answer(String name, String? lang, String source) => {
      'name': name,
      'lang': lang,
      'source': source,
      'report': _orNull(
        () => _report(
          WeatherReport.fromWttr(
            jsonDecode(source),
            fetchedAt: DateTime.utc(2026, 10, 3, 17, 20, 1, 234, 567),
            lang: lang,
          ),
        ),
      ),
    };

Map<String, Object?> _report(WeatherReport report) => {
      'json': jsonEncode(report.toJson()),
      'symbols': [
        for (final night in [false, true]) report.current.symbol(night: night),
      ],
      'days': [
        for (final day in report.days)
          [
            day.chanceOfRain,
            day.chanceOfSnow,
            day.representative?.hour,
            day.representative?.summary(fahrenheit: true, night: true),
          ],
      ],
      if (report.days.length > 1)
        'upcoming': [
          for (final now in [
            DateTime.utc(2026, 10, 2, 23, 59),
            DateTime.utc(2026, 10, 3, 16, 29, 59),
            DateTime.utc(2026, 10, 3, 16, 30),
            DateTime.utc(2026, 10, 4),
            DateTime.utc(2026, 10, 5, 22, 45),
          ])
            {
              'now': now.toIso8601String().replaceFirst('Z', ''),
              'hours': [
                for (final slot in report.upcomingHours(now))
                  slot.time.toIso8601String().replaceFirst('Z', ''),
              ],
              'days': report.upcomingDays(now).length,
              'today': report.dayOf(now) != null,
            },
        ],
    };

String _edited(void Function(Map<String, dynamic> json) edit) {
  final json = jsonDecode(wttrBerlinFixture) as Map<String, dynamic>;
  edit(json);
  return jsonEncode(json);
}

/// Name, language and body of answers a server could send.
Iterable<(String, String?, String)> _answers() sync* {
  yield ('Berlin', null, wttrBerlinFixture);
  yield ('Berlin', 'de', wttrBerlinFixture);
  yield ('without UV and moon', null, wttrBerlinWithoutUvAndMoon);
  for (final (lang, text) in [
    ('es', 'Parcialmente nublado '),
    ('fr', ' Éclaircies'),
    ('pt', 'Céu limpo'),
  ]) {
    yield (
      lang,
      lang,
      _edited((json) {
        (json['current_condition'] as List).first['lang_$lang'] = [
          {'value': text},
        ];
        (json['weather'] as List).first['hourly'][0]['lang_$lang'] = [
          {'value': text},
        ];
      }),
    );
  }

  const current =
      '"current_condition":[{"weatherCode":"113","temp_C":"5","temp_F":"41"}]';
  String describedBy(String description) =>
      '{"current_condition":[{"temp_C":"5","temp_F":"41",$description}]}';
  String at(String area) => '{$current,"nearest_area":[$area]}';
  for (final (name, source) in [
    ('no JSON', '<html>'),
    ('empty', ''),
    ('a list', '[]'),
    ('a text', '"location not found"'),
    ('null', 'null'),
    ('no current weather', '{"weather":[]}'),
    ('empty current weather', '{"current_condition":[]}'),
    ('current weather is null', '{"current_condition":null}'),
    ('current weather is an object', '{"current_condition":{"temp_C":"5","temp_F":"41"}}'),
    ('current weather is a text', '{"current_condition":["5"]}'),
    ('only current weather', '{$current}'),
    ('days are null', '{$current,"weather":null}'),
    ('days are an object', '{$current,"weather":{}}'),
    ('a day is a text', '{$current,"weather":["today"]}'),
    ('a day without a date', '{$current,"weather":[{}]}'),
    ('a day with only a date', '{$current,"weather":[{"date":"2026-10-03"}]}'),
    ('a date as a number', '{$current,"weather":[{"date":20261003}]}'),
    ('an unreadable date', '{$current,"weather":[{"date":"3 Oct"}]}'),
    ('a date that counts on', '{$current,"weather":[{"date":"2026-09-33"}]}'),
    ('hours are null', '{$current,"weather":[{"date":"2026-10-03","hourly":null}]}'),
    ('hours are a text', '{$current,"weather":[{"date":"2026-10-03","hourly":"x"}]}'),
    ('an hour is null', '{$current,"weather":[{"date":"2026-10-03","hourly":[null]}]}'),
    ('odd hours', '{$current,"weather":[{"date":"2026-10-03","hourly":[{"time":"2400"},{"time":"-300"},{"time":"150"},{"time":1200},{}]}]}'),
    ('astronomy is empty', '{$current,"weather":[{"date":"2026-10-03","astronomy":[]}]}'),
    ('astronomy is a text', '{$current,"weather":[{"date":"2026-10-03","astronomy":["x"]}]}'),
    ('astronomy is an object', '{$current,"weather":[{"date":"2026-10-03","astronomy":{}}]}'),
    ('sun times of any form', '{$current,"weather":[{"date":"2026-10-03","astronomy":[{"sunrise":711,"sunset":[null]}]}]}'),
    ('area is empty', '{$current,"nearest_area":[]}'),
    ('area is null', '{$current,"nearest_area":[null]}'),
    ('area is a text', '{$current,"nearest_area":["x"]}'),
    ('area is a number', '{$current,"nearest_area":[5]}'),
    ('area is a list', '{$current,"nearest_area":[[{"latitude":"52.5","longitude":"13"}]]}'),
    ('area is an object', '{$current,"nearest_area":{}}'),
    for (final (latitude, longitude) in [
      ('90', '-180'), ('-90', '180'), ('90.0001', '0'), ('-91', '13.4'), ('52.5', '180.5'), //
      ('52.5', '-181'), ('NaN', '13.4'), ('Infinity', '13.4'), ('52.5', '-Infinity'), //
      ('1e999', '13.4'), ('52.5d', '13.4'), ('0x10', '13.4'), ('5.25e1', '+13.4'), //
      ('\n52.5', '13.4\t'), ('52,5', '13.4'), ('.5', '5.'), (52, true), (-0.0, 0),
    ])
      ('at ${jsonEncode(latitude)}, ${jsonEncode(longitude)}',
          at(jsonEncode({'latitude': latitude, 'longitude': longitude, 'areaName': [{'value': 'A'}]}))),
    ('area without a longitude', '{$current,"nearest_area":[{"latitude":"52.5"}]}'),
    ('area with numbers', '{$current,"nearest_area":[{"latitude":52.5,"longitude":-0.0004}]}'),
    ('area with spaces', '{$current,"nearest_area":[{"latitude":" 52.5 ","longitude":"13"}]}'),
    ('area with words', '{$current,"nearest_area":[{"latitude":"north","longitude":"13"}]}'),
    ('a place', at('{"areaName":[{"value":"Steinrode"}],"region":[{"value":" Thuringen "}],"country":[{"value":"Germany"}]}')),
    ('a place named like its region', at('{"areaName":[{"value":"Berlin"}],"region":[{"value":"Berlin "}]}')),
    ('a place without a region', at('{"areaName":[{"value":"Berlin"}],"region":[]}')),
    ('a region without a place', at('{"areaName":[{"value":" "}],"region":[{"value":"Thuringen"}]}')),
    ('a place without a name', at('{"areaName":[{"value":""}],"region":[{"value":" "}]}')),
    ('places of other forms', at('{"areaName":"Berlin","region":[{"value":5}]}')),
    ('places in other lists', at('{"areaName":["Berlin"],"region":[{"name":"Berlin"},{"value":"Berlin"}]}')),
    ('the first of two places', at('{"areaName":[{"value":"A"},{"value":"B"}],"region":[{"value":"C"}]}')),
    ('numbers instead of texts', '{"current_condition":[{"weatherCode":116,"temp_C":-5,"temp_F":23,"humidity":70.0,"uvIndex":3}]}'),
    ('odd numbers', '{"current_condition":[{"weatherCode":" 116 ","temp_C":"+5","temp_F":"41.0","humidity":"70%","windspeedKmph":true,"uvIndex":"-1"}]}'),
    ('odd UV indexes', '{$current,"weather":[{"date":"2026-10-03","uvIndex":"4.5"},{"date":"2026-10-04","uvIndex":"+4"},{"date":"2026-10-05","uvIndex":4.0}]}'),
    ('no temperature', '{"current_condition":[{"weatherCode":"113"}]}'),
    ('no Fahrenheit', '{"current_condition":[{"weatherCode":"113","temp_C":"5"}]}'),
    ('no Celsius', '{"current_condition":[{"weatherCode":"113","temp_F":"41"}]}'),
    ('no temperature in the forecast', '{$current,"weather":[{"date":"2026-10-03","mintempC":"","hourly":[{"time":"0","tempC":"n/a"}]}]}'),
    ('a description as a number', describedBy('"weatherDesc":[{"value":5}]')),
    ('a description that is null', describedBy('"weatherDesc":[{"value":null}]')),
    ('no description', describedBy('"weatherDesc":[]')),
    ('a description as a text', describedBy('"weatherDesc":"Sunny"')),
    ('a description in a text', describedBy('"weatherDesc":["Sunny"]')),
    ('moon and UV index', '{$current,"weather":[{"date":"2026-10-03","uvIndex":7,"astronomy":[{"moon_phase":" full MOON ","moon_illumination":" 100 "}]}]}'),
    ('unknown moon and UV index', '{$current,"weather":[{"date":"2026-10-03","uvIndex":"n/a","astronomy":[{"moon_phase":"Blue Moon","moon_illumination":"-1"}]}]}'),
  ]) {
    yield (name, null, source);
  }
  for (final (name, translation) in [
    ('no translation', null), ('an empty translation', '[]'), //
    ('a translation that is null', 'null'), ('a blank translation', '[{"value":" "}]'),
    ('a translation as a text', '"Sonnig"'), ('a translation in a text', '["Sonnig"]'),
    ('a translation without a value', '[{"text":"Sonnig"}]'),
    ('a translation as an object', '{"value":"Sonnig"}'),
    ('a translation', '[{"value":" Sonnig "},{"value":"Heiter"}]'),
  ]) {
    yield (
      name,
      'de',
      describedBy([
        if (translation != null) '"lang_de":$translation',
        '"weatherDesc":[{"value":"Sunny "}]',
      ].join(',')),
    );
  }
  for (final temperature in [
    '18.5', '18.49', '-0.5', '-18.5', '0.5', '05', '-05', '+5', '5.', '.5', //
    '-.5', '1e1', '1.25E1', '1e-1', ' 5 ', '5\n', '5 5', '5,5', '5d', '5f', //
    '5L', '٥', '−5', '--5', '+', '.', 'e1', '1e', 'NaN', 'Infinity', //
    '-Infinity', '1e999', '', ' ', 'n/a', 5, -5, 5.5, 1e1, true, null, [5], {},
  ]) {
    yield (
      'a temperature of ${jsonEncode(temperature)}',
      null,
      jsonEncode({
        'current_condition': [
          {'temp_C': temperature, 'temp_F': '41', 'FeelsLikeC': temperature},
        ],
      }),
    );
  }
}

/// Name and text of reports as they could be in the cache.
Iterable<(String, String)> _cachedReports() sync* {
  Map<String, dynamic> report() => WeatherReport.fromWttr(
        jsonDecode(wttrBerlinFixture),
        fetchedAt: DateTime.utc(2026, 10, 3, 17, 20, 1, 234, 567),
        lang: 'de',
      ).toJson();
  String edited(void Function(Map<String, dynamic> report) edit) {
    final json = jsonDecode(jsonEncode(report())) as Map<String, dynamic>;
    // One day is enough to see what a change does.
    (json['days'] as List).length = 1;
    edit(json);
    return jsonEncode(json);
  }

  yield ('as it is', jsonEncode(report()));
  Map<String, dynamic> day(Map<String, dynamic> json) => (json['days'] as List).first;
  Map<String, dynamic> hour(Map<String, dynamic> json) => (day(json)['hours'] as List).first;
  yield (
    'version 1.10',
    edited((json) {
      (json['current'] as Map)
        ..remove('uvIndex')
        ..remove('latitude')
        ..remove('longitude');
      day(json)
        ..remove('uvIndex')
        ..remove('moonPhase')
        ..remove('moonIllumination');
      for (final hour in day(json)['hours'] as List) {
        (hour as Map).remove('chanceOfSnow');
      }
    }),
  );
  for (final (name, edit) in <(String, void Function(Map<String, dynamic>))>[
    ('an unknown moon', (json) => day(json)['moonPhase'] = 'blueMoon'),
    ('a moon as a number', (json) => day(json)['moonPhase'] = 3),
    ('the sun times of older versions', (json) => day(json)
      ..['sunrise'] = '07:11 AM'
      ..['sunset'] = '06:39 PM'),
    ('sun times of another form', (json) => day(json)
      ..['sunrise'] = 711
      ..['sunset'] = null),
    ('a time with microseconds', (json) => json['fetchedAt'] = '2026-10-03T17:20:00.000001Z'),
    ('a time without', (json) => json['fetchedAt'] = '2026-10-03T17:20:00.000Z'),
    ('a time with an offset', (json) => json['fetchedAt'] = '2026-10-03T17:20:00.000+02:00'),
    ('a place', (json) => json['place'] = 'Steinrode, Thuringen'),
    ('an empty place', (json) => json['place'] = ''),
    ('a place that is null', (json) => json['place'] = null),
    ('a place as a number', (json) => json['place'] = 5),
    ('no time', (json) => json.remove('fetchedAt')),
    ('an unreadable time', (json) => json['fetchedAt'] = 'yesterday'),
    ('a time as a number', (json) => json['fetchedAt'] = 1790000000000),
    ('no code', (json) => json['current'].remove('code')),
    ('a code as a text', (json) => json['current']['code'] = '119'),
    ('a temperature with a fraction', (json) => json['current']['tempC'] = 20.0),
    ('a description that is null', (json) => json['current']['description'] = null),
    ('a UV index as a text', (json) => json['current']['uvIndex'] = '3'),
    ('only a latitude', (json) => json['current']['longitude'] = null),
    ('a longitude without a latitude', (json) => json['current']
      ..['latitude'] = null
      ..['longitude'] = 'x'),
    ('a latitude as a text', (json) => json['current']['latitude'] = '52'),
    ('coordinates without a fraction', (json) => json['current']
      ..['latitude'] = 52
      ..['longitude'] = 0.0004),
    ('no current weather', (json) => json.remove('current')),
    ('no days', (json) => json.remove('days')),
    ('an empty list of days', (json) => json['days'] = <Object?>[]),
    ('a day that is null', (json) => json['days'] = [null]),
    ('a day without hours', (json) => day(json).remove('hours')),
    ('a day without a date', (json) => day(json).remove('date')),
    ('a day without a temperature', (json) => day(json).remove('minC')),
    ('an hour without a temperature', (json) => hour(json).remove('tempF')),
    ('an hour as a text', (json) => hour(json)['hour'] = '0'),
    ('a chance of snow that is null', (json) => hour(json)['chanceOfSnow'] = null),
    ('a chance of snow as a text', (json) => hour(json)['chanceOfSnow'] = '1'),
    ('unknown fields', (json) => json
      ..['new'] = true
      ..['current']['new'] = 1),
  ]) {
    yield (name, edited(edit));
  }
}
