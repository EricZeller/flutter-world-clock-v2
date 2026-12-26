import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:home_widget/home_widget.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

typedef WidgetCity = ({
  int? widgetId,
  City city,

  /// The name shown, in the app's language.
  String name,

  /// The weather now and the forecast after it, in the order of time.
  List<WidgetWeather> weather,
});

/// What a widget shows as the weather [from] a time until the next one
/// begins, or until [until] (defaulting to three hours after the last part).
/// After it the widget shows no weather, rather than an old one, until the
/// app is opened again.
typedef WidgetWeather = ({
  DateTime from,
  DateTime? until,
  String icon,
  String temperature,

  /// Read by screen readers.
  String text,
});

/// Pushes data to the Android home screen widget. Failures are only logged,
/// since the app must keep working on platforms without the widget.
class HomeWidgetService {
  static const _providerNames = [
    'WorldClockWidgetProvider',
    'WorldClockListWidgetProvider',
  ];

  /// How many favorites the widget with a list of them shows at most.
  static const maxListed = 5;

  // Updates run one after another so their writes never interleave.
  static Future<void> _queue = Future.value();

  /// Drops pending updates; each widget test runs in its own fake time zone,
  /// so a queue left over from a previous test would never complete.
  @visibleForTesting
  static void resetQueue() => _queue = Future.value();

  /// Writes the cities of all widgets and refreshes them once. Entries
  /// without a widget ID are the default for widgets without their own city.
  /// The first of the [favorites], by the names shown, are listed in the
  /// other kind of widget.
  static Future<void> update({
    required List<WidgetCity> cities,
    Iterable<int> removedWidgetIds = const [],
    required List<({City city, String name})> favorites,
    required ColorScheme colorScheme,
    required SettingsProvider settings,
  }) {
    // Capture the values now; settings may change while queued.
    final opacity = settings.widgetOpacity;
    final layout = settings.widgetLayout;
    final use24hr = settings.use24hr;
    final removed = removedWidgetIds.toList();
    return _enqueue(() async {
      for (final entry in cities) {
        final suffix = keySuffix(entry.widgetId);
        await HomeWidget.saveWidgetData<String>('city$suffix', entry.name);
        await HomeWidget.saveWidgetData<String>(
            'weather$suffix', _encodeWeather(entry.weather));
        await HomeWidget.saveWidgetData<String>(
            'timeZone$suffix', entry.city.timeZone);
        await HomeWidget.saveWidgetData<String>(
            'offsets$suffix', jsonEncode(_offsets(entry.city.timeZone)));
      }
      for (final widgetId in removed) {
        for (final key in cityKeys) {
          await HomeWidget.saveWidgetData<String>(
              '$key${keySuffix(widgetId)}', null);
        }
      }
      await HomeWidget.saveWidgetData<String>(
        'favorites',
        jsonEncode([
          for (final (:city, :name) in favorites.take(maxListed))
            {
              'id': city.id,
              'name': name,
              'timeZone': city.timeZone,
              'offsets': _offsets(city.timeZone),
            },
        ]),
      );
      await HomeWidget.saveWidgetData<String>(
          'bgColor', colorToHex(colorScheme.primaryContainer));
      await HomeWidget.saveWidgetData<String>(
          'primaryColor', colorToHex(colorScheme.onPrimaryContainer));
      await HomeWidget.saveWidgetData<String>(
          'secondaryColor', colorToHex(colorScheme.primary));
      await HomeWidget.saveWidgetData<String>(
          'widgetOpacity', opacity.toString());
      await HomeWidget.saveWidgetData<String>('widgetLayout', layout);
      await HomeWidget.saveWidgetData<bool>('use24hr', use24hr);

      // Tiny delay to ensure SharedPreferences are flushed to disk
      await Future.delayed(const Duration(milliseconds: 100));
      await _refresh();
    });
  }

  /// Keys that each widget can have for its own city.
  static const cityKeys = ['city', 'weather', 'timeZone', 'offsets'];

  /// The UTC offsets of a time zone in minutes, each with the time from which
  /// it counts, for two years. The phone's own time zone data may be years
  /// old or not know the zone, and the widgets would show another time than
  /// the app.
  static Map<String, Object> _offsets(String timeZone) {
    const years = Duration(days: 2 * 365);
    final now = DateTime.now();
    return {
      'until': now.add(years).millisecondsSinceEpoch,
      'changes': [
        [0, utcOffsetOf(timeZone, now: now).inMinutes],
        for (final (:at, :offset)
            in offsetChanges(timeZone, now: now, within: years))
          [at.millisecondsSinceEpoch, offset.inMinutes],
      ],
    };
  }

  static String _encodeWeather(List<WidgetWeather> weather) => jsonEncode([
        for (final part in weather)
          {
            'from': part.from.millisecondsSinceEpoch,
            if (part.until case final until?)
              'until': until.millisecondsSinceEpoch,
            'icon': part.icon,
            'temperature': part.temperature,
            'text': part.text,
          },
      ]);

  /// The native widget reads `city_<id>` first and falls back to `city`.
  static String keySuffix(int? widgetId) =>
      widgetId == null ? '' : '_$widgetId';

  /// The widget ID if Android started the app to choose a widget's city.
  static Future<int?> configureRequest() async {
    try {
      final id = await HomeWidget.initiallyLaunchedFromHomeWidgetConfigure();
      return id == null ? null : int.tryParse(id);
    } catch (_) {
      return null; // Not on Android.
    }
  }

  /// Ends the configuration and returns to the home screen.
  static Future<void> finishConfigure() async {
    try {
      await HomeWidget.finishHomeWidgetConfigure();
    } catch (e) {
      debugPrint('Error finishing widget configuration: $e');
    }
  }

  /// The city of the widget whose tap started the app, if one did.
  static Future<City?> launchCity(CityRepository cities) async {
    try {
      final uri = await HomeWidget.initiallyLaunchedFromHomeWidget();
      return uri == null ? null : await cityOfTap(uri, cities);
    } catch (_) {
      return null; // Not on Android.
    }
  }

  /// The cities of the widgets that are tapped while the app is running.
  static Stream<City> tappedCities(CityRepository cities) {
    if (defaultTargetPlatform != TargetPlatform.android) {
      return const Stream.empty();
    }
    return HomeWidget.widgetClicked
        .where((uri) => uri != null)
        .asyncMap((uri) => cityOfTap(uri!, cities));
  }

  /// The city shown by the widget that opens [uri]: `worldclock://widget/42`
  /// with its ID for its own city or, like the widget, the first favorite,
  /// and `worldclock://city?id=` with [City.id] for a city of the list, also
  /// if it was removed from the favorites since.
  @visibleForTesting
  static Future<City> cityOfTap(Uri uri, CityRepository cities) async {
    if (uri.host == 'city') {
      final favorites = await cities.loadFavorites();
      final id = uri.queryParameters['id'];
      return [...favorites, ...await cities.loadAllCities()]
          .firstWhere((city) => city.id == id, orElse: () => favorites.first);
    }
    final widgetId = int.tryParse(uri.pathSegments.lastOrNull ?? '');
    final city = (await cities.loadWidgetCities())[widgetId];
    final favorites = await cities.loadFavorites();
    if (city == null) return favorites.first;
    return favorites.firstWhere(
      (f) => f == city,
      orElse: () => city.withLabel(null),
    );
  }

  /// IDs of the widgets on the home screen, or `null` if unknown.
  static Future<List<int>?> installedWidgetIds() async {
    try {
      return [
        for (final widget in await HomeWidget.getInstalledWidgets())
          ?widget.androidWidgetId,
      ];
    } catch (_) {
      return null;
    }
  }

  static Future<void> updateTimeFormat(bool use24hr) {
    return _enqueue(() async {
      await HomeWidget.saveWidgetData<bool>('use24hr', use24hr);
      await _refresh();
    });
  }

  static Future<void> updateAppearance({
    required double opacity,
    required String layout,
  }) {
    return _enqueue(() async {
      await HomeWidget.saveWidgetData<String>(
          'widgetOpacity', opacity.toString());
      await HomeWidget.saveWidgetData<String>('widgetLayout', layout);
      await _refresh();
    });
  }

  static Future<void> _enqueue(Future<void> Function() task) {
    return _queue = _queue.then((_) async {
      try {
        await task();
      } catch (e) {
        debugPrint('Error updating home widget: $e');
      }
    });
  }

  static Future<void> _refresh() async {
    for (final name in _providerNames) {
      await HomeWidget.updateWidget(name: name, androidName: name);
    }
  }

  static String colorToHex(Color color) =>
      '#${color.toARGB32().toRadixString(16).padLeft(8, '0')}';
}
