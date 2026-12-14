import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/app_shell.dart';
import 'package:world_clock_v2/pages/home/city_page.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/pages/location/location_page.dart';
import 'package:world_clock_v2/pages/settings/settings_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';

import '../helpers/fake_wttr.dart';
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
      expect(find.text('Manage cities'), findsOneWidget);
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
      expect(find.text('Clocks'), findsOneWidget);
      expect(find.text('Cities'), findsOneWidget);
      expect(find.text('Settings'), findsOneWidget);
    });

    testWidgets('returning from Settings refreshes Clocks weather',
        (tester) async {
      final wttr = FakeWttr();
      await pumpShell(
        tester,
        logicalSize: const Size(480, 840),
        weather: wttr.service,
      );
      expect(wttr.requests, hasLength(1));

      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Settings'),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(
        find.descendant(
          of: find.byType(FloatingTabBar),
          matching: find.text('Clocks'),
        ),
      );
      await tester.pumpAndSettle();

      expect(wttr.requests, hasLength(2));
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

      // Tab 0 (Clocks) active.
      expect(tickerEnabledFor(HomePage), isTrue);
      expect(tickerEnabledFor(LocationPage), isFalse);
      expect(tickerEnabledFor(SettingsPage), isFalse);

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
      expect(tickerEnabledFor(SettingsPage), isFalse);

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

      // FABs should no longer carry the 84 dp floating-bar bottom padding,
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
      expect(find.byIcon(Icons.map_rounded), findsNothing,
          reason: 'map toggle FAB is hidden when map is always visible');
      expect(find.byTooltip('Add custom city'), findsOneWidget);

      final listRect = tester.getRect(find.byType(TextField));
      final mapRect = tester.getRect(find.byType(WorldMap));
      expect(listRect.right, lessThanOrEqualTo(mapRect.left + 2),
          reason: 'city list is to the left of the world map');
    });
  });
}
