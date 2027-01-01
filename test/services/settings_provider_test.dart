import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_platform_interface.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

void main() {
  group('SettingsProvider', () {
    setUp(() => SharedPreferences.setMockInitialValues({}));

    test('has sensible defaults without stored values', () async {
      final settings = SettingsProvider();
      await settings.load();

      expect(settings.themeMode, ThemeMode.system);
      expect(settings.use24hr, isTrue);
      expect(settings.showSeconds, isTrue);
      expect(settings.showSecondsLocal, isFalse);
      expect(settings.showMoreInfo, isTrue);
      expect(settings.useFahrenheit, isFalse);
      expect(settings.useCustomColor, isFalse);
      expect(settings.customColor.toARGB32(), Colors.indigo.toARGB32());
      expect(settings.colorIndex, 4);
      expect(settings.wttrServer, 'https://wttr.in');
      expect(settings.widgetOpacity, 0.8);
      expect(settings.widgetLayout, 'detailed');
      expect(settings.homeOverview, isFalse);
    });

    test('loads values stored by previous app versions', () async {
      SharedPreferences.setMockInitialValues({
        'themeMode': 'Dark',
        'use24hr': false,
        'showSeconds': false,
        'showSecondsLocal': true,
        'spMoreInfo': false,
        'useFahrenheit': true,
        'useCustomColor': true,
        'customColor': Colors.red.toARGB32(),
        'colorIndex': 0,
        'wttrServer': 'https://example.org',
        'widgetOpacity': 0.5,
        'widgetLayout': 'compact',
      });

      final settings = SettingsProvider();
      await settings.load();

      expect(settings.themeMode, ThemeMode.dark);
      expect(settings.use24hr, isFalse);
      expect(settings.showSeconds, isFalse);
      expect(settings.showSecondsLocal, isTrue);
      expect(settings.showMoreInfo, isFalse);
      expect(settings.useFahrenheit, isTrue);
      expect(settings.useCustomColor, isTrue);
      expect(settings.customColor.toARGB32(), Colors.red.toARGB32());
      expect(settings.colorIndex, 0);
      expect(settings.wttrServer, 'https://example.org');
      expect(settings.widgetOpacity, 0.5);
      expect(settings.widgetLayout, 'compact');
    });

    test('falls back to defaults for invalid stored values', () async {
      SharedPreferences.setMockInitialValues({
        'themeMode': 'Purple',
        'colorIndex': 99,
        'wttrServer': 'ftp://evil.example',
        'widgetOpacity': 5.0,
        'widgetLayout': 'giant',
      });

      final settings = SettingsProvider();
      await settings.load();

      expect(settings.themeMode, ThemeMode.system);
      expect(settings.colorIndex, SettingsProvider.defaultColorIndex);
      expect(settings.wttrServer, SettingsProvider.defaultWttrServer);
      expect(settings.widgetOpacity, 1.0);
      expect(settings.widgetLayout, 'detailed');

      SharedPreferences.setMockInitialValues({
        'widgetOpacity': 0.0,
      });
      await settings.load();
      expect(settings.widgetOpacity, SettingsProvider.minWidgetOpacity);
    });

    test('leaves out values of another type', () async {
      SharedPreferences.setMockInitialValues({
        PrefKeys.use24hr: 'no',
        PrefKeys.colorIndex: 'red',
        PrefKeys.widgetOpacity: true,
        PrefKeys.themeMode: 3,
        PrefKeys.useFahrenheit: true,
      });
      final settings = SettingsProvider();

      await settings.load();

      expect(settings.use24hr, isTrue);
      expect(settings.colorIndex, SettingsProvider.defaultColorIndex);
      expect(settings.widgetOpacity, 0.8);
      expect(settings.themeMode, ThemeMode.system);
      expect(settings.useFahrenheit, isTrue, reason: 'the others are read');
    });

    test('setters notify listeners and persist values', () async {
      final settings = SettingsProvider();
      await settings.load();
      var notifications = 0;
      settings.addListener(() => notifications++);

      await settings.setThemeMode(ThemeMode.light);
      await settings.setUse24hr(false);
      await settings.setShowSeconds(false);
      await settings.setShowSecondsLocal(true);
      await settings.setShowMoreInfo(false);
      await settings.setUseFahrenheit(true);
      await settings.setUseCustomColor(true);
      await settings.setColorIndex(9);
      await settings.setWttrServer('https://example.org');
      await settings.setWidgetOpacity(0.3);
      await settings.setWidgetLayout('compact');

      expect(notifications, 11);
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getString('themeMode'), 'Light');
      expect(prefs.getBool('use24hr'), isFalse);
      expect(prefs.getBool('showSeconds'), isFalse);
      expect(prefs.getBool('showSecondsLocal'), isTrue);
      expect(prefs.getBool('spMoreInfo'), isFalse);
      expect(prefs.getBool('useFahrenheit'), isTrue);
      expect(prefs.getBool('useCustomColor'), isTrue);
      expect(prefs.getInt('colorIndex'), 9);
      expect(prefs.getInt('customColor'), materialColors[9].toARGB32());
      expect(prefs.getString('wttrServer'), 'https://example.org');
      expect(prefs.getDouble('widgetOpacity'), 0.3);
      expect(prefs.getString('widgetLayout'), 'compact');
    });

    test('stored values survive a reload', () async {
      final settings = SettingsProvider();
      await settings.load();
      await settings.setThemeMode(ThemeMode.dark);
      await settings.setColorIndex(2);

      final reloaded = SettingsProvider();
      await reloaded.load();

      expect(reloaded.themeMode, ThemeMode.dark);
      expect(reloaded.colorIndex, 2);
      expect(reloaded.customColor.toARGB32(), materialColors[2].toARGB32());
    });

    test('applyBackup rolls back preferences and keeps state on write failure',
        () async {
      final store = _FailingStore();
      SharedPreferencesStorePlatform.instance = store;
      final settings = SettingsProvider();
      await settings.load();
      await settings.setThemeMode(ThemeMode.light);
      await settings.setUseFahrenheit(true);
      await settings.setWttrServer('http://localhost:8002');

      var notifications = 0;
      settings.addListener(() => notifications++);

      store.failing = 'flutter.${PrefKeys.widgetLayout}';
      final ok = await settings.applyBackup(
        const BackupSettings(
          themeMode: ThemeMode.dark,
          useFahrenheit: false,
          wttrServer: 'https://example.org',
          widgetLayout: 'compact',
        ),
      );

      expect(ok, isFalse);
      expect(notifications, 0);
      expect(settings.themeMode, ThemeMode.light);
      expect(settings.useFahrenheit, isTrue);
      expect(settings.wttrServer, 'http://localhost:8002');
      expect(settings.widgetLayout, 'detailed');

      store.failing = null;
      await (await SharedPreferences.getInstance()).reload();
      final reloaded = SettingsProvider();
      await reloaded.load();
      expect(reloaded.themeMode, ThemeMode.light);
      expect(reloaded.useFahrenheit, isTrue);
      expect(reloaded.wttrServer, 'http://localhost:8002');
      expect(reloaded.widgetLayout, 'detailed');
    });
  });
}

class _FailingStore extends InMemorySharedPreferencesStore {
  _FailingStore() : super.empty();

  String? failing;

  @override
  Future<bool> setValue(String valueType, String key, Object value) async {
    await super.setValue(valueType, key, value);
    return key != failing;
  }
}
