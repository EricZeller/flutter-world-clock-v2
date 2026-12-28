// Writes the names of countries and cities to the assets of the native app:
// one file per language from lib/data/place_names.g.dart, the source both
// apps share, so that only the language in use and the English names of the
// countries have to be loaded. Their licence notices go along.
//
//   dart run native-android/tools/generate_place_names.dart
//
// Run it again after tool/generate_place_names.dart.
import 'dart:convert';
import 'dart:io';

import 'package:world_clock_v2/data/place_names.g.dart';

const target = 'native-android/app/src/main/assets/place_names';

void main() {
  final root = File.fromUri(Platform.script).parent.parent.parent.path;
  for (final language in countryNames.keys) {
    _write(
      '$root/$target/$language.json',
      _json({
        'countries': countryNames[language]!,
        'cities': ?cityNames[language],
        'exonyms': ?cityExonyms[language],
      }),
    );
  }
  _write(
    '$root/$target/LICENSE.txt',
    _notices('$root/lib/data/place_names.g.dart'),
  );
}

void _write(String path, String text) {
  File(path)
    ..parent.createSync(recursive: true)
    ..writeAsStringSync('$text\n');
  stdout.writeln('Wrote $path');
}

/// [sections] as JSON with a line of its own for each name, like cities.json.
String _json(Map<String, Map<String, Object>> sections) {
  String object(Map<String, String> entries) => [
    '{',
    entries.entries
        .map((entry) => '${jsonEncode(entry.key)}:${entry.value}')
        .join(',\n'),
    '}',
  ].join('\n');
  return object(
    sections.map(
      (section, names) => MapEntry(
        section,
        object(names.map((name, value) => MapEntry(name, jsonEncode(value)))),
      ),
    ),
  );
}

/// The comment at the top of [source] without the words about the file itself.
String _notices(String source) {
  final comment = File(source)
      .readAsLinesSync()
      .takeWhile((line) => line.startsWith('//'))
      .map((line) => line.replaceFirst(RegExp('^// ?'), ''))
      .toList();
  final start = comment.indexWhere(
    (line) => line.startsWith('The names of the cities also'),
  );
  if (start < 0 || !comment.contains('UNICODE LICENSE V3')) {
    stderr.writeln('$source has no licence notices at its top');
    exit(1);
  }
  return [
    'The names of countries and cities in this folder come from the Unicode CLDR',
    '$cldrVersion (https://cldr.unicode.org).',
    '',
    ...comment.skip(start),
  ].join('\n');
}
