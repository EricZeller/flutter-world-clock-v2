import 'dart:convert';
import 'dart:typed_data';

import 'package:file_picker/file_picker.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/pages/about.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_service.dart';
import 'package:world_clock_v2/services/settings_provider.dart';

typedef BackupFileSaver = Future<bool> Function({
  required String fileName,
  required Uint8List bytes,
  String? dialogTitle,
});

typedef BackupFileReader = Future<Uint8List?> Function({String? dialogTitle});

/// Creates, exports, imports and restores [AppBackup] files.
class BackupService {
  static const maxBackupBytes = 5 * 1024 * 1024;

  /// Stored while the save dialog is open.
  static const exportPendingKey = 'backupExportPending';

  BackupService({
    BackupFileSaver? saveFile,
    BackupFileReader? readFile,
    Future<String> Function()? appVersionLoader,
  })  : _saveFile = saveFile ?? _defaultSaveFile,
        _readFile = readFile ?? _defaultReadFile,
        _appVersionLoader = appVersionLoader ?? getAppVersion;

  final BackupFileSaver _saveFile;
  final BackupFileReader _readFile;
  final Future<String> Function() _appVersionLoader;

  /// Collects the current favorites, custom cities and settings into a
  /// versioned [AppBackup] snapshot.
  Future<AppBackup> createBackup({
    required CityRepository cities,
    required SettingsProvider settings,
    DateTime? now,
  }) async {
    final favorites = await cities.loadFavorites();
    final currentIndex = await cities.loadCurrentIndex();
    final customCities = await cities.loadCustomCities();

    String appVersion;
    try {
      appVersion = await _appVersionLoader();
    } catch (_) {
      appVersion = '';
    }

    return AppBackup(
      appVersion: appVersion,
      exportedAt: (now ?? DateTime.now()).toUtc(),
      favorites: favorites,
      currentCityIndex: currentIndex.clamp(0, favorites.length - 1),
      customCities: customCities,
      settings: BackupSettings.fromProvider(settings),
    );
  }

  /// Opens the native save dialog and writes [backup] as pretty-printed UTF-8
  /// JSON. Returns `false` if the user canceled the dialog.
  Future<bool> exportBackup(
    AppBackup backup, {
    String? dialogTitle,
  }) async {
    final bytes = Uint8List.fromList(utf8.encode(backup.toJsonString()));
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(exportPendingKey, true);
    try {
      return await _saveFile(
        fileName: backup.suggestedFileName,
        bytes: bytes,
        dialogTitle: dialogTitle,
      );
    } finally {
      await prefs.remove(exportPendingKey);
    }
  }

  /// Whether the app was ended while the save dialog of an export was open,
  /// as Android does when it needs the memory. The dialog has created the
  /// file by then, but nothing is written to it. Reported only once.
  static Future<bool> takeInterruptedExport() async {
    final prefs = await SharedPreferences.getInstance();
    if (prefs.get(exportPendingKey) != true) return false;
    await prefs.remove(exportPendingKey);
    return true;
  }

  /// Opens the native file picker, reads the selected `.json` file and parses
  /// it into an [AppBackup]. Returns `null` if the user canceled the dialog.
  /// Throws [BackupException] if the file is not a valid or supported backup.
  Future<AppBackup?> pickBackup({String? dialogTitle}) async {
    final bytes = await _readFile(dialogTitle: dialogTitle);
    if (bytes == null) return null;
    if (bytes.length > maxBackupBytes) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Backup file is too large.',
      );
    }

    final String content;
    try {
      content = utf8.decode(bytes);
    } on FormatException catch (e) {
      throw BackupException(BackupError.invalidJson, details: e.message);
    }
    return AppBackup.fromJsonString(content);
  }

  /// Persists all data from [backup] into [cities] and [settings] and updates
  /// the home screen widgets. Throws if the platform could not store it.
  Future<void> restoreBackup({
    required AppBackup backup,
    required CityRepository cities,
    required SettingsProvider settings,
  }) async {
    final resolvedFavorites = await cities.resolveCities(backup.favorites);
    // Two cities of the backup can become the same bundled one, which moves
    // those behind them.
    final [current] = await cities.resolveCities([
      backup.favorites[backup.currentCityIndex],
    ]);
    final index = resolvedFavorites.indexOf(current);

    final previousFavorites = await cities.loadFavorites();
    final previousCustomCities = await cities.loadCustomCities();
    final previousIndex = await cities.loadCurrentIndex();

    Future<void> rollbackCities({bool includeIndex = false}) async {
      // The platform keeps in memory what it could not store and would store
      // it along with the next change.
      try {
        await cities.saveFavorites(previousFavorites);
      } catch (_) {}
      try {
        await cities.saveCustomCities(previousCustomCities);
      } catch (_) {}
      if (includeIndex) {
        try {
          await cities.saveCurrentIndex(previousIndex);
        } catch (_) {}
      }
    }

    var citiesSaved = false;
    try {
      citiesSaved = await cities.saveFavorites(resolvedFavorites) &&
          await cities.saveCustomCities(backup.customCities);
    } catch (_) {
      await rollbackCities();
      rethrow;
    }
    if (!citiesSaved) {
      await rollbackCities();
      throw Exception('The cities of the backup could not be stored.');
    }

    var settingsSaved = false;
    try {
      settingsSaved = await cities.saveCurrentIndex(index) &&
          await settings.applyBackup(backup.settings);
    } catch (_) {
      await rollbackCities(includeIndex: true);
      rethrow;
    }
    if (!settingsSaved) {
      await rollbackCities(includeIndex: true);
      throw Exception('The settings of the backup could not be stored.');
    }

    // Widgets let go of a custom city that is gone, as when it is deleted.
    for (final city in previousCustomCities) {
      if (!backup.customCities.contains(city)) {
        await cities.replaceWidgetCity(city, null);
      }
    }

    HomeWidgetService.updateTimeFormat(backup.settings.use24hr);
    HomeWidgetService.updateAppearance(
      opacity: backup.settings.widgetOpacity,
      layout: backup.settings.widgetLayout,
    );
  }

  static Future<bool> _defaultSaveFile({
    required String fileName,
    required Uint8List bytes,
    String? dialogTitle,
  }) async {
    final uri = await FilePicker.saveFile(
      fileName: fileName,
      bytes: bytes,
      mimeType: 'application/json',
      dialogTitle: dialogTitle,
      darwinOptions: const DarwinOptions(saveExtensions: ['json']),
      windowsOptions: const WindowsOptions(saveExtensions: ['json']),
      linuxOptions: const LinuxOptions(saveExtensions: ['json']),
    );
    return uri != null;
  }

  static Future<Uint8List?> _defaultReadFile({String? dialogTitle}) async {
    final file = await FilePicker.pickFile(
      dialogTitle: dialogTitle,
      // Not only `.json`: the file may have lost its ending, or come from an
      // app that does not name its type. What is no backup is rejected.
      type: FileType.any,
    );
    if (file == null) return null;
    try {
      final length = await file.length();
      if (length != null && length > maxBackupBytes) {
        throw const BackupException(
          BackupError.invalidFormat,
          details: 'Backup file is too large.',
        );
      }
      return await file.readAsBytes();
    } finally {
      // Android hands over a copy, which would stay in the app's cache.
      try {
        await FilePicker.clearTemporaryFiles();
      } catch (_) {}
    }
  }
}
