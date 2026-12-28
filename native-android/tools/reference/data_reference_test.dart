// Reference values of the Flutter app for the data layer of the native app:
// what its Dart code makes of JSON, times, weather and backups. Written to
// app/src/test/resources/reference/data_*.json, which the Kotlin tests read.
//
//   flutter test native-android/tools/reference/data_reference_test.dart
//
// The values do not depend on the time or the time zone of the computer.
import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/weather_symbols.dart';

import '../../../test/helpers/fake_wttr.dart';

const _folder = 'native-android/app/src/test/resources/reference';

void _write(String name, Object json) => File('$_folder/$name.json')
    .writeAsStringSync('${const JsonEncoder.withIndent(' ').convert(json)}\n');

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

/// The text of the weather cache after each of three downloads.
Future<List<String>> _storedCaches() async {
  SharedPreferences.setMockInitialValues({});
  var now = DateTime(2026, 10, 3, 12);
  final service = WeatherService(
    clock: () => now,
    client: MockClient(
      (_) async => http.Response.bytes(utf8.encode(wttrBerlinFixture), 200),
    ),
  );
  final stored = <String>[];
  for (final (zone, lang, time) in [
    ('Berlin', 'de', now),
    ('São Paulo', null, DateTime(2026, 10, 3, 12, 1)),
    ('Berlin', 'de', DateTime(2026, 10, 3, 12, 2, 0, 0, 5)),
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
            fetchedAt: DateTime(2026, 10, 3, 17, 20, 1, 234, 567),
            lang: lang,
          ),
        ),
      ),
    };

Map<String, Object?> _report(WeatherReport report) => {
      'json': jsonEncode(report.toJson()),
      'symbols': [
        for (final hour in [0, 6, 12, 18])
          report.current.symbolAt(DateTime.utc(2026, 10, 3, hour)),
      ],
      'nights': [
        for (final day in report.days)
          [for (final hour in day.hours) hour.isNight ? 1 : 0].join(),
      ],
      'days': [
        for (final day in report.days)
          [
            day.chanceOfRain,
            day.chanceOfSnow,
            day.representative?.hour,
            day.representative?.summary(fahrenheit: true),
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

/// One day with an hour every three hours at [latitude].
String _polar(String date, double? latitude, Object? sunrise, Object? sunset) =>
    jsonEncode({
      'current_condition': [
        {'weatherCode': '113', 'temp_C': '-3', 'weatherDesc': <Object?>[]},
      ],
      if (latitude != null)
        'nearest_area': [
          {'latitude': '$latitude', 'longitude': '18.957'},
        ],
      'weather': [
        {
          'date': date,
          'astronomy': [
            {'sunrise': sunrise, 'sunset': sunset},
          ],
          'hourly': [
            for (var hour = 0; hour < 24; hour += 3)
              {'time': '${hour * 100}', 'weatherCode': '113'},
          ],
        },
      ],
    });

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

  const current = '"current_condition":[{"weatherCode":"113","temp_C":"5"}]';
  for (final (name, source) in [
    ('no JSON', '<html>'),
    ('empty', ''),
    ('a list', '[]'),
    ('a text', '"location not found"'),
    ('null', 'null'),
    ('no current weather', '{"weather":[]}'),
    ('empty current weather', '{"current_condition":[]}'),
    ('current weather is null', '{"current_condition":null}'),
    ('current weather is an object', '{"current_condition":{"temp_C":"5"}}'),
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
    ('area is empty', '{$current,"nearest_area":[]}'),
    ('area is null', '{$current,"nearest_area":[null]}'),
    ('area is a text', '{$current,"nearest_area":["x"]}'),
    ('area is an object', '{$current,"nearest_area":{}}'),
    ('area without a longitude', '{$current,"nearest_area":[{"latitude":"52.5"}]}'),
    ('area with numbers', '{$current,"nearest_area":[{"latitude":52.5,"longitude":-0.0004}]}'),
    ('area with spaces', '{$current,"nearest_area":[{"latitude":" 52.5 ","longitude":"13"}]}'),
    ('area with words', '{$current,"nearest_area":[{"latitude":"north","longitude":"13"}]}'),
    ('numbers instead of texts', '{"current_condition":[{"weatherCode":116,"temp_C":-5,"temp_F":23,"humidity":70.0,"uvIndex":3}]}'),
    ('odd numbers', '{"current_condition":[{"weatherCode":" 116 ","temp_C":"+5","temp_F":"41.0","humidity":"70%","windspeedKmph":true,"uvIndex":"-1"}]}'),
    ('a description as a number', '{"current_condition":[{"weatherDesc":[{"value":5}]}]}'),
    ('a description that is null', '{"current_condition":[{"weatherDesc":[{"value":null}]}]}'),
    ('no description', '{"current_condition":[{"weatherDesc":[]}]}'),
    ('a description as a text', '{"current_condition":[{"weatherDesc":"Sunny"}]}'),
    ('a description in a text', '{"current_condition":[{"weatherDesc":["Sunny"]}]}'),
    ('moon and UV index', '{$current,"weather":[{"date":"2026-10-03","uvIndex":7,"astronomy":[{"moon_phase":" full MOON ","moon_illumination":" 100 "}]}]}'),
    ('unknown moon and UV index', '{$current,"weather":[{"date":"2026-10-03","uvIndex":"n/a","astronomy":[{"moon_phase":"Blue Moon","moon_illumination":"-1"}]}]}'),
  ]) {
    yield (name, null, source);
  }
  yield ('an empty translation', 'de', '{"current_condition":[{"lang_de":[],"weatherDesc":[{"value":"Sunny"}]}]}');
  yield ('no translation', 'de', '{"current_condition":[{"weatherDesc":[{"value":"Sunny "}]}]}');
  yield ('a translation as a text', 'de', '{"current_condition":[{"lang_de":"Sonnig","weatherDesc":[{"value":"Sunny"}]}]}');

  for (final latitude in [69.649, 78.0, 0.5, -77.846, null]) {
    for (final date in ['2026-06-21', '2026-12-15', '2026-03-21', '2026-09-23']) {
      yield ('polar $latitude $date', null, _polar(date, latitude, 'No sunrise', 'No sunset'));
    }
  }
  for (final (sunrise, sunset) in [
    ('12:00 AM', '12:00 AM'), ('01:24 AM', 'No sunset'), ('No sunrise', '08:30 PM'), //
    ('03:30 AM', '12:40 AM'), ('07:11 AM', '06:39 PM'), ('12:00 PM', '12:01 PM'),
    ('7:11 AM', '6:39 PM'), (' 07:11 AM ', '06:39 PM\n'), ('07:11am', '18:39'),
    ('07:11 AM', ''), ('', '06:39 PM'), (null, '06:39 PM'), (null, null), (711, 1839),
  ]) {
    yield ('sun $sunrise $sunset', null, _polar('2026-12-15', 69.649, sunrise, sunset));
  }
}

/// Name and text of reports as they could be in the cache.
Iterable<(String, String)> _cachedReports() sync* {
  Map<String, dynamic> report() => WeatherReport.fromWttr(
        jsonDecode(wttrBerlinFixture),
        fetchedAt: DateTime(2026, 10, 3, 17, 20, 1, 234, 567),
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
    ('midnight for both', (json) => day(json)
      ..['sunrise'] = '12:00 AM'
      ..['sunset'] = '12:00 AM'),
    ('no sun times', (json) => day(json)
      ..remove('sunrise')
      ..remove('sunset')),
    ('a time with microseconds', (json) => json['fetchedAt'] = '2026-10-03T17:20:00.000001'),
    ('a time without', (json) => json['fetchedAt'] = '2026-10-03T17:20:00.000'),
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
