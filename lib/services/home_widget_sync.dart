import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_service.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/utils/weather_status.dart';

/// Pushes the cities and their weather to the home screen widgets: widgets
/// with their own city show it, all others the first favorite, independent
/// of which city the home screen currently shows.
class HomeWidgetSync {
  HomeWidgetSync({required this.cities, required this.weather});

  final CityRepository cities;
  final WeatherService weather;

  // Syncs run one after another, so an older one never overwrites a newer.
  static Future<void> _queue = Future.value();

  @visibleForTesting
  static void resetQueue() => _queue = Future.value();

  /// Reads all context-dependent values right away; the work itself runs
  /// after any sync that is still in progress. Without [download] only
  /// cached weather is used, which never waits for the network.
  Future<void> sync(BuildContext context, SettingsProvider settings,
      {bool download = true}) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    final language = Localizations.localeOf(context).languageCode;
    return _queue = _queue.then((_) => _sync(
          l10n: l10n,
          names: PlaceNames(language),
          colorScheme: colorScheme,
          // wttr.in translates the descriptions; English is its default.
          lang: language == 'en' ? null : language,
          settings: settings,
          download: download,
        ));
  }

  Future<void> _sync({
    required AppLocalizations l10n,
    required PlaceNames names,
    required ColorScheme colorScheme,
    required String? lang,
    required SettingsProvider settings,
    required bool download,
  }) async {
    try {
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
      // In parallel, so a slow network delays the widgets only once.
      final entries = await Future.wait([
        _entry(null, favorites.first, l10n, names, lang, settings, download),
        for (final MapEntry(:key, :value) in widgetCities.entries)
          _entry(key, value, l10n, names, lang, settings, download),
      ]);
      await HomeWidgetService.update(
        cities: entries,
        removedWidgetIds: cleared,
        favorites: [
          for (final city in favorites)
            (name: names.name(city), timeZone: city.timeZone),
        ],
        colorScheme: colorScheme,
        settings: settings,
      );
    } catch (e) {
      debugPrint('Error syncing home widget: $e');
    }
  }

  Future<WidgetCity> _entry(int? widgetId, City city, AppLocalizations l10n,
      PlaceNames names, String? lang, SettingsProvider settings,
      bool download) async {
    final result = download
        ? await weather.current(
            server: settings.wttrServer,
            zone: city.weatherZone,
            lang: lang,
          )
        : WeatherResult(
            report: await weather.loadCached(
              server: settings.wttrServer,
              zone: city.weatherZone,
              lang: lang,
            ),
          );
    final report = result.report;
    return (
      widgetId: widgetId,
      city: city,
      name: names.name(city),
      weather: report != null
          ? _weatherOf(report, city, settings.useFahrenheit)
          // Without a report the widget shows the same status as the app.
          : [
              (
                from: DateTime.now(),
                icon: download ? '🛜' : '🛰️',
                temperature: '',
                text: weatherStatusText(l10n,
                    failure: result.failure, isLoading: !download),
              ),
            ],
    );
  }

  /// The weather of [report] from when it was fetched on, so a widget stays
  /// current while the app is closed. Like in the app, an hour of the
  /// forecast counts from 90 minutes before it.
  static List<WidgetWeather> _weatherOf(
      WeatherReport report, City city, bool fahrenheit) {
    final location = findLocation(city.timeZone);
    final current = report.current;
    return [
      (
        from: report.fetchedAt,
        icon: current.symbolAt(report.fetchedAt),
        temperature: '${current.temperature(fahrenheit)}°',
        text: report.summary(fahrenheit: fahrenheit),
      ),
      for (final day in report.days)
        for (final hour in day.hours)
          if (tz.TZDateTime(location, day.date.year, day.date.month,
                  day.date.day, hour.hour)
              .subtract(const Duration(minutes: 90))
              case final from when from.isAfter(report.fetchedAt))
            (
              from: from,
              icon: hour.symbol,
              temperature: '${hour.temperature(fahrenheit)}°',
              text: hour.summary(fahrenheit: fahrenheit),
            ),
    ];
  }
}
