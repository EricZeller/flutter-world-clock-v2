// Reference values: what the Dart code of the app calculates, written to JSON
// files that the tests of the native app compare their own results with. The
// generators are the `*_reference_test.dart` files in this folder:
//
//   flutter test native-android/tools/reference/logic_reference_test.dart
//
// They need no network and write the same files in every time zone. On another
// kind of computer the last digit of a sine can differ, and with it a time of
// the sun by a millisecond, which the native tests allow for. Run them again
// after a change of the Dart code or of the data in assets/; the native tests
// name the data that changed since.
import 'dart:convert';
import 'dart:io';

const referenceFolder = 'native-android/app/src/test/resources/reference';

/// Writes [values] to the file [name], one line per value so that changes can
/// be read. [inputs] are the files the values were calculated from, whose
/// hashes the native tests check first.
void writeReference(
  String name,
  Map<String, Object?> values, {
  List<String> inputs = const [],
}) {
  final file = File('$referenceFolder/$name.json');
  file.parent.createSync(recursive: true);
  file.writeAsStringSync(
    '${_lines({
      'inputs': {for (final path in inputs) path: fnv1a(File(path).readAsBytesSync())},
      ...values,
    }, 2)}\n',
  );
}

/// [value] as JSON whose upper [levels] have a line of their own per entry.
String _lines(Object? value, int levels) {
  final entries = switch (value) {
    Map() => [
      for (final MapEntry(:key, :value) in value.entries)
        '${jsonEncode(key)}: ${_lines(value, levels - 1)}',
    ],
    List() => [for (final item in value) _lines(item, levels - 1)],
    _ => const <String>[],
  };
  if (levels == 0 || entries.isEmpty) return jsonEncode(value);
  final text = entries.join(',\n');
  return value is Map ? '{\n$text\n}' : '[\n$text\n]';
}

/// Results that are too many to be stored: only the hash and the number of the
/// lines of each group are. If a native test finds other lines, it writes them
/// to a folder of `native-android/app/build/reference/kotlin`. This writes
/// those of Dart to the same folder of `dart`, for the groups whose name
/// contains `REFERENCE_LINES`:
///
///   REFERENCE_LINES=Europe/Berlin flutter test native-android/tools/reference/logic_reference_test.dart
class LineGroups {
  LineGroups(this.folder);

  /// The name of the reference file and the key the groups are stored under.
  final String folder;

  final _groups = <String, List<String>>{};

  void add(String group, String line) =>
      _groups.putIfAbsent(group, () => []).add(line);

  /// `[hash, number of lines]` by group.
  Map<String, List<Object>> toJson() {
    final wanted = Platform.environment['REFERENCE_LINES'];
    return _groups.map((group, lines) {
      final text = lines.join('\n');
      if (wanted != null && group.contains(wanted)) _write(group, text);
      return MapEntry(group, [fnv1a(utf8.encode(text)), lines.length]);
    });
  }

  void _write(String group, String text) {
    final name = group.replaceAll(RegExp('[^A-Za-z0-9+-]'), '_');
    final path = 'native-android/app/build/reference/dart/$folder/$name.txt';
    File(path)
      ..parent.createSync(recursive: true)
      ..writeAsStringSync('$text\n');
    stdout.writeln('Wrote $path');
  }
}

/// The 64-bit FNV-1a hash of [bytes], which is quickly written in Kotlin too.
String fnv1a(List<int> bytes) {
  var hash = 0xcbf29ce484222325;
  for (final byte in bytes) {
    hash = (hash ^ byte) * 0x100000001b3;
  }
  return BigInt.from(hash).toUnsigned(64).toRadixString(16).padLeft(16, '0');
}
