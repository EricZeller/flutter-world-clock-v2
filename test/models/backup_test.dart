import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/settings_provider.dart';

import '../helpers/time_zones.dart';

void main() {
  setUpAll(initializeAppTimeZones);
  const tokyo = City(
    name: 'Tokyo',
    country: 'Japan',
    timeZone: 'Asia/Tokyo',
    flag: 'jp.webp',
    utc: '+09:00',
    weatherZone: 'Tokyo',
    latitude: 35.6895,
    longitude: 139.6917,
    population: 13960000,
    isCapital: true,
  );

  const customCity = City(
    name: 'My Village',
    country: 'Germany',
    timeZone: 'Europe/Berlin',
    flag: 'de.webp',
    utc: '+01:00',
    weatherZone: 'My Village',
    isCustom: true,
  );

  AppBackup sampleBackup() => AppBackup(
        appVersion: '1.14.0',
        exportedAt: DateTime.utc(2026, 12, 14, 10, 30),
        favorites: const [City.berlin, tokyo, customCity],
        currentCityIndex: 1,
        customCities: const [customCity],
        settings: const BackupSettings(
          themeMode: ThemeMode.dark,
          useCustomColor: true,
          colorIndex: 2,
          use24hr: false,
          showSeconds: false,
          showSecondsLocal: true,
          showMoreInfo: false,
          showSunTimes: false,
          showMoonPhase: false,
          showTimeDiff: false,
          showCalendarWeek: false,
          showUtcOffset: true,
          showIanaZone: true,
          showDayOfYear: true,
          showCoordinates: true,
          useFahrenheit: true,
          homeOverview: true,
          wttrServer: 'https://weather.example.org',
          widgetOpacity: 0.65,
          widgetLayout: 'compact',
        ),
      );

  test('round-trips through JSON without losing data', () {
    final original = sampleBackup();
    final encoded = original.toJsonString();
    final decoded = AppBackup.fromJsonString(encoded);

    expect(decoded.schemaVersion, AppBackup.currentSchemaVersion);
    expect(decoded.appVersion, '1.14.0');
    expect(decoded.exportedAt, DateTime.utc(2026, 12, 14, 10, 30));
    expect(decoded.favorites, [City.berlin, tokyo, customCity]);
    expect(decoded.currentCityIndex, 1);
    expect(decoded.customCities, [customCity]);

    expect(decoded.settings.themeMode, ThemeMode.dark);
    expect(decoded.settings.useCustomColor, isTrue);
    expect(decoded.settings.colorIndex, 2);
    expect(decoded.settings.use24hr, isFalse);
    expect(decoded.settings.showSeconds, isFalse);
    expect(decoded.settings.showSecondsLocal, isTrue);
    expect(decoded.settings.showMoreInfo, isFalse);
    expect(decoded.settings.showSunTimes, isFalse);
    expect(decoded.settings.showMoonPhase, isFalse);
    expect(decoded.settings.showTimeDiff, isFalse);
    expect(decoded.settings.showCalendarWeek, isFalse);
    expect(decoded.settings.showUtcOffset, isTrue);
    expect(decoded.settings.showIanaZone, isTrue);
    expect(decoded.settings.showDayOfYear, isTrue);
    expect(decoded.settings.showCoordinates, isTrue);
    expect(decoded.settings.useFahrenheit, isTrue);
    expect(decoded.settings.homeOverview, isTrue);
    expect(decoded.settings.wttrServer, 'https://weather.example.org');
    expect(decoded.settings.widgetOpacity, 0.65);
    expect(decoded.settings.widgetLayout, 'compact');
  });

  test('ignores unknown keys for forward compatibility', () {
    final json = sampleBackup().toJson();
    json['futureRootField'] = {'enabled': true};
    (json['data'] as Map<String, dynamic>)['groups'] = ['Work', 'Family'];
    ((json['data'] as Map<String, dynamic>)['settings']
        as Map<String, dynamic>)['analogClock'] = true;

    final decoded = AppBackup.fromJsonString(jsonEncode(json));
    expect(decoded.favorites.length, 3);
    expect(decoded.settings.themeMode, ThemeMode.dark);
  });

  test('fills missing optional fields with defaults', () {
    final minimal = {
      'format': AppBackup.formatId,
      'schemaVersion': 1,
      'data': {
        'favorites': [City.berlin.toJson()],
      },
    };

    final decoded = AppBackup.fromJson(minimal);
    expect(decoded.favorites, [City.berlin]);
    expect(decoded.currentCityIndex, 0);
    expect(decoded.customCities, isEmpty);
    expect(decoded.settings.themeMode, ThemeMode.system);
    expect(decoded.settings.use24hr, isTrue);
    expect(decoded.settings.showSunTimes, isTrue);
    expect(decoded.settings.showMoonPhase, isTrue);
    expect(decoded.settings.showTimeDiff, isTrue);
    expect(decoded.settings.showCalendarWeek, isTrue);
    expect(decoded.settings.showUtcOffset, isFalse);
    expect(decoded.settings.showIanaZone, isFalse);
    expect(decoded.settings.showDayOfYear, isFalse);
    expect(decoded.settings.showCoordinates, isFalse);
    expect(decoded.settings.wttrServer, SettingsProvider.defaultWttrServer);
    expect(decoded.settings.widgetOpacity, 0.8);
    expect(decoded.settings.widgetLayout, 'detailed');
  });

  test('sanitizes out-of-range values and deduplicates favorites', () {
    final raw = {
      'format': AppBackup.formatId,
      'schemaVersion': 1,
      'data': {
        'favorites': [
          {...City.berlin.toJson(), 'flag': 'de.png'},
          City.berlin.toJson(),
        ],
        'currentCityIndex': 99,
        'settings': {
          'themeMode': 'unknown',
          'colorIndex': 999,
          'wttrServer': 'not-a-valid-url',
          'widget': {
            'opacity': 5.0,
            'layout': 'huge',
          },
        },
      },
    };

    final decoded = AppBackup.fromJson(raw);
    expect(decoded.favorites.length, 1);
    expect(decoded.favorites.first.flag, 'de.webp');
    expect(decoded.currentCityIndex, 0);
    expect(decoded.settings.themeMode, ThemeMode.system);
    expect(decoded.settings.colorIndex, SettingsProvider.defaultColorIndex);
    expect(decoded.settings.wttrServer, SettingsProvider.defaultWttrServer);
    expect(decoded.settings.widgetOpacity, 1.0);
    expect(decoded.settings.widgetLayout, 'detailed');
  });

  test('accepts local, LAN and IPv6 wttrServer URLs and rejects invalid ones',
      () {
    for (final valid in [
      'http://localhost:8002',
      'http://wttr:8002',
      'http://[::1]:8002',
      'https://example.org:65535',
    ]) {
      final settings = BackupSettings.fromJson({'wttrServer': valid});
      expect(settings.wttrServer, valid, reason: valid);
    }

    for (final invalid in [
      'https://${'a' * 2048}.org',
      'http://example.org:0',
      'http://example.org:65536',
      'http://example.org:99999',
      'ftp://wttr.in',
      'https://',
      'http://a b',
      'wttr.in',
      'http://user:pass@example.org',
      'https://wttr.in/',
    ]) {
      final settings = BackupSettings.fromJson({'wttrServer': invalid});
      expect(settings.wttrServer, SettingsProvider.defaultWttrServer,
          reason: invalid);
    }

    expect(
      BackupSettings.fromJson({
        'widget': {'opacity': double.nan},
      }).widgetOpacity,
      0.8,
    );
  });

  test('rejects invalid JSON and non-object roots', () {
    expect(
      () => AppBackup.fromJsonString('{broken'),
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.invalidJson),
      ),
    );
    expect(
      () => AppBackup.fromJsonString('[1, 2, 3]'),
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.invalidJson),
      ),
    );
  });

  test('rejects wrong format or empty favorites', () {
    expect(
      () => AppBackup.fromJson({'format': 'other.app', 'schemaVersion': 1}),
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.invalidFormat),
      ),
    );
    expect(
      () => AppBackup.fromJson({
        'format': AppBackup.formatId,
        'schemaVersion': 1,
        'data': {'favorites': []},
      }),
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.invalidFormat),
      ),
    );
  });

  test('rejects newer unsupported schema versions with version number', () {
    expect(
      () => AppBackup.fromJson({
        'format': AppBackup.formatId,
        'schemaVersion': AppBackup.currentSchemaVersion + 1,
        'data': {
          'favorites': [City.berlin.toJson()],
        },
      }),
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.unsupportedVersion)
            .having(
              (e) => e.schemaVersion,
              'schemaVersion',
              AppBackup.currentSchemaVersion + 1,
            ),
      ),
    );
  });

  test('generates a cross-platform date-based file name', () {
    final backup = sampleBackup();
    expect(
      backup.suggestedFileName,
      matches(RegExp(r'^world-clock-backup-\d{4}-\d{2}-\d{2}\.json$')),
    );
  });

  // The app keeps such cities as well and shows them in UTC, so one of them
  // must not make the export of everything else unreadable.
  test('keeps a city in an unknown time zone', () {
    final decoded = AppBackup.fromJson({
      'format': AppBackup.formatId,
      'schemaVersion': 1,
      'data': {
        'favorites': [
          City.berlin.toJson(),
          {...City.berlin.toJson(), 'timeZone': 'Europe/Kyiv'},
        ],
      },
    });
    expect(
      decoded.favorites.map((city) => city.timeZone),
      ['Europe/Berlin', 'Europe/Kyiv'],
    );
  });

  test('reads its own export of a custom city without a country or flag', () {
    // As the dialog of version 1.10 and older could save it.
    const city = City(
      name: 'Home',
      country: '',
      timeZone: 'Europe/Berlin',
      flag: '',
      utc: '+02:00',
      weatherZone: 'Home',
      isCustom: true,
    );
    final backup = AppBackup(
      appVersion: '1.14.0',
      exportedAt: DateTime.utc(2026, 12, 14),
      favorites: const [city],
      currentCityIndex: 0,
      customCities: const [city],
      settings: const BackupSettings(),
    );
    final decoded = AppBackup.fromJsonString(backup.toJsonString());
    expect(decoded.favorites, [city]);
    expect(decoded.customCities, [city]);
  });

  test('rejects a city without a name, time zone or weather place', () {
    for (final field in ['name', 'timeZone', 'utc', 'weatherZone']) {
      expect(
        () => AppBackup.fromJson({
          'format': AppBackup.formatId,
          'schemaVersion': 1,
          'data': {
            'favorites': [
              {...City.berlin.toJson(), field: ''},
            ],
          },
        }),
        throwsA(
          isA<BackupException>()
              .having((e) => e.error, 'error', BackupError.invalidFormat),
        ),
        reason: field,
      );
    }
  });

  Map<String, Object?> withData(Map<String, Object?> data) => {
        'format': AppBackup.formatId,
        'schemaVersion': 1,
        'data': data,
      };
  final isInvalid = throwsA(isA<BackupException>()
      .having((e) => e.error, 'error', BackupError.invalidFormat));

  test('rejects endless names and lists', () {
    final endless = 'x' * 1000;
    for (final city in [
      {...City.berlin.toJson(), 'name': endless},
      {...City.berlin.toJson(), 'name': ' '},
      {...City.berlin.toJson(), 'label': endless},
      {...City.berlin.toJson(), 'label': 7},
    ]) {
      expect(() => AppBackup.fromJson(withData({'favorites': [city]})),
          isInvalid);
    }
    expect(
        () => AppBackup.fromJson(withData({
              'favorites': List.filled(20000, City.berlin.toJson()),
            })),
        isInvalid);
  });

  test('a blank name of the user is none', () {
    final backup = AppBackup.fromJson(withData({
      'favorites': [
        {...City.berlin.toJson(), 'label': ' '},
      ],
    }));

    expect(backup.favorites.single.label, isNull);
  });

  test('only custom cities become custom cities', () {
    final custom =
        City.fromJson({...City.berlin.toJson(), 'isCustom': true});
    final backup = AppBackup.fromJson(withData({
      'favorites': [City.berlin.toJson()],
      'customCities': [City.berlin.toJson(), custom.toJson()],
    }));

    expect(backup.customCities, [custom]);
  });

  test('opens the same city although doubles before it are dropped', () {
    final cities = [
      for (final name in ['A', 'A', 'B', 'C'])
        {...City.berlin.toJson(), 'name': name},
    ];
    for (final (index, name) in ['A', 'A', 'B', 'C'].indexed) {
      final backup = AppBackup.fromJson(
          withData({'favorites': cities, 'currentCityIndex': index}));

      expect(backup.favorites, hasLength(3));
      expect(backup.favorites[backup.currentCityIndex].name, name);
    }
  });

  test('rejects flag paths with path traversal or separators', () {
    for (final badFlag in ['../secret.webp', 'sub/de.webp', r'sub\de.webp']) {
      expect(
        () => AppBackup.fromJson({
          'format': AppBackup.formatId,
          'schemaVersion': 1,
          'data': {
            'favorites': [
              {...City.berlin.toJson(), 'flag': badFlag},
            ],
          },
        }),
        throwsA(
          isA<BackupException>()
              .having((e) => e.error, 'error', BackupError.invalidFormat),
        ),
        reason: badFlag,
      );
    }
  });

  test('rejects out-of-range or non-finite coordinates', () {
    for (final coords in [
      {'latitude': 95, 'longitude': 13.4},
      {'latitude': -91, 'longitude': 13.4},
      {'latitude': 52.5, 'longitude': 185},
      {'latitude': 52.5, 'longitude': -185},
      {'latitude': double.nan, 'longitude': 13.4},
    ]) {
      expect(
        () => AppBackup.fromJson({
          'format': AppBackup.formatId,
          'schemaVersion': 1,
          'data': {
            'favorites': [
              {...City.berlin.toJson(), ...coords},
            ],
          },
        }),
        throwsA(
          isA<BackupException>()
              .having((e) => e.error, 'error', BackupError.invalidFormat),
        ),
        reason: coords.toString(),
      );
    }
  });

  test('adds favorite custom cities missing from customCities without duplicates', () {
    const secondCustom = City(
      name: 'Second Village',
      country: 'Germany',
      timeZone: 'Europe/Berlin',
      flag: 'de.webp',
      utc: '+01:00',
      weatherZone: 'Second Village',
      isCustom: true,
    );

    final decoded = AppBackup.fromJson({
      'format': AppBackup.formatId,
      'schemaVersion': 1,
      'data': {
        'favorites': [
          City.berlin.toJson(),
          customCity.toJson(),
          secondCustom.toJson(),
        ],
        'customCities': [secondCustom.toJson()],
      },
    });

    expect(decoded.customCities, [secondCustom, customCity]);

    final minimalDecoded = AppBackup.fromJson({
      'format': AppBackup.formatId,
      'schemaVersion': 1,
      'data': {
        'favorites': [customCity.toJson()],
      },
    });

    expect(minimalDecoded.customCities, [customCity]);
  });
}
