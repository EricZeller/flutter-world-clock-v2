import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_platform_interface.dart';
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
      now: DateTime(2026, 12, 14, 12),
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

  test('restores the names the user gave cities', () async {
    final cities = CityRepository();
    final settings = SettingsProvider();
    await cities.saveFavorites([City.berlin.withLabel('Oma')]);
    final service = BackupService(appVersionLoader: () async => '1.15.0');
    final backup =
        await service.createBackup(cities: cities, settings: settings);
    SharedPreferences.setMockInitialValues({});

    await service.restoreBackup(
      backup: AppBackup.fromJsonString(backup.toJsonString()),
      cities: cities,
      settings: settings,
    );

    expect((await cities.loadFavorites()).single.label, 'Oma');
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

  group('restore', () {
    AppBackup backup({
      List<City> favorites = const [City.berlin],
      int currentCityIndex = 0,
      BackupSettings settings = const BackupSettings(),
    }) =>
        AppBackup(
          appVersion: '1.14.0',
          exportedAt: DateTime.utc(2026, 12, 14),
          favorites: favorites,
          currentCityIndex: currentCityIndex,
          customCities: const [],
          settings: settings,
        );

    test('the restored settings survive a restart', () async {
      const restored = BackupSettings(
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
      );
      await BackupService().restoreBackup(
        backup: backup(settings: restored),
        cities: CityRepository(),
        settings: SettingsProvider(),
      );

      final afterRestart = SettingsProvider();
      await afterRestart.load();
      expect(
        BackupSettings.fromProvider(afterRestart).toJson(),
        restored.toJson(),
      );
    });

    test('a widget lets go of a custom city the backup does not have',
        () async {
      final repository = CityRepository();
      await repository.saveCustomCities([customCity]);
      await repository.saveWidgetCity(7, customCity);
      await repository.saveWidgetCity(8, City.berlin);
      await BackupService().restoreBackup(
        backup: backup(),
        cities: repository,
        settings: SettingsProvider(),
      );
      expect((await repository.loadWidgetCities()).keys, [8]);
    });

    test('opens the city that was shown when cities before it become one',
        () async {
      // Berlin twice: once as bundled, once as an older version stored it.
      final repository = _MergingRepository();
      const newYork = City(
        name: 'New York',
        country: 'United States',
        timeZone: 'America/New_York',
        flag: 'us.webp',
        utc: '-04:00',
        weatherZone: 'New York',
      );
      const paris = City(
        name: 'Paris',
        country: 'France',
        timeZone: 'Europe/Paris',
        flag: 'fr.webp',
        utc: '+02:00',
        weatherZone: 'Paris',
      );
      await BackupService().restoreBackup(
        backup: backup(
          favorites: const [
            City.berlin,
            _MergingRepository.oldBerlin,
            newYork,
            paris,
          ],
          currentCityIndex: 2,
        ),
        cities: repository,
        settings: SettingsProvider(),
      );
      expect(await repository.loadFavorites(), [City.berlin, newYork, paris]);
      expect(await repository.loadCurrentIndex(), 1);
    });

    test('on a full disk fails and leaves the cities as they were', () async {
      final store = _DiskStore();
      SharedPreferencesStorePlatform.instance = store;
      final repository = CityRepository();
      await repository.saveCustomCities([customCity]);
      await repository.saveFavorites([customCity, City.berlin]);

      for (final failing in [
        CityRepository.favoritesKey,
        CityRepository.customCitiesKey,
      ]) {
        store.failing = 'flutter.$failing';
        await expectLater(
          BackupService().restoreBackup(
            backup: backup(),
            cities: repository,
            settings: SettingsProvider(),
          ),
          throwsException,
          reason: failing,
        );
        // Also after a widget sync, which reads them from the platform again.
        await (await SharedPreferences.getInstance()).reload();
        expect(await repository.loadFavorites(), [customCity, City.berlin]);
        expect(await repository.loadSelectedCity(), customCity);
        expect(await repository.loadCustomCities(), [customCity]);
      }
    });

    test('fails when a setting could not be stored and rolls back everything',
        () async {
      final store = _DiskStore();
      SharedPreferencesStorePlatform.instance = store;
      final repository = CityRepository();
      final settings = SettingsProvider();
      await settings.load();
      await settings.setThemeMode(ThemeMode.light);
      await settings.setUseFahrenheit(true);
      await settings.setWidgetLayout('compact');
      await repository.saveCustomCities([customCity]);
      await repository.saveFavorites([customCity, City.berlin]);
      await repository.saveCurrentIndex(1);
      await repository.saveWidgetCity(7, customCity);

      var notifications = 0;
      settings.addListener(() => notifications++);

      const newSettings = BackupSettings(
        themeMode: ThemeMode.dark,
        useFahrenheit: false,
        widgetLayout: 'detailed',
      );

      for (final failing in [
        CityRepository.currentIndexKey,
        PrefKeys.themeMode,
        PrefKeys.useFahrenheit,
        PrefKeys.widgetLayout,
      ]) {
        store.failing = 'flutter.$failing';
        await expectLater(
          BackupService().restoreBackup(
            backup: backup(settings: newSettings),
            cities: repository,
            settings: settings,
          ),
          throwsException,
          reason: failing,
        );
        expect(notifications, 0, reason: failing);
        expect(settings.themeMode, ThemeMode.light, reason: failing);
        expect(settings.useFahrenheit, isTrue, reason: failing);
        expect(settings.widgetLayout, 'compact', reason: failing);

        store.failing = null;
        await (await SharedPreferences.getInstance()).reload();
        expect(await repository.loadFavorites(), [customCity, City.berlin],
            reason: failing);
        expect(await repository.loadCustomCities(), [customCity],
            reason: failing);
        expect(await repository.loadCurrentIndex(), 1, reason: failing);
        expect(await repository.loadWidgetCities(), {7: customCity},
            reason: failing);
        final reloaded = SettingsProvider();
        await reloaded.load();
        expect(reloaded.themeMode, ThemeMode.light, reason: failing);
        expect(reloaded.useFahrenheit, isTrue, reason: failing);
        expect(reloaded.widgetLayout, 'compact', reason: failing);
      }
    });
  });

  group('an export that never finished', () {
    final backup = AppBackup(
      appVersion: '1.14.0',
      exportedAt: DateTime.utc(2026, 12, 14),
      favorites: const [City.berlin],
      currentCityIndex: 0,
      customCities: const [],
      settings: const BackupSettings(),
    );

    test('is reported once', () async {
      // The app is ended while the dialog is open: the call never returns.
      BackupService(
        saveFile: ({required fileName, required bytes, dialogTitle}) =>
            Completer<bool>().future,
      ).exportBackup(backup);
      await pumpEventQueue();

      expect(await BackupService.takeInterruptedExport(), isTrue);
      expect(await BackupService.takeInterruptedExport(), isFalse);
    });

    test('is not reported after a finished, canceled or failed one', () async {
      Future<bool> export(Future<bool> Function() save) => BackupService(
            saveFile: ({required fileName, required bytes, dialogTitle}) =>
                save(),
          ).exportBackup(backup);

      expect(await export(() async => true), isTrue);
      expect(await BackupService.takeInterruptedExport(), isFalse);
      expect(await export(() async => false), isFalse);
      expect(await BackupService.takeInterruptedExport(), isFalse);
      await expectLater(
        export(() async => throw const FormatException()),
        throwsFormatException,
      );
      expect(await BackupService.takeInterruptedExport(), isFalse);
    });

    test('ignores a wrong stored value type', () async {
      SharedPreferences.setMockInitialValues({
        BackupService.exportPendingKey: 'true',
      });
      expect(await BackupService.takeInterruptedExport(), isFalse);
    });
  });
}

/// Tells that [failing] could not be written, but keeps the new value in
/// memory, as Android, Windows and Linux do.
class _DiskStore extends InMemorySharedPreferencesStore {
  _DiskStore() : super.empty();

  String? failing;

  @override
  Future<bool> setValue(String valueType, String key, Object value) async {
    await super.setValue(valueType, key, value);
    return key != failing;
  }
}

/// Resolves [oldBerlin] to the bundled Berlin.
class _MergingRepository extends CityRepository {
  static const oldBerlin = City(
    name: 'Berlin (old)',
    country: 'Germany',
    timeZone: 'Europe/Berlin',
    flag: 'de.webp',
    utc: '+01:00',
    weatherZone: 'Berlin',
  );

  @override
  Future<List<City>> loadBundledCities() async => const [City.berlin];

  @override
  Future<List<City>> resolveCities(Iterable<City> cities) =>
      super.resolveCities(
        cities.map((city) => city == oldBerlin ? City.berlin : city),
      );
}
