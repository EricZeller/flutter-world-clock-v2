// Writes where the tab bar with its lens, the app bar, the running times and
// the messages have their parts, how they move, and what the check of a server
// and the search make of a text:
//
//   flutter test native-android/tools/reference/calmer_design_reference_test.dart
import 'dart:ui' show GestureSettings;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/settings/wttr_server_tile.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/utils/city_sorting.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';
import 'package:world_clock_v2/widgets/page_app_bar.dart';
import 'package:world_clock_v2/widgets/steady_time.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';

import '../../../test/helpers/test_app.dart';
import '../../../test/helpers/time_zones.dart';
import 'design.dart';

const _languages = ['en', 'de', 'es', 'fr', 'pt'];
const _density = 2.625;

/// The size of the screens of the Kotlin tests in pixels, see
/// testing/Screenshots.kt.
const _phone = Size(1078, 2399);
const _narrow = Size(840, 1680);

/// Up to the width of a rail.
const _wide = Size(1572, 2399);

final _values = <String, Object>{};

void main() {
  setUpAll(() async {
    initializeAppTimeZones();
    await initializeDateFormatting();
    await loadFonts();
  });
  tearDownAll(() => writeDesignReference('calmer_design', _values));

  test('servers', () {
    _values['servers'] = [
      for (final text in _servers) [text, _isValidUrl(text)],
    ];
  });

  test('offsets in a search', () async {
    TestWidgetsFlutterBinding.ensureInitialized();
    final cities = await CityRepository().loadBundledCities();
    final winter = DateTime.utc(2026, 12, 24);
    _values['offsets'] = [
      for (final query in _queries)
        switch (filterCities(cities, query, PlaceNames.english, winter)) {
          final found => [
            query,
            found.length,
            {
              for (final city in found)
                utcOffsetOf(city.timeZone, now: winter).inMinutes,
            }.toList()..sort(),
          ],
        },
    ];
  });

  test('dates', () {
    _values['dates'] = {
      for (final language in _languages)
        language: [
          for (var month = 1; month <= 12; month++)
            DateFormat.MMMEd(language).format(DateTime(2026, month)),
        ],
    };
  });

  group('places', () {
    testWidgets('titles', (tester) async {
      final titles = <Object>[];
      for (final (screen, size) in [('Phone', _phone), ('Narrow', _narrow)]) {
        for (final scale in [1.0, 2.0]) {
          for (final language in _languages) {
            final l10n = lookupAppLocalizations(Locale(language));
            for (final (title, leading, actions) in [
              (l10n.navClocks, 1, 1),
              (l10n.navMap, 0, 2),
              (l10n.navCities, 0, 2),
              (l10n.settings, 0, 0),
              (l10n.widgetSettings, 1, 0),
              (l10n.aboutThisApp, 1, 0),
              (l10n.widgetCity, 0, 0),
            ]) {
              await _pump(
                tester,
                size,
                scale,
                Scaffold(
                  appBar: PageAppBar(
                    title: title,
                    leading: leading == 0
                        ? null
                        : IconButton(
                            icon: const Icon(Icons.arrow_back),
                            onPressed: () {},
                          ),
                    actions: [
                      for (var i = 0; i < actions; i++)
                        IconButton(
                          icon: const Icon(Icons.sort),
                          onPressed: () {},
                        ),
                    ],
                  ),
                ),
              );
              titles.add({
                'screen': screen,
                'scale': scale,
                'title': title,
                'leading': leading,
                'actions': actions,
                'bounds': _bounds(tester, find.byType(FittedBox)),
              });
            }
          }
        }
      }
      _values['titles'] = titles;
    });

    testWidgets('running times', (tester) async {
      final times = <Object>[];
      final token = find.descendant(
        of: find.byType(SteadyTime),
        matching: find.byType(Stack),
      );
      Future<void> add(
        String text,
        double fontSize,
        double? width,
        double scale,
      ) async {
        await _pump(
          tester,
          _phone,
          scale,
          Material(
            child: Align(
              alignment: Alignment.topLeft,
              child: SizedBox(
                width: width,
                child: SteadyTime(
                  text,
                  style: TextStyle(fontSize: fontSize),
                  textAlign: width == null ? null : TextAlign.center,
                ),
              ),
            ),
          ),
        );
        times.add({
          'text': text,
          'fontSize': fontSize,
          'width': width ?? 0,
          'scale': scale,
          'bounds': _bounds(tester, find.byType(SteadyTime)),
          'time': _bounds(tester, token),
        });
      }

      for (final time in ['21:11:09', '21:11:11', '00:00:00']) {
        await add(time, 80, null, 1);
      }
      for (final scale in [1.0, 1.3, 2.0]) {
        for (final language in _languages) {
          final l10n = lookupAppLocalizations(Locale(language));
          for (final time in ['21:34:11', '09:34:11 PM']) {
            for (final width in [379.0, 288.0]) {
              await add(l10n.localTime(time), 30, width, scale);
            }
          }
        }
      }
      _values['times'] = times;
    });

    testWidgets('messages', (tester) async {
      final messages = <Object>[];
      for (final (screen, size, scale) in [
        ('Phone', _phone, 1.0),
        ('Narrow', _narrow, 1.0),
        ('Narrow', _narrow, 2.0),
      ]) {
        for (final (text, label) in [
          ('Tokyo · 21:00', 'Add'),
          ('Tokio · 21:00', 'Hinzufügen'),
          ('New York · 21:00', 'Entfernen'),
          ('Tokyo added to your cities', null),
          (
            'The backup was saved. It contains your cities and all settings.',
            null,
          ),
        ]) {
          await _pump(tester, size, scale, const Scaffold(body: SizedBox()));
          _showMessage(tester, text, label);
          await tester.pumpAndSettle();
          final card = find.descendant(
            of: find.byType(SnackBar),
            matching: find.byType(Material),
          );
          messages.add({
            'screen': screen,
            'scale': scale,
            'text': text,
            'label': label ?? '',
            'card': _bounds(tester, card.first),
            'textBounds': _bounds(tester, find.text(text)),
            if (label != null) ...{
              'button': _bounds(tester, card.at(1)),
              'labelBounds': _bounds(tester, find.text(label)),
            },
          });
          await tester.pumpWidget(const SizedBox());
        }
      }
      _values['messages'] = messages;
    });

    testWidgets('tabs', (tester) async {
      final tabs = <Object>[];
      for (final (screen, size, scale, language) in [
        ('Phone', _phone, 1.0, 'en'),
        ('Phone', _phone, 1.3, 'de'),
        ('Wide', _wide, 1.0, 'en'),
        for (final language in _languages)
          for (final scale in [1.0, 2.0]) ('Narrow', _narrow, scale, language),
      ]) {
        final bar = await _pumpTabs(tester, size, scale, language, selected: 1);
        tabs.add({
          'screen': screen,
          'width': size.width / _density,
          'scale': scale,
          'language': language,
          'labels': bar.labels,
          'bar': _bounds(tester, bar.within(find.byType(Material)).first),
          'tabs': [
            for (var i = 0; i < 4; i++)
              _bounds(tester, bar.within(find.byType(InkWell)).at(i)),
          ],
          'texts': [
            for (var i = 0; i < 4; i++)
              _bounds(tester, bar.within(find.byType(FittedBox)).at(i)),
          ],
          'lens': _bounds(
            tester,
            find
                .descendant(of: bar.lens, matching: find.byType(DecoratedBox))
                .first,
          ),
        });
      }
      _values['tabs'] = tabs;
    });
  });

  testWidgets('how messages come and go', (tester) async {
    await _pump(tester, _phone, 1, const Scaffold(body: SizedBox()));
    final frames = <String, List<Object>>{'in': [], 'out': [], 'early': []};
    void note(String way, int time) {
      final text = find.text('Tokyo');
      final fade = tester.widget<FadeTransition>(
        find.ancestor(of: text, matching: find.byType(FadeTransition)).first,
      );
      final height = tester.widget<Align>(
        find
            .ancestor(
              of: text,
              matching: find.byWidgetPredicate(
                (widget) => widget is Align && widget.heightFactor != null,
              ),
            )
            .first,
      );
      frames[way]!.add([
        time,
        rounded(fade.opacity.value),
        rounded(height.heightFactor!),
      ]);
    }

    final messenger = _showMessage(tester, 'Tokyo', 'Add');
    await tester.pump();
    for (var time = 0; time <= 250; time += 10) {
      if (time > 0) await tester.pump(const Duration(milliseconds: 10));
      note('in', time);
    }
    // The animation is over once it has passed its end.
    await tester.pumpAndSettle();
    messenger.hideCurrentSnackBar();
    await tester.pump();
    for (var time = 0; time < 250; time += 10) {
      if (time > 0) await tester.pump(const Duration(milliseconds: 10));
      note('out', time);
    }
    await tester.pumpAndSettle();

    // One that is replaced while it still comes.
    _showMessage(tester, 'Tokyo', 'Add');
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 140));
    messenger.hideCurrentSnackBar();
    await tester.pump();
    for (var time = 0; time < 140; time += 10) {
      if (time > 0) await tester.pump(const Duration(milliseconds: 10));
      note('early', time);
    }
    _values['messageFrames'] = frames;
  });

  testWidgets('back to the whole map', (tester) async {
    final resets = <Object>[];
    for (final (size, city, scale, x, y) in [
      (const Size(400, 800), City.berlin, 6.0, -5000.0, -900.0),
      (const Size(400, 800), _funafuti, 3.0, -10.0, -10.0),
      (const Size(900, 300), tokyo, 20.0, -9000.0, -3000.0),
      (const Size(400, 800), City.berlin, 1.0, 0.0, 0.0),
    ]) {
      final key = GlobalKey<WorldMapState>();
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(
        MaterialApp(
          home: WorldMap(
            key: key,
            cities: [City.berlin, tokyo, _funafuti],
            selectedCities: [city],
            onCityTap: (_) {},
          ),
        ),
      );
      final view = tester
          .widget<InteractiveViewer>(find.byType(InteractiveViewer))
          .transformationController!;
      view.value = Matrix4.translationValues(x, y, 0)
        ..scaleByDouble(scale, scale, 1, 1);
      await tester.pump();
      key.currentState!.resetView();
      final frames = <Object>[];
      await tester.pump();
      for (var time = 0; time <= 272; time += 16) {
        if (time > 0) await tester.pump(const Duration(milliseconds: 16));
        final place = view.value.getTranslation();
        frames.add([
          rounded(view.value.getMaxScaleOnAxis()),
          rounded(place.x),
          rounded(place.y),
        ]);
      }
      resets.add({
        'width': size.width,
        'height': size.height,
        'city': city.name,
        'start': [scale, x, y],
        'frames': frames,
      });
      await tester.pumpWidget(const SizedBox());
    }
    _values['resets'] = resets;
  });

  testWidgets('the lens', (tester) async {
    final lenses = <String, Object>{};
    for (final MapEntry(key: name, value: play) in _plays.entries) {
      final (selected, isRefused, steps) = play;
      final felt = <int>[];
      final chosen = <Object>[];
      var step = 0;
      tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        (call) async {
          if (call.arguments == 'HapticFeedbackType.selectionClick') {
            felt.add(step);
          }
          return null;
        },
      );
      final bar = await _pumpTabs(
        tester,
        _phone,
        1,
        'en',
        selected: selected,
        onSelected: (index) {
          chosen.add([step, index]);
          return !isRefused;
        },
      );
      final area = tester.getRect(bar.within(find.byType(LayoutBuilder)));
      Offset at(double x, double y) =>
          area.centerLeft + Offset(x * area.width / 4, y);

      final gesture = await tester.createGesture();
      final frames = <Object>[];
      final colors = <Object>[];
      for (; step < steps.length; step++) {
        final time = Duration(milliseconds: 16 * step);
        final [what, ...numbers] = steps[step].split(' ');
        final [x, y, ...] = [...numbers.map(double.parse), 0.0, 0.0];
        switch (what) {
          case 'down':
            await gesture.down(at(x, y), timeStamp: time);
          case 'move':
            await gesture.moveTo(at(x, y), timeStamp: time);
          case 'up':
            await gesture.up(timeStamp: time);
          case 'cancel':
            await gesture.cancel(timeStamp: time);
          case 'tap':
            await tester.tap(bar.within(find.byType(InkWell)).at(x.round()));
          case 'select':
            bar.select(x.round());
        }
        await tester.pump(const Duration(milliseconds: 16));
        final place = tester.widget<Positioned>(bar.lens);
        final size = tester.widget<Transform>(
          find.descendant(of: bar.lens, matching: find.byType(Transform)).first,
        );
        frames.add([
          rounded(place.left! / place.width!),
          rounded((size.transform.storage[0] - 1) / 0.05),
        ]);
        colors.add([
          for (final icon in tester.widgetList<Icon>(
            bar.within(find.byType(Icon)),
          ))
            icon.color!.toARGB32().toRadixString(16),
        ]);
      }
      lenses[name] = {
        'selected': selected,
        'isRefused': isRefused,
        'steps': steps,
        'frames': frames,
        'felt': felt,
        'chosen': chosen,
        if (name == 'drag') 'colors': colors,
      };
      await tester.pumpWidget(const SizedBox());
    }
    _values['lens'] = lenses;
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      null,
    );
  });
}

/// A port that does not fit into an integer makes the check throw.
bool _isValidUrl(String text) {
  try {
    return WttrServerTile.isValidUrl(text);
  } on FormatException {
    return false;
  }
}

const _funafuti = City(
  name: 'Funafuti',
  country: 'Tuvalu',
  timeZone: 'Pacific/Funafuti',
  flag: '',
  utc: '+12:00',
  weatherZone: 'Funafuti',
);

/// Left, top, right and bottom in logical pixels.
List<double> _bounds(WidgetTester tester, Finder finder) {
  final rect = tester.getRect(finder);
  return [
    for (final edge in [rect.left, rect.top, rect.right, rect.bottom])
      rounded(edge),
  ];
}

Future<void> _pump(
  WidgetTester tester,
  Size size,
  double scale,
  Widget page,
) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = _density;
  tester.view.gestureSettings = const GestureSettings(
    physicalTouchSlop: 8 * _density,
  );
  addTearDown(tester.view.reset);
  tester.platformDispatcher.textScaleFactorTestValue = scale;
  addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
  await tester.pumpWidget(
    MaterialApp(
      theme: appTheme(seed: Colors.teal),
      home: page,
    ),
  );
  await tester.pumpAndSettle();
}

ScaffoldMessengerState _showMessage(
  WidgetTester tester,
  String text,
  String? label,
) => ScaffoldMessenger.of(tester.element(find.byType(Scaffold)))
  ..showSnackBar(
    SnackBar(
      content: Text(text),
      action: label == null
          ? null
          : SnackBarAction(label: label, onPressed: () {}),
    ),
  );

/// The bar of the app. [onSelected] tells whether the tab is opened.
Future<_Tabs> _pumpTabs(
  WidgetTester tester,
  Size size,
  double scale,
  String language, {
  required int selected,
  bool Function(int index)? onSelected,
}) async {
  final l10n = lookupAppLocalizations(Locale(language));
  final labels = [
    l10n.navClocks,
    l10n.navMap,
    l10n.navCities,
    l10n.navSettings,
  ];
  final current = ValueNotifier(selected);
  await _pump(
    tester,
    size,
    scale,
    Scaffold(
      bottomNavigationBar: ValueListenableBuilder(
        valueListenable: current,
        builder: (context, index, _) => FloatingTabBar(
          selectedIndex: index,
          onSelected: (index) {
            if (onSelected?.call(index) ?? true) current.value = index;
          },
          items: [
            for (final (label, icon, selectedIcon) in [
              (labels[0], Icons.watch_later_outlined, Icons.watch_later),
              (labels[1], Icons.explore_outlined, Icons.explore),
              (labels[2], Icons.place_outlined, Icons.place),
              (labels[3], Icons.settings_outlined, Icons.settings),
            ])
              FloatingTabItem(
                icon: icon,
                selectedIcon: selectedIcon,
                label: label,
              ),
          ],
        ),
      ),
    ),
  );
  return _Tabs(labels, (index) => current.value = index);
}

class _Tabs {
  const _Tabs(this.labels, this.select);

  final List<String> labels;
  final void Function(int index) select;

  Finder within(Finder child) =>
      find.descendant(of: find.byType(FloatingTabBar), matching: child);

  Finder get lens => within(find.byType(Positioned));
}

/// What a finger does with the bar, one step per frame of 16 ms, places in
/// tabs from the left and in logical pixels below the middle. Each play begins
/// with the selected tab and whether another one is refused.
final _plays = <String, (int, bool, List<String>)>{
  'tap': (0, false, ['tap 2', ..._rest(40)]),
  'taps': (0, false, ['tap 3', ..._rest(5), 'tap 1', ..._rest(40)]),
  'tap on the selected tab': (1, false, ['tap 1', ..._rest(5)]),
  'another selection': (0, false, ['select 1', ..._rest(40)]),
  'drag': (
    0,
    false,
    [
      'down 0.5',
      for (var i = 1; i <= 14; i++) 'move ${0.5 + 0.2 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'drag from another tab': (
    0,
    false,
    [
      'down 2.7',
      for (var i = 1; i <= 6; i++) 'move ${2.7 - 0.05 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'back to the same tab': (
    1,
    false,
    [
      'down 1.5',
      for (var i = 1; i <= 8; i++) 'move ${1.5 + 0.05 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'flick to the right': (
    0,
    false,
    [
      'down 0.5',
      for (var i = 1; i <= 4; i++) 'move ${0.5 + 0.1 * i}',
      'up',
      ..._rest(40),
    ],
  ),
  'flick to the left': (
    3,
    false,
    [
      'down 3.5',
      for (var i = 1; i <= 4; i++) 'move ${3.5 - 0.1 * i}',
      'up',
      ..._rest(40),
    ],
  ),
  'flick further than the next tab': (
    1,
    false,
    [
      'down 1.5',
      for (var i = 1; i <= 7; i++) 'move ${1.5 + 0.15 * i}',
      'up',
      ..._rest(40),
    ],
  ),
  'flick back where it came from': (
    1,
    false,
    [
      'down 1.5',
      for (var i = 1; i <= 6; i++) 'move ${1.5 + 0.11 * i}',
      for (var i = 1; i <= 3; i++) 'move ${2.16 - 0.11 * i}',
      'up',
      ..._rest(40),
    ],
  ),
  'only two places': (0, false, ['down 0.5', 'move 1.9', 'up', ..._rest(40)]),
  'beyond the ends': (
    0,
    false,
    [
      'down 0.5',
      for (var i = 1; i <= 6; i++) 'move ${0.5 - 0.2 * i}',
      for (var i = 1; i <= 26; i++) 'move ${-0.7 + 0.2 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'refused': (
    3,
    true,
    [
      'down 3.5',
      for (var i = 1; i <= 15; i++) 'move ${3.5 - 0.2 * i}',
      ..._rest(4),
      'up',
      ..._rest(60),
    ],
  ),
  'refused tap': (3, true, ['tap 0', ..._rest(5)]),
  'canceled': (
    0,
    false,
    [
      'down 0.5',
      for (var i = 1; i <= 9; i++) 'move ${0.5 + 0.2 * i}',
      ..._rest(4),
      'cancel',
      ..._rest(40),
    ],
  ),
  'another selection while dragging': (
    0,
    false,
    [
      'down 0.5',
      for (var i = 1; i <= 5; i++) 'move ${0.5 + 0.2 * i}',
      'select 3',
      for (var i = 6; i <= 9; i++) 'move ${0.5 + 0.2 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'caught while it moves': (
    0,
    false,
    [
      'tap 3',
      ..._rest(6),
      'down 0.7',
      for (var i = 1; i <= 8; i++) 'move ${0.7 + 0.11 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'let go before it is lifted': (
    0,
    false,
    [
      'down 0.5',
      'move 0.65',
      'move 0.8',
      'up',
      ..._rest(2),
      'down 2.6',
      'move 2.7',
      'move 2.8',
      'move 2.9',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'up instead of along the bar': (
    0,
    false,
    [
      'down 2.5',
      for (var i = 1; i <= 8; i++) 'move 2.5 ${-3 * i}',
      ..._rest(4),
      'up',
      ..._rest(40),
    ],
  ),
  'hardly moved': (0, false, ['down 2.5', 'move 2.55', 'up', ..._rest(40)]),
};

List<String> _rest(int frames) => [for (var i = 0; i < frames; i++) 'rest'];

final _servers = [
  // Of the tests.
  'https://wttr.in', 'http://localhost', 'http://localhost:8002',
  'http://wttr:8002', 'http://[::1]:8002', 'http://[2001:db8::1]',
  'http://192.168.1.10:8002', 'https://example.org:1',
  'https://example.org:65535', '', 'wttr.in', 'ftp://wttr.in', 'https://',
  'http://a b', 'https://wttr.in/', 'https://wttr.in/path',
  'https://wttr.in?q=1', 'https://wttr.in#hash', 'http://user:pass@example.org',
  'http://@example.org', 'https://example.org:', 'https://example.org:0',
  'https://example.org:65536', 'https://example.org:99999',
  'https://example.org:123456', 'http://999.999.999.999',
  'http://-bad.example.org', 'https://${'a' * 2048}.org',
  // Schemes.
  'HTTPS://wttr.in', 'hTTp://wttr.in', 'https:/wttr.in', 'https:wttr.in',
  'https//wttr.in', '//wttr.in', 'https:///wttr.in', 'https://https://wttr.in',
  ' https://wttr.in', 'https ://wttr.in', 'file://wttr.in', 'httpss://wttr.in',
  // Names.
  'https://WTTR.in', 'https://a', 'https://a-b.c-d', 'https://a--b.c',
  'https://a-.b', 'https://a.-b', 'https://a.b-', 'https://-', 'https://.a',
  'https://a.', 'https://a..b', 'https://.', 'https://a_b.c', 'https://1a.b2',
  'https://xn--kln-sna.de', 'https://köln.de', 'https://a,b.c', 'https://a;b.c',
  'https://(a).b', 'https://a!.b', "https://a'b.c", 'https://a*b.c',
  r'https://a$b.c', 'https://a&b.c', 'https://a=b.c', 'https://a+b.c',
  'https://a~b.c', r'https://a.b\c', 'https://a.b|c', 'https://<a>.b',
  'https://a"b.c', 'https://a^b.c', 'https://a`b.c', 'https://{a}.b',
  // What is invisible.
  'https://wttr.in ', 'https://wttr.in\n', 'https://wttr.in\t',
  'https://wttr\u00a0.in', 'https://wttr.in\u00a0', 'https://wttr\u200b.in',
  'https://wttr\u0000.in', 'https://wttr\u007f.in', '\ufeffhttps://wttr.in',
  // Ports.
  'https://a.b:443', 'http://a.b:80', 'https://a.b:01', 'https://a.b:00443',
  'https://a.b:00', 'https://a.b:000000000000000000000443', 'https://a.b:+80',
  'https://a.b:-1', 'https://a.b:8a', 'https://a.b: 80', 'https://a.b:80:90',
  'https://a.b:80/', 'https://a.b::80', 'https://:80', 'https://a.b:٨',
  'https://a.b:99999999999999999999', 'https://a.b:80?', 'https://a.b:80#',
  // More than a host.
  'https://a.b?', 'https://a.b#', 'https://a.b/?', 'https://a@b.c',
  'https://a:b@c.d', 'https://a.b//',
  // IPv4.
  'https://1.2.3.4', 'https://0.0.0.0', 'https://255.255.255.255',
  'https://256.1.1.1',
  'https://1.2.3.256',
  'https://1.2.3',
  'https://1.2.3.4.5',
  'https://01.2.3.4', 'https://1.2.3.00', 'https://1.2.3.', 'https://1.2.3.a',
  'https://123', 'https://0', 'https://0x7f.1.1.1', 'https://1.2.3.4:80',
  // IPv6.
  for (final host in [
    '::',
    '::1',
    '1::',
    '1:2:3:4:5:6:7:8',
    '1:2:3:4:5:6:7',
    '1:2:3:4:5:6:7:8:9',
    '1:2:3:4:5:6:7::',
    '::2:3:4:5:6:7:8',
    '1::3:4:5:6:7:8',
    '1::2:3:4:5:6:7:8',
    '1:2:3:4:5:6:7:8::',
    '1::2::3',
    ':::',
    '1:::2',
    ':1::2',
    ':1',
    '1:',
    '1::2:',
    ':',
    '',
    '12345::',
    '1234::ABCD',
    'g::',
    '::0000',
    '::00000',
    '::-1',
    '::1.2.3.4',
    '::ffff:192.168.1.1',
    '::ffff:256.1.1.1',
    '::01.2.3.4',
    '::1.2.3',
    '1.2.3.4',
    '1.2.3.4::',
    '1:2:3:4:5:6:1.2.3.4',
    '1:2:3:4:5:1.2.3.4',
    '1:2:3:4:5:6:7:1.2.3.4',
    '1:2:3:4:5::1.2.3.4',
    '1:2:3:4:5:6::1.2.3.4',
    '::1.2.3.4:5',
    '::a.2.3.4',
    'fe80::1%25eth0',
    'fe80::1%eth0',
    ' ::1',
    '::1 ',
    'v1.fe80',
    '[::1]',
    'a.b',
  ])
    'https://[$host]',
  'https://[::1', 'https://::1', 'https://::1]', 'https://[::1]a',
  'https://[::1].de', 'https://a[::1]', 'https://[::1]:0', 'https://[::1]:80',
  'https://[::1]:', 'https://[::1]/', 'HTTPS://[::1]', 'https://[ABCD::]',
];

final _queries = [
  // Of the tests.
  '+1', 'UTC+1', 'utc +01:00', 'GMT+01', '+0100', '-4', 'utc-4', '−4',
  'UTC-04:00', '+5:30', '-3:30', 'gmt', '+1 germany', '+13', 'UTC+1, Germany',
  'Germany, UTC+1', 'GMT, London', 'UTC + 1, Germany', 'UTC - 4', 'UTC − 4',
  'UTC -', 'UTC +', '+0:60', '+1:99', 'UTC+0:60', '+0060',
  // Before and after it.
  ' +1', '+1 ', '+1,', ',+1', ' ,+1, ', 'germany,+1', 'germany+1', '+1germany',
  '(+1)', '+1.', 'x+1', '+1x', 'utc+1x', 'utcx', 'xutc', 'xutc+1', 'utc+1;',
  'berlin utc', 'utc berlin', 'berlin,utc', 'utc,berlin', 'europe/berlin +1',
  // Its parts.
  'utc', 'UtC', 'Gmt+1', 'utc  +  1', 'utc+ 1', 'utc +1', '+ 1', '- 4', '−  4',
  'utc+1 :30', 'utc+1: 30', 'utc+5:3', 'utc+530', '+530', '+0530', '+5.30',
  '+5:30:00', '+05:30', '+5:300', '+130', '+14', '+99', '+100', '+1000',
  '+00', '-0', '+0', '-00:00', '-9:30', '+12:45', '+1245', '+8:45', '+10:30',
  // Several.
  '+1+2', '+1 +2', '+1 -4', 'utc utc+1', 'utc+1 utc', 'utc, +1', '+0:60 +1',
  '+1 +0:60', 'utc+1 gmt+1', 'gmt utc', '++1', '--4', '+-1', 'utc++1', '+',
  '-', '−', 'utc-', 'utc−', 'utc -germany', 'utc +germany', 'utc - germany',
  // Spaces and signs of other kinds.
  'utc\u00a0+1', 'germany\u00a0+1', '+1\u00a0germany', 'utc\t+1', 'utc\u2009+1',
  '\u3000+1', '\ufeff+1', '+1\u200b', '–4', '—4', '+١', 'ＵＴＣ+1', '+１',
];
