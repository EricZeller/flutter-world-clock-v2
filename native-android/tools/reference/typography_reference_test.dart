// Writes how Flutter lays out the texts of the app:
//
//   flutter test native-android/tools/reference/typography_reference_test.dart
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

import 'design.dart';

/// The changes to a role of the text theme that the pages make.
const _changes = [
  ('bodyMedium', TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
  ('bodyMedium', TextStyle(fontSize: 13)),
  ('bodyMedium', TextStyle(fontSize: 14, height: 1)),
  ('bodyMedium', TextStyle(fontSize: 16, fontWeight: FontWeight.bold)),
  ('bodyMedium', TextStyle(fontSize: 18, letterSpacing: 2)),
  ('bodyMedium', TextStyle(fontSize: 18)),
  ('bodyMedium', TextStyle(fontSize: 20)),
  ('bodyMedium', TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
  ('bodyMedium', TextStyle(fontSize: 24)),
  ('bodyMedium', TextStyle(fontSize: 24, fontWeight: FontWeight.bold)),
  ('bodyMedium', TextStyle(fontSize: 30)),
  ('bodyMedium', TextStyle(fontSize: 48)),
  ('bodyMedium', TextStyle(fontSize: 48, fontWeight: FontWeight.bold)),
  ('bodyMedium', TextStyle(fontSize: 80)),
  ('bodyMedium', TextStyle(fontSize: 20, fontFamily: _accent)),
  ('bodyMedium', TextStyle(fontSize: 24, fontFamily: _accent)),
  ('bodyMedium', TextStyle(fontSize: 28, fontFamily: _accent)),
  ('bodyMedium', TextStyle(fontSize: 55, fontFamily: _accent)),
  ('titleLarge', TextStyle(fontSize: 24, fontFamily: _accent)),
  ('titleLarge', TextStyle(fontSize: 24, fontWeight: FontWeight.bold)),
  ('titleMedium', TextStyle(fontSize: 13)),
  ('bodyLarge', TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
  ('bodyLarge', TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
  ('bodyLarge', TextStyle(fontWeight: FontWeight.w600)),
  ('labelLarge', TextStyle(fontWeight: FontWeight.bold)),
  ('labelSmall', TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
  ('labelSmall', TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
  ('labelSmall', TextStyle(fontSize: 28)),
];

const _accent = AppTheme.accentFontFamily;

void main() {
  setUpAll(loadFonts);

  testWidgets('typography', (tester) async {
    late TextTheme theme;
    await tester.pumpWidget(
      MaterialApp(
        theme: appTheme(),
        home: Builder(
          builder: (context) {
            theme = Theme.of(context).textTheme;
            return const SizedBox();
          },
        ),
      ),
    );
    final roles = {
      'displayLarge': theme.displayLarge!,
      'displayMedium': theme.displayMedium!,
      'displaySmall': theme.displaySmall!,
      'headlineLarge': theme.headlineLarge!,
      'headlineMedium': theme.headlineMedium!,
      'headlineSmall': theme.headlineSmall!,
      'titleLarge': theme.titleLarge!,
      'titleMedium': theme.titleMedium!,
      'titleSmall': theme.titleSmall!,
      'bodyLarge': theme.bodyLarge!,
      'bodyMedium': theme.bodyMedium!,
      'bodySmall': theme.bodySmall!,
      'labelLarge': theme.labelLarge!,
      'labelMedium': theme.labelMedium!,
      'labelSmall': theme.labelSmall!,
    };
    for (final style in roles.values) {
      expect(style.leadingDistribution, TextLeadingDistribution.even);
      expect(style.fontFamily, AppTheme.fontFamily);
    }

    writeDesignReference('typography', {
      'roles': roles.map(
        (name, style) => MapEntry(name, [
          style.fontSize!,
          style.height!,
          style.letterSpacing!,
          style.fontWeight!.value,
        ]),
      ),
      'layouts': [
        for (final scale in [1.0, 1.3, 2.0])
          for (final (role, change) in [
            for (final role in roles.keys) (role, const TextStyle()),
            ..._changes,
          ])
            for (final (text, wraps) in [
              ('Ag 07:20', false),
              ('Display more info on homescreen', true),
            ])
              _layout(role, roles[role]!.merge(change), scale, text, wraps),
      ],
    });
  });
}

Map<String, Object> _layout(
  String role,
  TextStyle style,
  double scale,
  String text,
  bool wraps,
) {
  final maxWidth = wraps
      ? (12 * scale * style.fontSize!).roundToDouble()
      : double.infinity;
  final painter = TextPainter(
    text: TextSpan(text: text, style: style),
    textDirection: TextDirection.ltr,
    textScaler: TextScaler.linear(scale),
  )..layout(maxWidth: maxWidth);
  final baseline = painter.computeDistanceToActualBaseline(
    TextBaseline.alphabetic,
  );
  final layout = {
    'role': role,
    'fontSize': style.fontSize!,
    'weight': style.fontWeight!.value,
    'font': style.fontFamily!,
    'lineHeight': style.height!,
    'letterSpacing': style.letterSpacing!,
    'scale': scale,
    'text': text,
    if (wraps) 'maxWidth': maxWidth,
    'width': rounded(painter.maxIntrinsicWidth),
    'height': painter.height,
    // Where the engine draws the letters.
    'baseline': (baseline + 0.5).floor(),
    'lines': painter.computeLineMetrics().length,
  };
  painter.dispose();
  return layout;
}
