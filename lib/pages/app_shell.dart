import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/pages/home/home_page.dart';
import 'package:world_clock_v2/pages/location/location_page.dart';
import 'package:world_clock_v2/pages/settings/settings_page.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';

/// Top-level adaptive navigation shell hosting Clocks, Cities, and Settings.
///
/// Uses a floating pill bottom bar on compact screens (`< 600 dp`) and a
/// Material 3 [NavigationRail] on medium and expanded screens (`>= 600 dp`).
class AppShell extends StatefulWidget {
  const AppShell({super.key});

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  static const _railBreakpoint = 600.0;

  int _selectedTab = 0;
  final ValueNotifier<int> _reloadCounter = ValueNotifier<int>(0);
  final ValueNotifier<int> _citiesReloadCounter = ValueNotifier<int>(0);
  final GlobalKey _stackKey = GlobalKey();

  @override
  void dispose() {
    _reloadCounter.dispose();
    _citiesReloadCounter.dispose();
    super.dispose();
  }

  void _notifyReload() {
    if (mounted) _reloadCounter.value++;
  }

  void _notifyCitiesReload() {
    if (mounted) _citiesReloadCounter.value++;
  }

  void _selectTab(int index) {
    if (index == _selectedTab) return;
    final leavingSettings = _selectedTab == 2;
    setState(() => _selectedTab = index);
    if (leavingSettings) {
      _notifyReload();
      _notifyCitiesReload();
    }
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
        TickerMode(
          enabled: _selectedTab == 0,
          child: HomePage(
            embedded: true,
            reloadSignal: _reloadCounter,
          ),
        ),
        TickerMode(
          enabled: _selectedTab == 1,
          child: LocationPage(
            embedded: true,
            onFavoritesChanged: _notifyReload,
            reloadSignal: _citiesReloadCounter,
          ),
        ),
        TickerMode(
          enabled: _selectedTab == 2,
          child: const SettingsPage(embedded: true),
        ),
      ],
    );

    final Widget scaffold;
    if (useRail) {
      scaffold = Scaffold(
        body: Row(
          children: [
            NavigationRail(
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
                  icon: const Icon(Icons.schedule_outlined),
                  selectedIcon: const Icon(Icons.schedule),
                  label: Text(l10n.navClocks),
                ),
                NavigationRailDestination(
                  icon: const Icon(Icons.public_outlined),
                  selectedIcon: const Icon(Icons.public),
                  label: Text(l10n.navCities),
                ),
                NavigationRailDestination(
                  icon: const Icon(Icons.settings_outlined),
                  selectedIcon: const Icon(Icons.settings),
                  label: Text(l10n.navSettings),
                ),
              ],
            ),
            VerticalDivider(
              width: 1,
              thickness: 1,
              color: colorScheme.outlineVariant.withValues(alpha: 0.3),
            ),
            Expanded(child: pages),
          ],
        ),
      );
    } else {
      final keyboardOpen = MediaQuery.viewInsetsOf(context).bottom > 0;
      scaffold = Scaffold(
        extendBody: true,
        resizeToAvoidBottomInset: false,
        body: pages,
        bottomNavigationBar: keyboardOpen
            ? null
            : FloatingTabBar(
                selectedIndex: _selectedTab,
                onSelected: _selectTab,
                items: [
                  FloatingTabItem(
                    icon: Icons.schedule_outlined,
                    selectedIcon: Icons.schedule,
                    label: l10n.navClocks,
                  ),
                  FloatingTabItem(
                    icon: Icons.public_outlined,
                    selectedIcon: Icons.public,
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
      child: scaffold,
    );
  }
}
