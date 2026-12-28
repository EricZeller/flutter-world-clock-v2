// What the generators of the design's reference values share: the fonts of the
// app, which tests replace with blocks, its theme, and the JSON files.
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

const _folder = 'native-android/app/src/test/resources/reference';

Future<void> loadFonts() async {
  final sdk = Platform.environment['FLUTTER_ROOT']!;
  for (final (family, path) in [
    (
      AppTheme.fontFamily,
      'fonts/Red_Hat_Display/RedHatDisplay-VariableFont_wght.ttf',
    ),
    (AppTheme.accentFontFamily, 'fonts/Pacifico/Pacifico-Regular.ttf'),
    (
      'MaterialIcons',
      '$sdk/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
    ),
  ]) {
    final bytes = File(path).readAsBytesSync();
    await (FontLoader(family)
          ..addFont(Future.value(ByteData.sublistView(bytes))))
        .load();
  }
}

/// The theme of the app on Android with the colors made from [seed].
ThemeData appTheme({
  Brightness brightness = Brightness.light,
  Color seed = Colors.indigo,
}) => AppTheme.themeData(
  AppTheme.colorScheme(
    brightness: brightness,
    dynamicScheme: null,
    useCustomColor: true,
    seedColor: seed,
  ),
).copyWith(platform: TargetPlatform.android);

/// Writes [values] to the file [name], one line per entry of its lists and
/// maps, so that changes can be read.
void writeDesignReference(String name, Map<String, Object> values) {
  String lines(Object value) => switch (value) {
    final List<Object> list =>
      '[\n${list.map((item) => '    ${jsonEncode(item)}').join(',\n')}\n  ]',
    final Map<String, Object> map =>
      '{\n${map.entries.map((entry) => '    ${jsonEncode(entry.key)}: '
          '${jsonEncode(entry.value)}').join(',\n')}\n  }',
    _ => jsonEncode(value),
  };
  final file = File('$_folder/$name.json')..parent.createSync(recursive: true);
  file.writeAsStringSync(
    '{\n${values.entries.map((entry) => '  ${jsonEncode(entry.key)}: '
        '${lines(entry.value)}').join(',\n')}\n}\n',
  );
}

/// [value] without the noise of 32-bit numbers.
double rounded(double value) => double.parse(value.toStringAsFixed(3));
