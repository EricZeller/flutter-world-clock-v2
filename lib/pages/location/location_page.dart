import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/location/anchored_scroll_controller.dart';
import 'package:world_clock_v2/pages/location/city_tile.dart';
import 'package:world_clock_v2/pages/location/custom_city_dialog.dart';
import 'package:world_clock_v2/pages/location/rename_city_dialog.dart';
import 'package:world_clock_v2/pages/location/sort_menu.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/city_sorting.dart';
import 'package:world_clock_v2/utils/device_city.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/page_app_bar.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';

/// Manages the favorite cities shown on the home screen.
class LocationPage extends StatefulWidget {
  const LocationPage({
    super.key,
    this.deviceOffset = deviceTimeZoneOffset,
    this.embedded = false,
    this.reloadSignal,
    this.onFavoritesChanged,
    this.scrollController,
  });

  /// The UTC offset of the device's time zone at an instant, by which its
  /// city is suggested.
  final Duration Function(DateTime instant) deviceOffset;

  /// Whether this page is hosted inside [AppShell] as a persistent tab.
  final bool embedded;

  /// Incremented when another tab (such as Map) changed favorites.
  final ValueListenable<int>? reloadSignal;

  /// Called after favorites or custom cities are persisted.
  final VoidCallback? onFavoritesChanged;

  /// Scrolls the list of cities, one of its own by default. The [AppShell]
  /// passes one to scroll the list from its own scaffold.
  final AnchoredScrollController? scrollController;

  @override
  State<LocationPage> createState() => _LocationPageState();
}

class _LocationPageState extends State<LocationPage> {
  List<City> _cities = [];
  List<City> _favorites = [City.berlin];

  /// The city of the device's time zone, suggested while it is no favorite.
  City? _deviceCity;
  String _query = '';
  CitySort _sort = CitySort.city;
  bool _showMap = false;
  late final _scrollController =
      widget.scrollController ?? AnchoredScrollController();

  // The field is built anew when the layout changes and must keep its text.
  final _searchController = TextEditingController();

  // Read once, so saving after an await never needs this page's context.
  late final CityRepository _repository;
  late final AppLifecycleListener _lifecycle;

  @override
  void initState() {
    super.initState();
    _repository = context.read<CityRepository>();
    widget.reloadSignal?.addListener(_onReloadSignal);
    _loadCities();
    // The tab stays open while the device travels to another time zone.
    _lifecycle = AppLifecycleListener(onResume: _suggestDeviceCity);
  }

  @override
  void didUpdateWidget(covariant LocationPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.reloadSignal != widget.reloadSignal) {
      oldWidget.reloadSignal?.removeListener(_onReloadSignal);
      widget.reloadSignal?.addListener(_onReloadSignal);
    }
  }

  void _onReloadSignal() {
    _dismissMapTap();
    _loadCities();
  }

  /// The name and time of the city last tapped on the map, with its button.
  ScaffoldFeatureController<SnackBar, SnackBarClosedReason>? _mapSnackBar;

  /// The city last tapped on the map, which the check button adds as well.
  City? _mapTapped;

  @override
  void dispose() {
    // The SnackBar would stay for a while on the page this one returns to,
    // where its button would act on a disposed state.
    widget.reloadSignal?.removeListener(_onReloadSignal);
    _mapSnackBar?.close();
    _lifecycle.dispose();
    if (widget.scrollController == null) _scrollController.dispose();
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _loadCities() async {
    final cities = await _repository.loadAllCities();
    final favorites = await _repository.loadFavorites();
    if (!mounted) return;
    setState(() {
      _cities = cities;
      _favorites = favorites;
    });
    await _suggestDeviceCity();
  }

  Future<void> _suggestDeviceCity() async {
    final bundled = await _repository.loadBundledCities();
    if (!mounted) return;
    final locale = WidgetsBinding.instance.platformDispatcher.locale;
    setState(() {
      _deviceCity = deviceCity(
        bundled,
        countryCode: locale.countryCode,
        deviceOffset: widget.deviceOffset,
      );
    });
  }

  /// Takes back the message of a city tapped on the map, whose button would
  /// add a city as it was before it was edited or deleted.
  void _dismissMapTap() {
    _mapSnackBar?.close();
    _mapTapped = null;
  }

  void _showMessage(String text) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(text)));
  }

  Future<void> _persistFavorites() async {
    await _repository.saveFavorites(_favorites);
    widget.onFavoritesChanged?.call();
  }

  /// Adds or removes [city]; returns whether it is a favorite afterwards.
  ///
  /// The list entry [tapped] keeps its place on screen although the
  /// favorites above it grow or shrink.
  bool _toggleFavorite(City city, {BuildContext? tapped}) {
    final isFavorite = _favorites.contains(city);
    if (isFavorite && _favorites.length == 1) {
      _showMessage(AppLocalizations.of(context)!.keepOneCity);
      return true;
    }
    HapticFeedback.lightImpact();
    // While searching, the favorites are hidden and nothing moves.
    if (tapped != null && _query.trim().isEmpty) {
      _scrollController.keepInPlace(tapped);
    }
    setState(() {
      _favorites = isFavorite
          ? _favorites.where((item) => item != city).toList()
          : [..._favorites, city];
    });
    _persistFavorites();
    return !isFavorite;
  }

  /// A tap on a city of the map shows its name and time with a button to
  /// add or remove it, so a tap on the wrong one of two close markers does
  /// not change the favorites.
  void _onMapTap(City city) {
    final l10n = AppLocalizations.of(context)!;
    final isFavorite = _favorites.contains(city);
    setState(() => _mapTapped = city);
    final messenger = ScaffoldMessenger.of(context)..hideCurrentSnackBar();
    final snackBar = messenger.showSnackBar(
      SnackBar(
        content: Text(
          '${PlaceNames.of(context).name(city)} · ${_timeIn(city)}',
        ),
        // With a button it would stay, and the time in it grow old.
        persist: false,
        action: SnackBarAction(
          label: isFavorite ? l10n.removeFromFavorites : l10n.add,
          onPressed: () => _toggleFromMap(city, add: !isFavorite),
        ),
      ),
    );
    _mapSnackBar = snackBar;
    // Closing one that is gone already would be an error.
    snackBar.closed.whenComplete(() {
      if (identical(_mapSnackBar, snackBar)) _mapSnackBar = null;
    });
  }

  /// Adds or removes [city] as its button said; nothing if the list did it
  /// in the meantime.
  void _toggleFromMap(City city, {required bool add}) {
    if (!mounted || _favorites.contains(city) == add) return;
    setState(() => _mapTapped = null);
    final l10n = AppLocalizations.of(context)!;
    final wasFavorite = _favorites.contains(city);
    final isFavorite = _toggleFavorite(city);
    if (wasFavorite == isFavorite) return;
    final time = _timeIn(city);
    final name = PlaceNames.of(context).name(city);
    _showMessage(
      isFavorite
          ? l10n.cityAddedAt(name, time)
          : l10n.cityRemovedAt(name, time),
    );
  }

  String _timeIn(City city) => formatTimeInZone(
    city.timeZone,
    use24hr: context.read<SettingsProvider>().use24hr,
    showSeconds: false,
  );

  void _reorder(int oldIndex, int newIndex) {
    setState(() {
      final favorites = [..._favorites];
      favorites.insert(newIndex, favorites.removeAt(oldIndex));
      _favorites = favorites;
    });
    _persistFavorites();
  }

  /// Gives a bundled city a name of the user's own. A custom city has one
  /// already, which is edited along with the rest of it.
  Future<void> _editFavorite(City city) async {
    final custom = _cities.where((item) => city.isCustom && item == city);
    if (custom.isNotEmpty) return _editCustomCity(editing: custom.first);
    final name = await showRenameCityDialog(context, city);
    if (name == null || !mounted) return;
    final cityName = PlaceNames.of(context).cityName(city);
    final renamed =
        city.withLabel(name.isEmpty || name == cityName ? null : name);
    setState(() {
      _favorites = [
        for (final item in _favorites) item == city ? renamed : item,
      ];
    });
    await _repository.saveFavorites(_favorites);
    await _repository.replaceWidgetCity(city, renamed);
    widget.onFavoritesChanged?.call();
  }

  Future<void> _editCustomCity({City? editing}) async {
    final countryZones = await _repository.loadCountryZones();
    // Another tab may have been opened meanwhile, which turns the tickers of
    // this one off.
    if (!mounted ||
        !TickerMode.getValuesNotifier(context).value.enabled) {
      return;
    }
    final city = await showCustomCityDialog(
      context,
      cities: _cities,
      countryZones: countryZones,
      editing: editing,
    );
    if (city == null || !mounted) return;

    setState(() {
      _dismissMapTap();
      // An equal one is replaced: the app could not tell the two apart.
      final position = editing == null ? -1 : _cities.indexOf(editing);
      _cities = [
        for (final (index, item) in _cities.indexed)
          if (index == position) city else if (item != city) item,
        if (position < 0) city,
      ];
      // A new city is shown right away; an edited one keeps its place and
      // stays a favorite only if it was one. If editing a non-favorite
      // collides with an existing favorite, update that favorite in place.
      final favoriteIndex = editing == null ? -1 : _favorites.indexOf(editing);
      if (favoriteIndex >= 0) {
        _favorites = [
          for (final (index, item) in _favorites.indexed)
            if (index == favoriteIndex) city else if (item != city) item,
        ];
      } else if (editing == null) {
        _favorites = [..._favorites.where((item) => item != city), city];
      } else if (_favorites.contains(city)) {
        _favorites = [
          for (final item in _favorites)
            if (item == city) city.withLabel(item.label) else item,
        ];
      }
    });
    // The favorites first: the home page reloads them as soon as this closes.
    await _repository.saveFavorites(_favorites);
    await _repository.saveCustomCities(_cities.where((item) => item.isCustom));
    if (editing != null) await _repository.replaceWidgetCity(editing, city);
    widget.onFavoritesChanged?.call();
  }

  Future<void> _deleteCustomCity(City city) async {
    setState(() {
      _dismissMapTap();
      _cities = _cities.where((item) => item != city).toList();
      final favorites = _favorites.where((item) => item != city).toList();
      _favorites = favorites.isEmpty ? [City.berlin] : favorites;
    });
    await _repository.saveFavorites(_favorites);
    await _repository.saveCustomCities(_cities.where((item) => item.isCustom));
    // The home page syncs the widgets as soon as this page closes.
    await _repository.replaceWidgetCity(city, null);
    widget.onFavoritesChanged?.call();
  }

  /// Leaves the page; with the map showing a tapped city that is no
  /// favorite yet, that city is added first, as the check mark suggests.
  void _close() {
    final tapped = _mapTapped;
    if (_showMap && tapped != null && !_favorites.contains(tapped)) {
      _toggleFavorite(tapped);
    }
    HapticFeedback.lightImpact();
    Navigator.pop(context);
  }

  /// All cities, with the names the user gave the favorites, and those of
  /// them that match the search, in order. Kept until something they depend
  /// on changes: sorting hundreds of cities takes a phone longer than a
  /// frame, and the keyboard alone rebuilds the page with every frame.
  ({List<City> all, List<City> visible}) _lists(PlaceNames names) {
    final named = {
      for (final city in _favorites)
        if (city.label != null) city: city,
    };
    final inputs = (
      _cities,
      named.values.map((city) => '${city.id}|${city.label}').join('|'),
      _query,
      _sort,
      names,
    );
    if (inputs != _listInputs) {
      final all = named.isEmpty
          ? _cities
          : [for (final city in _cities) named[city] ?? city];
      _listInputs = inputs;
      _cityLists = (
        all: all,
        visible: sortCities(filterCities(all, _query, names), _sort, names),
      );
    }
    return _cityLists;
  }

  Object? _listInputs;
  late ({List<City> all, List<City> visible}) _cityLists;

  Widget _header(String text) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
      child: Text(
        text,
        style: Theme.of(context).textTheme.titleSmall?.copyWith(
          color: Theme.of(context).colorScheme.primary,
          fontWeight: FontWeight.bold,
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    // Above the scaffold, so a tap on the iOS status bar still scrolls the
    // list to the top.
    return PrimaryScrollController(
      controller: _scrollController,
      child: _buildScaffold(context),
    );
  }

  Widget _buildScaffold(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    final names = PlaceNames.of(context);
    final (all: allCities, visible: visibleCities) = _lists(names);
    final showFavorites = _query.trim().isEmpty;
    final deviceCity = _deviceCity;
    final isExpanded = MediaQuery.sizeOf(context).width >= 840;

    final cityListPane = Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(8, 8, 8, 0),
          child: TextField(
            controller: _searchController,
            onChanged: (query) => setState(() => _query = query),
            // Else the keyboard comes back once a menu or dialog closes.
            onTapOutside: (_) => FocusManager.instance.primaryFocus?.unfocus(),
            decoration: InputDecoration(
              border: const OutlineInputBorder(),
              labelText: l10n.searchCity,
              prefixIcon: const Icon(Icons.search),
              suffixText: showFavorites
                  ? null
                  : l10n.searchHint(visibleCities.length),
            ),
          ),
        ),
        Expanded(
          child: CustomScrollView(
            // Keeps the place when the map comes beside the list.
            key: const PageStorageKey('cities'),
            primary: true,
            slivers: [
              if (showFavorites) ...[
                if (deviceCity != null && !_favorites.contains(deviceCity))
                  SliverToBoxAdapter(
                    child: DeviceCityTile(
                      city: deviceCity,
                      onAdd: () => _toggleFavorite(deviceCity),
                    ),
                  ),
                SliverToBoxAdapter(child: _header(l10n.favorites)),
                SliverReorderableList(
                  itemCount: _favorites.length,
                  onReorderItem: _reorder,
                  itemBuilder: (context, index) => FavoriteTile(
                    key: ValueKey(_favorites[index]),
                    city: _favorites[index],
                    index: index,
                    onEdit: () => _editFavorite(_favorites[index]),
                    onRemove: () => _toggleFavorite(_favorites[index]),
                  ),
                ),
                SliverToBoxAdapter(child: _header(l10n.allCities)),
              ],
              SliverList.builder(
                itemCount: visibleCities.length,
                itemBuilder: (context, index) {
                  final city = visibleCities[index];
                  return Builder(
                    builder: (tile) => CityTile(
                      city: city,
                      isFavorite: _favorites.contains(city),
                      onToggleFavorite: () =>
                          _toggleFavorite(city, tapped: tile),
                      onEdit: () => _editCustomCity(editing: city),
                      onDelete: () => _deleteCustomCity(city),
                    ),
                  );
                },
              ),
              SliverToBoxAdapter(
                child: SizedBox(
                  height: MediaQuery.paddingOf(context).bottom + 24,
                ),
              ),
            ],
          ),
        ),
      ],
    );

    // It opens centered on the first favorite, so it waits for them.
    final worldMap = _cities.isEmpty
        ? const SizedBox.shrink()
        : WorldMap(
            cities: allCities,
            selectedCities: _favorites,
            highlighted: _mapTapped,
            onCityTap: _onMapTap,
          );

    // Where Clocks has the button that changes its view.
    final mapButton = IconButton(
      tooltip: _showMap ? l10n.showList : l10n.showMap,
      icon: Icon(_showMap ? Icons.view_agenda_outlined : Icons.map_outlined),
      onPressed: () {
        HapticFeedback.lightImpact();
        setState(() {
          _dismissMapTap();
          _showMap = !_showMap;
        });
      },
    );

    return Scaffold(
      backgroundColor: colorScheme.surfaceContainer,
      appBar: PageAppBar(
        title: l10n.navCities,
        automaticallyImplyLeading: false,
        leading: widget.embedded
            ? null
            : IconButton(
                icon: Icon(Icons.arrow_back_ios_new, semanticLabel: l10n.ok),
                onPressed: _close,
              ),
        actions: [
          if (!widget.embedded && !isExpanded) mapButton,
          // The map has no order.
          if (isExpanded || !_showMap)
            SortMenu(
              selected: _sort,
              onSelected: (sort) => setState(() => _sort = sort),
            ),
          IconButton(
            tooltip: l10n.addCustomCity,
            icon: const Icon(Icons.add_location_alt_outlined),
            onPressed: () {
              HapticFeedback.lightImpact();
              _editCustomCity();
            },
          ),
        ],
      ),
      body: isExpanded
          ? Row(
              children: [
                SizedBox(
                  width: 380,
                  child: FocusTraversalGroup(child: cityListPane),
                ),
                VerticalDivider(
                  width: 1,
                  thickness: 1,
                  color: colorScheme.outlineVariant.withValues(alpha: 0.4),
                ),
                Expanded(child: worldMap),
              ],
            )
          : (_showMap ? worldMap : cityListPane),
      floatingActionButton: widget.embedded
          ? null
          : FloatingActionButton(
              onPressed: _close,
              backgroundColor: colorScheme.secondary,
              foregroundColor: colorScheme.onSecondary,
              child: Icon(Icons.check, semanticLabel: l10n.ok),
            ),
    );
  }
}
