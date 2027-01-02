// Writes where the parts of the shared widgets are, in several widths and font
// sizes, and what a switch looks like while it moves:
//
//   flutter test native-android/tools/reference/components_reference_test.dart
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/pages/settings/settings_widgets.dart';
import 'package:world_clock_v2/widgets/fact_list.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';

import 'design.dart';

/// List tiles like those of the pages. What is at their sides is a box of the
/// same size.
const _tiles = [
  // Settings: a plain entry, a switch and a long title beside one.
  _Tile(title: 'Widget Settings', leading: (24, 24), trailing: (16, 16)),
  _Tile(title: 'Use 24hr format', leading: (24, 24), trailing: (60, 48)),
  _Tile(
    title: 'Display more info on homescreen',
    leading: (24, 24),
    trailing: (60, 48),
  ),
  // Settings: two lines, two switches in the second one, a check box.
  _Tile(
    title: 'Export backup',
    subtitle: 'Save cities and settings as a JSON file',
    leading: (24, 24),
  ),
  _Tile(title: 'Show seconds', subtitleHeight: 48, leading: (24, 24)),
  _Tile(
    title: 'Time difference',
    trailing: (40, 40),
    isCompact: true,
    padding: (56, 17),
  ),
  // Cities: a city of the list, a favorite, the one of the device.
  _Tile(
    title: 'Abu Dhabi',
    titleSize: 20,
    subtitle: 'United Arab Emirates, UTC+04:00 \nAsia/Dubai',
    leading: (40, 40),
    trailing: (40, 27),
    isThreeLine: true,
  ),
  _Tile(
    title: 'Berlin',
    titleSize: 20,
    subtitle: 'Germany, UTC+01:00',
    leading: (40, 24),
    trailing: (88, 48),
  ),
  // About: a source without padding.
  _Tile(
    title: 'IANA Time Zone Database',
    titleSize: 18,
    subtitle: 'Time zones of the countries. Public domain',
    trailing: (24, 24),
    padding: (0, 0),
  ),
  // Forecast: a day.
  _Tile(
    title: 'Tomorrow',
    subtitle: 'Overcast',
    leading: (36, 41),
    trailing: (92, 40),
  ),
];

class _Tile {
  const _Tile({
    required this.title,
    this.titleSize = 16,
    this.subtitle,
    this.subtitleHeight,
    this.leading,
    this.trailing,
    this.isThreeLine = false,
    this.isCompact = false,
    this.padding = (16, 24),
  });

  final String title;

  /// Bold unless it is the usual one.
  final double titleSize;
  final String? subtitle;

  /// Of a box instead of a text.
  final double? subtitleHeight;
  final (double, double)? leading;
  final (double, double)? trailing;
  final bool isThreeLine;
  final bool isCompact;
  final (double, double) padding;

  Widget build() => ListTile(
    title: Text(
      title,
      key: const Key('title'),
      style: titleSize == 16
          ? null
          : TextStyle(fontSize: titleSize, fontWeight: FontWeight.bold),
    ),
    subtitle: switch ((subtitle, subtitleHeight)) {
      (final text?, _) => Text(text, key: const Key('subtitle')),
      (_, final height?) => SizedBox(
        key: const Key('subtitle'),
        height: height,
      ),
      _ => null,
    },
    leading: _box('leading', leading),
    trailing: _box('trailing', trailing),
    isThreeLine: isThreeLine,
    visualDensity: isCompact ? VisualDensity.compact : null,
    contentPadding: EdgeInsetsDirectional.only(
      start: padding.$1,
      end: padding.$2,
    ),
  );

  static Widget? _box(String key, (double, double)? size) => size == null
      ? null
      : SizedBox(key: Key(key), width: size.$1, height: size.$2);

  Map<String, Object> toJson() => {
    'title': title,
    'titleSize': titleSize,
    'subtitle': ?subtitle,
    'subtitleHeight': ?subtitleHeight,
    if (leading case (final width, final height)?) 'leading': [width, height],
    if (trailing case (final width, final height)?) 'trailing': [width, height],
    'isThreeLine': isThreeLine,
    'isCompact': isCompact,
    'padding': [padding.$1, padding.$2],
  };
}

const _facts = [
  ('Week', '52'),
  ('Time difference', '+00:00'),
  ('IANA time zone', 'America/Argentina/Buenos_Aires'),
];

const _chips = ['08:17 – 15:59', 'Clocks change in 3 days: +01:00'];

const _dialogs = [
  (
    'Unsaved changes',
    'Please save the changes you have made to the wttr.in server',
  ),
  ('No changes to save', ''),
  (
    'URL saved',
    'wttr.in server setted. \nPlease check the home screen to ensure that the '
        'new server is working properly. \nAPI will update in a maximum of 30 '
        'seconds.',
  ),
];

void main() {
  setUpAll(loadFonts);

  Future<void> pump(
    WidgetTester tester,
    Widget widget, {
    required Size screen,
    required double scale,
  }) async {
    tester.view.physicalSize = screen;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        theme: appTheme(),
        builder: (context, child) => MediaQuery(
          data: MediaQuery.of(
            context,
          ).copyWith(textScaler: TextScaler.linear(scale)),
          child: child!,
        ),
        home: Scaffold(
          body: Align(alignment: Alignment.topLeft, child: widget),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  List<double> rect(WidgetTester tester, Finder finder) {
    final rect = tester.getRect(finder);
    return [
      for (final value in [rect.left, rect.top, rect.right, rect.bottom])
        rounded(value),
    ];
  }

  const phone = Size(411, 2000);

  testWidgets('components', (tester) async {
    final tiles = <Object>[];
    for (final (index, tile) in _tiles.indexed) {
      for (final (width, scale) in [
        (387.0, 1.0), (296.0, 1.0), (680.0, 1.0), //
        (387.0, 1.3), (387.0, 2.0), (296.0, 2.0), //
      ]) {
        await pump(
          tester,
          SizedBox(width: width, child: tile.build()),
          screen: const Size(700, 2000),
          scale: scale,
        );
        tiles.add({
          'of': index,
          'width': width,
          'scale': scale,
          'tile': rect(tester, find.byType(ListTile)),
          for (final part in ['leading', 'title', 'subtitle', 'trailing'])
            if (find.byKey(Key(part)).evaluate().isNotEmpty)
              part: rect(tester, find.byKey(Key(part))),
        });
      }
    }

    final facts = <Object>[];
    for (final (width, scale) in [
      (381.0, 1.0),
      (280.0, 1.0),
      (351.0, 1.3),
      (280.0, 2.0),
    ]) {
      await pump(
        tester,
        SizedBox(
          width: width,
          child: const Align(
            alignment: Alignment.topLeft,
            child: FactList(facts: _facts),
          ),
        ),
        screen: phone,
        scale: scale,
      );
      facts.add({
        'width': width,
        'scale': scale,
        'texts': [
          for (final (label, value) in _facts)
            for (final text in [label, value]) rect(tester, find.text(text)),
        ],
      });
    }

    final chips = <Object>[];
    for (final label in _chips) {
      for (final (width, scale) in [(379.0, 1.0), (379.0, 1.3), (280.0, 2.0)]) {
        await pump(
          tester,
          ConstrainedBox(
            constraints: BoxConstraints(maxWidth: width),
            child: InfoChip(icon: Icons.more_time_rounded, label: label),
          ),
          screen: phone,
          scale: scale,
        );
        chips.add({
          'label': label,
          'width': width,
          'scale': scale,
          'chip': rect(tester, find.byType(InfoChip)),
          'text': rect(tester, find.text(label)),
        });
      }
    }

    final dialogs = <Object>[];
    for (final (title, text) in _dialogs) {
      for (final (screen, scale) in [
        (const Size(411, 914), 1.0),
        (const Size(320, 640), 1.0),
        (const Size(1280, 800), 1.0),
        (const Size(411, 914), 1.3),
        (const Size(411, 914), 2.0),
      ]) {
        const page = Key('page');
        await pump(
          tester,
          const SizedBox(key: page),
          screen: screen,
          scale: scale,
        );
        showInfoDialog(tester.element(find.byKey(page)), title, text);
        await tester.pumpAndSettle();
        dialogs.add({
          'title': title,
          'text': text,
          'screen': [screen.width, screen.height],
          'scale': scale,
          'titleAt': rect(tester, find.text(title)),
          if (text.isNotEmpty) 'textAt': rect(tester, find.text(text)),
          'buttonAt': rect(tester, find.text('OK')),
        });
        await tester.pumpWidget(const SizedBox());
      }
    }

    final switches = <Object>[];
    for (final brightness in Brightness.values) {
      switches.addAll(await _switchLooks(tester, brightness));
    }

    writeDesignReference('components', {
      'tiles': [for (final tile in _tiles) tile.toJson()],
      'tileLayouts': tiles,
      'facts': [
        for (final (label, value) in _facts) [label, value],
      ],
      'factLayouts': facts,
      'chips': chips,
      'dialogs': dialogs,
      'switches': switches,
      'tooltips': [
        for (final (target, size) in [
          (const Offset(200, 400), const Size(120, 32)),
          (const Offset(30, 400), const Size(120, 32)),
          (const Offset(390, 400), const Size(120, 32)),
          (const Offset(200, 870), const Size(120, 32)),
          (const Offset(200, 850), const Size(120, 72)),
          (const Offset(200, 400), const Size(405, 52)),
        ])
          {
            'target': [target.dx, target.dy],
            'size': [size.width, size.height],
            'at': [
              ...() {
                final offset = positionDependentBox(
                  size: const Size(411, 914),
                  childSize: size,
                  target: target,
                  preferBelow: true,
                  verticalOffset: 24,
                );
                return [offset.dx, offset.dy];
              }(),
            ],
          },
      ],
    });
  });
}

/// What a switch looks like while it turns on and off, below a finger and while
/// it follows one: the colors along a line above its icon, each with the number
/// of half dp it goes on for.
Future<List<Object>> _switchLooks(
  WidgetTester tester,
  Brightness brightness,
) async {
  final looks = <Object>[];
  Future<void> show({required bool isOn}) => tester.pumpWidget(
    MaterialApp(
      theme: appTheme(brightness: brightness),
      home: Scaffold(
        body: Align(
          alignment: Alignment.topLeft,
          child: RepaintBoundary(
            key: const Key('switch'),
            child: SettingsSwitch(value: isOn, onChanged: (_) {}),
          ),
        ),
      ),
    ),
  );
  Future<void> look({
    required bool isOn,
    double? progress,
    double press = 0,
    bool followsFinger = false,
  }) async {
    final boundary = tester.renderObject<RenderRepaintBoundary>(
      find.byKey(const Key('switch')),
    );
    expect(boundary.size, const Size(60, 48));
    final pixels = await tester.runAsync(() async {
      final image = await boundary.toImage(pixelRatio: 2);
      return image.toByteData();
    });
    looks.add({
      'isDark': brightness == Brightness.dark,
      'isOn': isOn,
      'progress': rounded(progress ?? (isOn ? 1 : 0)),
      'isMoving': progress != null && !followsFinger,
      'press': press,
      'followsFinger': followsFinger,
      'colors': _runs([
        for (var x = 0; x < 120; x++)
          pixels!.getUint32((28 * 120 + x) * 4) >> 8,
      ]),
    });
  }

  for (final isOn in [true, false]) {
    await show(isOn: !isOn);
    await tester.pumpAndSettle();
    await show(isOn: isOn);
    await tester.pump();
    var shown = 0;
    for (final millis in [30, 60, 90, 150, 240]) {
      await tester.pump(Duration(milliseconds: millis - shown));
      shown = millis;
      final progress = millis / 300;
      await look(isOn: isOn, progress: isOn ? progress : 1 - progress);
    }
    await tester.pumpAndSettle();
    await look(isOn: isOn);

    final finger = await tester.startGesture(const Offset(30, 24));
    // The press is noticed after a moment, and then animated.
    await tester.pump(const Duration(milliseconds: 100));
    await tester.pump(const Duration(milliseconds: 100));
    await look(isOn: isOn, press: 1);
    final direction = isOn ? -1.0 : 1.0;
    await finger.moveBy(Offset(25 * direction, 0));
    await finger.moveBy(Offset(8 * direction, 0));
    await tester.pump();
    await look(
      isOn: isOn,
      progress: isOn ? 0.6 : 0.4,
      press: 1,
      followsFinger: true,
    );
    await finger.cancel();
    await tester.pumpAndSettle();
  }
  await tester.pumpWidget(const SizedBox());
  return looks;
}

String _runs(List<int> colors) {
  final runs = <(int, int)>[];
  for (final color in colors) {
    if (runs.isNotEmpty && runs.last.$1 == color) {
      runs.last = (color, runs.last.$2 + 1);
    } else {
      runs.add((color, 1));
    }
  }
  return [
    for (final (color, count) in runs)
      '${color.toRadixString(16).padLeft(6, '0')}x$count',
  ].join(' ');
}
