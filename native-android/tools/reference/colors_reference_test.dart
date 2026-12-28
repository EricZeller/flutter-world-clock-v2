// Writes the color schemes of the app, as Flutter and dynamic_color make them:
//
//   flutter test native-android/tools/reference/colors_reference_test.dart
//
// ignore_for_file: deprecated_member_use, depend_on_referenced_packages
import 'dart:math';

import 'package:dynamic_color/dynamic_color.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_color_utilities/material_color_utilities.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

import 'design.dart';

/// Every role of [ColorScheme], also the deprecated ones.
Map<String, Color> _roles(ColorScheme scheme) => {
  'primary': scheme.primary,
  'onPrimary': scheme.onPrimary,
  'primaryContainer': scheme.primaryContainer,
  'onPrimaryContainer': scheme.onPrimaryContainer,
  'inversePrimary': scheme.inversePrimary,
  'secondary': scheme.secondary,
  'onSecondary': scheme.onSecondary,
  'secondaryContainer': scheme.secondaryContainer,
  'onSecondaryContainer': scheme.onSecondaryContainer,
  'tertiary': scheme.tertiary,
  'onTertiary': scheme.onTertiary,
  'tertiaryContainer': scheme.tertiaryContainer,
  'onTertiaryContainer': scheme.onTertiaryContainer,
  'background': scheme.background,
  'onBackground': scheme.onBackground,
  'surface': scheme.surface,
  'onSurface': scheme.onSurface,
  'surfaceVariant': scheme.surfaceVariant,
  'onSurfaceVariant': scheme.onSurfaceVariant,
  'surfaceTint': scheme.surfaceTint,
  'inverseSurface': scheme.inverseSurface,
  'inverseOnSurface': scheme.onInverseSurface,
  'error': scheme.error,
  'onError': scheme.onError,
  'errorContainer': scheme.errorContainer,
  'onErrorContainer': scheme.onErrorContainer,
  'outline': scheme.outline,
  'outlineVariant': scheme.outlineVariant,
  'scrim': scheme.scrim,
  'shadow': scheme.shadow,
  'surfaceBright': scheme.surfaceBright,
  'surfaceDim': scheme.surfaceDim,
  'surfaceContainer': scheme.surfaceContainer,
  'surfaceContainerHigh': scheme.surfaceContainerHigh,
  'surfaceContainerHighest': scheme.surfaceContainerHighest,
  'surfaceContainerLow': scheme.surfaceContainerLow,
  'surfaceContainerLowest': scheme.surfaceContainerLowest,
  'primaryFixed': scheme.primaryFixed,
  'primaryFixedDim': scheme.primaryFixedDim,
  'onPrimaryFixed': scheme.onPrimaryFixed,
  'onPrimaryFixedVariant': scheme.onPrimaryFixedVariant,
  'secondaryFixed': scheme.secondaryFixed,
  'secondaryFixedDim': scheme.secondaryFixedDim,
  'onSecondaryFixed': scheme.onSecondaryFixed,
  'onSecondaryFixedVariant': scheme.onSecondaryFixedVariant,
  'tertiaryFixed': scheme.tertiaryFixed,
  'tertiaryFixedDim': scheme.tertiaryFixedDim,
  'onTertiaryFixed': scheme.onTertiaryFixed,
  'onTertiaryFixedVariant': scheme.onTertiaryFixedVariant,
};

String _hex(int argb) => (argb & 0xffffffff).toRadixString(16).padLeft(8, '0');

String _colors(ColorScheme scheme) =>
    _roles(scheme).values.map((color) => _hex(color.toARGB32())).join(' ');

/// The colors with neither hue nor chroma, those with the most of it, the
/// ones at the ends of the scale, and one that is not opaque.
const _specialSeeds = [
  0xff000000, 0xffffffff, 0xff808080, 0xff010101, 0xfffefefe, 0xffff0000, //
  0xff00ff00, 0xff0000ff, 0xffffff00, 0xff00ffff, 0xffff00ff, 0x40336699,
];

/// The colors `android.R.color.system_accent1_1000` to `system_neutral2_0` in
/// the order the plugin reads them, in the manner in which Android makes them
/// of the wallpaper color [seed]. The chromas differ between its versions.
List<int> _palettesOf(
  int seed, {
  double? accent1,
  double accent2 = 16,
  double accent3 = 24,
  double neutral1 = 6,
  double neutral2 = 8,
}) {
  final hct = Hct.fromInt(seed);
  List<int> palette(double hue, double chroma) => [
    for (final tone in [0, 10, 20, 30, 40, 49.6, 60, 70, 80, 90, 95, 99, 100])
      Hct.from(hue, tone < 90 ? chroma : min(chroma, 40), tone + 0.0).toInt(),
  ];
  return [
    ...palette(hct.hue, accent1 ?? max(48, hct.chroma)),
    ...palette(hct.hue, accent2),
    ...palette((hct.hue + 60) % 360, accent3),
    ...palette(hct.hue, neutral1),
    ...palette(hct.hue, neutral2),
  ];
}

/// The palettes that Android 15 and 16 have before a wallpaper is chosen.
const _defaultPalettes = '''
000000 001945 152e60 2f4578 475d92 6076ac 7a90c8 94aae4 b0c6ff d9e2ff eef0ff fefbff ffffff
000000 151b2c 2a3042 404659 575e71 70778b 8a90a5 a4abc1 c0c6dc dce2f9 eef0ff fefbff ffffff
000000 2a122c 412742 593d59 725572 8c6d8c a886a6 c3a0c1 e0bbdd fdd7fa ffebfa fffbff ffffff
000000 1a1b20 2f3036 45464c 5d5e64 76777d 909097 ababb1 c6c6cd e2e2e9 f1f0f7 fefbff ffffff
000000 191b23 2e3038 44464f 5c5e67 757780 8f9099 a9abb4 c5c6d0 e1e2ec f0f0fa fefbff ffffff
''';

void main() {
  test('color schemes', () {
    final random = Random(1);
    final seeds = [
      for (final color in materialColors) color.toARGB32(),
      ..._specialSeeds,
      for (var i = 0; i < 50; i++) 0xff000000 | random.nextInt(0x1000000),
    ];
    final palettes = {
      'default': [
        for (final color in _defaultPalettes.trim().split(RegExp(r'\s')))
          0xff000000 | int.parse(color, radix: 16),
      ],
      'Android 12, blue': _palettesOf(
        0xff1b6ef3, //
        accent3: 32,
        neutral1: 4,
      ),
      'Android 12, green': _palettesOf(
        0xff3f6b35, //
        accent3: 32,
        neutral1: 4,
      ),
      'Android 13, orange': _palettesOf(0xffb0651c, accent1: 36, neutral1: 4),
      'Android 14, blue': _palettesOf(0xff2f7fa8, accent1: 36),
      'Android 14, pink': _palettesOf(0xffc2185b, accent1: 36),
      'monochrome': _palettesOf(
        0xff777777,
        accent1: 0,
        accent2: 0,
        accent3: 0,
        neutral1: 0,
        neutral2: 0,
      ),
    };

    ColorScheme fromSeed(int seed, Brightness brightness) =>
        AppTheme.colorScheme(
          brightness: brightness,
          dynamicScheme: null,
          useCustomColor: true,
          seedColor: Color(seed),
        );
    ColorScheme fromPalettes(List<int> colors, Brightness brightness) =>
        AppTheme.colorScheme(
          brightness: brightness,
          // The platform channel delivers signed integers.
          dynamicScheme: CorePalette.fromList([
            for (final color in colors) color.toSigned(32),
          ]).toColorScheme(brightness: brightness),
          useCustomColor: false,
          seedColor: Colors.indigo,
        );

    writeDesignReference('colors', {
      'roles': [..._roles(fromSeed(0xff3f51b5, Brightness.light)).keys],
      'seeds': {
        for (final seed in seeds)
          _hex(seed): [
            for (final brightness in [Brightness.light, Brightness.dark])
              _colors(fromSeed(seed, brightness)),
          ],
      },
      'palettes': {
        for (final MapEntry(:key, :value) in palettes.entries)
          key: [
            value.map(_hex).join(' '),
            for (final brightness in [Brightness.light, Brightness.dark])
              _colors(fromPalettes(value, brightness)),
          ],
      },
    });
  });
}
