import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/pages/settings/color_picker_tile.dart';
import 'package:world_clock_v2/pages/settings/settings_widgets.dart';
import 'package:world_clock_v2/pages/settings/wttr_server_tile.dart';
import 'package:world_clock_v2/services/backup_service.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/services/home_widget_service.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

class SettingsPage extends StatefulWidget {
  const SettingsPage({
    super.key,
    this.backupService,
    this.embedded = false,
    this.onRestored,
  });

  final BackupService? backupService;
  final bool embedded;

  /// Called after a backup replaced the cities and settings.
  final VoidCallback? onRestored;

  @override
  State<SettingsPage> createState() => SettingsPageState();
}

class SettingsPageState extends State<SettingsPage> {
  late final TextEditingController _urlController;
  late final BackupService _backupService;
  bool _isValidUrl = true;
  bool _transferring = false;

  @override
  void initState() {
    super.initState();
    _backupService = widget.backupService ?? BackupService();
    _urlController = TextEditingController(
      text: context.read<SettingsProvider>().wttrServer,
    );
  }

  @override
  void dispose() {
    _urlController.dispose();
    super.dispose();
  }

  bool get _hasUnsavedServer => _isUnsaved(context.read<SettingsProvider>());

  bool _isUnsaved(SettingsProvider settings) =>
      settings.wttrServer != _urlController.text.trim();

  void _saveUrl(AppLocalizations l10n) {
    if (!_hasUnsavedServer) {
      showInfoDialog(context, l10n.noChanges, '');
      return;
    }
    final enteredUrl = _urlController.text.trim();
    if (WttrServerTile.isValidUrl(enteredUrl)) {
      context.read<SettingsProvider>().setWttrServer(enteredUrl);
      showInfoDialog(context, l10n.urlSaved, l10n.serverSuccessNotice);
    } else {
      setState(() => _isValidUrl = false);
    }
  }

  void _resetUrl(AppLocalizations l10n) {
    setState(() {
      _urlController.text = SettingsProvider.defaultWttrServer;
      _isValidUrl = true;
    });
    context
        .read<SettingsProvider>()
        .setWttrServer(SettingsProvider.defaultWttrServer);
    showInfoDialog(context, l10n.urlRestored, l10n.apiUpdateNotice);
  }

  /// Whether the page may be left; asks to save a changed server first.
  bool confirmLeave() {
    if (!_hasUnsavedServer) return true;
    final l10n = AppLocalizations.of(context)!;
    showInfoDialog(context, l10n.unsavedChanges, l10n.saveChangesPrompt);
    return false;
  }

  void _close() {
    HapticFeedback.lightImpact();
    if (confirmLeave()) Navigator.pop(context);
  }

  /// Runs an export or import unless one is running. The system opens only
  /// one file dialog, so a second tap would fail and report that.
  Future<void> _transfer(Future<void> Function() action) async {
    if (_transferring) return;
    _transferring = true;
    try {
      await action();
    } finally {
      _transferring = false;
    }
  }

  Future<void> _exportBackup(AppLocalizations l10n) async {
    HapticFeedback.lightImpact();
    final cities = context.read<CityRepository>();
    final settings = context.read<SettingsProvider>();
    try {
      final backup = await _backupService.createBackup(
        cities: cities,
        settings: settings,
      );
      final saved = await _backupService.exportBackup(
        backup,
        dialogTitle: l10n.backupExport,
      );
      if (!mounted || !saved) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(l10n.backupExported)),
      );
    } catch (_) {
      if (!mounted) return;
      showInfoDialog(context, l10n.backupExport, l10n.backupExportFailed);
    }
  }

  Future<void> _importBackup(AppLocalizations l10n) async {
    HapticFeedback.lightImpact();
    final cities = context.read<CityRepository>();
    final settings = context.read<SettingsProvider>();

    final AppBackup? backup;
    try {
      backup = await _backupService.pickBackup(dialogTitle: l10n.backupImport);
    } on BackupException catch (e) {
      if (!mounted) return;
      final message = e.error == BackupError.unsupportedVersion
          ? l10n.backupUnsupportedVersion(e.schemaVersion ?? 0)
          : l10n.backupInvalidFile;
      showInfoDialog(context, l10n.backupImport, message);
      return;
    } catch (_) {
      if (!mounted) return;
      showInfoDialog(context, l10n.backupImport, l10n.backupImportFailed);
      return;
    }

    if (backup == null || !mounted) return;

    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(l10n.backupImportConfirmTitle),
        content: Text([
          l10n.backupImportConfirmBody(
            backup!.favorites.length,
            backup.customCities.length,
          ),
          // It gets the names of all cities, so it never changes unnoticed.
          if (backup.settings.wttrServer != settings.wttrServer)
            l10n.backupImportServer(backup.settings.wttrServer),
          if (defaultTargetPlatform == TargetPlatform.android)
            l10n.backupImportWidgets,
        ].join('\n\n')),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: Text(l10n.cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(l10n.backupRestoreAction),
          ),
        ],
      ),
    );

    if (confirmed != true || !mounted) return;

    try {
      await _backupService.restoreBackup(
        backup: backup,
        cities: cities,
        settings: settings,
      );
    } catch (e) {
      debugPrint('Could not restore the backup: $e');
      if (!mounted) return;
      showInfoDialog(context, l10n.backupImport, l10n.backupRestoreFailed);
      return;
    }
    widget.onRestored?.call();
    if (!mounted) return;
    setState(() {
      _urlController.text = backup!.settings.wttrServer;
      _isValidUrl = true;
    });
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(l10n.backupRestored)),
    );
  }

  String _themeModeLabel(AppLocalizations l10n, ThemeMode mode) {
    return switch (mode) {
      ThemeMode.system => l10n.themeSystem,
      ThemeMode.dark => l10n.themeDark,
      ThemeMode.light => l10n.themeLight,
    };
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final settings = context.watch<SettingsProvider>();
    final colorScheme = Theme.of(context).colorScheme;

    final scaffold = Scaffold(
        backgroundColor: colorScheme.surfaceContainer,
        appBar: AppBar(
          automaticallyImplyLeading: !widget.embedded,
          centerTitle: true,
          title: Text(
            l10n.settings,
            style: TextStyle(
              color: colorScheme.onPrimaryContainer,
              fontFamily: AppTheme.accentFontFamily,
              fontSize: 24,
            ),
          ),
          backgroundColor: colorScheme.primaryContainer,
          leading: widget.embedded
              ? null
              : IconButton(
                  icon: Icon(
                    Icons.arrow_back,
                    color: colorScheme.onPrimaryContainer,
                    semanticLabel: l10n.ok,
                  ),
                  onPressed: _close,
                ),
        ),
        body: SingleChildScrollView(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 680),
              child: Padding(
                padding: const EdgeInsets.all(12.0),
                child: Column(
              children: [
                SettingsCard(
                  child: Column(
                    children: [
                      ListTile(
                        title: Text(l10n.defaultTheme),
                        leading: Icon(Icons.light_mode_outlined,
                            semanticLabel: l10n.defaultTheme),
                        trailing: DropdownButton<ThemeMode>(
                          value: settings.themeMode,
                          onChanged: (ThemeMode? value) {
                            if (value == null) return;
                            HapticFeedback.lightImpact();
                            settings.setThemeMode(value);
                          },
                          items: ThemeMode.values
                              .map((mode) => DropdownMenuItem(
                                    value: mode,
                                    child: Text(_themeModeLabel(l10n, mode)),
                                  ))
                              .toList(),
                        ),
                      ),
                      SwitchSettingTile(
                        icon: Icons.color_lens_outlined,
                        title: l10n.customMaterialColor,
                        value: settings.useCustomColor,
                        onChanged: settings.setUseCustomColor,
                      ),
                      AnimatedContainer(
                        duration: const Duration(milliseconds: 750),
                        curve: Curves.easeInOut,
                        height: settings.useCustomColor ? 70 : 0,
                        child: Visibility(
                          visible: settings.useCustomColor,
                          child: ColorPickerTile(
                            colors: materialColors,
                            selectedColor: materialColors[settings.colorIndex],
                            onColorSelected: (color) => settings.setColorIndex(
                                materialColors.indexWhere((c) => c == color)),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12.0),
                // Only those of Android read the settings.
                if (defaultTargetPlatform == TargetPlatform.android) ...[
                  SettingsCard(
                    child: ListTile(
                      leading: const Icon(Icons.widgets_outlined),
                      title: Text(l10n.widgetSettings),
                      trailing: const Icon(Icons.arrow_forward_ios, size: 16),
                      onTap: () {
                        HapticFeedback.lightImpact();
                        Navigator.pushNamed(context, '/widget_settings');
                      },
                    ),
                  ),
                  const SizedBox(height: 12.0),
                ],
                SettingsCard(
                  child: Column(
                    children: [
                      ListTile(
                        title: Text(l10n.showSeconds),
                        leading: Icon(Icons.schedule,
                            semanticLabel: l10n.showSeconds),
                        subtitle: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Text(l10n.worldClock),
                            SettingsSwitch(
                              onIcon: Icons.public,
                              offIcon: Icons.public_off,
                              value: settings.showSeconds,
                              onChanged: settings.setShowSeconds,
                            ),
                            Text(l10n.local),
                            SettingsSwitch(
                              onIcon: Icons.location_on,
                              offIcon: Icons.location_off,
                              value: settings.showSecondsLocal,
                              onChanged: settings.setShowSecondsLocal,
                            ),
                          ],
                        ),
                      ),
                      SwitchSettingTile(
                        icon: Icons.travel_explore,
                        title: l10n.use24hrFormat,
                        value: settings.use24hr,
                        onChanged: (value) {
                          settings.setUse24hr(value);
                          HomeWidgetService.updateTimeFormat(value);
                        },
                      ),
                      SwitchSettingTile(
                        icon: Icons.thermostat,
                        title: l10n.useFahrenheit,
                        value: settings.useFahrenheit,
                        onChanged: settings.setUseFahrenheit,
                      ),
                      SwitchSettingTile(
                        icon: Icons.info_outline,
                        title: l10n.displayMoreInfo,
                        value: settings.showMoreInfo,
                        onChanged: settings.setShowMoreInfo,
                      ),
                      // In the order the home screen shows them.
                      if (settings.showMoreInfo)
                        for (final info in [
                          (
                            label: l10n.chipSunTimes,
                            selected: settings.showSunTimes,
                            onChanged: settings.setShowSunTimes,
                          ),
                          (
                            label: l10n.chipMoonPhase,
                            selected: settings.showMoonPhase,
                            onChanged: settings.setShowMoonPhase,
                          ),
                          (
                            label: l10n.chipTimeDiff,
                            selected: settings.showTimeDiff,
                            onChanged: settings.setShowTimeDiff,
                          ),
                          (
                            label: l10n.chipCalendarWeek,
                            selected: settings.showCalendarWeek,
                            onChanged: settings.setShowCalendarWeek,
                          ),
                          (
                            label: l10n.chipDayOfYear,
                            selected: settings.showDayOfYear,
                            onChanged: settings.setShowDayOfYear,
                          ),
                          (
                            label: l10n.chipUtcOffset,
                            selected: settings.showUtcOffset,
                            onChanged: settings.setShowUtcOffset,
                          ),
                          (
                            label: l10n.chipIanaZone,
                            selected: settings.showIanaZone,
                            onChanged: settings.setShowIanaZone,
                          ),
                          (
                            label: l10n.chipCoordinates,
                            selected: settings.showCoordinates,
                            onChanged: settings.setShowCoordinates,
                          ),
                        ])
                          CheckboxListTile(
                            visualDensity: VisualDensity.compact,
                            // Below the title of the switch above.
                            contentPadding:
                                const EdgeInsetsDirectional.only(
                                    start: 56, end: 17),
                            title: Text(info.label),
                            value: info.selected,
                            onChanged: (value) {
                              HapticFeedback.lightImpact();
                              info.onChanged(value!);
                            },
                          ),
                    ],
                  ),
                ),
                const SizedBox(height: 12.0),
                SettingsCard(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 8.0),
                    child: WttrServerTile(
                      controller: _urlController,
                      isValid: _isValidUrl,
                      hint: settings.wttrServer,
                      onChanged: (value) => setState(
                        () => _isValidUrl = WttrServerTile.isValidUrl(value.trim()),
                      ),
                      onSave: () => _saveUrl(l10n),
                      onReset: () => _resetUrl(l10n),
                    ),
                  ),
                ),
                const SizedBox(height: 12.0),
                SettingsCard(
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.upload_file_outlined),
                        title: Text(l10n.backupExport),
                        subtitle: Text(l10n.backupExportSubtitle),
                        onTap: () => _transfer(() => _exportBackup(l10n)),
                      ),
                      ListTile(
                        leading: const Icon(Icons.download_outlined),
                        title: Text(l10n.backupImport),
                        subtitle: Text(l10n.backupImportSubtitle),
                        onTap: () => _transfer(() => _importBackup(l10n)),
                      ),
                    ],
                  ),
                ),
                SizedBox(
                  height: widget.embedded
                      ? MediaQuery.paddingOf(context).bottom + 12
                      : 116,
                ),
              ],
            ),
          ),
        ),
        ),
        ),
        floatingActionButton: widget.embedded
            ? null
            : FloatingActionButton(
                backgroundColor: colorScheme.primary,
                foregroundColor: colorScheme.onPrimary,
                onPressed: _close,
                child: Icon(Icons.check, semanticLabel: l10n.ok),
              ),
      );

    if (widget.embedded) return scaffold;

    return PopScope(
      canPop: !_isUnsaved(settings),
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _close();
      },
      child: scaffold,
    );
  }
}
