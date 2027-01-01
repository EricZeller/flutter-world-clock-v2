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
  String get sourceCode => 'Source Code';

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
  String get searchCity => 'Search for city';

  @override
  String get aboutThisApp => 'About this app';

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
  String get customMaterialColor => 'Custom Material color';

  @override
  String get selectColor => 'Select color';

  @override
  String get showSeconds => 'Show seconds';

  @override
  String get worldClock => 'World clock';

  @override
  String get local => 'Local';

  @override
  String get use24hrFormat => 'Use 24hr format';

  @override
  String get useFahrenheit => 'Use °F';

  @override
  String get displayMoreInfo => 'Display more info on homescreen';

  @override
  String get widgetSettings => 'Widget Settings';

  @override
  String get widgetPreview => 'Preview';

  @override
  String get widgetLayout => 'Layout';

  @override
  String get layoutDetailed => 'Detailed';

  @override
  String get layoutCompact => 'Compact';

  @override
  String get widgetTransparency => 'Widget transparency';

  @override
  String get setWttrServer => 'Set own wttr.in server';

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
      'Please save the changes you have made to the wttr.in server';

  @override
  String get apiUpdateNotice => 'API will update in a maximum of 30 seconds.';

  @override
  String get serverSuccessNotice =>
      'wttr.in server setted. \nPlease check the home screen to ensure that the new server is working properly. \nAPI will update in a maximum of 30 seconds.';

  @override
  String get ok => 'OK';

  @override
  String get aboutDescription =>
      'World Clock is a Flutter app that displays the current time and weather for various cities. The app uses the Material You theme to provide a modern and customizable user experience.\nCheck out the numerous settings for an even more personalized experience.';

  @override
  String get licenseDescription =>
      'This app is licensed under the GNU GPL 3.0. For more details, see the LICENSE file in the repository.';

  @override
  String get contactDescription =>
      'If you have any questions or suggestions, feel free to contact me over GitHub or open an Issue over the repository of this app.';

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
  String get sortByCity => 'Sort by city';

  @override
  String get sortByCountry => 'Sort by country';

  @override
  String get sortByUtc => 'Sort by UTC timezone';

  @override
  String get sortByContinent => 'Sort by continent/region';

  @override
  String searchHint(int count) {
    return 'Search city or country ($count found)';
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
  String get ownName => 'Your own name';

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
  String get sortList => 'Sort the list';

  @override
  String get showList => 'Show list';

  @override
  String get showMap => 'Show map';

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
  String feelsLike(String temperature) {
    return 'Feels like $temperature';
  }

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
    return 'UV $index · $risk';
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
  String offsetChangeToday(String change) {
    return 'Clocks change today: $change';
  }

  @override
  String offsetChangeTomorrow(String change) {
    return 'Clocks change tomorrow: $change';
  }

  @override
  String offsetChangeInDays(int days, String change) {
    return 'Clocks change in $days days: $change';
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
    return 'This replaces your current cities and settings with those of the backup.\n\nFavorites: $favorites\nCustom cities: $custom';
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
  String get navCities => 'Cities';

  @override
  String get navSettings => 'Settings';
}
