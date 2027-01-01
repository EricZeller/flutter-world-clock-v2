import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/location/custom_city_dialog.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/page_app_bar.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';

/// Full-screen interactive world map tab showing daylight and all cities.
class MapPage extends StatefulWidget {
  const MapPage({
    super.key,
    this.reloadSignal,
    this.onFavoritesChanged,
  });

  /// Incremented when another tab changed favorites or custom cities.
  final ValueListenable<int>? reloadSignal;

  /// Called after favorites are persisted from the map.
  final VoidCallback? onFavoritesChanged;

  @override
  State<MapPage> createState() => _MapPageState();
}

class _MapPageState extends State<MapPage> {
  List<City> _cities = [];
  List<City> _favorites = [City.berlin];
  City? _tapped;
  ScaffoldFeatureController<SnackBar, SnackBarClosedReason>? _snackBar;
  final _mapKey = GlobalKey<WorldMapState>();
  late final CityRepository _repository;

  @override
  void initState() {
    super.initState();
    _repository = context.read<CityRepository>();
    widget.reloadSignal?.addListener(_reload);
    _loadCities();
  }

  @override
  void didUpdateWidget(covariant MapPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.reloadSignal != widget.reloadSignal) {
      oldWidget.reloadSignal?.removeListener(_reload);
      widget.reloadSignal?.addListener(_reload);
    }
  }

  @override
  void dispose() {
    widget.reloadSignal?.removeListener(_reload);
    _snackBar?.close();
    super.dispose();
  }

  void _reload() {
    _dismissTap();
    _loadCities();
  }

  void _dismissTap() {
    _snackBar?.close();
    if (_tapped != null && mounted) {
      setState(() => _tapped = null);
    } else {
      _tapped = null;
    }
  }

  Future<void> _loadCities() async {
    final cities = await _repository.loadAllCities();
    final favorites = await _repository.loadFavorites();
    if (!mounted) return;
    setState(() {
      _cities = cities;
      _favorites = favorites;
    });
  }

  List<City> _namedCities() {
    final named = {
      for (final city in _favorites)
        if (city.label != null) city: city,
    };
    if (named.isEmpty) return _cities;
    return [for (final city in _cities) named[city] ?? city];
  }

  void _showMessage(String text) {
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(text)));
  }

  String _timeIn(City city) => formatTimeInZone(
        city.timeZone,
        use24hr: context.read<SettingsProvider>().use24hr,
        showSeconds: false,
      );

  Future<void> _persistFavorites() async {
    await _repository.saveFavorites(_favorites);
    widget.onFavoritesChanged?.call();
  }

  void _onCityTap(City city) {
    final l10n = AppLocalizations.of(context)!;
    final isFavorite = _favorites.contains(city);
    setState(() => _tapped = city);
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
          onPressed: () => _toggleFavorite(city, add: !isFavorite),
        ),
      ),
    );
    _snackBar = snackBar;
    snackBar.closed.whenComplete(() {
      if (identical(_snackBar, snackBar)) _snackBar = null;
    });
  }

  void _toggleFavorite(City city, {required bool add}) {
    if (!mounted || _favorites.contains(city) == add) return;
    setState(() => _tapped = null);
    final l10n = AppLocalizations.of(context)!;
    final isFavorite = _favorites.contains(city);
    if (isFavorite && _favorites.length == 1) {
      _showMessage(l10n.keepOneCity);
      return;
    }
    HapticFeedback.lightImpact();
    setState(() {
      _favorites = isFavorite
          ? _favorites.where((item) => item != city).toList()
          : [..._favorites, city];
    });
    _persistFavorites();
    final time = _timeIn(city);
    final name = PlaceNames.of(context).name(city);
    _showMessage(
      isFavorite
          ? l10n.cityRemovedAt(name, time)
          : l10n.cityAddedAt(name, time),
    );
  }

  Future<void> _addCustomCity() async {
    final countryZones = await _repository.loadCountryZones();
    if (!mounted || !TickerMode.getValuesNotifier(context).value.enabled) {
      return;
    }
    final city = await showCustomCityDialog(
      context,
      cities: _cities,
      countryZones: countryZones,
    );
    if (city == null || !mounted) return;
    _snackBar?.close();
    setState(() {
      _tapped = null;
      _cities = [
        for (final item in _cities)
          if (item != city) item,
        city,
      ];
      _favorites = [..._favorites.where((item) => item != city), city];
    });
    await _repository.saveFavorites(_favorites);
    await _repository.saveCustomCities(_cities.where((item) => item.isCustom));
    widget.onFavoritesChanged?.call();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    return Scaffold(
      backgroundColor: colorScheme.surfaceContainer,
      appBar: PageAppBar(
        title: l10n.navMap,
        automaticallyImplyLeading: false,
        actions: [
          IconButton(
            tooltip: l10n.resetMapZoom,
            icon: const Icon(Icons.center_focus_strong_outlined),
            onPressed: () {
              HapticFeedback.lightImpact();
              _mapKey.currentState?.resetView();
            },
          ),
          IconButton(
            tooltip: l10n.addCustomCity,
            icon: const Icon(Icons.add_location_alt_outlined),
            onPressed: () {
              HapticFeedback.lightImpact();
              _addCustomCity();
            },
          ),
        ],
      ),
      // The map opens centered on the first favorite, so it waits for them.
      body: _cities.isEmpty
          ? null
          : WorldMap(
              key: _mapKey,
              cities: _namedCities(),
              selectedCities: _favorites,
              highlighted: _tapped,
              onCityTap: _onCityTap,
            ),
    );
  }
}
