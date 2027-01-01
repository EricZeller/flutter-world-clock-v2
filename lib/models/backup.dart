import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/settings/wttr_server_tile.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

/// Failure reasons when parsing or validating a backup file.
enum BackupError {
  invalidJson,
  invalidFormat,
  unsupportedVersion,
}

class BackupException implements Exception {
  const BackupException(
    this.error, {
    this.schemaVersion,
    this.details,
  });

  final BackupError error;
  final int? schemaVersion;
  final String? details;

  @override
  String toString() =>
      'BackupException($error, schemaVersion: $schemaVersion, details: $details)';
}

/// Snapshot of user settings stored in a backup file.
///
/// Missing fields fall back to their app defaults so backups from older
/// versions import cleanly; unknown fields are ignored so backups from newer
/// minor versions remain readable.
class BackupSettings {
  const BackupSettings({
    this.themeMode = ThemeMode.system,
    this.useCustomColor = false,
    this.colorIndex = SettingsProvider.defaultColorIndex,
    this.use24hr = true,
    this.showSeconds = true,
    this.showSecondsLocal = false,
    this.showMoreInfo = true,
    this.showSunTimes = true,
    this.showMoonPhase = true,
    this.showTimeDiff = true,
    this.showCalendarWeek = true,
    this.showUtcOffset = false,
    this.showIanaZone = false,
    this.showDayOfYear = false,
    this.showCoordinates = false,
    this.useFahrenheit = false,
    this.homeOverview = false,
    this.wttrServer = SettingsProvider.defaultWttrServer,
    this.widgetOpacity = 0.8,
    this.widgetLayout = 'detailed',
  });

  factory BackupSettings.fromProvider(SettingsProvider settings) {
    return BackupSettings(
      themeMode: settings.themeMode,
      useCustomColor: settings.useCustomColor,
      colorIndex: settings.colorIndex,
      use24hr: settings.use24hr,
      showSeconds: settings.showSeconds,
      showSecondsLocal: settings.showSecondsLocal,
      showMoreInfo: settings.showMoreInfo,
      showSunTimes: settings.showSunTimes,
      showMoonPhase: settings.showMoonPhase,
      showTimeDiff: settings.showTimeDiff,
      showCalendarWeek: settings.showCalendarWeek,
      showUtcOffset: settings.showUtcOffset,
      showIanaZone: settings.showIanaZone,
      showDayOfYear: settings.showDayOfYear,
      showCoordinates: settings.showCoordinates,
      useFahrenheit: settings.useFahrenheit,
      homeOverview: settings.homeOverview,
      wttrServer: settings.wttrServer,
      widgetOpacity: settings.widgetOpacity,
      widgetLayout: settings.widgetLayout,
    );
  }

  factory BackupSettings.fromJson(Map<String, dynamic> json) {
    final widget = json['widget'] is Map<String, dynamic>
        ? json['widget'] as Map<String, dynamic>
        : const <String, dynamic>{};

    final rawColorIndex = json['colorIndex'];
    final colorIndex = rawColorIndex is int &&
            rawColorIndex >= 0 &&
            rawColorIndex < materialColors.length
        ? rawColorIndex
        : SettingsProvider.defaultColorIndex;

    final rawServer = json['wttrServer'];
    final wttrServer =
        rawServer is String && WttrServerTile.isValidUrl(rawServer)
            ? rawServer
            : SettingsProvider.defaultWttrServer;

    final rawOpacity = widget['opacity'];
    final widgetOpacity = rawOpacity is num && rawOpacity.isFinite
        ? rawOpacity.toDouble().clamp(SettingsProvider.minWidgetOpacity, 1.0)
        : 0.8;

    final rawLayout = widget['layout'];
    final widgetLayout =
        rawLayout == 'compact' || rawLayout == 'detailed'
            ? rawLayout as String
            : 'detailed';

    return BackupSettings(
      themeMode: _parseThemeMode(json['themeMode']),
      useCustomColor: _readBool(json['useCustomColor'], fallback: false),
      colorIndex: colorIndex,
      use24hr: _readBool(json['use24hr'], fallback: true),
      showSeconds: _readBool(json['showSeconds'], fallback: true),
      showSecondsLocal: _readBool(json['showSecondsLocal'], fallback: false),
      showMoreInfo: _readBool(json['showMoreInfo'], fallback: true),
      showSunTimes: _readBool(json['showSunTimes'], fallback: true),
      showMoonPhase: _readBool(json['showMoonPhase'], fallback: true),
      showTimeDiff: _readBool(json['showTimeDiff'], fallback: true),
      showCalendarWeek: _readBool(json['showCalendarWeek'], fallback: true),
      showUtcOffset: _readBool(json['showUtcOffset'], fallback: false),
      showIanaZone: _readBool(json['showIanaZone'], fallback: false),
      showDayOfYear: _readBool(json['showDayOfYear'], fallback: false),
      showCoordinates: _readBool(json['showCoordinates'], fallback: false),
      useFahrenheit: _readBool(json['useFahrenheit'], fallback: false),
      homeOverview: _readBool(json['homeOverview'], fallback: false),
      wttrServer: wttrServer,
      widgetOpacity: widgetOpacity,
      widgetLayout: widgetLayout,
    );
  }

  final ThemeMode themeMode;
  final bool useCustomColor;
  final int colorIndex;
  final bool use24hr;
  final bool showSeconds;
  final bool showSecondsLocal;
  final bool showMoreInfo;
  final bool showSunTimes;
  final bool showMoonPhase;
  final bool showTimeDiff;
  final bool showCalendarWeek;
  final bool showUtcOffset;
  final bool showIanaZone;
  final bool showDayOfYear;
  final bool showCoordinates;
  final bool useFahrenheit;
  final bool homeOverview;
  final String wttrServer;
  final double widgetOpacity;
  final String widgetLayout;

  Map<String, dynamic> toJson() => {
        'themeMode': themeMode.name,
        'useCustomColor': useCustomColor,
        'colorIndex': colorIndex,
        'use24hr': use24hr,
        'showSeconds': showSeconds,
        'showSecondsLocal': showSecondsLocal,
        'showMoreInfo': showMoreInfo,
        'showSunTimes': showSunTimes,
        'showMoonPhase': showMoonPhase,
        'showTimeDiff': showTimeDiff,
        'showCalendarWeek': showCalendarWeek,
        'showUtcOffset': showUtcOffset,
        'showIanaZone': showIanaZone,
        'showDayOfYear': showDayOfYear,
        'showCoordinates': showCoordinates,
        'useFahrenheit': useFahrenheit,
        'homeOverview': homeOverview,
        'wttrServer': wttrServer,
        'widget': {
          'opacity': widgetOpacity,
          'layout': widgetLayout,
        },
      };

  static ThemeMode _parseThemeMode(Object? raw) {
    if (raw is! String) return ThemeMode.system;
    return switch (raw.toLowerCase()) {
      'dark' => ThemeMode.dark,
      'light' => ThemeMode.light,
      _ => ThemeMode.system,
    };
  }

  static bool _readBool(Object? raw, {required bool fallback}) =>
      raw is bool ? raw : fallback;
}

/// Versioned, extensible backup envelope for World Clock v2.
///
/// Format rules:
/// - `format` identifies the file as a World Clock v2 backup.
/// - `schemaVersion` is a monotonically increasing integer for breaking
///   structural changes. Additive optional fields do not bump it; older
///   versions ignore unknown keys and newer versions default missing ones.
/// - `exportedAt` is an RFC 3339 / ISO 8601 UTC timestamp.
/// - `data` holds modular domain sections (`favorites`, `customCities`,
///   `settings`, and any future sections).
class AppBackup {
  static const formatId = 'de.ericz.worldclockv2.backup';
  static const currentSchemaVersion = 1;

  const AppBackup({
    this.schemaVersion = currentSchemaVersion,
    required this.appVersion,
    required this.exportedAt,
    required this.favorites,
    required this.currentCityIndex,
    required this.customCities,
    required this.settings,
  });

  final int schemaVersion;
  final String appVersion;
  final DateTime exportedAt;
  final List<City> favorites;
  final int currentCityIndex;
  final List<City> customCities;
  final BackupSettings settings;

  /// Suggested cross-platform file name (no colons or special characters).
  String get suggestedFileName {
    final local = exportedAt.toLocal();
    final y = local.year.toString().padLeft(4, '0');
    final m = local.month.toString().padLeft(2, '0');
    final d = local.day.toString().padLeft(2, '0');
    return 'world-clock-backup-$y-$m-$d.json';
  }

  Map<String, dynamic> toJson() => {
        'format': formatId,
        'schemaVersion': schemaVersion,
        'appVersion': appVersion,
        'exportedAt': exportedAt.toUtc().toIso8601String(),
        'data': {
          'favorites': favorites.map((c) => c.toJson()).toList(),
          'currentCityIndex': currentCityIndex,
          'customCities': customCities.map((c) => c.toJson()).toList(),
          'settings': settings.toJson(),
        },
      };

  String toJsonString() =>
      '${const JsonEncoder.withIndent('  ').convert(toJson())}\n';

  factory AppBackup.fromJsonString(String source) {
    final Object? decoded;
    try {
      decoded = jsonDecode(source);
    } on FormatException catch (e) {
      throw BackupException(BackupError.invalidJson, details: e.message);
    }
    if (decoded is! Map<String, dynamic>) {
      throw const BackupException(
        BackupError.invalidJson,
        details: 'Root JSON value must be an object.',
      );
    }
    return AppBackup.fromJson(decoded);
  }

  factory AppBackup.fromJson(Map<String, dynamic> json) {
    if (json['format'] != formatId) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Missing or unknown backup format identifier.',
      );
    }

    final rawVersion = json['schemaVersion'];
    if (rawVersion is! int || rawVersion < 1) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Missing or invalid schemaVersion.',
      );
    }
    if (rawVersion > currentSchemaVersion) {
      throw BackupException(
        BackupError.unsupportedVersion,
        schemaVersion: rawVersion,
      );
    }

    final migrated = _migrate(rawVersion, json);
    final data = migrated['data'];
    if (data is! Map<String, dynamic>) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Missing data section.',
      );
    }

    final listed = _parseCityList(data['favorites'], required: true);
    final favorites = listed.toSet().toList();
    if (favorites.isEmpty) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Favorites list must not be empty.',
      );
    }

    // The favorites can hold custom cities that are missing in the list.
    final customCities = [
      ..._parseCityList(data['customCities'], required: false),
      ...favorites,
    ].where((city) => city.isCustom).toSet().toList();

    final rawIndex = data['currentCityIndex'];
    final currentCityIndex = rawIndex is int
        ? favorites.indexOf(listed[rawIndex.clamp(0, listed.length - 1)])
        : 0;

    final rawSettings = data['settings'];
    if (rawSettings != null && rawSettings is! Map<String, dynamic>) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Settings section must be an object.',
      );
    }
    final settings = BackupSettings.fromJson(
      rawSettings as Map<String, dynamic>? ?? const {},
    );

    final rawExportedAt = migrated['exportedAt'];
    final exportedAt = rawExportedAt is String
        ? DateTime.tryParse(rawExportedAt)?.toUtc() ??
            DateTime.fromMillisecondsSinceEpoch(0, isUtc: true)
        : DateTime.fromMillisecondsSinceEpoch(0, isUtc: true);

    final appVersion = migrated['appVersion'] is String
        ? migrated['appVersion'] as String
        : '';

    return AppBackup(
      schemaVersion: currentSchemaVersion,
      appVersion: appVersion,
      exportedAt: exportedAt,
      favorites: favorites,
      currentCityIndex: currentCityIndex,
      customCities: customCities,
      settings: settings,
    );
  }

  /// Upgrades a decoded backup payload from [fromVersion] to
  /// [currentSchemaVersion] one step at a time.
  static Map<String, dynamic> _migrate(
    int fromVersion,
    Map<String, dynamic> json,
  ) {
    var current = Map<String, dynamic>.from(json);
    var version = fromVersion;
    while (version < currentSchemaVersion) {
      // Future breaking migrations go here:
      // if (version == 1) { current = _migrateV1ToV2(current); }
      version++;
    }
    return current;
  }

  static List<City> _parseCityList(Object? raw, {required bool required}) {
    if (raw == null) {
      if (required) {
        throw const BackupException(
          BackupError.invalidFormat,
          details: 'Missing city list.',
        );
      }
      return const [];
    }
    if (raw is! List) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'City list must be an array.',
      );
    }
    if (raw.length > _maxCities) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'City list is too long.',
      );
    }
    return [
      for (final entry in raw)
        if (entry is Map<String, dynamic>)
          _parseCity(entry)
        else
          throw const BackupException(
            BackupError.invalidFormat,
            details: 'City entry must be an object.',
          ),
    ];
  }

  /// More than twice as many as the app has.
  static const _maxCities = 2000;

  /// Longer texts are no names, and could not be handed to a widget.
  static const _maxTextLength = 300;

  static City _parseCity(Map<String, dynamic> json) {
    // Custom cities could be saved without a country or flag up to 1.10.
    const requiredStringFields = {
      'name': true,
      'country': false,
      'timeZone': true,
      'flag': false,
      'utc': true,
      'weatherZone': true,
    };
    for (final MapEntry(key: field, value: mustHaveText)
        in requiredStringFields.entries) {
      final value = json[field];
      if (value is! String ||
          (mustHaveText && value.trim().isEmpty) ||
          value.length > _maxTextLength) {
        throw BackupException(
          BackupError.invalidFormat,
          details: 'City has no valid string field "$field".',
        );
      }
    }
    final label = json['label'];
    if (label != null && (label is! String || label.length > _maxTextLength)) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Invalid name of the user.',
      );
    }
    final flag = json['flag'] as String;
    if (flag.contains('/') || flag.contains(r'\') || flag.contains('..')) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Invalid flag path.',
      );
    }
    final City city;
    try {
      city = City.fromJson(json);
    } catch (e) {
      throw BackupException(
        BackupError.invalidFormat,
        details: 'Invalid city entry: $e',
      );
    }
    final lat = city.latitude;
    final lon = city.longitude;
    if ((lat != null && (!lat.isFinite || lat < -90 || lat > 90)) ||
        (lon != null && (!lon.isFinite || lon < -180 || lon > 180))) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Invalid coordinates.',
      );
    }
    return city;
  }
}
