import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/city_page.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';
import 'package:world_clock_v2/pages/home/home_menu.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_sync.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';

/// The favorite cities, one page each; swipe to switch between them. The
/// overview lists all of them instead.
class HomePage extends StatefulWidget {
  const HomePage({
    super.key,
    this.embedded = false,
    this.reloadSignal,
  });

  /// Whether this page is hosted inside [AppShell], where Cities and Settings
  /// live in the persistent navigation chrome.
  final bool embedded;

  /// Notifies this page to reload favorites and refresh weather (e.g. after
  /// editing cities or changing settings in another tab).
  final ValueListenable<int>? reloadSignal;

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  // Until the favorites are known, nothing is pushed to the home widget.
  List<City>? _favorites;
  int _index = 0;
  PageController? _controller;
  int _refreshGeneration = 0;
  late final AppLifecycleListener _lifecycle;

  @override
  void initState() {
    super.initState();
    _loadFavorites();
    widget.reloadSignal?.addListener(_onReloadSignal);
    // A widget may have got its own city while the app was in the
    // background, e.g. one whose weather is not cached yet; the city pages
    // only sync once their own weather is due again.
    _lifecycle = AppLifecycleListener(onResume: _syncHomeWidget);
  }

  @override
  void didUpdateWidget(HomePage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.reloadSignal != widget.reloadSignal) {
      oldWidget.reloadSignal?.removeListener(_onReloadSignal);
      widget.reloadSignal?.addListener(_onReloadSignal);
    }
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // Theme changes alter the widget colors.
    _syncHomeWidget();
  }

  @override
  void dispose() {
    widget.reloadSignal?.removeListener(_onReloadSignal);
    _lifecycle.dispose();
    _controller?.dispose();
    super.dispose();
  }

  Future<void> _onReloadSignal() async {
    await _loadFavorites();
    if (mounted) setState(() => _refreshGeneration++);
  }

  Future<void> _loadFavorites() async {
    final repository = context.read<CityRepository>();
    final favorites = await repository.loadFavorites();
    final savedIndex = await repository.loadCurrentIndex();
    if (!mounted) return;
    // Stay on the shown city if it is still a favorite.
    final shown = _favorites == null ? null : _favorites![_index];
    final shownIndex = shown == null ? -1 : favorites.indexOf(shown);
    final index = (shownIndex >= 0 ? shownIndex : savedIndex)
        .clamp(0, favorites.length - 1);
    final controller = _controller;
    setState(() {
      _favorites = favorites;
      _index = index;
      _controller = controller ?? PageController(initialPage: index);
    });
    if (controller != null && controller.hasClients) {
      controller.jumpToPage(index);
    }
    // The jump happens before the pages are rebuilt and does not always
    // report a page change, e.g. to a page the old list did not have.
    if (index != savedIndex) repository.saveCurrentIndex(index);
    _syncHomeWidget();
  }

  void _syncHomeWidget() {
    if (_favorites == null) return;
    HomeWidgetSync(
      cities: context.read<CityRepository>(),
      weather: context.read<WeatherService>(),
    ).sync(context, context.read<SettingsProvider>());
  }

  void _onPageChanged(int index) {
    setState(() => _index = index);
    context.read<CityRepository>().saveCurrentIndex(index);
  }

  /// Leaves the overview for the page of the city at [index].
  void _showCity(int index) {
    HapticFeedback.lightImpact();
    _controller?.jumpToPage(index);
    // The hidden pages do not always report the change.
    if (index != _index) _onPageChanged(index);
    context.read<SettingsProvider>().setHomeOverview(false);
  }

  /// Selects a city in the tablet split-view without changing `homeOverview`.
  void _selectCityInSplitView(int index) {
    HapticFeedback.lightImpact();
    final controller = _controller;
    if (controller != null && controller.hasClients) {
      controller.jumpToPage(index);
    } else {
      controller?.dispose();
      _controller = PageController(initialPage: index);
    }
    if (index != _index) _onPageChanged(index);
  }

  Future<void> _openSettings() async {
    await Navigator.pushNamed(context, '/settings');
    if (!mounted) return;
    // A restored backup may have replaced favorites and settings, or the
    // weather server may have changed.
    await _loadFavorites();
    if (mounted) setState(() => _refreshGeneration++);
  }

  Future<void> _manageCities() async {
    await Navigator.pushNamed(context, '/location');
    if (mounted) _loadFavorites();
  }

  // A Selector rather than context.select: this state syncs the home
  // screen widget whenever one of its dependencies changes, and the view
  // is none of the widget's business.
  @override
  Widget build(BuildContext context) => Selector<SettingsProvider, bool>(
    selector: (context, settings) => settings.homeOverview,
    builder: (_, overview, _) => _page(overview),
  );

  Widget _page(bool overview) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    final width = MediaQuery.sizeOf(context).width;
    final isExpanded = width >= 840;
    final isCompact = width < 600;
    final bottomInset =
        widget.embedded && isCompact ? MediaQuery.paddingOf(context).bottom : 0.0;
    final favorites = _favorites;
    final controller = _controller;
    final viewLabel = overview ? l10n.showSingleCity : l10n.showOverview;
    return Scaffold(
      backgroundColor: colorScheme.primaryContainer,
      appBar: AppBar(
        automaticallyImplyLeading: false,
        leading: isExpanded
            ? null
            : IconButton(
                tooltip: viewLabel,
                icon: Icon(overview
                    ? Icons.view_carousel_outlined
                    : Icons.view_agenda_outlined),
                onPressed: () {
                  HapticFeedback.lightImpact();
                  context.read<SettingsProvider>().setHomeOverview(!overview);
                },
              ),
        actions: [
          HomeMenu(
            onOpenSettings: widget.embedded ? null : _openSettings,
            onChangeCity: widget.embedded ? null : _manageCities,
          ),
        ],
        backgroundColor: colorScheme.primaryContainer,
        foregroundColor: colorScheme.onPrimaryContainer,
        title: Text(l10n.appTitle),
        centerTitle: true,
      ),
      body: SafeArea(
        bottom: !(widget.embedded && isCompact),
        child: favorites == null || controller == null
            ? const SizedBox.shrink()
            : isExpanded
                ? Row(
                    children: [
                      SizedBox(
                        width: 340,
                        child: FavoritesOverview(
                          cities: favorites,
                          selectedIndex: _index,
                          onSelected: _selectCityInSplitView,
                          padding: EdgeInsets.only(
                            top: 8,
                            bottom: widget.embedded ? 24 : 96,
                          ),
                        ),
                      ),
                      VerticalDivider(
                        width: 1,
                        thickness: 1,
                        color: colorScheme.outlineVariant
                            .withValues(alpha: 0.4),
                      ),
                      Expanded(
                        child: Center(
                          child: ConstrainedBox(
                            constraints: const BoxConstraints(maxWidth: 600),
                            child: CityPage(
                              key: ValueKey(favorites[_index]),
                              city: favorites[_index],
                              isActive: true,
                              refreshGeneration: _refreshGeneration,
                              onWeatherUpdated: _syncHomeWidget,
                              onManageCities: _manageCities,
                              showManageButton: !widget.embedded,
                              bottomPadding: widget.embedded ? 32 : 80,
                            ),
                          ),
                        ),
                      ),
                    ],
                  )
                : Stack(
                    children: [
                      // Kept while the overview is shown, so the pages keep
                      // the city they were on and its weather stays current,
                      // also for the home screen widget.
                      Offstage(
                        offstage: overview,
                        // Their clocks stand still meanwhile, and the keyboard
                        // does not reach their buttons.
                        child: TickerMode(
                          enabled: !overview,
                          child: ExcludeFocus(
                            excluding: overview,
                            child: PageView.builder(
                              controller: controller,
                              itemCount: favorites.length,
                              onPageChanged: _onPageChanged,
                              itemBuilder: (context, index) => CityPage(
                                key: ValueKey(favorites[index]),
                                city: favorites[index],
                                isActive: index == _index,
                                refreshGeneration: _refreshGeneration,
                                onWeatherUpdated: _syncHomeWidget,
                                onManageCities: _manageCities,
                                showManageButton: !widget.embedded,
                                bottomPadding: widget.embedded && isCompact
                                    ? bottomInset + 56
                                    : 80,
                              ),
                            ),
                          ),
                        ),
                      ),
                      if (overview)
                        FavoritesOverview(
                          cities: favorites,
                          onSelected: _showCity,
                          padding: widget.embedded && isCompact
                              ? EdgeInsets.only(top: 8, bottom: bottomInset + 32)
                              : null,
                        )
                      else if (favorites.length > 1)
                        Positioned(
                          left: 0,
                          right: 0,
                          bottom: widget.embedded && isCompact
                              ? bottomInset + 16
                              : 28,
                          child:
                              _PageDots(count: favorites.length, index: _index),
                        ),
                    ],
                  ),
      ),
      floatingActionButton: widget.embedded
          ? null
          : FloatingActionButton(
              backgroundColor: colorScheme.primary,
              foregroundColor: colorScheme.onPrimary,
              onPressed: () {
                HapticFeedback.lightImpact();
                _openSettings();
              },
              child: Icon(Icons.settings, semanticLabel: l10n.settings),
            ),
    );
  }
}

class _PageDots extends StatelessWidget {
  const _PageDots({required this.count, required this.index});

  final int count;
  final int index;

  // Width of an inactive dot with its margins, and the extra of the active.
  static const _dotExtent = 16.0;
  static const _activeExtra = 10.0;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final color = theme.colorScheme.primary;
    return Semantics(
      label: AppLocalizations.of(context)!.cityPosition(index + 1, count),
      excludeSemantics: true,
      child: LayoutBuilder(
        builder: (context, constraints) {
          // Too many cities for dots: the position as text instead.
          if (count * _dotExtent + _activeExtra > constraints.maxWidth) {
            return Text(
              '${index + 1} / $count',
              textAlign: TextAlign.center,
              style: theme.textTheme.labelLarge?.copyWith(color: color),
            );
          }
          return Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              for (var i = 0; i < count; i++)
                AnimatedContainer(
                  duration: const Duration(milliseconds: 200),
                  margin: const EdgeInsets.symmetric(horizontal: 4),
                  width: i == index ? 18 : 8,
                  height: 8,
                  decoration: BoxDecoration(
                    color: i == index ? color : color.withValues(alpha: 0.35),
                    borderRadius: BorderRadius.circular(4),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}
