// Writes where the Flutter app has the clock of a city, the dots below its page
// and the rows of the overview, in windows and with settings of which there are
// no pictures:
//
//   flutter test native-android/tools/reference/home_layout_reference_test.dart
//
// It runs as a copy with a clock of its own, see with_clock.dart.
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/city_clock.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/widgets/steady_time.dart';

import '../../../native-android/tools/reference/design.dart';
import '../../../test/helpers/fake_wttr.dart';
import '../../../test/helpers/test_app.dart';
import '../../../test/helpers/time_zones.dart';
import 'with_clock.dart';

const _isCopy = false;
const _name = 'home_layout_reference_test.dart';
const _density = 2.625;

const _import = "import 'package:flutter/material.dart';\n";
const _clockImport = "$_import" "import 'with_clock.dart' as fixed;\n";
const _others = {
  'pages/home/city_page': <String, String>{},
  'pages/home/city_clock': {
    _import: _clockImport,
    '.details(city)': '.details(city, now: fixed.now())',
    'showSeconds: settings.showSeconds,': 'showSeconds: settings.showSeconds, now: fixed.now(),',
  },
  'pages/home/favorites_overview': {
    _import: _clockImport,
    'this.clock = DateTime.now,': 'this.clock = fixed.current,',
  },
};

/// The favorites of the pictures; the second one has a name of its own.
const _cities = [
  ['Berlin'],
  ['Honolulu', 'Mama'],
  ['Havana'],
  ['Kathmandu'],
];
const _phone = [411, 914];
const _narrow = [320, 640];
const _medium = [700, 900];
const _landscape = [914, 411];
const _low = [800, 360];
const _tablet = [1280, 800];

typedef _Case = ({
  List<int> window,
  double scale,
  String language,
  List<List<String>> cities,
  int index,
  Map<String, bool> settings,
});

_Case _case(
  List<int> window, {
  double scale = 1,
  String language = 'en',
  List<List<String>> cities = _cities,
  int index = 0,
  Map<String, bool> settings = const {},
}) => (window: window, scale: scale, language: language, cities: cities, index: index, settings: settings);

final _pages = [
  _case(_phone),
  _case(_narrow),
  for (final window in [_phone, _narrow, _medium, _landscape, _low, _tablet, [411, 480], [411, 479]])
    _case(window, index: 1),
  // The clock with AM or PM.
  for (final window in [_phone, _narrow, _medium, _landscape, _low])
    _case(window, index: 1, settings: {'use24hr': false}),
  for (final window in [_phone, _low]) ...[
    _case(window, index: 1, settings: {'use24hr': false, 'showSeconds': false}),
    _case(window, settings: {'spMoreInfo': false}),
  ],
  _case(_phone, settings: {'showSeconds': false}),
  for (final scale in [1.3, 2.0])
    for (final window in [_phone, _narrow, _low]) ...[
      _case(window, scale: scale, language: 'de', index: 1),
      _case(window, scale: scale, index: 1, settings: {'use24hr': false}),
    ],
  // Long names, and lines that end after a hyphen.
  for (final (window, scale) in [(_narrow, 1.3), (_narrow, 2.0), (_phone, 2.0)]) ...[
    _case(window, scale: scale, cities: [['Port-au-Prince', 'Großmutter in der Karibik'], ['Berlin']]),
    for (final language in ['en', 'fr'])
      for (final name in ['Bissau', 'Dili'])
        _case(window, scale: scale, language: language, cities: [[name, 'Oma'], ['Berlin']]),
  ],
];

final _overviews = [
  for (final use24hr in [true, false]) ...[
    for (final scale in [1.0, 1.3, 2.0])
      for (final window in [_phone, _narrow])
        _case(window, scale: scale, settings: {'homeOverview': true, 'use24hr': use24hr}),
    _case(_medium, settings: {'homeOverview': true, 'use24hr': use24hr}),
  ],
  for (final language in ['de', 'fr'])
    _case(_narrow, scale: 1.3, language: language, settings: {'homeOverview': true}),
  for (final scale in [1.0, 2.0])
    for (final window in [_landscape, _tablet])
      _case(window, scale: scale, index: 1, settings: {'use24hr': false}),
];

void main() {
  if (_isCopy) return _measureAll();
  test('measures with a clock of its own', () => runWithClock(_name, others: _others),
      timeout: const Timeout(Duration(minutes: 5)));
}

void _measureAll() {
  final values = <String, Object>{};
  late final List<City> bundled;
  setUpAll(() async {
    initializeAppTimeZones();
    await loadFonts();
    bundled = await CityRepository().loadBundledCities();
    now = () => DateTime.utc(2026, 12, 28, 6, 34, 11).toLocal();
    expect(now().timeZoneOffset, const Duration(hours: 1), reason: 'to be run in the time zone of Berlin');
  });
  tearDownAll(() => writeDesignReference('home_layout', values));

  Future<void> show(WidgetTester tester, _Case value) async {
    final [width, height] = value.window;
    // Whole pixels, as in the Kotlin tests.
    tester.view
      ..physicalSize = Size((width * _density).floorToDouble(), (height * _density).floorToDouble())
      ..devicePixelRatio = _density;
    addTearDown(tester.view.reset);
    tester.platformDispatcher.textScaleFactorTestValue = value.scale;
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    // ignore: invalid_use_of_visible_for_testing_member
    SharedPreferences.setMockInitialValues(value.settings);
    final repository = FakeCityRepository(bundled);
    await repository.saveFavorites([
      for (final [name, ...label] in value.cities)
        bundled.firstWhere((city) => city.name == name).withLabel(label.firstOrNull),
    ]);
    await repository.saveCurrentIndex(value.index);
    await tester.pumpWidget(
      MultiProvider(
        key: UniqueKey(),
        providers: [
          ChangeNotifierProvider<SettingsProvider>.value(value: await loadSettings()),
          Provider<CityRepository>.value(value: repository),
          Provider<WeatherService>.value(value: FakeWttr(offline: true).service),
        ],
        child: MaterialApp(
          theme: appTheme(seed: Colors.teal),
          locale: Locale(value.language),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const HomePage(embedded: true),
        ),
      ),
    );
    await tester.pump(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));
  }

  List<double> bounds(WidgetTester tester, Finder finder) {
    final rect = tester.getRect(finder);
    return [for (final edge in [rect.left, rect.top, rect.right, rect.bottom]) rounded(edge)];
  }

  Map<String, Object> described(_Case value) => {
    'window': value.window,
    'scale': value.scale,
    'language': value.language,
    'cities': value.cities,
    'index': value.index,
    'settings': value.settings,
  };

  testWidgets('pages', (tester) async {
    final pages = <Object>[];
    for (final value in _pages) {
      await show(tester, value);
      final clock = find.byType(CityClock);
      Finder text(int index) => find.descendant(of: clock, matching: find.byType(Text)).at(index);
      String textAt(int index) => tester.widget<Text>(text(index)).data!;
      final hasDetails = value.settings['spMoreInfo'] ?? true;
      final time = find.descendant(of: clock, matching: find.byType(SteadyTime));
      final half = find.descendant(of: clock, matching: find.textContaining(RegExp(r'^[AP]M$')));
      final dots = find.byWidgetPredicate((widget) => '${widget.runtimeType}' == '_PageDots');
      pages.add({
        ...described(value),
        'name': [textAt(0), bounds(tester, text(0))],
        if (hasDetails) 'details': [_linesOf(tester, text(1)), bounds(tester, text(1))],
        'time': [tester.widget<SteadyTime>(time).text, bounds(tester, time)],
        if (half.evaluate().isNotEmpty) 'half': [tester.widget<Text>(half).data!, bounds(tester, half)],
        if (dots.evaluate().isNotEmpty) 'dots': bounds(tester, dots),
      });
    }
    values['pages'] = pages;
  });

  testWidgets('rows', (tester) async {
    final overviews = <Object>[];
    for (final value in _overviews) {
      await show(tester, value);
      final list = find.byType(FavoritesOverview);
      final rows = find.descendant(of: list, matching: find.byType(InkWell));
      overviews.add({
        ...described(value),
        'rows': [
          for (var i = 0; i < rows.evaluate().length; i++)
            {
              'bounds': bounds(tester, rows.at(i)),
              'texts': [
                for (final element in find.descendant(of: rows.at(i), matching: find.byType(Text)).evaluate())
                  [(element.widget as Text).data!, bounds(tester, find.byWidget(element.widget))],
              ],
            },
        ],
      });
    }
    values['overviews'] = overviews;
  });
}

/// The lines of [text] without the spaces at their ends.
List<String> _linesOf(WidgetTester tester, Finder text) {
  final paragraph = tester.renderObject<RenderParagraph>(
    find.descendant(of: text, matching: find.byType(RichText)),
  );
  final all = paragraph.text.toPlainText();
  final lines = <String>[];
  double? top;
  for (var i = 0; i < all.length; i++) {
    final y = paragraph.getOffsetForCaret(TextPosition(offset: i), Rect.zero).dy;
    if (y != top) lines.add('');
    top = y;
    lines.last += all[i];
  }
  return [for (final line in lines) line.trimRight()];
}
