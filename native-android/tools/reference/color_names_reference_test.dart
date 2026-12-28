// Writes the names the Flutter app shows for its seed colors:
//
//   flutter test native-android/tools/reference/color_names_reference_test.dart
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/pages/settings/color_picker_tile.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

void main() {
  test('write the names of the seed colors', () {
    File('native-android/app/src/test/resources/reference/color_names.json')
      ..parent.createSync(recursive: true)
      ..writeAsStringSync('${const JsonEncoder.withIndent('  ').convert([
            for (final color in materialColors)
              {
                'color': color.toARGB32(),
                'name': ColorPickerTile.colorName(color),
              },
          ])}\n');
  });
}
