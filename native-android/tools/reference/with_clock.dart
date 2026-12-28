// Lets reference tests of the home screen move the time on.
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// The time of the copied pages.
DateTime Function() now = DateTime.now;

const _folder = 'native-android/tools/reference';
const _pages = ['city_page', 'home_page', 'widget_city_page'];

/// Runs the test [name] of this folder once more as a copy, whose `_isCopy` is
/// true. The pages of the home screen take the time from the computer, which a
/// test cannot move on; for the copy they are copied too and take it from [now].
Future<void> runWithClock(String name) async {
  // As deep as this folder, for the relative imports.
  final copies = Directory('.dart_tool/native/$name')..createSync(recursive: true);
  void copy(String path, [Map<String, String> changes = const {}]) {
    var source = File(path).readAsStringSync();
    for (final page in _pages) {
      source = source.replaceAll("'package:world_clock_v2/pages/home/$page.dart'", "'$page.dart'");
    }
    for (final MapEntry(:key, :value) in changes.entries) {
      expect(source, contains(key));
      source = source.replaceAll(key, value);
    }
    File('${copies.path}/${path.split('/').last}').writeAsStringSync(source);
  }

  for (final page in _pages) {
    copy('lib/pages/home/$page.dart', {
      if (page == 'city_page') ...{
        'DateTime.now()': 'now()',
        "import 'dart:async';\n": "import 'dart:async';\nimport 'with_clock.dart' show now;\n",
      },
    });
  }
  copy('$_folder/with_clock.dart');
  copy('$_folder/$name', {'const _isCopy = false;': 'const _isCopy = true;'});
  final run = await Process.run('flutter', ['test', '${copies.path}/$name']);
  copies.deleteSync(recursive: true);
  expect(run.exitCode, 0, reason: '${run.stdout}\n${run.stderr}');
}
