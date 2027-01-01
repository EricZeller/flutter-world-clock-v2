import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

enum WeatherFailure {
  /// The server could not be reached, e.g. because the device is offline.
  network,

  /// The server answered with an error or unreadable data, e.g. for a city
  /// wttr.in does not know.
  server,
}

/// Outcome of a refresh: the newest available report (possibly from the
/// cache) and why fetching a fresh one failed, if it did.
class WeatherResult {
  const WeatherResult({this.report, this.failure});

  final WeatherReport? report;
  final WeatherFailure? failure;

  bool get isFresh => failure == null;
}

class WeatherException implements Exception {
  const WeatherException(this.failure, this.message, {this.isTimeout = false});

  final WeatherFailure failure;
  final String message;

  /// Whether the server took too long. It may still work on the answer.
  final bool isTimeout;

  @override
  String toString() => 'WeatherException($failure): $message';
}

/// Loads weather from a wttr.in server and caches the last report of each
/// location so it can be shown while offline.
class WeatherService {
  WeatherService({http.Client? client, DateTime Function()? clock})
    : _client = client ?? http.Client(),
      _clock = clock ?? DateTime.now;

  static const cacheKey = 'weatherCache';
  /// Reports kept in the cache, one per server, place and language. Enough
  /// for many favorites and widget cities, so swiping through them does not
  /// evict reports needed offline; a report takes about 3 KB.
  static const maxCachedLocations = 50;

  /// How long a report counts as current.
  static const refreshInterval = Duration(minutes: 15);

  /// How long to wait after a failure before asking again unprompted.
  static const retryInterval = Duration(minutes: 2);
  static const _timeout = Duration(seconds: 15);

  final http.Client _client;
  final DateTime Function() _clock;
  // Requests that are running, so callers asking for the same place share one.
  final _inFlight = <String, Future<WeatherResult>>{};
  // Requests the server answered last with an error, such as one for too
  // many requests, or not in time, and when.
  final _serverFailures = <String, ({DateTime at, WeatherResult result})>{};

  /// The time by which reports are current or not.
  DateTime now() => _clock();

  static Uri buildUri(String server, String zone, {String? lang}) {
    return Uri.parse(
      '$server/${Uri.encodeComponent(zone)}',
    ).replace(queryParameters: {'format': 'j1', 'lang': ?lang});
  }

  /// Fetches a fresh report, throwing a [WeatherException] on failure.
  Future<WeatherReport> fetch({
    required String server,
    required String zone,
    String? lang,
  }) async {
    final http.Response response;
    try {
      response = await _client
          .get(buildUri(server, zone, lang: lang))
          .timeout(_timeout);
    } on TimeoutException {
      throw const WeatherException(WeatherFailure.network, 'timeout',
          isTimeout: true);
    } catch (e) {
      throw WeatherException(WeatherFailure.network, '$e');
    }
    if (response.statusCode != 200) {
      throw WeatherException(
        WeatherFailure.server,
        'HTTP ${response.statusCode}',
      );
    }
    try {
      final json = jsonDecode(utf8.decode(response.bodyBytes));
      return WeatherReport.fromWttr(json, fetchedAt: _clock(), lang: lang);
    } catch (e) {
      throw WeatherException(WeatherFailure.server, 'invalid data: $e');
    }
  }

  /// Fetches a fresh report and caches it; falls back to the cached report.
  /// Concurrent calls for the same request share one download. Never throws.
  Future<WeatherResult> refresh({
    required String server,
    required String zone,
    String? lang,
  }) {
    final key = cacheKeyFor(server: server, zone: zone, lang: lang);
    return _inFlight[key] ??= _refresh(server: server, zone: zone, lang: lang)
        // A block, not `=>`: returning the removed future would make
        // whenComplete wait for itself.
        .whenComplete(() {
          _inFlight.remove(key);
        });
  }

  /// The result of [request], see [cacheKeyFor], if the server answered it
  /// with an error or not in time less than [retryInterval] ago. Until then
  /// only the user may ask it again. A failed connection does not count, since
  /// retrying it costs the server nothing.
  WeatherResult? recentServerFailure(String request) {
    final failure = _serverFailures[request];
    if (failure == null ||
        !isWithin(retryInterval, since: failure.at, now: _clock())) {
      return null;
    }
    return failure.result;
  }

  /// Lets every request be sent again at once, e.g. to a server the user
  /// just changed to.
  void forgetServerFailures() => _serverFailures.clear();

  /// The cached report while it is younger than [refreshInterval], otherwise
  /// the [recentServerFailure] or a [refresh]. Never throws.
  Future<WeatherResult> current({
    required String server,
    required String zone,
    String? lang,
  }) async {
    final cached = await loadCached(server: server, zone: zone, lang: lang);
    if (cached != null && cached.isYoungerThan(refreshInterval, _clock())) {
      return WeatherResult(report: cached);
    }
    final key = cacheKeyFor(server: server, zone: zone, lang: lang);
    return recentServerFailure(key) ??
        await refresh(server: server, zone: zone, lang: lang);
  }

  Future<WeatherResult> _refresh({
    required String server,
    required String zone,
    String? lang,
  }) async {
    final key = cacheKeyFor(server: server, zone: zone, lang: lang);
    _serverFailures.remove(key);
    final WeatherReport report;
    try {
      report = await fetch(server: server, zone: zone, lang: lang);
    } on WeatherException catch (e) {
      // Offline, an older report in another language beats none at all.
      final cached = await loadCached(server: server, zone: zone, lang: lang) ??
          await _loadAnyCached(zone);
      final result = WeatherResult(report: cached, failure: e.failure);
      if (e.failure == WeatherFailure.server || e.isTimeout) {
        _serverFailures[key] = (at: _clock(), result: result);
      }
      return result;
    }
    try {
      await _store(key, report);
    } catch (e) {
      // A failing cache must not hide the fresh report.
      debugPrint('Could not cache weather: $e');
    }
    return WeatherResult(report: report);
  }

  /// Reports are cached per server, place and language, so a changed
  /// server or app language never shows the old data as current.
  static String cacheKeyFor({
    required String server,
    required String zone,
    String? lang,
  }) =>
      '$server|$zone|${lang ?? 'en'}';

  /// The last cached report for this request, or `null` if none can be read.
  Future<WeatherReport?> loadCached({
    required String server,
    required String zone,
    String? lang,
  }) async {
    try {
      final entry = (await _loadCache())[
          cacheKeyFor(server: server, zone: zone, lang: lang)];
      return entry is Map<String, dynamic>
          ? WeatherReport.fromJson(entry)
          : null;
    } catch (_) {
      return null;
    }
  }

  /// The newest cached report of [zone] from any server or language,
  /// including those of version 1.10, which cached them by zone alone.
  Future<WeatherReport?> _loadAnyCached(String zone) async {
    final Map<String, dynamic> cache;
    try {
      cache = await _loadCache();
    } catch (_) {
      return null;
    }
    final keys = cache.keys.where((key) => _matchesZone(key, zone)).toList()
      ..sort((a, b) => _fetchedAt(cache[b]).compareTo(_fetchedAt(cache[a])));
    for (final key in keys) {
      try {
        final entry = cache[key];
        if (entry is Map<String, dynamic>) {
          return WeatherReport.fromJson(entry);
        }
      } catch (_) {
        // Skip corrupt entries and fall back to older cached reports.
      }
    }
    return null;
  }

  static bool _matchesZone(String key, String zone) {
    if (key == zone) return true;
    final first = key.indexOf('|');
    final last = key.lastIndexOf('|');
    return first != -1 && first < last && key.substring(first + 1, last) == zone;
  }

  Future<void> _store(String key, WeatherReport report) async {
    final prefs = await SharedPreferences.getInstance();
    // Read and write without an await in between, so reports that finish
    // downloading at the same time do not drop each other from the cache.
    final cache = _readCache(prefs);
    cache[key] = report.toJson();
    // Keep only the most recently fetched locations.
    final zones = cache.keys.toList()
      ..sort((a, b) => _fetchedAt(cache[b]).compareTo(_fetchedAt(cache[a])));
    for (final stale in zones.skip(maxCachedLocations)) {
      cache.remove(stale);
    }
    await prefs.setString(cacheKey, jsonEncode(cache));
  }

  Future<Map<String, dynamic>> _loadCache() async =>
      _readCache(await SharedPreferences.getInstance());

  static Map<String, dynamic> _readCache(SharedPreferences prefs) {
    final stored = prefs.get(cacheKey);
    if (stored is! String) return {};
    try {
      return Map<String, dynamic>.from(jsonDecode(stored));
    } catch (_) {
      return {};
    }
  }

  static final _epoch = DateTime.fromMillisecondsSinceEpoch(0, isUtc: true);

  static DateTime _fetchedAt(dynamic entry) {
    if (entry is! Map) return _epoch;
    final raw = entry['fetchedAt'];
    if (raw is! String) return _epoch;
    return DateTime.tryParse(raw)?.toUtc() ?? _epoch;
  }

  void dispose() => _client.close();
}
