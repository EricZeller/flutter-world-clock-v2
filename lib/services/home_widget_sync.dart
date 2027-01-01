import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_service.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/city_sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/utils/weather_status.dart';

/// Pushes the cities and their weather to the home screen widgets: widgets
/// with their own city show it, all others the first favorite, independent
/// of which city the home screen currently shows.
class HomeWidgetSync {
  HomeWidgetSync({required this.cities, required this.weather});

  final CityRepository cities;
  final WeatherService weather;

  // The widgets are written one after another, so an older write never
  // overwrites a newer.
  static Future<void> _queue = Future.value();

  /// Counts the syncs. One that is not the latest any more stops.
  static int _latest = 0;

  /// The most recently requested write, used when a download finishes after a
  /// non-downloading sync (e.g. widget appearance change).
  static _Write? _latestWrite;

  /// How long a transient loading indicator (`🛰️`) stays visible on a widget
  /// if the app is killed mid-fetch.
  static const loadingDuration = Duration(minutes: 2);

  @visibleForTesting
  static void resetQueue() {
    _queue = Future.value();
    _latestWrite = null;
  }

  /// Shows the cities as they are now with the weather that is known, and
  /// then, unless without [download], with new weather where that is older
  /// than [WeatherService.refreshInterval]. An edited favorite does not wait
  /// for a slow server that way.
  ///
  /// A city without any weather shows that it [isLoading] meanwhile. Reads
  /// all context-dependent values right away.
  Future<void> sync(
    BuildContext context,
    SettingsProvider settings, {
    bool download = true,
    bool isLoading = true,
  }) async {
    final language = Localizations.localeOf(context).languageCode;
    final write = _Write(
      number: ++_latest,
      l10n: AppLocalizations.of(context)!,
      names: PlaceNames(language),
      colorScheme: Theme.of(context).colorScheme,
      // wttr.in translates the descriptions; English is its default.
      lang: language == 'en' ? null : language,
      settings: settings,
      download: download,
      isLoading: isLoading,
    );
    _latestWrite = write;
    final outdated = await _enqueue(write);
    if (!download || outdated.isEmpty || write.number != _latest) return;
    final results = await Future.wait([
      for (final city in outdated)
        weather.current(
          server: settings.wttrServer,
          zone: city.weatherZone,
          lang: write.lang,
        ),
    ]);
    final fetched = {
      for (final (index, city) in outdated.indexed) city: results[index],
    };
    if (write.number == _latest) {
      await _enqueue(write, fetched);
      return;
    }
    // A non-downloading sync (such as changing widget opacity) superseded the
    // write while the download was in flight. Replay it so the widgets receive
    // the new weather with the newer settings.
    final latest = _latestWrite;
    if (latest != null && !latest.download) {
      final sameQuery = latest.settings.wttrServer == write.settings.wttrServer &&
          latest.lang == write.lang;
      await _enqueue(latest, sameQuery ? fetched : const {});
    }
  }

  /// Writes the widgets once it is their turn, with the weather of [results]
  /// or else that of the cache. Returns the cities without recent weather.
  Future<List<City>> _enqueue(
    _Write write, [
    Map<City, WeatherResult> results = const {},
  ]) {
    final outdated = _queue.then((_) async {
      if (write.number != _latest) return const <City>[];
      try {
        return await _run(write, results);
      } catch (e) {
        debugPrint('Error syncing home widget: $e');
        return const <City>[];
      }
    });
    _queue = outdated.then((_) {});
    return outdated;
  }

  Future<List<City>> _run(
    _Write write,
    Map<City, WeatherResult> results,
  ) async {
    final settings = write.settings;
    var widgetCities = await cities.loadWidgetCities();
    // Forget widgets that were removed from the home screen.
    final installed = await HomeWidgetService.installedWidgetIds();
    final removed = installed == null
        ? const <int>[]
        : widgetCities.keys.where((id) => !installed.contains(id)).toList();
    if (removed.isNotEmpty) {
      await cities.removeWidgetCities(removed);
      widgetCities = {
        for (final MapEntry(:key, :value) in widgetCities.entries)
          if (!removed.contains(key)) key: value,
      };
    }
    // Widgets that lost their own city, e.g. a deleted custom city, must
    // drop its keys to show the first favorite again.
    final cleared = [
      ...removed,
      ...?installed?.where((id) => !widgetCities.containsKey(id)),
    ];

    final favorites = await cities.loadFavorites();
    final shown = [
      (id: null, city: favorites.first),
      for (final MapEntry(key: id, value: city) in widgetCities.entries)
        // The favorite has the current name of the user's own; a city that is
        // no longer a favorite drops any stale own-name.
        (
          id: id,
          city: favorites.firstWhere(
            (f) => f == city,
            orElse: () => city.withLabel(null),
          ),
        ),
    ];
    final now = DateTime.now();
    final outdated = <City>[];
    final entries = <WidgetCity>[];
    for (final (:id, :city) in shown) {
      final result = results[city] ??
          WeatherResult(
            report: await weather.loadCached(
              server: settings.wttrServer,
              zone: city.weatherZone,
              lang: write.lang,
            ),
          );
      final report = result.report;
      if (!outdated.contains(city) &&
          report?.isYoungerThan(WeatherService.refreshInterval, now) != true) {
        outdated.add(city);
      }
      entries.add((
        widgetId: id,
        city: city,
        name: write.names.name(city),
        weather: report != null
            ? _weatherOf(report, city, settings.useFahrenheit)
            : _statusOf(result, write, now),
      ));
    }
    await HomeWidgetService.update(
      cities: entries,
      removedWidgetIds: cleared,
      favorites: [
        for (final city in favorites) (city: city, name: write.names.name(city)),
      ],
      colorScheme: write.colorScheme,
      settings: settings,
    );
    return outdated;
  }

  /// What a widget shows without any weather: the same status as the app.
  /// A transient loading state expires quickly so it cannot stay stuck if the
  /// app is killed mid-fetch.
  static List<WidgetWeather> _statusOf(
      WeatherResult result, _Write write, DateTime now) {
    final isLoading = result.failure == null;
    if (isLoading && !write.isLoading) return const [];
    return [
      (
        from: now,
        until: isLoading ? now.add(loadingDuration) : null,
        icon: isLoading ? '🛰️' : '📡',
        temperature: '',
        text: weatherStatusText(write.l10n,
            failure: result.failure, isLoading: isLoading),
      ),
    ];
  }

  /// The weather of [report] from when it was fetched on, so a widget stays
  /// current while the app is closed. Like in the app, an hour of the
  /// forecast counts from 90 minutes before it, and the symbol changes when
  /// the sun rises or sets.
  static List<WidgetWeather> _weatherOf(
      WeatherReport report, City city, bool fahrenheit) {
    final current = report.current;
    final place = current.location;
    final hours = [
      for (final day in report.days)
        for (final hour in day.hours)
          (
            from: instantIn(
                    city.timeZone,
                    DateTime.utc(day.date.year, day.date.month, day.date.day,
                        hour.hour))
                .subtract(const Duration(minutes: 90)),
            forecast: hour,
          ),
    ].where((hour) => hour.from.isAfter(report.fetchedAt)).toList();
    final sunChanges = [
      for (final day in report.days)
        if (citySunTimes(city,
                weatherLocation: place,
                now: instantIn(
                    city.timeZone,
                    DateTime.utc(
                        day.date.year, day.date.month, day.date.day, 12)))
            case final sun?) ...[?sun.sunrise, ?sun.sunset],
    ].where((time) =>
        time.isAfter(report.fetchedAt) &&
        hours.isNotEmpty &&
        time.isBefore(hours.last.from.add(const Duration(hours: 3))));

    final parts = <WidgetWeather>[];
    for (final from in {
      report.fetchedAt,
      for (final hour in hours) hour.from,
      ...sunChanges,
    }.toList()
      ..sort()) {
      // A minute later: at the very sunrise it is neither day nor night.
      final night = isNightIn(city, from.add(const Duration(minutes: 1)),
          weatherLocation: place);
      final hour = hours.where((hour) => !hour.from.isAfter(from)).lastOrNull;
      final part = hour == null
          ? (
              from: from,
              until: null,
              icon: current.symbol(night: night),
              temperature: '${current.temperature(fahrenheit)}°',
              text: current.summary(fahrenheit: fahrenheit, night: night),
            )
          : (
              from: from,
              until: null,
              icon: hour.forecast.symbol(night: night),
              temperature: '${hour.forecast.temperature(fahrenheit)}°',
              text: hour.forecast.summary(fahrenheit: fahrenheit, night: night),
            );
      // Where the sun does not show, its rise and set change nothing.
      final isHour = hour?.from == from || parts.isEmpty;
      if (isHour || part.icon != parts.last.icon) parts.add(part);
    }
    return parts;
  }
}

/// What one sync writes with, read when it was asked for.
class _Write {
  const _Write({
    required this.number,
    required this.l10n,
    required this.names,
    required this.colorScheme,
    required this.lang,
    required this.settings,
    required this.download,
    required this.isLoading,
  });

  final int number;
  final AppLocalizations l10n;
  final PlaceNames names;
  final ColorScheme colorScheme;
  final String? lang;
  final SettingsProvider settings;
  final bool download;
  final bool isLoading;
}
