import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:world_clock_v2/models/backup.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

/// SharedPreferences keys. They must stay stable so existing installs keep
/// their settings after an update.
class PrefKeys {
  static const themeMode = 'themeMode';
  static const use24hr = 'use24hr';
  static const showSeconds = 'showSeconds';
  static const showSecondsLocal = 'showSecondsLocal';
  static const showMoreInfo = 'spMoreInfo';
  static const showSunTimes = 'showSunTimes';
  static const showMoonPhase = 'showMoonPhase';
  static const showTimeDiff = 'showTimeDiff';
  static const showCalendarWeek = 'showCalendarWeek';
  static const showUtcOffset = 'showUtcOffset';
  static const showIanaZone = 'showIanaZone';
  static const showDayOfYear = 'showDayOfYear';
  static const showCoordinates = 'showCoordinates';
  static const useFahrenheit = 'useFahrenheit';
  static const useCustomColor = 'useCustomColor';
  static const customColor = 'customColor';
  static const colorIndex = 'colorIndex';
  static const wttrServer = 'wttrServer';
  static const widgetOpacity = 'widgetOpacity';
  static const widgetLayout = 'widgetLayout';
  static const homeOverview = 'homeOverview';
}

class SettingsProvider extends ChangeNotifier {
  static const defaultWttrServer = 'https://wttr.in';
  static const defaultColorIndex = 4; // indigo

  /// Below this the widgets could not be seen.
  static const minWidgetOpacity = 0.1;

  // Stored values of the theme mode, kept for compatibility with older versions.
  static const _themeModeNames = {
    ThemeMode.system: 'System',
    ThemeMode.dark: 'Dark',
    ThemeMode.light: 'Light',
  };

  ThemeMode _themeMode = ThemeMode.system;
  bool _use24hr = true;
  bool _showSeconds = true;
  bool _showSecondsLocal = false;
  bool _showMoreInfo = true;
  bool _showSunTimes = true;
  bool _showMoonPhase = true;
  bool _showTimeDiff = true;
  bool _showCalendarWeek = true;
  bool _showUtcOffset = false;
  bool _showIanaZone = false;
  bool _showDayOfYear = false;
  bool _showCoordinates = false;
  bool _useFahrenheit = false;
  bool _useCustomColor = false;
  Color _customColor = Colors.indigo;
  int _colorIndex = defaultColorIndex;
  String _wttrServer = defaultWttrServer;
  double _widgetOpacity = 0.8;
  String _widgetLayout = 'detailed'; // 'detailed' or 'compact'
  bool _homeOverview = false;

  ThemeMode get themeMode => _themeMode;
  bool get use24hr => _use24hr;
  bool get showSeconds => _showSeconds;
  bool get showSecondsLocal => _showSecondsLocal;
  bool get showMoreInfo => _showMoreInfo;
  bool get showSunTimes => _showSunTimes;
  bool get showMoonPhase => _showMoonPhase;
  bool get showTimeDiff => _showTimeDiff;
  bool get showCalendarWeek => _showCalendarWeek;
  bool get showUtcOffset => _showUtcOffset;
  bool get showIanaZone => _showIanaZone;
  bool get showDayOfYear => _showDayOfYear;
  bool get showCoordinates => _showCoordinates;
  bool get useFahrenheit => _useFahrenheit;
  bool get useCustomColor => _useCustomColor;
  Color get customColor => _customColor;
  int get colorIndex => _colorIndex;
  String get wttrServer => _wttrServer;
  double get widgetOpacity => _widgetOpacity;
  String get widgetLayout => _widgetLayout;

  /// Whether the home screen lists all cities instead of one per page.
  bool get homeOverview => _homeOverview;

  Future<void> load() async {
    final prefs = await SharedPreferences.getInstance();
    // A value of another type is left out rather than keeping the app from
    // starting.
    T? read<T>(String key) => switch (prefs.get(key)) {
          final T value => value,
          _ => null,
        };
    final storedThemeMode = read<String>(PrefKeys.themeMode);
    _themeMode = _themeModeNames.entries
        .firstWhere(
          (entry) => entry.value == storedThemeMode,
          orElse: () => const MapEntry(ThemeMode.system, 'System'),
        )
        .key;
    _use24hr = read<bool>(PrefKeys.use24hr) ?? true;
    _showSeconds = read<bool>(PrefKeys.showSeconds) ?? true;
    _showSecondsLocal = read<bool>(PrefKeys.showSecondsLocal) ?? false;
    _showMoreInfo = read<bool>(PrefKeys.showMoreInfo) ?? true;
    _showSunTimes = read<bool>(PrefKeys.showSunTimes) ?? true;
    _showMoonPhase = read<bool>(PrefKeys.showMoonPhase) ?? true;
    _showTimeDiff = read<bool>(PrefKeys.showTimeDiff) ?? true;
    _showCalendarWeek = read<bool>(PrefKeys.showCalendarWeek) ?? true;
    _showUtcOffset = read<bool>(PrefKeys.showUtcOffset) ?? false;
    _showIanaZone = read<bool>(PrefKeys.showIanaZone) ?? false;
    _showDayOfYear = read<bool>(PrefKeys.showDayOfYear) ?? false;
    _showCoordinates = read<bool>(PrefKeys.showCoordinates) ?? false;
    _useFahrenheit = read<bool>(PrefKeys.useFahrenheit) ?? false;
    _useCustomColor = read<bool>(PrefKeys.useCustomColor) ?? false;
    _customColor =
        Color(read<int>(PrefKeys.customColor) ?? Colors.indigo.toARGB32());
    final colorIndex = read<int>(PrefKeys.colorIndex) ?? defaultColorIndex;
    _colorIndex = colorIndex >= 0 && colorIndex < materialColors.length
        ? colorIndex
        : defaultColorIndex;
    _wttrServer = read<String>(PrefKeys.wttrServer) ?? defaultWttrServer;
    _widgetOpacity = read<double>(PrefKeys.widgetOpacity) ?? 0.8;
    _widgetLayout = read<String>(PrefKeys.widgetLayout) ?? 'detailed';
    _homeOverview = read<bool>(PrefKeys.homeOverview) ?? false;
    notifyListeners();
  }

  Future<void> setThemeMode(ThemeMode value) async {
    _themeMode = value;
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(PrefKeys.themeMode, _themeModeNames[value]!);
  }

  Future<void> setUse24hr(bool value) =>
      _setBool(PrefKeys.use24hr, value, () => _use24hr = value);

  Future<void> setShowSeconds(bool value) =>
      _setBool(PrefKeys.showSeconds, value, () => _showSeconds = value);

  Future<void> setShowSecondsLocal(bool value) => _setBool(
      PrefKeys.showSecondsLocal, value, () => _showSecondsLocal = value);

  Future<void> setShowMoreInfo(bool value) =>
      _setBool(PrefKeys.showMoreInfo, value, () => _showMoreInfo = value);

  Future<void> setShowSunTimes(bool value) =>
      _setBool(PrefKeys.showSunTimes, value, () => _showSunTimes = value);

  Future<void> setShowMoonPhase(bool value) =>
      _setBool(PrefKeys.showMoonPhase, value, () => _showMoonPhase = value);

  Future<void> setShowTimeDiff(bool value) =>
      _setBool(PrefKeys.showTimeDiff, value, () => _showTimeDiff = value);

  Future<void> setShowCalendarWeek(bool value) => _setBool(
      PrefKeys.showCalendarWeek, value, () => _showCalendarWeek = value);

  Future<void> setShowUtcOffset(bool value) =>
      _setBool(PrefKeys.showUtcOffset, value, () => _showUtcOffset = value);

  Future<void> setShowIanaZone(bool value) =>
      _setBool(PrefKeys.showIanaZone, value, () => _showIanaZone = value);

  Future<void> setShowDayOfYear(bool value) =>
      _setBool(PrefKeys.showDayOfYear, value, () => _showDayOfYear = value);

  Future<void> setShowCoordinates(bool value) =>
      _setBool(PrefKeys.showCoordinates, value, () => _showCoordinates = value);

  Future<void> setUseFahrenheit(bool value) =>
      _setBool(PrefKeys.useFahrenheit, value, () => _useFahrenheit = value);

  Future<void> setUseCustomColor(bool value) =>
      _setBool(PrefKeys.useCustomColor, value, () => _useCustomColor = value);

  /// Selects one of [materialColors] as seed color for the custom theme.
  Future<void> setColorIndex(int index) async {
    _colorIndex = index;
    _customColor = materialColors[index];
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setInt(PrefKeys.colorIndex, index);
    await prefs.setInt(PrefKeys.customColor, _customColor.toARGB32());
  }

  Future<void> setWttrServer(String value) async {
    _wttrServer = value;
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(PrefKeys.wttrServer, value);
  }

  Future<void> setWidgetOpacity(double value) async {
    _widgetOpacity = value;
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setDouble(PrefKeys.widgetOpacity, value);
  }

  Future<void> setWidgetLayout(String value) async {
    _widgetLayout = value;
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(PrefKeys.widgetLayout, value);
  }

  Future<void> setHomeOverview(bool value) =>
      _setBool(PrefKeys.homeOverview, value, () => _homeOverview = value);

  /// Applies all settings from a restored [BackupSettings] snapshot and
  /// persists them in one batch. Returns `false` if the platform could not
  /// store one of them.
  Future<bool> applyBackup(BackupSettings backup) async {
    _themeMode = backup.themeMode;
    _useCustomColor = backup.useCustomColor;
    _colorIndex = backup.colorIndex;
    _customColor = materialColors[backup.colorIndex];
    _use24hr = backup.use24hr;
    _showSeconds = backup.showSeconds;
    _showSecondsLocal = backup.showSecondsLocal;
    _showMoreInfo = backup.showMoreInfo;
    _showSunTimes = backup.showSunTimes;
    _showMoonPhase = backup.showMoonPhase;
    _showTimeDiff = backup.showTimeDiff;
    _showCalendarWeek = backup.showCalendarWeek;
    _showUtcOffset = backup.showUtcOffset;
    _showIanaZone = backup.showIanaZone;
    _showDayOfYear = backup.showDayOfYear;
    _showCoordinates = backup.showCoordinates;
    _useFahrenheit = backup.useFahrenheit;
    _homeOverview = backup.homeOverview;
    _wttrServer = backup.wttrServer;
    _widgetOpacity = backup.widgetOpacity;
    _widgetLayout = backup.widgetLayout;
    notifyListeners();

    final prefs = await SharedPreferences.getInstance();
    return await prefs.setString(
            PrefKeys.themeMode, _themeModeNames[_themeMode]!) &&
        await prefs.setBool(PrefKeys.useCustomColor, _useCustomColor) &&
        await prefs.setInt(PrefKeys.colorIndex, _colorIndex) &&
        await prefs.setInt(PrefKeys.customColor, _customColor.toARGB32()) &&
        await prefs.setBool(PrefKeys.use24hr, _use24hr) &&
        await prefs.setBool(PrefKeys.showSeconds, _showSeconds) &&
        await prefs.setBool(PrefKeys.showSecondsLocal, _showSecondsLocal) &&
        await prefs.setBool(PrefKeys.showMoreInfo, _showMoreInfo) &&
        await prefs.setBool(PrefKeys.showSunTimes, _showSunTimes) &&
        await prefs.setBool(PrefKeys.showMoonPhase, _showMoonPhase) &&
        await prefs.setBool(PrefKeys.showTimeDiff, _showTimeDiff) &&
        await prefs.setBool(PrefKeys.showCalendarWeek, _showCalendarWeek) &&
        await prefs.setBool(PrefKeys.showUtcOffset, _showUtcOffset) &&
        await prefs.setBool(PrefKeys.showIanaZone, _showIanaZone) &&
        await prefs.setBool(PrefKeys.showDayOfYear, _showDayOfYear) &&
        await prefs.setBool(PrefKeys.showCoordinates, _showCoordinates) &&
        await prefs.setBool(PrefKeys.useFahrenheit, _useFahrenheit) &&
        await prefs.setBool(PrefKeys.homeOverview, _homeOverview) &&
        await prefs.setString(PrefKeys.wttrServer, _wttrServer) &&
        await prefs.setDouble(PrefKeys.widgetOpacity, _widgetOpacity) &&
        await prefs.setString(PrefKeys.widgetLayout, _widgetLayout);
  }

  Future<void> _setBool(String key, bool value, VoidCallback apply) async {
    apply();
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(key, value);
  }
}
