import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/pages/home/city_clock.dart';
import 'package:world_clock_v2/pages/home/forecast_sheet.dart';
import 'package:world_clock_v2/pages/home/local_time_section.dart';
import 'package:world_clock_v2/pages/home/weather_section.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

/// Clock, weather and local time of one city on the home screen.
class CityPage extends StatefulWidget {
  const CityPage({
    super.key,
    required this.city,
    required this.isActive,
    this.isPrimary = true,
    required this.isShown,
    required this.refreshGeneration,
    required this.onWeatherUpdated,
    required this.onManageCities,
    this.showManageButton = true,
    this.bottomPadding = 80,
  });

  final City city;

  /// Only the page on screen refreshes its weather in the background.
  final bool isActive;

  /// Whether this page attaches to the route's [PrimaryScrollController].
  final bool isPrimary;

  /// Whether the tab with this page is shown. The weather of a hidden one
  /// waits until then.
  final bool isShown;

  /// Incremented by the home page to request a refresh, e.g. after the
  /// wttr.in server was changed in the settings.
  final int refreshGeneration;

  final VoidCallback onWeatherUpdated;
  final VoidCallback onManageCities;
  final bool showManageButton;
  final double bottomPadding;

  @override
  State<CityPage> createState() => _CityPageState();
}

class _CityPageState extends State<CityPage> {
  final _scrollController = ScrollController();
  late final Timer _timer;
  late final AppLifecycleListener _lifecycle;
  WeatherReport? _weather;
  WeatherFailure? _weatherFailure;
  bool _weatherLoading = true;
  DateTime? _lastWeatherAttempt;
  ({String request, Future<void> future})? _pendingWeather;
  String? _weatherLanguage;
  // Server, place and language of the report shown, to notice when any of
  // them changes, e.g. in the settings while this page was not on screen.
  String? _shownRequest;

  @override
  void initState() {
    super.initState();
    // The clocks tick on their own; this only checks whether the weather is
    // due for a refresh.
    _timer = Timer.periodic(const Duration(seconds: 15), (_) {
      if (widget.isActive && widget.isShown && _isDue) _refreshWeather();
    });
    _lifecycle = AppLifecycleListener(onResume: () {
      // After a failure the weather is due as soon as the server may be asked.
      if (_weatherFailure != null) _lastWeatherAttempt = null;
      if (widget.isActive && widget.isShown && _isDue) _refreshWeather();
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // wttr.in translates the descriptions; English is its default.
    final languageCode = Localizations.localeOf(context).languageCode;
    _weatherLanguage = languageCode == 'en' ? null : languageCode;
    // First call, or the app language changed.
    if (_shownRequest != _request) _loadWeather();
  }

  @override
  void didUpdateWidget(CityPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_shownRequest != _request) {
      // Other place, or the server changed in the settings.
      _loadWeather();
    } else if (!widget.isActive || !widget.isShown) {
      return;
    } else if (oldWidget.refreshGeneration != widget.refreshGeneration ||
        (!oldWidget.isActive && _isDue)) {
      _refreshWeather();
    } else if (!oldWidget.isShown) {
      if (_weatherFailure == WeatherFailure.network &&
          _recentServerFailure == null) {
        _refreshWeather();
      } else if (_isDue || _weatherLoading) {
        // A sync of the home screen widgets may have got it, or an error,
        // while the tab was hidden.
        _loadWeather();
      }
    }
  }

  String get _server => context.read<SettingsProvider>().wttrServer;

  String get _request => WeatherService.cacheKeyFor(
        server: _server,
        zone: widget.city.weatherZone,
        lang: _weatherLanguage,
      );

  WeatherResult? get _recentServerFailure =>
      context.read<WeatherService>().recentServerFailure(_request);

  @override
  void dispose() {
    _timer.cancel();
    _lifecycle.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  bool get _isDue {
    if (_recentServerFailure != null) return false;
    final last = _lastWeatherAttempt;
    if (last == null) return true;
    // Retry sooner after a failure so the weather recovers quickly.
    final interval = _weatherFailure != null
        ? WeatherService.retryInterval
        : WeatherService.refreshInterval;
    return !isWithin(interval,
        since: last, now: context.read<WeatherService>().now());
  }

  /// Shows the cached report at once and only downloads a new one when the
  /// cached one is outdated, so swiping between cities costs no data.
  Future<void> _loadWeather() async {
    final weather = context.read<WeatherService>();
    final request = _request;
    // A changed server or language is asked at once; a page built anew, as
    // in another layout, waits like the one before.
    if (_shownRequest != null && _shownRequest != request) {
      weather.forgetServerFailures();
    }
    _shownRequest = request;
    final cached = await weather.loadCached(
          server: _server,
          zone: widget.city.weatherZone,
          lang: _weatherLanguage,
        );
    // A newer load (other place, server or language) supersedes this one.
    if (!mounted || _shownRequest != request) return;
    final failed = _recentServerFailure;
    setState(() {
      _weather = cached ?? failed?.report;
      _weatherFailure = failed?.failure;
      _lastWeatherAttempt = cached?.fetchedAt;
      _weatherLoading = _isDue;
    });
    if (widget.isShown && _isDue) await _refreshWeather();
  }

  /// Fetches the weather unless the same request is already running.
  Future<void> _refreshWeather() {
    final city = widget.city;
    final server = _server;
    final language = _weatherLanguage;
    final request = _request;
    final pending = _pendingWeather;
    if (pending != null && pending.request == request) return pending.future;
    final future = _fetchWeather(request, city, server, language);
    _pendingWeather = (request: request, future: future);
    return future.whenComplete(() {
      if (identical(_pendingWeather?.future, future)) _pendingWeather = null;
    });
  }

  Future<void> _fetchWeather(
      String request, City city, String server, String? language) async {
    final weather = context.read<WeatherService>();
    final attempt = _lastWeatherAttempt = weather.now();
    final result = await weather.refresh(
          server: server,
          zone: city.weatherZone,
          lang: language,
        );
    // A newer request (other city, server or language) supersedes this one,
    // also when its recent cached report made a download unnecessary.
    if (!mounted ||
        _shownRequest != request ||
        _pendingWeather?.request != request) {
      return;
    }
    setState(() {
      _weather = result.report ?? _weather;
      _weatherFailure = result.failure;
      _weatherLoading = false;
      // The app may have been left and opened again meanwhile.
      _lastWeatherAttempt = attempt;
    });
    widget.onWeatherUpdated();
  }

  void _showForecast() {
    final weather = _weather;
    if (weather == null) return;
    showForecastSheet(
      context,
      city: widget.city,
      report: weather,
      isOffline: _weatherFailure != null,
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    return RefreshIndicator(
      onRefresh: _refreshWeather,
      child: SingleChildScrollView(
        primary: false,
        controller: widget.isPrimary
            ? (PrimaryScrollController.maybeOf(context) ?? _scrollController)
            : _scrollController,
        physics: const AlwaysScrollableScrollPhysics(),
        child: SizedBox(
          width: double.infinity,
          child: Column(
            children: [
              SizedBox(height: isLowWindow(context) ? 0 : 40),
              CityClock(city: widget.city),
              const SizedBox(height: 12.0),
              WeatherSection(
                city: widget.city,
                report: _weather,
                failure: _weatherFailure,
                isLoading: _weatherLoading,
                onTap: _showForecast,
              ),
              const SizedBox(height: 24),
              LocalTimeSection(city: widget.city),
              if (widget.showManageButton) ...[
                const SizedBox(height: 20),
                TextButton.icon(
                  onPressed: () {
                    HapticFeedback.lightImpact();
                    widget.onManageCities();
                  },
                  label: Text(
                    l10n.manageCities,
                    style: TextStyle(
                      fontWeight: FontWeight.bold,
                      color: colorScheme.primary,
                    ),
                  ),
                  icon: Icon(
                    Icons.edit_location_alt_outlined,
                    color: colorScheme.primary,
                  ),
                ),
              ],
              SizedBox(height: widget.bottomPadding),
            ],
          ),
        ),
      ),
    );
  }
}
