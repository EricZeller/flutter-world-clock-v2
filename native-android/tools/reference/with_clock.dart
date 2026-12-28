// Lets reference tests of the home screen move the time on.
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// The time of the weather service in these tests, and of the copied files.
DateTime Function() now = DateTime.now;

const _folder = 'native-android/tools/reference';

/// The sync of the home screen widgets, which takes the time from the
/// computer, and the page that calls it.
const _files = ['services/home_widget_sync', 'pages/home/home_page'];

/// [now] as a function that can be the default of a parameter.
DateTime current() => now();

/// Runs the test [name] of this folder once more as a copy, whose `_isCopy` is
/// true. A test cannot move the clock of the computer on, so for the copy the
/// [_files] are copied too and take the time from [now]. So are the [others],
/// each with what has to be replaced in it.
Future<void> runWithClock(String name, {Map<String, Map<String, String>> others = const {}}) async {
  // As deep as this folder, for the relative imports.
  final copies = Directory('.dart_tool/native/$name')..createSync(recursive: true);
  void copy(String path, [Map<String, String> changes = const {}]) {
    var source = File(path).readAsStringSync();
    for (final file in [..._files, ...others.keys]) {
      source = source.replaceAll("'package:world_clock_v2/$file.dart'", "'${file.split('/').last}.dart'");
    }
    for (final MapEntry(:key, :value) in changes.entries) {
      expect(source, contains(key));
      source = source.replaceAll(key, value);
    }
    File('${copies.path}/${path.split('/').last}').writeAsStringSync(source);
  }

  for (final file in _files) {
    copy('lib/$file.dart', {
      if (file == 'services/home_widget_sync') ...{
        'DateTime.now()': 'clock.now()',
        "import 'package:flutter/material.dart';\n":
            "import 'package:flutter/material.dart';\nimport 'with_clock.dart' as clock;\n",
      },
    });
  }
  for (final MapEntry(:key, :value) in others.entries) {
    copy('lib/$key.dart', value);
  }
  copy('$_folder/with_clock.dart');
  copy('$_folder/$name', {'const _isCopy = false;': 'const _isCopy = true;'});
  final run = await Process.run('flutter', ['test', '${copies.path}/$name']);
  copies.deleteSync(recursive: true);
  expect(run.exitCode, 0, reason: '${run.stdout}\n${run.stderr}');
}
