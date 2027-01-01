import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/pages/location/anchored_scroll_controller.dart';
import 'package:world_clock_v2/pages/location/location_page.dart';
import 'package:world_clock_v2/pages/map/map_page.dart';
import 'package:world_clock_v2/pages/settings/settings_page.dart';
import 'package:world_clock_v2/pages/settings/settings_widgets.dart';
import 'package:world_clock_v2/services/backup_service.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';

/// Top-level adaptive navigation shell hosting Clocks, Map, Cities, and Settings.
///
/// Uses a floating pill bottom bar on compact screens (`< 600 dp`) and a
/// Material 3 [NavigationRail] on medium and expanded screens (`>= 600 dp`).
class AppShell extends StatefulWidget {
  const AppShell({
    super.key,
    this.tappedCity,
    this.tappedCities = const Stream.empty(),
  });

  /// The city to start with, of the home screen widget that was tapped.
  final City? tappedCity;

  /// The cities of the home screen widgets tapped while the app is open.
  final Stream<City> tappedCities;

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  static const _railBreakpoint = 600.0;
  static const _clocksTab = 0;
  static const _mapTab = 1;
  static const _citiesTab = 2;
  static const _settingsTab = 3;

  int _selectedTab = _clocksTab;

  /// The tabs opened so far; the others are not built yet.
  final Set<int> _openedTabs = {_clocksTab};

  /// Whether the home page does not know the latest favorites yet.
  bool _favoritesEdited = false;
  final ValueNotifier<int> _reloadCounter = ValueNotifier<int>(0);
  final ValueNotifier<int> _mapReloadCounter = ValueNotifier<int>(0);
  final ValueNotifier<int> _citiesReloadCounter = ValueNotifier<int>(0);
  int _settingsRevision = 0;

  /// The city the home page is to show next.
  late final _tappedCity = ValueNotifier<City?>(widget.tappedCity);
  late final StreamSubscription<City> _taps;

  /// Counts the restored backups. The pages start anew with each, so none
  /// keeps cities that are gone.
  int _restores = 0;

  final _mapScrollController = ScrollController();
  final _citiesScrollController = AnchoredScrollController();
  final _settingsScrollController = ScrollController();

  final GlobalKey _stackKey = GlobalKey();
  final _settingsKey = GlobalKey<SettingsPageState>();
  late final AppLifecycleListener _lifecycle;

  @override
  void initState() {
    super.initState();
    // The home screen widgets show the favorites as well.
    _lifecycle = AppLifecycleListener(onInactive: _onInactive);
    _taps = widget.tappedCities.listen(_openTappedCity);
    _reportInterruptedExport();
  }

  @override
  void dispose() {
    _lifecycle.dispose();
    _taps.cancel();
    _tappedCity.dispose();
    _reloadCounter.dispose();
    _mapReloadCounter.dispose();
    _citiesReloadCounter.dispose();
    _mapScrollController.dispose();
    _citiesScrollController.dispose();
    _settingsScrollController.dispose();
    super.dispose();
  }

  Future<void> _reportInterruptedExport() async {
    if (!await BackupService.takeInterruptedExport() || !mounted) return;
    final l10n = AppLocalizations.of(context)!;
    showInfoDialog(context, l10n.backupExport, l10n.backupExportInterrupted);
  }

  void _openTappedCity(City city) {
    if (!mounted) return;
    final navigator = Navigator.of(context);
    late final Route<dynamic> top;
    navigator.popUntil((route) {
      top = route;
      return true;
    });
    // A city or name that is being entered in Cities or Map is not thrown away.
    if ((_selectedTab == _citiesTab || _selectedTab == _mapTab) &&
        top is RawDialogRoute) {
      return;
    }
    navigator.popUntil((route) => route.isFirst);
    _selectTab(_clocksTab);
    // Settings keeps its tab while the server is not saved.
    if (_selectedTab == _clocksTab) _tappedCity.value = city;
  }

  void _selectTab(int index) {
    if (index == _selectedTab) return;
    final leavingSettings = _selectedTab == _settingsTab;
    if (leavingSettings && !_settingsKey.currentState!.confirmLeave()) return;
    setState(() {
      _selectedTab = index;
      _openedTabs.add(index);
      if (leavingSettings) _settingsRevision++;
    });
    if (index == _clocksTab) _reloadEditedFavorites();
  }

  void _onInactive() {
    _reloadEditedFavorites();
    // The widgets show the temperature in the unit that was just chosen.
    if (_selectedTab == _settingsTab) setState(() => _settingsRevision++);
  }

  /// The home page reloads the favorites when it is shown or the app is
  /// left, not with every edit: each reload syncs the home screen widgets,
  /// which may ask the weather server.
  void _reloadEditedFavorites() {
    if (!_favoritesEdited) return;
    _favoritesEdited = false;
    _reloadCounter.value++;
  }

  void _onFavoritesChanged({required int fromTab}) {
    if (!mounted) return;
    _favoritesEdited = true;
    if (fromTab != _mapTab) _mapReloadCounter.value++;
    if (fromTab != _citiesTab) _citiesReloadCounter.value++;
    // Saving took longer than changing the tab.
    if (_selectedTab == _clocksTab) _reloadEditedFavorites();
  }

  /// Each tab has its own, so a tap on the iOS status bar scrolls only the
  /// shown one. The clocks keep the one of the route, which the keyboard
  /// scrolls while nothing has the focus.
  ScrollController _scrollControllerOf(int tab) => switch (tab) {
        _clocksTab => PrimaryScrollController.of(context),
        _mapTab => _mapScrollController,
        _citiesTab => _citiesScrollController,
        _ => _settingsScrollController,
      };

  /// One page of the stack. Each has its own messenger, so a message shows
  /// up above the buttons of its page and stays there.
  Widget _tab(int index, Widget page) {
    if (!_openedTabs.contains(index)) return const SizedBox.shrink();
    return TickerMode(
      enabled: _selectedTab == index,
      child: PrimaryScrollController(
        controller: _scrollControllerOf(index),
        child: ScaffoldMessenger(child: page),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    final useRail = MediaQuery.sizeOf(context).width >= _railBreakpoint;

    final pages = IndexedStack(
      key: _stackKey,
      index: _selectedTab,
      children: [
        _tab(
          _clocksTab,
          HomePage(
            key: ValueKey(_restores),
            embedded: true,
            reloadSignal: _reloadCounter,
            settingsRevision: _settingsRevision,
            tappedCity: _tappedCity,
          ),
        ),
        _tab(
          _mapTab,
          MapPage(
            key: ValueKey(_restores),
            reloadSignal: _mapReloadCounter,
            onFavoritesChanged: () => _onFavoritesChanged(fromTab: _mapTab),
          ),
        ),
        _tab(
          _citiesTab,
          LocationPage(
            key: ValueKey(_restores),
            embedded: true,
            reloadSignal: _citiesReloadCounter,
            onFavoritesChanged: () => _onFavoritesChanged(fromTab: _citiesTab),
            scrollController: _citiesScrollController,
          ),
        ),
        _tab(
          _settingsTab,
          SettingsPage(
            key: _settingsKey,
            embedded: true,
            onRestored: () {
              if (mounted) {
                _favoritesEdited = false;
                setState(() => _restores++);
              }
            },
          ),
        ),
      ],
    );

    final Widget scaffold;
    if (useRail) {
      scaffold = Scaffold(
        body: Row(
          children: [
            FocusTraversalGroup(
              child: NavigationRail(
                scrollable: true,
                selectedIndex: _selectedTab,
                onDestinationSelected: (index) {
                  HapticFeedback.selectionClick();
                  _selectTab(index);
                },
                labelType: NavigationRailLabelType.all,
                backgroundColor: colorScheme.surfaceContainerLow,
                useIndicator: true,
                indicatorColor: colorScheme.secondaryContainer,
                selectedIconTheme: IconThemeData(
                  color: colorScheme.onSecondaryContainer,
                ),
                unselectedIconTheme: IconThemeData(
                  color: colorScheme.onSurfaceVariant,
                ),
                selectedLabelTextStyle:
                    Theme.of(context).textTheme.labelMedium?.copyWith(
                          color: colorScheme.onSurface,
                          fontWeight: FontWeight.w700,
                        ),
                unselectedLabelTextStyle:
                    Theme.of(context).textTheme.labelMedium?.copyWith(
                          color: colorScheme.onSurfaceVariant,
                        ),
                destinations: [
                  NavigationRailDestination(
                    icon: const Icon(Icons.watch_later_outlined),
                    selectedIcon: const Icon(Icons.watch_later),
                    label: Text(l10n.navClocks),
                  ),
                  NavigationRailDestination(
                    icon: const Icon(Icons.explore_outlined),
                    selectedIcon: const Icon(Icons.explore),
                    label: Text(l10n.navMap),
                  ),
                  NavigationRailDestination(
                    icon: const Icon(Icons.place_outlined),
                    selectedIcon: const Icon(Icons.place),
                    label: Text(l10n.navCities),
                  ),
                  NavigationRailDestination(
                    icon: const Icon(Icons.settings_outlined),
                    selectedIcon: const Icon(Icons.settings),
                    label: Text(l10n.navSettings),
                  ),
                ],
            ),
            ),
            VerticalDivider(
              width: 1,
              thickness: 1,
              color: colorScheme.outlineVariant.withValues(alpha: 0.3),
            ),
            Expanded(
              child: FocusTraversalGroup(
                // The scaffold already keeps clear of the keyboard, which only
                // the context below it knows, and the rail of a cutout on its
                // side.
                child: Builder(
                  builder: (context) => MediaQuery.removePadding(
                    context: context,
                    removeLeft: true,
                    child: pages,
                  ),
                ),
              ),
            ),
          ],
        ),
      );
    } else {
      final keyboardOpen = MediaQuery.viewInsetsOf(context).bottom > 0;
      scaffold = Scaffold(
        extendBody: true,
        resizeToAvoidBottomInset: false,
        // The bar counts as part of the screen's edge, so the buttons and
        // messages of the pages stay above it whatever its height.
        body: Builder(builder: (context) {
          final media = MediaQuery.of(context);
          return MediaQuery(
            data: media.copyWith(
              viewPadding: media.viewPadding.copyWith(
                bottom: media.padding.bottom,
              ),
            ),
            child: pages,
          );
        }),
        bottomNavigationBar: keyboardOpen
            ? null
            : FloatingTabBar(
                selectedIndex: _selectedTab,
                onSelected: _selectTab,
                items: [
                  FloatingTabItem(
                    icon: Icons.watch_later_outlined,
                    selectedIcon: Icons.watch_later,
                    label: l10n.navClocks,
                  ),
                  FloatingTabItem(
                    icon: Icons.explore_outlined,
                    selectedIcon: Icons.explore,
                    label: l10n.navMap,
                  ),
                  FloatingTabItem(
                    icon: Icons.place_outlined,
                    selectedIcon: Icons.place,
                    label: l10n.navCities,
                  ),
                  FloatingTabItem(
                    icon: Icons.settings_outlined,
                    selectedIcon: Icons.settings,
                    label: l10n.navSettings,
                  ),
                ],
              ),
      );
    }

    return PopScope(
      canPop: _selectedTab == 0,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && _selectedTab != 0) _selectTab(0);
      },
      // Beside the rail only the scaffold of the shell gets a tap on the
      // status bar. The rail itself does not scroll with the page.
      child: PrimaryScrollController(
        controller: _scrollControllerOf(_selectedTab),
        automaticallyInheritForPlatforms: const {},
        child: scaffold,
      ),
    );
  }
}
