import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';
import 'package:world_clock_v2/pages/app_shell.dart';
import 'package:world_clock_v2/pages/home/city_page.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/pages/location/city_tile.dart';
import 'package:world_clock_v2/pages/location/custom_city_dialog.dart';
import 'package:world_clock_v2/pages/location/location_page.dart';
import 'package:world_clock_v2/pages/settings/settings_page.dart';
import 'package:world_clock_v2/services/backup_service.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';

import '../helpers/fake_wttr.dart';
import '../helpers/home_widget_recorder.dart';
import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

const _newYork = City(
  name: 'New York',
  country: 'United States',
  timeZone: 'America/New_York',
  flag: 'us.webp',
  utc: '-04:00',
  weatherZone: 'New York',
);

void main() {
  setUpAll(initializeAppTimeZones);
  setUp(() => SharedPreferences.setMockInitialValues({}));

  Future<void> pumpShell(
    WidgetTester tester, {
    required Size logicalSize,
    SettingsProvider? settings,
    WeatherService? weather,
    CityRepository? cities,
    Locale locale = const Locale('en'),
  }) async {
    tester.view.physicalSize = logicalSize;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final loadedSettings = settings ?? await loadSettings();
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: loadedSettings),
          Provider<CityRepository>.value(
            value: cities ?? FakeCityRepository([City.berlin, tokyo, _newYork]),
          ),
          Provider<WeatherService>.value(value: weather ?? FakeWttr().service),
        ],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: locale,
          home: const AppShell(),
          routes: {
            '/about': (_) => const Scaffold(body: Text('about route')),
            '/widget_settings': (_) => const Scaffold(body: Text('widgets')),
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  group('compact layout (< 600 dp)', () {
    testWidgets('the map opens centered on the first favorite', (tester) async {
    SharedPreferences.setMockInitialValues({
      CityRepository.favoritesKey: jsonEncode([tokyo.toJson()]),
    });
    await pumpShell(tester, logicalSize: const Size(400, 800));
    await tester.tap(find.text('Map'));
    await tester.pumpAndSettle();

    final controller = tester
        .widget<InteractiveViewer>(find.byType(InteractiveViewer))
        .transformationController!;
    final opened = controller.value.clone();
    await tester.tap(find.byIcon(Icons.center_focus_strong_outlined));
    await tester.pumpAndSettle();

    expect(controller.value, opened, reason: 'where resetting it leads');
  });

  testWidgets('shows FloatingTabBar without NavigationRail and switches tabs',
        (tester) async {
      // 480 dp is compact (< 600 dp) and wide enough for SettingsPage's
      // existing Show-seconds Row under the square Ahem test font.
      await pumpShell(tester, logicalSize: const Size(480, 840));

      expect(find.byType(FloatingTabBar), findsOneWidget);
      expect(find.byType(NavigationRail), findsNothing);

      // Initially on Clocks tab.
      expect(find.byType(HomePage), findsOneWidget);
      expect(find.byType(CityPage), findsOneWidget);
      expect(find.text('Berlin'), findsOneWidget);
      // Embedded Clocks hides standalone Settings FAB and Manage cities button.
      expect(find.byType(FloatingActionButton), findsNothing);
      expect(find.text('Manage cities'), findsNothing);

      // Switch to Cities tab.
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(LocationPage), findsOneWidget);
      expect(find.text('Cities'), findsNWidgets(2),
          reason: 'the title and the tab');
      expect(find.byType(WorldMap), findsNothing,
          reason: 'compact layout toggles between list and map');
      expect(find.byIcon(Icons.check), findsNothing,
          reason: 'embedded LocationPage hides confirm FAB');
      expect(find.byIcon(Icons.arrow_back_ios_new), findsNothing,
          reason: 'embedded LocationPage hides back button');

      // Switch to Settings tab.
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Settings'),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(SettingsPage), findsOneWidget);
      expect(find.text('Default theme'), findsOneWidget);
      expect(find.byIcon(Icons.arrow_back), findsNothing);

      // Switch back to Clocks tab.
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Clocks'),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(CityPage), findsOneWidget);
      expect(find.text('Berlin'), findsOneWidget);
    });

    testWidgets('shows FloatingTabBar at 400x840 and switches to Cities',
        (tester) async {
      await pumpShell(tester, logicalSize: const Size(400, 840));

      expect(tester.takeException(), isNull);
      expect(find.byType(FloatingTabBar), findsOneWidget);
      expect(find.byType(NavigationRail), findsNothing);

      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.byType(LocationPage), findsOneWidget);
      expect(find.byType(WorldMap), findsNothing);
    });

    testWidgets('fits cleanly on a narrow 360 dp phone without overflow',
        (tester) async {
      await pumpShell(tester, logicalSize: const Size(360, 780));

      expect(tester.takeException(), isNull);
      expect(find.byType(FloatingTabBar), findsOneWidget);
      expect(find.text('Clocks'), findsNWidgets(2),
          reason: 'the title and the tab');
      expect(find.text('Cities'), findsOneWidget);
      expect(find.text('Settings'), findsOneWidget);
    });

    testWidgets('adding a favorite on Cities tab updates Clocks tab',
        (tester) async {
      final repository = FakeCityRepository([City.berlin, tokyo]);
      await pumpShell(
        tester,
        logicalSize: const Size(400, 840),
        cities: repository,
      );

      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.text('Tokyo').last);
      await tester.pumpAndSettle();

      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Clocks'),
        ),
      );
      await tester.pumpAndSettle();

      // Now Clocks has 2 favorites, so the page indicator appears.
      expect(find.bySemanticsLabel('City 1 of 2'), findsOneWidget);
    });

    testWidgets(
        'pauses TickerMode for hidden tabs and re-enables on tab return',
        (tester) async {
      await pumpShell(tester, logicalSize: const Size(480, 840));

      bool tickerEnabledFor(Type pageType) {
        final mode = tester
            .widgetList<TickerMode>(
              find.ancestor(
                of: find.byType(pageType, skipOffstage: false),
                matching: find.byType(TickerMode, skipOffstage: false),
              ),
            )
            .first;
        return mode.enabled;
      }

      // Tab 0 (Clocks) active; the others are built when they are opened.
      expect(tickerEnabledFor(HomePage), isTrue);
      expect(find.byType(LocationPage, skipOffstage: false), findsNothing);
      expect(find.byType(SettingsPage, skipOffstage: false), findsNothing);

      // Switch to Cities (tab 1).
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();

      expect(tickerEnabledFor(HomePage), isFalse);
      expect(tickerEnabledFor(LocationPage), isTrue);
      expect(find.byType(SettingsPage, skipOffstage: false), findsNothing);

      // Switch to Settings (tab 2).
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Settings'),
        ),
      );
      await tester.pumpAndSettle();

      expect(tickerEnabledFor(HomePage), isFalse);
      expect(tickerEnabledFor(LocationPage), isFalse);
      expect(tickerEnabledFor(SettingsPage), isTrue);

      // Switch back to Clocks (tab 0).
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Clocks'),
        ),
      );
      await tester.pumpAndSettle();

      expect(tickerEnabledFor(HomePage), isTrue);
      expect(tickerEnabledFor(LocationPage), isFalse);
      expect(tickerEnabledFor(SettingsPage), isFalse);
    });

    testWidgets(
        'hides FloatingTabBar and drops FAB bottom gap when keyboard is open',
        (tester) async {
      await pumpShell(tester, logicalSize: const Size(480, 840));

      // Navigate to Cities tab where both FloatingTabBar and FABs are shown.
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(FloatingTabBar), findsOneWidget);
      final fabBottomWithoutKeyboard =
          tester.getBottomLeft(find.byTooltip('Add custom city')).dy;

      // Simulate soft keyboard opening (viewInsets.bottom = 300).
      tester.view.viewInsets = const FakeViewPadding(bottom: 300);
      await tester.pumpAndSettle();

      expect(find.byType(FloatingTabBar), findsNothing);
      final outerScaffold = tester.widget<Scaffold>(
        find.descendant(
          of: find.byType(AppShell),
          matching: find.byType(Scaffold),
        ).first,
      );
      expect(outerScaffold.resizeToAvoidBottomInset, isFalse);

      // FABs no longer keep clear of the floating bar,
      // though the inner LocationPage Scaffold still lifts them above the 300 px inset.
      final fabBottomWithKeyboard =
          tester.getBottomLeft(find.byTooltip('Add custom city')).dy;
      expect(
        fabBottomWithoutKeyboard - fabBottomWithKeyboard,
        lessThan(300),
      );

      // Closing keyboard restores FloatingTabBar.
      tester.view.viewInsets = FakeViewPadding.zero;
      await tester.pumpAndSettle();

      expect(find.byType(FloatingTabBar), findsOneWidget);
    });

    testWidgets(
        'PopScope disables pop on Cities/Settings and system back returns to Clocks',
        (tester) async {
      await pumpShell(tester, logicalSize: const Size(480, 840));

      PopScope appShellPopScope() => tester.widget<PopScope>(
            find
                .descendant(
                  of: find.byType(AppShell),
                  matching: find.byWidgetPredicate((w) => w is PopScope),
                )
                .first,
          );

      expect(appShellPopScope().canPop, isTrue);

      // Switch to Cities tab -> canPop becomes false.
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();
      expect(appShellPopScope().canPop, isFalse);

      // System back returns to Clocks tab without popping the route.
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();

      expect(appShellPopScope().canPop, isTrue);
      expect(find.byType(CityPage), findsOneWidget);
      expect(find.byType(AppShell), findsOneWidget);

      // Switch to Settings tab -> canPop becomes false.
      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Settings'),
        ),
      );
      await tester.pumpAndSettle();
      expect(appShellPopScope().canPop, isFalse);

      // Navigator.maybePop returns true (pop intercepted by PopScope, app stays
      // open) and switches back to Clocks.
      final handled = await Navigator.of(
        tester.element(find.byType(AppShell)),
      ).maybePop();
      await tester.pumpAndSettle();

      expect(handled, isTrue);
      expect(find.byType(AppShell), findsOneWidget);
      expect(appShellPopScope().canPop, isTrue);
      expect(find.byType(CityPage), findsOneWidget);
    });
  });

  group('tablet split-view layout (1024x768)', () {
    testWidgets(
        'shows NavigationRail, HomePage master-detail split-view, and LocationPage list + map split-view',
        (tester) async {
      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey: jsonEncode([
          City.berlin.toJson(),
          tokyo.toJson(),
          _newYork.toJson(),
        ]),
        CityRepository.currentIndexKey: 0,
      });
      final wttr = FakeWttr();
      await pumpShell(
        tester,
        logicalSize: const Size(1024, 768),
        weather: wttr.service,
      );

      // NavigationRail instead of FloatingTabBar.
      expect(find.byType(NavigationRail), findsOneWidget);
      expect(find.byType(FloatingTabBar), findsNothing);

      // HomePage renders FavoritesOverview and CityPage side-by-side.
      expect(find.byType(FavoritesOverview), findsOneWidget);
      expect(find.byType(CityPage), findsOneWidget);
      expect(find.byTooltip('Show all cities'), findsNothing,
          reason: 'overview toggle is hidden in split-view');
      expect(find.byTooltip('Show one city'), findsNothing);

      final overviewRect = tester.getRect(find.byType(FavoritesOverview));
      final detailRect = tester.getRect(find.byType(CityPage));
      expect(overviewRect.right, lessThanOrEqualTo(detailRect.left + 2),
          reason: 'master pane is to the left of the detail pane');

      // Initially Berlin is shown in the detail pane.
      expect(
        find.descendant(of: find.byType(CityPage), matching: find.text('Berlin')),
        findsOneWidget,
      );

      // Tapping Tokyo in the master list updates the detail pane.
      await tester.tap(
        find.descendant(
          of: find.byType(FavoritesOverview),
          matching: find.text('Tokyo'),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.descendant(of: find.byType(CityPage), matching: find.text('Tokyo')),
        findsOneWidget,
      );
      expect(
        find.descendant(of: find.byType(CityPage), matching: find.text('Berlin')),
        findsNothing,
      );
      expect(tester.widget<FavoritesOverview>(find.byType(FavoritesOverview)).selectedIndex, 1);

      // Switch to Cities tab via NavigationRail.
      await tester.tap(
        find.descendant(
          of: find.byType(NavigationRail),
          matching: find.text('Cities'),
        ),
      );
      await tester.pumpAndSettle();

      // LocationPage renders city list AND WorldMap side-by-side.
      expect(find.byType(LocationPage), findsOneWidget);
      expect(find.byType(TextField), findsOneWidget);
      expect(find.byType(WorldMap), findsOneWidget);
      expect(
          find.descendant(
            of: find.byType(LocationPage),
            matching: find.byIcon(Icons.map_outlined),
          ),
          findsNothing,
          reason: 'map toggle button is hidden when map is always visible');
      expect(find.byTooltip('Add custom city'), findsOneWidget);

      final listRect = tester.getRect(find.byType(TextField));
      final mapRect = tester.getRect(find.byType(WorldMap));
      expect(listRect.right, lessThanOrEqualTo(mapRect.left + 2),
          reason: 'city list is to the left of the world map');
    });
  });

  void storeFavorites(List<City> favorites, {int index = 0}) =>
      SharedPreferences.setMockInitialValues({
        CityRepository.favoritesKey:
            jsonEncode([for (final city in favorites) city.toJson()]),
        CityRepository.currentIndexKey: index,
      });

  Future<void> resize(WidgetTester tester, Size size) async {
    tester.view.physicalSize = size;
    await tester.pumpAndSettle();
  }

  // The bar or the rail, whichever the layout shows.
  Future<void> openTab(WidgetTester tester, String label) async {
    final rail = find.byType(NavigationRail);
    await tester.tap(
      find.descendant(
        of: rail.evaluate().isEmpty ? find.byType(FloatingTabBar) : rail,
        matching: find.text(label),
      ),
    );
    await tester.pumpAndSettle();
  }

  Finder shownCity(String name) =>
      find.descendant(of: find.byType(CityPage), matching: find.text(name));

  const phone = Size(480, 840);
  const tablet = Size(1024, 768);

  group('the shown city', () {
    testWidgets('stays when the layout changes', (tester) async {
      storeFavorites([City.berlin, tokyo, _newYork]);
      await pumpShell(tester, logicalSize: phone);

      await tester.fling(find.byType(PageView), const Offset(-400, 0), 1000);
      await tester.pumpAndSettle();
      expect(shownCity('Tokyo'), findsOneWidget);

      await resize(tester, tablet);
      expect(shownCity('Tokyo'), findsOneWidget);
      await resize(tester, phone);
      expect(shownCity('Tokyo'), findsOneWidget);

      await resize(tester, tablet);
      await tester.tap(
        find.descendant(
          of: find.byType(FavoritesOverview),
          matching: find.text('New York'),
        ),
      );
      await tester.pumpAndSettle();
      expect(shownCity('New York'), findsOneWidget);

      await resize(tester, phone);
      expect(shownCity('New York'), findsOneWidget);
      expect(find.bySemanticsLabel('City 3 of 3'), findsOneWidget);
    });

    testWidgets('stays when a city before it is removed', (tester) async {
      storeFavorites([City.berlin, tokyo, _newYork], index: 1);
      await pumpShell(tester, logicalSize: tablet);
      expect(shownCity('Tokyo'), findsOneWidget);

      await openTab(tester, 'Cities');
      await tester.tap(find.byTooltip('Remove').first);
      await tester.pumpAndSettle();
      await openTab(tester, 'Clocks');
      expect(shownCity('Tokyo'), findsOneWidget);
      await resize(tester, phone);

      expect(shownCity('Tokyo'), findsOneWidget);
      expect(find.bySemanticsLabel('City 1 of 2'), findsOneWidget);
    });

    testWidgets('is the one of a restored backup', (tester) async {
      final widget = HomeWidgetRecorder.install();
      storeFavorites([City.berlin, tokyo]);
      final repository = FakeCityRepository([City.berlin, tokyo, _newYork]);
      await pumpShell(tester, logicalSize: phone, cities: repository);

      // The search belongs to the old list of cities.
      await openTab(tester, 'Cities');
      await tester.enterText(find.byType(TextField), 'New');
      await tester.pumpAndSettle();
      await openTab(tester, 'Settings');

      await repository.saveFavorites([_newYork, City.berlin, tokyo]);
      await repository.saveCurrentIndex(2);
      tester.widget<SettingsPage>(find.byType(SettingsPage)).onRestored!();
      await tester.pumpAndSettle();
      expect(widget.current['city'], 'New York',
          reason: 'without leaving the settings first');

      await openTab(tester, 'Cities');
      expect(find.text('New'), findsNothing);
      expect(find.byTooltip('Remove'), findsNWidgets(3));
      await openTab(tester, 'Clocks');
      expect(shownCity('Tokyo'), findsOneWidget);
      expect(find.bySemanticsLabel('City 3 of 3'), findsOneWidget);
    });
  });

  testWidgets('leaving the app from the Cities tab updates the widgets',
      (tester) async {
    final widget = HomeWidgetRecorder.install();
    storeFavorites([City.berlin, tokyo]);
    await pumpShell(tester, logicalSize: phone);
    expect(widget.current['city'], 'Berlin');

    await openTab(tester, 'Cities');
    await tester.tap(find.byTooltip('Remove').first);
    await tester.pumpAndSettle();
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
    await tester.pumpAndSettle();
    expect(widget.current['city'], 'Tokyo');
    tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
    // The sync after returning to the app.
    await tester.pump(const Duration(seconds: 1));
  });

  testWidgets('a city deleted beside the map does not come back',
      (tester) async {
    const cabin = City(
      name: 'Cabin',
      country: 'Germany',
      timeZone: 'Europe/Berlin',
      flag: 'de.webp',
      utc: '+02:00',
      weatherZone: 'Cabin',
      isCustom: true,
    );
    SharedPreferences.setMockInitialValues({
      CityRepository.customCitiesKey: jsonEncode([cabin.toJson()]),
    });
    await pumpShell(tester, logicalSize: tablet);
    await openTab(tester, 'Cities');
    tester.widget<WorldMap>(find.byType(WorldMap)).onCityTap(cabin);
    await tester.pumpAndSettle();
    expect(find.widgetWithText(SnackBar, 'Add'), findsOneWidget);

    await tester.tap(find.byType(PopupMenuButton<String>).last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Delete'));
    await tester.pumpAndSettle();
    expect(find.byType(SnackBar), findsNothing);
  });

  for (final (tab, size) in [('Map', phone), ('Cities', tablet)]) {
    testWidgets('the message of a city tapped on the map in $tab goes away',
        (tester) async {
      await pumpShell(tester, logicalSize: size);
      await openTab(tester, tab);
      tester.widget<WorldMap>(find.byType(WorldMap)).onCityTap(tokyo);
      await tester.pumpAndSettle();
      expect(find.widgetWithText(SnackBar, 'Add'), findsOneWidget);

      await tester.pump(const Duration(seconds: 5));
      await tester.pumpAndSettle();
      expect(find.byType(SnackBar), findsNothing);
      // The city and its time zone stay marked.
      expect(
        tester.widget<WorldMap>(find.byType(WorldMap)).highlighted,
        tokyo,
      );
    });
  }

  testWidgets('a custom city dialog that loads slowly stays in its tab',
      (tester) async {
    final repository = _SlowZonesRepository();
    await pumpShell(tester, logicalSize: phone, cities: repository);
    await openTab(tester, 'Cities');
    await tester.tap(find.byTooltip('Add custom city'));
    await openTab(tester, 'Clocks');
    repository.zones.complete({});
    await tester.pumpAndSettle();
    expect(find.byType(CustomCityDialog), findsNothing);

    await openTab(tester, 'Cities');
    expect(find.byType(CustomCityDialog), findsNothing);
    await tester.tap(find.byTooltip('Add custom city'));
    await tester.pumpAndSettle();
    expect(find.byType(CustomCityDialog), findsOneWidget);
  });

  testWidgets('a widget tap does not discard a custom city dialog on the Map tab',
      (tester) async {
    final taps = StreamController<City>.broadcast();
    addTearDown(taps.close);
    final loadedSettings = await loadSettings();
    tester.view.physicalSize = phone;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider.value(value: loadedSettings),
          Provider<CityRepository>.value(
            value: FakeCityRepository([City.berlin, tokyo]),
          ),
          Provider<WeatherService>.value(value: FakeWttr().service),
        ],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('en'),
          home: AppShell(tappedCities: taps.stream),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await openTab(tester, 'Map');
    await tester.tap(find.byTooltip('Add custom city'));
    await tester.pumpAndSettle();
    expect(find.byType(CustomCityDialog), findsOneWidget);

    taps.add(tokyo);
    await tester.pumpAndSettle();
    expect(find.byType(CustomCityDialog), findsOneWidget);
  });

  group('weather requests', () {
    testWidgets('editing the favorites costs none', (tester) async {
      storeFavorites([City.berlin]);
      final wttr = FakeWttr();
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      expect(wttr.requests, hasLength(1));

      await openTab(tester, 'Cities');
      await tester.tap(find.text('Tokyo').last);
      await tester.pumpAndSettle();
      await tester.tap(find.text('New York').last);
      await tester.pumpAndSettle();
      await openTab(tester, 'Clocks');

      expect(find.bySemanticsLabel('City 1 of 3'), findsOneWidget);
      expect(wttr.requests, hasLength(1));
    });

    testWidgets('resizing the window or the keyboard costs none',
        (tester) async {
      final widget = HomeWidgetRecorder.install();
      storeFavorites([City.berlin, tokyo]);
      final wttr = FakeWttr(statusCode: 503);
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      final requests = wttr.requests.length;
      final updates = widget.writes.length;

      for (var width = 490.0; width < 590; width += 20) {
        await resize(tester, Size(width, 840));
      }
      tester.view.viewInsets = const FakeViewPadding(bottom: 300);
      await tester.pumpAndSettle();

      expect(wttr.requests, hasLength(requests));
      expect(widget.writes, hasLength(updates));
    });

    /// Stores a report of [city] that is due after [remaining].
    Future<void> cacheReport(City city, Duration remaining) {
      final fetchedAt = DateTime.now()
          .subtract(WeatherService.refreshInterval)
          .add(remaining);
      return FakeWttr(clock: () => fetchedAt).service.refresh(
          server: SettingsProvider.defaultWttrServer, zone: city.weatherZone);
    }

    // The age of a report counts by the real clock, which pump does not
    // advance.
    Future<void> waitUntilDue(WidgetTester tester) async {
      await tester.runAsync(
          () => Future<void>.delayed(const Duration(milliseconds: 5100)));
      await tester.pump(const Duration(seconds: 15));
      await tester.pumpAndSettle();
    }

    for (final (name, size) in [('phone', phone), ('tablet', tablet)]) {
      testWidgets('$name: due weather waits until Clocks is shown again',
          (tester) async {
        await cacheReport(City.berlin, const Duration(seconds: 5));
        final wttr = FakeWttr();
        await pumpShell(tester, logicalSize: size, weather: wttr.service);
        await openTab(tester, 'Cities');
        await waitUntilDue(tester);
        expect(wttr.requests, isEmpty);

        await openTab(tester, 'Clocks');
        expect(wttr.requests, hasLength(1));
      });
    }

    testWidgets('due weather waits as well if the hidden page is built anew',
        (tester) async {
      await cacheReport(City.berlin, const Duration(seconds: 5));
      final wttr = FakeWttr();
      await pumpShell(tester,
          logicalSize: const Size(700, 840), weather: wttr.service);
      await openTab(tester, 'Cities');
      await waitUntilDue(tester);
      await resize(tester, tablet);
      expect(wttr.requests, isEmpty);

      await openTab(tester, 'Clocks');
      expect(wttr.requests, hasLength(1));
    });

    testWidgets('returning to the app keeps the widgets current in any tab',
        (tester) async {
      final widget = HomeWidgetRecorder.install();
      storeFavorites([City.berlin, tokyo], index: 1);
      await cacheReport(City.berlin, const Duration(seconds: 5));
      await cacheReport(tokyo, const Duration(seconds: 5));
      final wttr = FakeWttr();
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      await openTab(tester, 'Cities');
      await waitUntilDue(tester);
      expect(wttr.requests, isEmpty);

      final updates = widget.writes.length;
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pump(const Duration(seconds: 1));
      expect(widget.writes.length, greaterThan(updates));
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin']);

      await openTab(tester, 'Clocks');
      expect(wttr.requests.map((uri) => uri.path), ['/Berlin', '/Tokyo']);
    });

    testWidgets('a report the widgets got meanwhile is not downloaded again',
        (tester) async {
      HomeWidgetRecorder.install();
      await cacheReport(City.berlin, const Duration(seconds: 5));
      final wttr = FakeWttr();
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      await openTab(tester, 'Cities');
      await waitUntilDue(tester);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pump(const Duration(seconds: 1));
      expect(wttr.requests, hasLength(1));

      await openTab(tester, 'Clocks');
      expect(wttr.requests, hasLength(1));
    });

    testWidgets('leaving Settings costs none and updates the widgets',
        (tester) async {
      final widget = HomeWidgetRecorder.install();
      final wttr = FakeWttr();
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      expect(wttr.requests, hasLength(1));
      expect(widget.weather().$2, '20°');

      await openTab(tester, 'Settings');
      await tester.tap(find.text('Use °F'));
      await openTab(tester, 'Clocks');
      expect(find.text('☁️ Cloudy +68°F'), findsOneWidget);
      expect(widget.weather().$2, '68°');
      expect(wttr.requests, hasLength(1));
    });

    testWidgets('leaving the app from Settings updates the widgets',
        (tester) async {
      final widget = HomeWidgetRecorder.install();
      await pumpShell(tester, logicalSize: phone);
      await openTab(tester, 'Settings');
      await tester.tap(find.text('Use °F'));
      await tester.pumpAndSettle();

      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.inactive);
      await tester.pump(const Duration(seconds: 1));

      expect(widget.weather().$2, '68°');
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pump(const Duration(seconds: 1));
    });

    testWidgets('a server changed in Settings is asked once', (tester) async {
      final wttr = FakeWttr();
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);

      await openTab(tester, 'Settings');
      final field = find.byType(TextField);
      await tester.ensureVisible(field);
      await tester.enterText(field, 'https://wttr.example.org');
      await tester.pumpAndSettle();
      await tester.tap(find.byIcon(Icons.save_outlined));
      await tester.pumpAndSettle();
      await tester.tap(find.text('OK'));
      await tester.pumpAndSettle();
      await openTab(tester, 'Clocks');

      expect(wttr.requests.map((uri) => uri.host),
          ['wttr.in', 'wttr.example.org']);
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });

    testWidgets('a lost connection is retried when Clocks is shown again',
        (tester) async {
      final wttr = FakeWttr(offline: true);
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      expect(find.text('Connection error'), findsOneWidget);

      await openTab(tester, 'Settings');
      wttr.offline = false;
      await openTab(tester, 'Clocks');
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });

    testWidgets('another layout does not ask a server that just failed',
        (tester) async {
      var now = DateTime.now();
      final wttr = FakeWttr(clock: () => now, statusCode: 429);
      await pumpShell(tester, logicalSize: phone, weather: wttr.service);
      expect(wttr.requests, hasLength(1));

      const rail = Size(700, 840);
      for (final size in [rail, tablet, rail, phone, tablet]) {
        await resize(tester, size);
        expect(find.text('Weather unavailable'), findsOneWidget);
      }
      expect(wttr.requests, hasLength(1));

      now = now.add(WeatherService.retryInterval);
      wttr.statusCode = 200;
      await resize(tester, phone);
      expect(wttr.requests, hasLength(2));
      expect(find.text('☁️ Cloudy +20°C'), findsOneWidget);
    });
  });

  testWidgets('an unsaved server keeps the Settings tab open', (tester) async {
    await pumpShell(tester, logicalSize: phone);
    await openTab(tester, 'Settings');
    final field = find.byType(TextField);
    await tester.ensureVisible(field);
    await tester.enterText(field, 'https://wttr.example.org');
    await tester.pumpAndSettle();

    await openTab(tester, 'Clocks');
    expect(find.text('Unsaved changes'), findsOneWidget);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    expect(find.byType(SettingsPage), findsOneWidget);

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text('Unsaved changes'), findsOneWidget);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();

    await tester.tap(find.byIcon(Icons.save_outlined));
    await tester.pumpAndSettle();
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();
    await openTab(tester, 'Clocks');
    expect(find.byType(CityPage), findsOneWidget);
  });

  testWidgets('a favorite saved after the tab was changed is shown',
      (tester) async {
    final repository = _SlowRepository([City.berlin, tokyo]);
    await pumpShell(tester, logicalSize: phone, cities: repository);
    await openTab(tester, 'Cities');
    repository.saving = Completer();
    await tester.tap(find.text('Tokyo'));
    await tester.pump();
    await openTab(tester, 'Clocks');
    expect(find.bySemanticsLabel('City 1 of 2'), findsNothing);

    repository.saving!.complete();
    await tester.pumpAndSettle();
    expect(find.bySemanticsLabel('City 1 of 2'), findsOneWidget);
  });

  testWidgets('the keyboard takes its space only once beside the rail',
      (tester) async {
    for (final (size, keyboard) in [
      (const Size(1280, 800), 380.0),
      (const Size(800, 1280), 380.0),
      (const Size(480, 840), 300.0),
    ]) {
      await pumpShell(tester, logicalSize: size);
      await openTab(tester, 'Cities');
      final list = find.byKey(const PageStorageKey('cities'));
      final height = tester.getSize(list).height;

      tester.view.viewInsets = FakeViewPadding(bottom: keyboard);
      await tester.pumpAndSettle();

      expect(tester.getSize(list).height, height - keyboard, reason: '$size');
      tester.view.resetViewInsets();
      await tester.pumpWidget(const SizedBox());
    }
  });

  testWidgets('the Tab key goes through the rail, then through the page',
      (tester) async {
    await pumpShell(tester, logicalSize: const Size(1280, 800));

    final inRail = <bool>[];
    for (var i = 0; i < 8; i++) {
      await tester.sendKeyEvent(LogicalKeyboardKey.tab);
      await tester.pump();
      inRail.add(FocusManager.instance.primaryFocus!.context!
              .findAncestorWidgetOfExactType<NavigationRail>() !=
          null);
    }
    final changes = [
      for (var i = 1; i < inRail.length; i++)
        if (inRail[i] != inRail[i - 1]) i,
    ];
    expect(inRail, contains(true));
    expect(inRail, contains(false));
    expect(changes.length, lessThanOrEqualTo(2), reason: '$inRail');
  });

  testWidgets('the city list keeps its place when the map comes beside it',
      (tester) async {
    final cities = await tester.runAsync(CityRepository().loadBundledCities);
    await pumpShell(tester,
        logicalSize: tablet, cities: FakeCityRepository(cities!));
    await openTab(tester, 'Cities');
    final list = find.byKey(const PageStorageKey('cities'));
    await tester.fling(list, const Offset(0, -600), 3000);
    await tester.pumpAndSettle();
    double position() => Scrollable.of(
            tester.element(find.byType(CityTile).hitTestable().first))
        .position
        .pixels;
    final before = position();
    expect(before, greaterThan(500));

    await resize(tester, const Size(1280, 800));
    expect(position(), before);
  });

  testWidgets('the search keeps its text when the layout changes',
      (tester) async {
    await pumpShell(tester, logicalSize: phone);
    await openTab(tester, 'Cities');
    await tester.enterText(find.byType(TextField), 'Tok');
    await tester.pumpAndSettle();

    await resize(tester, tablet);
    expect(find.widgetWithText(TextField, 'Tok'), findsOneWidget);
    expect(find.text('New York'), findsNothing);
  });

  testWidgets('tells once that the last export was interrupted',
      (tester) async {
    SharedPreferences.setMockInitialValues({
      BackupService.exportPendingKey: true,
    });
    await pumpShell(tester, logicalSize: phone);
    expect(find.textContaining('closed during the last export'),
        findsOneWidget);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();

    await tester.pumpWidget(const SizedBox());
    await pumpShell(tester, logicalSize: phone);
    expect(find.textContaining('closed during the last export'), findsNothing);
  });

  group('scrolling', () {
    final cities = [
      City.berlin,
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

    Future<void> tapStatusBar(WidgetTester tester) async {
      await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
        'flutter/status_bar',
        const JSONMethodCodec()
            .encodeMethodCall(const MethodCall('handleScrollToTop')),
        (_) {},
      );
      await tester.pumpAndSettle();
    }

    ScrollPosition positionIn(WidgetTester tester, Type page, Type scrollView) =>
        tester
            .state<ScrollableState>(
              find
                  .descendant(
                    of: find.descendant(
                      of: find.byType(page),
                      matching: find.byType(scrollView),
                    ),
                    matching: find.byType(Scrollable),
                  )
                  .first,
            )
            .position;

    for (final (name, size) in [
      ('phone', const Size(480, 480)),
      ('rail', const Size(700, 480)),
      ('split view', const Size(1024, 480)),
    ]) {
      testWidgets('$name: a tap on the status bar scrolls the shown tab only',
          (tester) async {
        tester.view.padding = const FakeViewPadding(top: 40);
        await pumpShell(tester,
            logicalSize: size, cities: FakeCityRepository(cities));
        ScrollPosition clocks() =>
            positionIn(tester, CityPage, SingleChildScrollView);
        ScrollPosition list() =>
            positionIn(tester, LocationPage, CustomScrollView);
        ScrollPosition settings() =>
            positionIn(tester, SettingsPage, SingleChildScrollView);

        clocks().jumpTo(50);
        await openTab(tester, 'Settings');
        settings().jumpTo(100);
        await openTab(tester, 'Cities');
        list().jumpTo(200);
        await tester.pumpAndSettle();

        await tapStatusBar(tester);
        expect(list().pixels, 0);
        await openTab(tester, 'Settings');
        expect(settings().pixels, 100);
        await openTab(tester, 'Clocks');
        expect(clocks().pixels, 50);

        await tapStatusBar(tester);
        expect(clocks().pixels, 0);
        await openTab(tester, 'Settings');
        expect(settings().pixels, 100);
        await tapStatusBar(tester);
        expect(settings().pixels, 0);
      }, variant: TargetPlatformVariant.only(TargetPlatform.iOS));
    }

    testWidgets('beside the rail a checked city keeps its place',
        (tester) async {
      await pumpShell(tester,
          logicalSize: tablet, cities: FakeCityRepository(cities));
      await openTab(tester, 'Cities');
      positionIn(tester, LocationPage, CustomScrollView).jumpTo(400);
      await tester.pumpAndSettle();
      final tile = find.widgetWithText(CheckboxListTile, 'City 14');
      final before = tester.getTopLeft(tile).dy;
      await tester.tap(tile);
      await tester.pumpAndSettle();
      expect(tester.widget<CheckboxListTile>(tile).value, isTrue);
      expect(tester.getTopLeft(tile).dy, moreOrLessEquals(before, epsilon: 1));
    });

    testWidgets(
        'swiping cities and toggling overview keeps status-bar scroll safe',
        (tester) async {
      storeFavorites(cities.take(15).toList());
      tester.view.padding = const FakeViewPadding(top: 40);
      await pumpShell(
        tester,
        logicalSize: const Size(480, 480),
        cities: FakeCityRepository(cities),
      );

      // Swipe to the second city and scroll it down.
      await tester.fling(find.byType(PageView), const Offset(-300, 0), 1000);
      await tester.pumpAndSettle();
      final activeCityScroll =
          positionIn(tester, CityPage, SingleChildScrollView);
      activeCityScroll.jumpTo(50);
      await tester.pumpAndSettle();

      await tapStatusBar(tester);
      expect(activeCityScroll.pixels, 0);

      // Switch to Overview, scroll the list, and tap status bar.
      activeCityScroll.jumpTo(50);
      await tester.tap(find.byTooltip('Show all cities'));
      await tester.pumpAndSettle();
      final overviewScroll =
          positionIn(tester, FavoritesOverview, ListView);
      overviewScroll.jumpTo(150);
      await tester.pumpAndSettle();

      await tapStatusBar(tester);
      expect(overviewScroll.pixels, 0);
      expect(activeCityScroll.pixels, 50,
          reason: 'offstage city page is not scrolled while overview is open');

      // Closing Overview restores primary scroll control and preserves offset.
      await tester.tap(find.byTooltip('Show one city'));
      await tester.pumpAndSettle();
      expect(positionIn(tester, CityPage, SingleChildScrollView).pixels, 50);
      await tapStatusBar(tester);
      expect(positionIn(tester, CityPage, SingleChildScrollView).pixels, 0);
      expect(tester.takeException(), isNull);
    }, variant: TargetPlatformVariant.only(TargetPlatform.iOS));
  });

  group('nothing covers anything', () {
    for (final (scale, inset) in [(1.0, 0.0), (1.0, 48.0), (2.0, 24.0)]) {
      testWidgets('text x$scale, system bar of $inset dp', (tester) async {
        tester.platformDispatcher.textScaleFactorTestValue = scale;
        addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
        tester.view.padding = FakeViewPadding(bottom: inset);
        tester.view.viewPadding = FakeViewPadding(bottom: inset);
        storeFavorites([City.berlin, tokyo]);
        await pumpShell(tester, logicalSize: phone);

        final bar = tester.getRect(
          find.descendant(
            of: find.byType(FloatingTabBar),
            matching: find.byType(Material),
          ).first,
        );
        final dots = tester.getRect(find.bySemanticsLabel('City 1 of 2'));
        expect(tester.getRect(find.byType(CityPage)).bottom,
            lessThanOrEqualTo(dots.top));
        expect(dots.bottom, lessThan(bar.top));

        await openTab(tester, 'Cities');
        expect(tester.getRect(find.byTooltip('Add custom city')).bottom,
            lessThan(bar.top));

        // Adding a city and showing a map SnackBar stays clear of the floating bar.
        await tester.ensureVisible(find.text('New York').last);
        await tester.pumpAndSettle();
        await tester.tap(find.text('New York').last);
        await tester.pumpAndSettle();
        await openTab(tester, 'Map');
        final map = tester.widget<WorldMap>(find.byType(WorldMap));
        map.onCityTap(tokyo);
        await tester.pumpAndSettle();
        final message = tester.getRect(find.textContaining('Tokyo ·'));
        expect(message.bottom, lessThan(bar.top));
        expect(tester.getRect(find.text('Map').first).bottom,
            lessThan(message.top));

        await openTab(tester, 'Clocks');
        expect(find.textContaining('Tokyo ·'), findsNothing,
            reason: 'its button belongs to the map');
      });
    }

    testWidgets('the rail fits above the keyboard of a landscape phone',
        (tester) async {
      await pumpShell(tester, logicalSize: const Size(800, 360));
      await openTab(tester, 'Cities');
      tester.view.viewInsets = const FakeViewPadding(bottom: 220);
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    });

    testWidgets('a cutout moves the pages beside the rail only once',
        (tester) async {
      tester.view.padding = const FakeViewPadding(left: 40);
      tester.view.viewPadding = const FakeViewPadding(left: 40);
      await pumpShell(tester, logicalSize: tablet);
      final rail = tester.getRect(find.byType(NavigationRail));
      expect(
        tester.getRect(find.byType(FavoritesOverview)).left,
        closeTo(rail.right, 2),
      );
    });
  });
}

/// Has the time zones of the countries only once [zones] is completed.
class _SlowZonesRepository extends FakeCityRepository {
  final zones = Completer<Map<String, List<CountryZone>>>();

  @override
  Future<Map<String, List<CountryZone>>> loadCountryZones() => zones.future;
}

/// Stores the favorites only once [saving] is completed.
class _SlowRepository extends FakeCityRepository {
  _SlowRepository(super.cities);

  Completer<void>? saving;

  @override
  Future<bool> saveFavorites(List<City> favorites) async {
    await saving?.future;
    return super.saveFavorites(favorites);
  }
}
