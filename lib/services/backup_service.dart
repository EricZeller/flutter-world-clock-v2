import 'dart:convert';
import 'dart:typed_data';

import 'package:file_picker/file_picker.dart';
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
  }) {
    final bytes = Uint8List.fromList(utf8.encode(backup.toJsonString()));
    return _saveFile(
      fileName: backup.suggestedFileName,
      bytes: bytes,
      dialogTitle: dialogTitle,
    );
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
  /// the home screen widgets.
  Future<void> restoreBackup({
    required AppBackup backup,
    required CityRepository cities,
    required SettingsProvider settings,
  }) async {
    final resolvedFavorites = await cities.resolveCities(backup.favorites);
    final index = backup.currentCityIndex.clamp(
      0,
      resolvedFavorites.length - 1,
    );

    await cities.saveCustomCities(backup.customCities);
    await cities.saveFavorites(resolvedFavorites);
    await cities.saveCurrentIndex(index);
    await settings.applyBackup(backup.settings);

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
      type: FileType.custom,
      allowedExtensions: ['json'],
    );
    if (file == null) return null;
    final length = await file.length();
    if (length != null && length > maxBackupBytes) {
      throw const BackupException(
        BackupError.invalidFormat,
        details: 'Backup file is too large.',
      );
    }
    return file.readAsBytes();
  }
}
