import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/settings/color_picker_tile.dart';
import 'package:world_clock_v2/pages/settings/settings_page.dart';
import 'package:world_clock_v2/pages/settings/wttr_server_tile.dart';
import 'package:world_clock_v2/services/backup_service.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

import '../helpers/fake_wttr.dart';
import '../helpers/test_app.dart';

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  Finder switchFor(String title) => find.descendant(
        of: find.widgetWithText(ListTile, title),
        matching: find.byType(Switch),
      );

  testWidgets('toggles update the settings immediately', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.tap(switchFor('24-hour clock'));
    await tester.tap(switchFor('Use °F'));
    await tester.pumpAndSettle();

    expect(settings.use24hr, isFalse);
    expect(settings.useFahrenheit, isTrue);
    final prefs = await SharedPreferences.getInstance();
    expect(prefs.getBool('use24hr'), isFalse);
  });

  testWidgets('tapping the text of a setting toggles it', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.tap(find.text('Use °F'));
    await tester.pumpAndSettle();

    expect(settings.useFahrenheit, isTrue);
  });

  testWidgets('screen readers hear each setting once', (tester) async {
    final semantics = tester.ensureSemantics();
    await pumpPage(tester, const SettingsPage(), settings: await loadSettings());

    final node = tester.getSemantics(find.widgetWithText(ListTile, 'Use °F'));
    expect(node.label, 'Use °F');
    final themeNode =
        tester.getSemantics(find.widgetWithText(ListTile, 'Default theme'));
    expect(themeNode.label, contains('Default theme'));
    expect(themeNode.label, contains('System'));
    semantics.dispose();
  });

  testWidgets('theme mode can be changed without restart', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.tap(find.text('System'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Dark').last);
    await tester.pumpAndSettle();

    expect(settings.themeMode, ThemeMode.dark);
  });

  testWidgets('shows the color picker only for custom colors',
      (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);
    expect(find.text('Select color'), findsNothing);

    await tester.tap(switchFor('Custom color'));
    await tester.pumpAndSettle();

    expect(settings.useCustomColor, isTrue);
    expect(find.text('Select color'), findsOneWidget);
    expect(find.byType(ColorPickerTile), findsOneWidget);

    await tester.tap(find.byType(DropdownButton<Color>));
    await tester.pumpAndSettle();
    await tester.tap(find.text(ColorPickerTile.colorName(materialColors[1])).last);
    await tester.pumpAndSettle();
    expect(settings.colorIndex, 1);
  });

  testWidgets('rejects an invalid wttr.in server', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.enterText(find.byType(TextField), 'not a url');
    await tester.pump();

    expect(find.text('Invalid URL'), findsOneWidget);
    expect(settings.wttrServer, 'https://wttr.in');
  });

  testWidgets('the icon that saves the server is readable', (tester) async {
    await pumpPage(tester, const SettingsPage(), settings: await loadSettings());

    final icon = tester.element(find.byIcon(Icons.save_outlined));
    expect(IconTheme.of(icon).color, Theme.of(icon).colorScheme.onPrimary);
  });

  testWidgets('saves a valid wttr.in server', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.enterText(find.byType(TextField), 'https://example.org');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();

    expect(settings.wttrServer, 'https://example.org');
    expect(find.text('URL saved'), findsOneWidget);
  });

  testWidgets('saves a server with a port and a space at the end',
      (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.enterText(
        find.byType(TextField), 'http://192.168.1.10:8002 ');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();

    expect(settings.wttrServer, 'http://192.168.1.10:8002');
    expect(WttrServerTile.isValidUrl('https://example.org:123456'), isFalse);
  });

  test('validates wttr.in server URLs strictly', () {
    for (final valid in [
      'https://wttr.in',
      'http://localhost',
      'http://localhost:8002',
      'http://wttr:8002',
      'http://[::1]:8002',
      'http://[2001:db8::1]',
      'http://192.168.1.10:8002',
      'https://example.org:1',
      'https://example.org:65535',
    ]) {
      expect(WttrServerTile.isValidUrl(valid), isTrue, reason: valid);
    }

    for (final invalid in [
      '',
      'wttr.in',
      'ftp://wttr.in',
      'https://',
      'http://a b',
      'https://wttr.in/',
      'https://wttr.in/path',
      'https://wttr.in?q=1',
      'https://wttr.in#hash',
      'http://user:pass@example.org',
      'http://@example.org',
      'https://example.org:',
      'https://example.org:0',
      'https://example.org:65536',
      'https://example.org:99999',
      'https://example.org:123456',
      'http://999.999.999.999',
      'http://-bad.example.org',
      'https://${'a' * 2048}.org',
    ]) {
      expect(WttrServerTile.isValidUrl(invalid), isFalse, reason: invalid);
    }
  });

  testWidgets('forgets weather server failures when server changes or restores',
      (tester) async {
    final wttr = FakeWttr(statusCode: 503);
    final key = WeatherService.cacheKeyFor(
      server: 'https://wttr.in',
      zone: 'Berlin',
    );
    await wttr.service.current(server: 'https://wttr.in', zone: 'Berlin');
    expect(wttr.service.recentServerFailure(key), isNotNull);

    final backup = AppBackup(
      appVersion: '1.14.0',
      exportedAt: DateTime.utc(2026, 12, 14),
      favorites: const [City.berlin],
      currentCityIndex: 0,
      customCities: const [],
      settings: const BackupSettings(wttrServer: 'https://restored.example'),
    );
    final settings = await loadSettings();
    await pumpPage(
      tester,
      SettingsPage(
        backupService: BackupService(
          readFile: ({dialogTitle}) async =>
              Uint8List.fromList(utf8.encode(backup.toJsonString())),
        ),
      ),
      settings: settings,
      weather: wttr.service,
    );

    // Save server clears failures.
    await tester.enterText(find.byType(TextField), 'http://localhost:8002');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();
    expect(wttr.service.recentServerFailure(key), isNull);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();

    // Reset server clears failures.
    await wttr.service.current(server: 'https://wttr.in', zone: 'Berlin');
    expect(wttr.service.recentServerFailure(key), isNotNull);
    await tester.tap(find.byIcon(Icons.restart_alt_rounded));
    await tester.pumpAndSettle();
    expect(wttr.service.recentServerFailure(key), isNull);
    await tester.tap(find.text('OK'));
    await tester.pumpAndSettle();

    // Backup restore clears failures.
    await wttr.service.current(server: 'https://wttr.in', zone: 'Berlin');
    expect(wttr.service.recentServerFailure(key), isNotNull);
    await tester.ensureVisible(find.text('Import backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Import backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Restore'));
    await tester.pumpAndSettle();
    expect(wttr.service.recentServerFailure(key), isNull);
  });

  testWidgets('warns about an unsaved server before leaving', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    await tester.enterText(find.byType(TextField), 'https://example.org');
    await tester.pump();
    await tester.tap(find.byIcon(Icons.check));
    await tester.pumpAndSettle();

    expect(find.text('Unsaved changes'), findsOneWidget);
    expect(find.byType(SettingsPage), findsOneWidget);
  });

  testWidgets('exports a backup and shows confirmation', (tester) async {
    Uint8List? savedBytes;
    final backupService = BackupService(
      appVersionLoader: () async => '1.14.0',
      saveFile: ({required fileName, required bytes, dialogTitle}) async {
        savedBytes = bytes;
        return true;
      },
    );
    final settings = await loadSettings();
    await pumpPage(
      tester,
      SettingsPage(backupService: backupService),
      settings: settings,
    );

    await tester.ensureVisible(find.text('Export backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Export backup'));
    await tester.pumpAndSettle();

    expect(savedBytes, isNotNull);
    expect(find.text('Backup exported'), findsOneWidget);
  });

  testWidgets('a second tap while the save dialog is open does nothing',
      (tester) async {
    final dialog = Completer<bool>();
    var calls = 0;
    await pumpPage(
      tester,
      SettingsPage(
        backupService: BackupService(
          appVersionLoader: () async => '1.14.0',
          saveFile: ({required fileName, required bytes, dialogTitle}) {
            // As the plugin answers while its dialog is open.
            if (++calls > 1) throw StateError('already active');
            return dialog.future;
          },
        ),
      ),
      settings: await loadSettings(),
    );
    await tester.ensureVisible(find.text('Export backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Export backup'));
    await tester.tap(find.text('Export backup'));
    await tester.pumpAndSettle();
    expect(find.text('Could not export the backup.'), findsNothing);

    dialog.complete(true);
    await tester.pumpAndSettle();
    expect(find.text('Backup exported'), findsOneWidget);
    expect(calls, 1);
  });

  testWidgets('imports a backup after confirmation and updates settings',
      (tester) async {
    final backup = AppBackup(
      appVersion: '1.14.0',
      exportedAt: DateTime.utc(2026, 12, 14),
      favorites: const [City.berlin],
      currentCityIndex: 0,
      customCities: const [],
      settings: const BackupSettings(
        themeMode: ThemeMode.dark,
        useFahrenheit: true,
        wttrServer: 'https://restored.example.org',
      ),
    );
    final backupService = BackupService(
      readFile: ({dialogTitle}) async =>
          Uint8List.fromList(utf8.encode(backup.toJsonString())),
    );
    final settings = await loadSettings();
    var restores = 0;
    await pumpPage(
      tester,
      SettingsPage(
        backupService: backupService,
        onRestored: () => restores++,
      ),
      settings: settings,
    );

    await tester.ensureVisible(find.text('Import backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Import backup'));
    await tester.pumpAndSettle();

    expect(find.text('Restore backup?'), findsOneWidget);
    expect(
      find.textContaining('Your cities: 1\nCustom cities: 0'),
      findsOneWidget,
    );
    expect(
      find.textContaining(
        'The wttr.in server changes to https://restored.example.org.',
      ),
      findsOneWidget,
    );
    expect(restores, 0);
    await tester.tap(find.text('Restore'));
    await tester.pumpAndSettle();

    expect(restores, 1);
    expect(settings.themeMode, ThemeMode.dark);
    expect(settings.useFahrenheit, isTrue);
    expect(settings.wttrServer, 'https://restored.example.org');
    expect(find.text('Backup restored'), findsOneWidget);
    expect(
        tester.widget<TextField>(find.byType(TextField)).controller!.text,
        'https://restored.example.org',
        reason: 'else the old server would count as unsaved');
  });

  testWidgets('tells when a backup could not be restored', (tester) async {
    final backup = AppBackup(
      appVersion: '1.14.0',
      exportedAt: DateTime.utc(2026, 12, 14),
      favorites: const [City.berlin],
      currentCityIndex: 0,
      customCities: const [],
      settings: const BackupSettings(),
    );
    var restores = 0;
    await pumpPage(
      tester,
      SettingsPage(
        backupService: BackupService(
          readFile: ({dialogTitle}) async =>
              Uint8List.fromList(utf8.encode(backup.toJsonString())),
        ),
        onRestored: () => restores++,
      ),
      settings: await loadSettings(),
      cities: _FullDiskRepository(),
    );

    await tester.ensureVisible(find.text('Import backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Import backup'));
    await tester.pumpAndSettle();
    expect(find.textContaining('server changes'), findsNothing);
    await tester.tap(find.text('Restore'));
    await tester.pumpAndSettle();

    expect(find.text('Could not restore the backup.'), findsOneWidget);
    expect(find.text('Backup restored'), findsNothing);
    expect(restores, 0);
  });

  testWidgets('shows an error dialog for an unsupported backup schema version',
      (tester) async {
    final futureJson = jsonEncode({
      'format': AppBackup.formatId,
      'schemaVersion': 99,
      'data': {
        'favorites': [City.berlin.toJson()],
      },
    });
    final backupService = BackupService(
      readFile: ({dialogTitle}) async =>
          Uint8List.fromList(utf8.encode(futureJson)),
    );
    final settings = await loadSettings();
    await pumpPage(
      tester,
      SettingsPage(backupService: backupService),
      settings: settings,
    );

    await tester.ensureVisible(find.text('Import backup'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Import backup'));
    await tester.pumpAndSettle();

    expect(find.textContaining('schema v99'), findsOneWidget);
  });

  testWidgets('toggles the extra info and hides the choice when master off',
      (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);

    expect(find.widgetWithText(CheckboxListTile, 'Calendar week'), findsOneWidget);
    expect(find.widgetWithText(CheckboxListTile, 'UTC offset'), findsOneWidget);

    await tester.ensureVisible(find.widgetWithText(CheckboxListTile, 'UTC offset'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(CheckboxListTile, 'UTC offset'));
    await tester.pumpAndSettle();
    expect(settings.showUtcOffset, isTrue);

    await tester.ensureVisible(switchFor('Show more information'));
    await tester.pumpAndSettle();
    await tester.tap(switchFor('Show more information'));
    await tester.pumpAndSettle();
    expect(find.byType(CheckboxListTile), findsNothing);
  });

  testWidgets('each checkbox changes its own setting', (tester) async {
    final settings = await loadSettings();
    await pumpPage(tester, const SettingsPage(), settings: settings);
    List<bool> values() => [
          settings.showSunTimes,
          settings.showMoonPhase,
          settings.showTimeDiff,
          settings.showCalendarWeek,
          settings.showDayOfYear,
          settings.showUtcOffset,
          settings.showIanaZone,
          settings.showCoordinates,
        ];

    for (final (index, label) in [
      'Sunrise & sunset',
      'Moon phase',
      'Time difference',
      'Calendar week',
      'Day of year',
      'UTC offset',
      'IANA time zone',
      'Coordinates',
    ].indexed) {
      final expected = values();
      expected[index] = !expected[index];
      await tester.ensureVisible(find.text(label));
      await tester.tap(find.text(label));
      await tester.pumpAndSettle();
      expect(values(), expected, reason: label);
    }
  });

  testWidgets('the settings of the Android widgets are on Android only',
      (tester) async {
    await pumpPage(tester, const SettingsPage(),
        settings: await loadSettings());

    expect(find.byIcon(Icons.widgets_outlined),
        defaultTargetPlatform == TargetPlatform.android
            ? findsOneWidget
            : findsNothing);
  }, variant: TargetPlatformVariant.all());

  testWidgets('embedded mode hides back button and floating action button',
      (tester) async {
    final settings = await loadSettings();
    await pumpPage(
      tester,
      const SettingsPage(embedded: true),
      settings: settings,
    );

    expect(find.byIcon(Icons.arrow_back), findsNothing);
    expect(find.byType(FloatingActionButton), findsNothing);
  });
}

class _FullDiskRepository extends FakeCityRepository {
  @override
  Future<bool> saveFavorites(List<City> favorites) async =>
      throw Exception('No space left on device');
}
