// Writes where the Flutter app has its tabs, titles and buttons, the colors of its app bars, and those of tabs
// that change or are pressed:
//
//   flutter test native-android/tools/reference/navigation_reference_test.dart
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/about.dart';
import 'package:world_clock_v2/pages/app_shell.dart';
import 'package:world_clock_v2/pages/widget_settings.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';

import '../../../test/helpers/fake_wttr.dart';
import '../../../test/helpers/test_app.dart';
import '../../../test/helpers/time_zones.dart';
import 'design.dart';

/// The size in pixels that the screens have in the Kotlin tests, see
/// testing/Screenshots.kt, with their system bars and cutouts.
const _screens = {
  'Phone': (Size(1078, 2399), 2.625, FakeViewPadding(top: 128, bottom: 63)),
  'Narrow': (Size(840, 1680), 2.625, FakeViewPadding(top: 90, bottom: 63)),
  'Landscape': (Size(2399, 1078), 2.625, FakeViewPadding(left: 128, top: 63, bottom: 63)),
  'Medium': (Size(1837, 2362), 2.625, FakeViewPadding(top: 126, bottom: 63)),
  'Tablet': (Size(2560, 1600), 2.0, FakeViewPadding(top: 85)),
};

final _cases = [
  ('Phone', 'en', 1.0),
  ('Phone', 'de', 1.3),
  ('Phone', 'fr', 1.3),
  for (final language in ['en', 'de', 'es', 'fr', 'pt'])
    for (final scale in [1.0, 2.0]) ('Narrow', language, scale),
  ('Landscape', 'en', 1.0),
  ('Landscape', 'de', 1.0),
  ('Landscape', 'de', 2.0),
  ('Medium', 'en', 1.0),
  ('Medium', 'de', 2.0),
  ('Tablet', 'en', 1.0),
  ('Tablet', 'de', 1.0),
  ('Tablet', 'de', 2.0),
  ('Tablet', 'fr', 1.3),
];

/// Enough cities for lists that scroll.
final _cities = [
  City.berlin,
  tokyo,
  for (var i = 10; i < 40; i++)
    City(
      name: 'City $i',
      country: 'Country',
      timeZone: 'Europe/Berlin',
      flag: 'de.webp',
      utc: '+02:00',
      weatherZone: 'City $i',
    ),
];

void main() {
  setUpAll(() {
    initializeAppTimeZones();
    return loadFonts();
  });

  final screens = <Object>[];
  final colors = <String, Object>{};
  final frames = <String, Object>{};
  final pressed = <String, Object>{};
  tearDownAll(
    () => writeDesignReference('navigation', {
      'screens': screens,
      'colors': colors,
      'frames': frames,
      'pressed': pressed,
    }),
  );

  Future<void> pumpApp(
    WidgetTester tester, {
    required String language,
    Brightness brightness = Brightness.light,
    bool overview = false,
  }) async {
    addTearDown(tester.view.reset);
    // ignore: invalid_use_of_visible_for_testing_member
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: jsonEncode([
        for (final city in _cities.take(20)) city.toJson(),
      ]),
    });
    final settings = await loadSettings();
    if (overview) settings.setHomeOverview(true);
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider<SettingsProvider>.value(value: settings),
          Provider<CityRepository>.value(value: FakeCityRepository(_cities)),
          Provider<WeatherService>.value(value: FakeWttr().service),
        ],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: Locale(language),
          theme: appTheme(brightness: brightness, seed: Colors.teal),
          home: const AppShell(),
          routes: {
            '/about': (_) => const AboutPage(),
            '/widget_settings': (_) => const WidgetSettingsPage(),
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  final bar = find.byType(FloatingTabBar);
  final rail = find.byType(NavigationRail);
  Finder tabs() => rail.evaluate().isEmpty ? bar : rail;
  Finder within(Finder parent, Finder child) =>
      find.descendant(of: parent, matching: child);

  /// On a narrow screen the content of some pages does not fit. That says
  /// nothing about their bars.
  Future<void> settle(WidgetTester tester) async {
    await tester.pumpAndSettle();
    final overflow = tester.takeException();
    if (overflow != null) debugPrint('$overflow'.split('\n').first);
  }

  Finder destinations() => rail.evaluate().isEmpty
      ? within(bar, find.byType(InkWell))
      : within(
          rail,
          find.byWidgetPredicate(
            (widget) => '${widget.runtimeType}' == '_RailDestination',
          ),
        );

  Future<void> openTab(WidgetTester tester, String label) async {
    await tester.tap(within(tabs(), find.text(label)));
    await settle(tester);
  }

  Future<void> openPage(WidgetTester tester, String route) async {
    tester.state<NavigatorState>(find.byType(Navigator)).pushNamed(route);
    await settle(tester);
  }

  Future<void> closePage(WidgetTester tester) async {
    tester.state<NavigatorState>(find.byType(Navigator)).pop();
    await tester.pumpAndSettle();
  }

  for (final (name, language, scale) in _cases) {
    testWidgets('$name $language x$scale', (tester) async {
      final (size, density, padding) = _screens[name]!;
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = density;
      tester.view.padding = padding;
      tester.view.viewPadding = padding;
      tester.platformDispatcher.textScaleFactorTestValue = scale;
      addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
      await pumpApp(tester, language: language);
      final l10n = lookupAppLocalizations(Locale(language));

      List<double> bounds(Finder finder) {
        final rect = tester.getRect(finder);
        return [
          for (final edge in [rect.left, rect.top, rect.right, rect.bottom])
            double.parse((edge * density).toStringAsFixed(1)),
        ];
      }

      List<List<double>> all(Finder finder) => [
        for (var i = 0; i < finder.evaluate().length; i++) bounds(finder.at(i)),
      ];

      Map<String, Object> appBar() {
        final bar = find.bySubtype<AppBar>();
        return {
          'bar': bounds(bar),
          'title': bounds(find.byWidget(tester.widget<AppBar>(bar).title!)),
          'buttons': all(within(bar, find.byType(IconButton))),
        };
      }

      final isRail = rail.evaluate().isNotEmpty;
      final labels = [l10n.navClocks, l10n.navMap, l10n.navCities, l10n.navSettings];
      final result = {
        'screen': name,
        'language': language,
        'scale': scale,
        'area': bounds(isRail ? rail : within(bar, find.byType(Material)).first),
        'tabs': all(destinations()),
        'labels': [
          for (final label in labels) bounds(within(tabs(), find.text(label))),
        ],
        'Home': appBar(),
      };
      await openTab(tester, l10n.navMap);
      result['Map'] = appBar();
      await openTab(tester, l10n.navCities);
      result['Cities'] = appBar();
      await openTab(tester, l10n.navSettings);
      result['Settings'] = appBar();
      await openPage(tester, '/about');
      result['About'] = appBar();
      await closePage(tester);
      await openPage(tester, '/widget_settings');
      result['WidgetSettings'] = appBar();
      screens.add(result);
    });
  }

  /// The colors of the screen at [spots].
  Future<List<String>> colorsAt(WidgetTester tester, List<Offset> spots) async {
    final view = tester.binding.renderViews.single;
    final pixels = await tester.runAsync(() async {
      final layer = view.debugLayer! as OffsetLayer;
      return (await layer.toImage(view.paintBounds)).toByteData();
    });
    final width = view.paintBounds.width.toInt();
    return [
      for (final Offset(:dx, :dy) in spots)
        'ff${(pixels!.getUint32((dy.toInt() * width + dx.toInt()) * 4) >>> 8)
            .toRadixString(16).padLeft(6, '0')}',
    ];
  }

  /// [colorsAt] before [change] and every 16 ms after it.
  Future<List<List<String>>> framesOf(
    WidgetTester tester,
    List<Offset> spots,
    VoidCallback change,
  ) async {
    final result = [await colorsAt(tester, spots)];
    change();
    await tester.pump();
    for (var frame = 1; frame <= 15; frame++) {
      await tester.pump(const Duration(milliseconds: 16));
      result.add(await colorsAt(tester, spots));
    }
    await tester.pumpAndSettle();
    return result;
  }

  /// The color at [spot] while a finger stays there, after the wave it set off.
  Future<String> pressedColor(WidgetTester tester, Offset spot) async {
    final finger = await tester.startGesture(spot);
    await tester.pump();
    await tester.pump(const Duration(seconds: 2));
    await tester.pump(const Duration(seconds: 2));
    final color = (await colorsAt(tester, [spot])).single;
    await finger.cancel();
    await tester.pumpAndSettle();
    return color;
  }

  // The lens of the bar is compared in calmer_design_reference_test.dart.
  testWidgets('tabs of the bar that are pressed', (tester) async {
    tester.view.physicalSize = const Size(480, 840);
    tester.view.devicePixelRatio = 1;
    await pumpApp(tester, language: 'en');
    // Beside icon and text.
    Offset spot(int index) =>
        tester.getRect(destinations().at(index)).centerLeft + const Offset(14, 0);
    pressed['bar'] = await pressedColor(tester, spot(1));
    pressed['selected in the bar'] = await pressedColor(tester, spot(0));
  });

  testWidgets('tabs of the rail that change or are pressed', (tester) async {
    tester.view.physicalSize = const Size(1024, 768);
    tester.view.devicePixelRatio = 1;
    await pumpApp(tester, language: 'en');
    // In the middle of the indicator above the icon, and near its end.
    List<Offset> spots(int index) {
      final top = tester.getRect(destinations().at(index)).topCenter;
      return [top + const Offset(0, 2), top + const Offset(-22, 16)];
    }

    pressed['rail'] = await pressedColor(tester, spots(1).last);
    frames['rail'] = await framesOf(
      tester,
      [...spots(1), ...spots(0)],
      () => tester.widget<NavigationRail>(rail).onDestinationSelected!(1),
    );
  });

  for (final brightness in Brightness.values) {
    testWidgets('colors ${brightness.name}', (tester) async {
      tester.view.physicalSize = const Size(480, 500);
      tester.view.devicePixelRatio = 1;
      final l10n = lookupAppLocalizations(const Locale('en'));

      String color() {
        final model = within(find.bySubtype<AppBar>(), find.byType(PhysicalModel));
        final argb = tester.widget<PhysicalModel>(model.first).color.toARGB32();
        return argb.toRadixString(16);
      }

      /// The color before and in the first frame after scrolling.
      Future<List<String>> scrolled(Finder area) async {
        final atRest = color();
        await tester.drag(area.first, const Offset(0, -120));
        await tester.pump();
        final result = [atRest, color()];
        await tester.pumpAndSettle();
        expect(color(), result.last, reason: 'no color in between');
        return result;
      }

      await pumpApp(tester, language: 'en', brightness: brightness);
      final result = {'Home': await scrolled(find.byType(PageView))};
      await openTab(tester, l10n.navCities);
      result['Cities'] = await scrolled(find.byType(CustomScrollView));
      await openTab(tester, l10n.navSettings);
      result['Settings'] = await scrolled(find.byType(SingleChildScrollView));
      await openPage(tester, '/about');
      result['About'] = await scrolled(find.byType(SingleChildScrollView));
      await closePage(tester);
      await openPage(tester, '/widget_settings');
      result['WidgetSettings'] = await scrolled(
        find.byType(SingleChildScrollView),
      );

      await tester.pumpWidget(const SizedBox());
      await pumpApp(
        tester,
        language: 'en',
        brightness: brightness,
        overview: true,
      );
      result['Overview'] = await scrolled(find.byType(ListView));
      await tester.tap(find.byTooltip(l10n.showSingleCity));
      await tester.pumpAndSettle();
      result['HomeAfterOverview'] = [color()];
      colors[brightness.name] = result;
    });
  }
}
