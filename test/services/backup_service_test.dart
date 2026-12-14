import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/backup_service.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/settings_provider.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() => SharedPreferences.setMockInitialValues({}));

  const customCity = City(
    name: 'Testville',
    country: 'Germany',
    timeZone: 'Europe/Berlin',
    flag: 'de.webp',
    utc: '+01:00',
    weatherZone: 'Testville',
    isCustom: true,
  );

  test('exports and restores favorites, custom cities and settings', () async {
    Uint8List? writtenBytes;
    String? writtenFileName;

    final service = BackupService(
      appVersionLoader: () async => '1.14.0',
      saveFile: ({required fileName, required bytes, dialogTitle}) async {
        writtenFileName = fileName;
        writtenBytes = bytes;
        return true;
      },
      readFile: ({dialogTitle}) async => writtenBytes,
    );

    final cities = CityRepository();
    final settings = SettingsProvider();
    await settings.load();
    await settings.setThemeMode(ThemeMode.dark);
    await settings.setUseFahrenheit(true);
    await settings.setUse24hr(false);
    await settings.setColorIndex(1);
    await settings.setUseCustomColor(true);
    await settings.setWttrServer('https://custom.example.org');
    await settings.setWidgetOpacity(0.5);
    await settings.setWidgetLayout('compact');
    await settings.setHomeOverview(true);

    await cities.saveCustomCities([customCity]);
    await cities.saveFavorites([City.berlin, customCity]);
    await cities.saveCurrentIndex(1);

    final backup = await service.createBackup(
      cities: cities,
      settings: settings,
      now: DateTime.utc(2026, 12, 14, 12),
    );
    final exported = await service.exportBackup(backup);

    expect(exported, isTrue);
    expect(writtenFileName, 'world-clock-backup-2026-12-14.json');
    expect(writtenBytes, isNotNull);

    // Wipe storage to simulate a fresh device.
    SharedPreferences.setMockInitialValues({});
    final freshSettings = SettingsProvider();
    await freshSettings.load();
    expect(freshSettings.themeMode, ThemeMode.system);
    expect(freshSettings.useFahrenheit, isFalse);

    final imported = await service.pickBackup();
    expect(imported, isNotNull);

    await service.restoreBackup(
      backup: imported!,
      cities: cities,
      settings: freshSettings,
    );

    expect(freshSettings.themeMode, ThemeMode.dark);
    expect(freshSettings.useFahrenheit, isTrue);
    expect(freshSettings.use24hr, isFalse);
    expect(freshSettings.useCustomColor, isTrue);
    expect(freshSettings.colorIndex, 1);
    expect(freshSettings.wttrServer, 'https://custom.example.org');
    expect(freshSettings.widgetOpacity, 0.5);
    expect(freshSettings.widgetLayout, 'compact');
    expect(freshSettings.homeOverview, isTrue);

    expect(await cities.loadCustomCities(), [customCity]);
    expect(await cities.loadFavorites(), [City.berlin, customCity]);
    expect(await cities.loadCurrentIndex(), 1);
  });

  test('returns null when user cancels file picker', () async {
    final service = BackupService(
      readFile: ({dialogTitle}) async => null,
    );
    expect(await service.pickBackup(), isNull);
  });

  test('throws invalidJson on non-UTF-8 file bytes', () async {
    final service = BackupService(
      readFile: ({dialogTitle}) async => Uint8List.fromList([0xFF, 0xFE, 0x00]),
    );
    expect(
      service.pickBackup,
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.invalidJson),
      ),
    );
  });

  test('resolves outdated bundled city metadata on restore', () async {
    const outdatedBerlin = City(
      name: 'Berlin',
      country: 'Germany',
      timeZone: 'Europe/Berlin',
      flag: 'de.png',
      utc: '+99:00',
      weatherZone: 'Berlin',
    );
    final backup = AppBackup(
      appVersion: '1.10.0',
      exportedAt: DateTime.utc(2026, 1, 1),
      favorites: const [outdatedBerlin],
      currentCityIndex: 0,
      customCities: const [],
      settings: const BackupSettings(),
    );

    final service = BackupService(
      readFile: ({dialogTitle}) async =>
          Uint8List.fromList(utf8.encode(backup.toJsonString())),
    );
    final cities = CityRepository();
    final settings = SettingsProvider();
    await settings.load();

    final parsed = await service.pickBackup();
    await service.restoreBackup(
      backup: parsed!,
      cities: cities,
      settings: settings,
    );

    final restored = await cities.loadFavorites();
    expect(restored.single.name, 'Berlin');
    expect(restored.single.flag, 'de.webp');
    expect(restored.single.utc, isNot('+99:00'));
  });

  test('rejects oversized backup payloads', () async {
    final service = BackupService(
      readFile: ({dialogTitle}) async =>
          Uint8List(BackupService.maxBackupBytes + 1),
    );
    expect(
      service.pickBackup,
      throwsA(
        isA<BackupException>()
            .having((e) => e.error, 'error', BackupError.invalidFormat),
      ),
    );
  });
}
