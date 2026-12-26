// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AppLocalizationsEn extends AppLocalizations {
  AppLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get appTitle => 'World Clock v2';

  @override
  String get settings => 'Settings';

  @override
  String get about => 'About';

  @override
  String get sourceCode => 'Source code';

  @override
  String get reportBug => 'Report a bug';

  @override
  String localTime(String time) {
    return 'Local time: $time';
  }

  @override
  String get weatherLoading => 'Loading...';

  @override
  String get connectionError => 'Connection error';

  @override
  String get apiError => 'Weather unavailable';

  @override
  String get searchCity => 'Search city or country';

  @override
  String get aboutThisApp => 'About';

  @override
  String get license => 'License';

  @override
  String get contact => 'Contact';

  @override
  String currentVersion(String version) {
    return 'Current version: v$version';
  }

  @override
  String get defaultTheme => 'Default theme';

  @override
  String get customMaterialColor => 'Custom color';

  @override
  String colorPosition(int index, int count) {
    return 'Color $index of $count';
  }

  @override
  String get use24hrFormat => '24-hour clock';

  @override
  String get showSecondsCities => 'Show seconds for cities';

  @override
  String get showSecondsLocal => 'Show seconds for local time';

  @override
  String get useFahrenheit => 'Use °F';

  @override
  String get displayMoreInfo => 'Show more information';

  @override
  String get widgetSettings => 'Widget settings';

  @override
  String get widgetPreview => 'Preview';

  @override
  String get widgetLayout => 'Layout';

  @override
  String get layoutDetailed => 'Detailed';

  @override
  String get layoutCompact => 'Compact';

  @override
  String get widgetTransparency => 'Background opacity';

  @override
  String get setWttrServer => 'Custom wttr.in server';

  @override
  String get saveServer => 'Save server';

  @override
  String get resetServer => 'Reset to wttr.in';

  @override
  String get invalidUrl => 'Invalid URL';

  @override
  String get urlSaved => 'URL saved';

  @override
  String get urlRestored => 'URL restored and saved';

  @override
  String get noChanges => 'No changes to save';

  @override
  String get unsavedChanges => 'Unsaved changes';

  @override
  String get saveChangesPrompt =>
      'Save the new wttr.in server or reset it before you leave the settings.';

  @override
  String get serverSuccessNotice =>
      'The weather now comes from this server. Open Clocks to check that it works.';

  @override
  String get ok => 'OK';

  @override
  String get aboutDescription =>
      'World Clock shows the time and weather of your cities. Its colors follow your device or the color you choose.';

  @override
  String get licenseDescription =>
      'This app is licensed under the GNU GPL 3.0. For more details, see the LICENSE file in the repository.';

  @override
  String get contactDescription =>
      'If you have questions or suggestions, contact me on GitHub or open an issue in the app\'s repository.';

  @override
  String get dataSources => 'Data sources';

  @override
  String get dataSourcesDescription => 'Tap a source to open its website.';

  @override
  String get geoNamesCredit =>
      'Cities with their coordinates, populations and names in other languages. CC BY 4.0';

  @override
  String get cldrCredit =>
      'Country and city names in other languages. Unicode License v3';

  @override
  String get timeZonesCredit => 'Time zones of the countries. Public domain';

  @override
  String get flagsCredit => 'Flags';

  @override
  String get weatherCredit => 'Weather, from the server chosen in the settings';

  @override
  String get fontsCredit =>
      'Fonts Red Hat Display and Pacifico. SIL Open Font License';

  @override
  String get openWebsite => 'Open website';

  @override
  String get sortByCity => 'City';

  @override
  String get sortByCountry => 'Country';

  @override
  String get sortByUtc => 'UTC offset';

  @override
  String get sortByContinent => 'Continent';

  @override
  String searchHint(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count results',
      one: '$count result',
    );
    return '$_temp0';
  }

  @override
  String get addCustomCity => 'Add custom city';

  @override
  String get cityName => 'City name';

  @override
  String get country => 'Country';

  @override
  String get pickCountryFromList => 'Pick a country from the list';

  @override
  String get ianaTimeZone => 'IANA time zone';

  @override
  String get pickCountryFirst => 'Pick a country first';

  @override
  String get timeZoneNotInCountry => 'Not a time zone of this country';

  @override
  String get customCityOfflineHint =>
      'Time works offline. Weather may be unavailable if wttr.in does not know this city.';

  @override
  String get add => 'Add';

  @override
  String get cancel => 'Cancel';

  @override
  String linkFailed(String url) {
    return 'Could not open $url';
  }

  @override
  String get editCustomCity => 'Edit custom city';

  @override
  String get edit => 'Edit';

  @override
  String get save => 'Save';

  @override
  String get ownName => 'Custom name';

  @override
  String ownNameHelp(String city) {
    return 'Leave empty to show $city.';
  }

  @override
  String get delete => 'Delete';

  @override
  String get themeSystem => 'System';

  @override
  String get themeDark => 'Dark';

  @override
  String get themeLight => 'Light';

  @override
  String get sortList => 'Sort by';

  @override
  String get showList => 'Show list';

  @override
  String get showMap => 'Show map';

  @override
  String get worldMap => 'World map. The list has the same cities.';

  @override
  String lastUpdated(String time) {
    return 'Last updated $time';
  }

  @override
  String get sunrise => 'Sunrise';

  @override
  String get sunset => 'Sunset';

  @override
  String get polarDay => 'Polar day';

  @override
  String get polarNight => 'Polar night';

  @override
  String forecast(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count-day forecast',
      one: '1-day forecast',
    );
    return '$_temp0';
  }

  @override
  String get nextHours => 'Next hours';

  @override
  String get today => 'Today';

  @override
  String get tomorrow => 'Tomorrow';

  @override
  String get yesterday => 'Yesterday';

  @override
  String get showOverview => 'Show all cities';

  @override
  String get showSingleCity => 'Show one city';

  @override
  String get feelsLike => 'Feels like';

  @override
  String get humidity => 'Humidity';

  @override
  String get wind => 'Wind';

  @override
  String get chanceOfRain => 'Chance of rain';

  @override
  String weatherFor(String place) {
    return 'Weather for $place';
  }

  @override
  String get chanceOfSnow => 'Chance of snow';

  @override
  String get uvIndex => 'UV index';

  @override
  String uvIndexValue(String index, String risk) {
    return '$index · $risk';
  }

  @override
  String get uvRiskLow => 'low';

  @override
  String get uvRiskModerate => 'moderate';

  @override
  String get uvRiskHigh => 'high';

  @override
  String get uvRiskVeryHigh => 'very high';

  @override
  String get uvRiskExtreme => 'extreme';

  @override
  String get moonPhase => 'Moon phase';

  @override
  String get moonNew => 'New moon';

  @override
  String get moonWaxingCrescent => 'Waxing crescent';

  @override
  String get moonFirstQuarter => 'First quarter';

  @override
  String get moonWaxingGibbous => 'Waxing gibbous';

  @override
  String get moonFull => 'Full moon';

  @override
  String get moonWaningGibbous => 'Waning gibbous';

  @override
  String get moonLastQuarter => 'Last quarter';

  @override
  String get moonWaningCrescent => 'Waning crescent';

  @override
  String get showForecast => 'Show forecast';

  @override
  String get manageCities => 'Manage cities';

  @override
  String get favorites => 'Your cities';

  @override
  String get allCities => 'All cities';

  @override
  String get keepOneCity => 'At least one city must stay';

  @override
  String get removeFromFavorites => 'Remove';

  @override
  String get reorderCity => 'Drag to reorder';

  @override
  String cityAddedAt(String city, String time) {
    return '$city added · $time';
  }

  @override
  String cityRemovedAt(String city, String time) {
    return '$city removed · $time';
  }

  @override
  String cityPosition(int index, int count) {
    return 'City $index of $count';
  }

  @override
  String get widgetCity => 'City for this widget';

  @override
  String offsetChangeToday(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Clocks go forward $amount today',
      'other': 'Clocks go back $amount today',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeTomorrow(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Clocks go forward $amount tomorrow',
      'other': 'Clocks go back $amount tomorrow',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeInDays(int days, String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Clocks go forward $amount in $days days',
      'other': 'Clocks go back $amount in $days days',
    });
    return '$_temp0';
  }

  @override
  String get offsetChangeTooltip => 'Daylight saving time change in this city';

  @override
  String differenceChangeToday(String difference) {
    return 'Time difference from today: $difference';
  }

  @override
  String differenceChangeTomorrow(String difference) {
    return 'Time difference from tomorrow: $difference';
  }

  @override
  String differenceChangeInDays(int days, String difference) {
    return 'Time difference in $days days: $difference';
  }

  @override
  String get differenceChangeTooltip =>
      'The clocks change in only one of the two places';

  @override
  String get deviceTimeZone => 'Your time zone';

  @override
  String get backupExport => 'Export backup';

  @override
  String get backupExportSubtitle => 'Save cities and settings as a JSON file';

  @override
  String get backupImport => 'Import backup';

  @override
  String get backupImportSubtitle =>
      'Restore cities and settings from a JSON file';

  @override
  String get backupExported => 'Backup exported';

  @override
  String get backupExportFailed => 'Could not export the backup.';

  @override
  String get backupImportConfirmTitle => 'Restore backup?';

  @override
  String backupImportConfirmBody(int favorites, int custom) {
    return 'This replaces your current cities and settings with those of the backup.\n\nYour cities: $favorites\nCustom cities: $custom';
  }

  @override
  String backupImportServer(String server) {
    return 'The wttr.in server changes to $server.';
  }

  @override
  String get backupImportWidgets =>
      'Cities chosen for single widgets are not part of a backup.';

  @override
  String get backupRestoreAction => 'Restore';

  @override
  String get backupRestored => 'Backup restored';

  @override
  String get backupInvalidFile =>
      'The selected file is not a valid World Clock backup.';

  @override
  String backupUnsupportedVersion(int version) {
    return 'This backup was created by a newer version of the app (schema v$version). Please update the app first.';
  }

  @override
  String get backupImportFailed => 'Could not read the backup file.';

  @override
  String get backupRestoreFailed => 'Could not restore the backup.';

  @override
  String get backupExportInterrupted =>
      'The app was closed during the last export, so the saved file may be empty. Please export the backup again.';

  @override
  String get chipSunTimes => 'Sunrise & sunset';

  @override
  String get chipMoonPhase => 'Moon phase';

  @override
  String get chipTimeDiff => 'Time difference';

  @override
  String get chipCalendarWeek => 'Calendar week';

  @override
  String get chipDayOfYear => 'Day of year';

  @override
  String get chipUtcOffset => 'UTC offset';

  @override
  String get chipIanaZone => 'IANA time zone';

  @override
  String get chipCoordinates => 'Coordinates';

  @override
  String get navClocks => 'Clocks';

  @override
  String get navMap => 'Map';

  @override
  String get resetMapZoom => 'Reset map view';

  @override
  String get navCities => 'Cities';

  @override
  String get navSettings => 'Settings';
}
