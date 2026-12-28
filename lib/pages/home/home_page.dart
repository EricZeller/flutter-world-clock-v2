import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/city_page.dart';
import 'package:world_clock_v2/pages/home/favorites_overview.dart';
import 'package:world_clock_v2/pages/home/home_menu.dart';
import 'package:world_clock_v2/pages/home/widget_city_page.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_sync.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/widgets/page_app_bar.dart';

/// The favorite cities, one page each; swipe to switch between them. The
/// overview lists all of them instead.
class HomePage extends StatefulWidget {
  const HomePage({
    super.key,
    this.embedded = false,
    this.reloadSignal,
    this.settingsRevision = 0,
    this.tappedCity,
  });

  /// Whether this page is hosted inside [AppShell], where Cities and Settings
  /// live in the persistent navigation chrome.
  final bool embedded;

  /// Notifies this page to reload the favorites after they were edited in
  /// another tab.
  final ValueListenable<int>? reloadSignal;

  /// Incremented when the Settings tab was left.
  final int settingsRevision;

  /// The city of a home screen widget that was tapped. This page shows it and
  /// sets the value back to `null`.
  final ValueNotifier<City?>? tappedCity;

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  // Until the favorites are known, nothing is pushed to the home widget.
  List<City>? _favorites;
  int _index = 0;

  /// Incremented to show the pages anew at [_index].
  int _pagerRevision = 0;
  int _refreshGeneration = 0;
  late final AppLifecycleListener _lifecycle;

  @override
  void initState() {
    super.initState();
    _loadFavorites();
    widget.reloadSignal?.addListener(_loadFavorites);
    widget.tappedCity?.addListener(_onCityTapped);
    // A widget may have got its own city while the app was in the
    // background, e.g. one whose weather is not cached yet; the city pages
    // only sync once their own weather is due again.
    _lifecycle = AppLifecycleListener(onResume: _syncHomeWidget);
  }

  @override
  void didUpdateWidget(HomePage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.reloadSignal != widget.reloadSignal) {
      oldWidget.reloadSignal?.removeListener(_loadFavorites);
      widget.reloadSignal?.addListener(_loadFavorites);
    }
    if (oldWidget.tappedCity != widget.tappedCity) {
      oldWidget.tappedCity?.removeListener(_onCityTapped);
      widget.tappedCity?.addListener(_onCityTapped);
    }
    // The home screen widgets show the temperature in the chosen unit. The
    // city page notices a changed server itself.
    if (oldWidget.settingsRevision != widget.settingsRevision) {
      _syncHomeWidget();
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
    widget.reloadSignal?.removeListener(_loadFavorites);
    widget.tappedCity?.removeListener(_onCityTapped);
    _lifecycle.dispose();
    super.dispose();
  }

  Future<void> _loadFavorites() async {
    final repository = context.read<CityRepository>();
    final favorites = await repository.loadFavorites();
    final savedIndex = await repository.loadCurrentIndex();
    if (!mounted) return;
    final tapped = widget.tappedCity?.value;
    widget.tappedCity?.value = null;
    final isFavorite = favorites.contains(tapped);
    // Stay on the shown city if it is still a favorite.
    final shown = isFavorite
        ? tapped
        : _favorites == null
            ? null
            : _favorites![_index];
    final shownIndex = shown == null ? -1 : favorites.indexOf(shown);
    final index = (shownIndex >= 0 ? shownIndex : savedIndex)
        .clamp(0, favorites.length - 1);
    setState(() {
      if (index != _index) _pagerRevision++;
      _favorites = favorites;
      _index = index;
    });
    if (index != savedIndex) repository.saveCurrentIndex(index);
    _syncHomeWidget();
    if (isFavorite) {
      context.read<SettingsProvider>().setHomeOverview(false);
    } else if (tapped != null) {
      Navigator.push(
        context,
        MaterialPageRoute<void>(
          builder: (context) => WidgetCityPage(
            city: tapped,
            onWeatherUpdated: _syncHomeWidget,
          ),
        ),
      );
    }
  }

  void _onCityTapped() {
    if (widget.tappedCity!.value != null) _loadFavorites();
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

  /// Shows the city at [index], which was not reached by swiping.
  void _jumpTo(int index) {
    HapticFeedback.lightImpact();
    if (index == _index) return;
    _pagerRevision++;
    _onPageChanged(index);
  }

  /// Leaves the overview for the page of the city at [index].
  void _showCity(int index) {
    _jumpTo(index);
    context.read<SettingsProvider>().setHomeOverview(false);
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
  // is none of the widget's business. Neither is the size of the window, the
  // keyboard or the shown tab, so they are read with the builder's context.
  @override
  Widget build(BuildContext context) => Selector<SettingsProvider, bool>(
    selector: (context, settings) => settings.homeOverview,
    builder: (context, overview, _) => _page(
      overview,
      // The shell turns the tickers of a hidden tab off.
      isShown: TickerMode.valuesOf(context).enabled,
      width: MediaQuery.sizeOf(context).width,
      bottomPadding: MediaQuery.paddingOf(context).bottom,
    ),
  );

  Widget _page(
    bool overview, {
    required bool isShown,
    required double width,
    required double bottomPadding,
  }) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    final isExpanded = width >= 840;
    final isCompact = width < 600;
    final bottomInset = widget.embedded && isCompact ? bottomPadding : 0.0;
    final favorites = _favorites;
    final showDots = !overview && (favorites?.length ?? 0) > 1;
    final viewLabel = overview ? l10n.showSingleCity : l10n.showOverview;
    return Scaffold(
      backgroundColor: colorScheme.primaryContainer,
      appBar: PageAppBar(
        title: l10n.navClocks,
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
      ),
      body: SafeArea(
        bottom: !(widget.embedded && isCompact),
        child: favorites == null
            ? const SizedBox.shrink()
            : isExpanded
                ? Row(
                    children: [
                      SizedBox(
                        width: 400,
                        child: FavoritesOverview(
                          cities: favorites,
                          selectedIndex: _index,
                          onSelected: _jumpTo,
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
                              isPrimary: true,
                              isShown: isShown,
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
                : Column(
                    children: [
                      Expanded(
                        child: Stack(
                          children: [
                            // Kept while the overview is shown, so the pages
                            // keep the city they were on and its weather stays
                            // current, also for the home screen widget.
                            Offstage(
                              offstage: overview,
                              // Their clocks stand still meanwhile, and the
                              // keyboard does not reach their buttons.
                              child: TickerMode(
                                enabled: !overview,
                                child: ExcludeFocus(
                                  excluding: overview,
                                  child: _CityPager(
                                    key: ValueKey(_pagerRevision),
                                    initialIndex: _index,
                                    count: favorites.length,
                                    onPageChanged: _onPageChanged,
                                    itemBuilder: (context, index) => CityPage(
                                      key: ValueKey(favorites[index]),
                                      city: favorites[index],
                                      isActive: index == _index,
                                      isPrimary: !overview && index == _index,
                                      isShown: isShown,
                                      refreshGeneration: _refreshGeneration,
                                      onWeatherUpdated: _syncHomeWidget,
                                      onManageCities: _manageCities,
                                      showManageButton: !widget.embedded,
                                      bottomPadding: !widget.embedded
                                          ? 80
                                          : showDots
                                              ? 16
                                              : bottomInset + 24,
                                    ),
                                  ),
                                ),
                              ),
                            ),
                            if (overview)
                              FavoritesOverview(
                                cities: favorites,
                                onSelected: _showCity,
                                isPrimary: true,
                                padding: widget.embedded && isCompact
                                    ? EdgeInsets.only(
                                        top: 8, bottom: bottomInset + 32)
                                    : null,
                              ),
                          ],
                        ),
                      ),
                      // Below the pages, whose text would show through.
                      if (showDots)
                        Padding(
                          padding: EdgeInsets.only(
                            bottom: widget.embedded ? bottomInset + 2 : 12,
                          ),
                          child: _PageDots(
                            count: favorites.length,
                            index: _index,
                            onSelected: _jumpTo,
                          ),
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

/// The city pages, starting at [initialIndex] whenever they are built anew,
/// such as after the layout with the list beside the city.
class _CityPager extends StatefulWidget {
  const _CityPager({
    super.key,
    required this.initialIndex,
    required this.count,
    required this.onPageChanged,
    required this.itemBuilder,
  });

  final int initialIndex;
  final int count;
  final ValueChanged<int> onPageChanged;
  final IndexedWidgetBuilder itemBuilder;

  @override
  State<_CityPager> createState() => _CityPagerState();
}

class _CityPagerState extends State<_CityPager> {
  late final _controller = PageController(initialPage: widget.initialIndex);

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => PageView.builder(
    controller: _controller,
    // On the desktop the pages can be swiped with the mouse as well.
    scrollBehavior: ScrollConfiguration.of(context).copyWith(
      scrollbars: false,
      dragDevices: PointerDeviceKind.values.toSet(),
    ),
    itemCount: widget.count,
    onPageChanged: widget.onPageChanged,
    itemBuilder: widget.itemBuilder,
  );
}

class _PageDots extends StatelessWidget {
  const _PageDots({
    required this.count,
    required this.index,
    required this.onSelected,
  });

  final int count;
  final int index;
  final ValueChanged<int> onSelected;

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
            return Padding(
              padding: const EdgeInsets.symmetric(vertical: 12),
              child: Text(
                '${index + 1} / $count',
                textAlign: TextAlign.center,
                style: theme.textTheme.labelLarge?.copyWith(color: color),
              ),
            );
          }
          return Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              for (var i = 0; i < count; i++)
                GestureDetector(
                  behavior: HitTestBehavior.opaque,
                  onTap: () => onSelected(i),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 4,
                      vertical: 16,
                    ),
                    child: AnimatedContainer(
                      duration: const Duration(milliseconds: 200),
                      width: i == index ? 18 : 8,
                      height: 8,
                      decoration: BoxDecoration(
                        color:
                            i == index ? color : color.withValues(alpha: 0.5),
                        borderRadius: BorderRadius.circular(4),
                      ),
                    ),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}
