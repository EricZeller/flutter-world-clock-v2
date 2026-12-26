import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_de.dart';
import 'app_localizations_en.dart';
import 'app_localizations_es.dart';
import 'app_localizations_fr.dart';
import 'app_localizations_pt.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AppLocalizations
/// returned by `AppLocalizations.of(context)`.
///
/// Applications need to include `AppLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'l10n/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AppLocalizations.localizationsDelegates,
///   supportedLocales: AppLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AppLocalizations.supportedLocales
/// property.
abstract class AppLocalizations {
  AppLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AppLocalizations? of(BuildContext context) {
    return Localizations.of<AppLocalizations>(context, AppLocalizations);
  }

  static const LocalizationsDelegate<AppLocalizations> delegate =
      _AppLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('en'),
    Locale('de'),
    Locale('es'),
    Locale('fr'),
    Locale('pt'),
  ];

  /// No description provided for @appTitle.
  ///
  /// In en, this message translates to:
  /// **'World Clock v2'**
  String get appTitle;

  /// No description provided for @settings.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get settings;

  /// No description provided for @about.
  ///
  /// In en, this message translates to:
  /// **'About'**
  String get about;

  /// No description provided for @sourceCode.
  ///
  /// In en, this message translates to:
  /// **'Source code'**
  String get sourceCode;

  /// No description provided for @reportBug.
  ///
  /// In en, this message translates to:
  /// **'Report a bug'**
  String get reportBug;

  /// No description provided for @localTime.
  ///
  /// In en, this message translates to:
  /// **'Local time: {time}'**
  String localTime(String time);

  /// No description provided for @weatherLoading.
  ///
  /// In en, this message translates to:
  /// **'Loading...'**
  String get weatherLoading;

  /// No description provided for @connectionError.
  ///
  /// In en, this message translates to:
  /// **'Connection error'**
  String get connectionError;

  /// No description provided for @apiError.
  ///
  /// In en, this message translates to:
  /// **'Weather unavailable'**
  String get apiError;

  /// No description provided for @searchCity.
  ///
  /// In en, this message translates to:
  /// **'Search city or country'**
  String get searchCity;

  /// No description provided for @aboutThisApp.
  ///
  /// In en, this message translates to:
  /// **'About'**
  String get aboutThisApp;

  /// No description provided for @license.
  ///
  /// In en, this message translates to:
  /// **'License'**
  String get license;

  /// No description provided for @contact.
  ///
  /// In en, this message translates to:
  /// **'Contact'**
  String get contact;

  /// No description provided for @currentVersion.
  ///
  /// In en, this message translates to:
  /// **'Current version: v{version}'**
  String currentVersion(String version);

  /// No description provided for @defaultTheme.
  ///
  /// In en, this message translates to:
  /// **'Default theme'**
  String get defaultTheme;

  /// No description provided for @customMaterialColor.
  ///
  /// In en, this message translates to:
  /// **'Custom color'**
  String get customMaterialColor;

  /// No description provided for @colorPosition.
  ///
  /// In en, this message translates to:
  /// **'Color {index} of {count}'**
  String colorPosition(int index, int count);

  /// No description provided for @use24hrFormat.
  ///
  /// In en, this message translates to:
  /// **'24-hour clock'**
  String get use24hrFormat;

  /// No description provided for @showSecondsCities.
  ///
  /// In en, this message translates to:
  /// **'Show seconds for cities'**
  String get showSecondsCities;

  /// No description provided for @showSecondsLocal.
  ///
  /// In en, this message translates to:
  /// **'Show seconds for local time'**
  String get showSecondsLocal;

  /// No description provided for @useFahrenheit.
  ///
  /// In en, this message translates to:
  /// **'Use °F'**
  String get useFahrenheit;

  /// No description provided for @displayMoreInfo.
  ///
  /// In en, this message translates to:
  /// **'Show more information'**
  String get displayMoreInfo;

  /// No description provided for @widgetSettings.
  ///
  /// In en, this message translates to:
  /// **'Widget settings'**
  String get widgetSettings;

  /// No description provided for @widgetPreview.
  ///
  /// In en, this message translates to:
  /// **'Preview'**
  String get widgetPreview;

  /// No description provided for @widgetLayout.
  ///
  /// In en, this message translates to:
  /// **'Layout'**
  String get widgetLayout;

  /// No description provided for @layoutDetailed.
  ///
  /// In en, this message translates to:
  /// **'Detailed'**
  String get layoutDetailed;

  /// No description provided for @layoutCompact.
  ///
  /// In en, this message translates to:
  /// **'Compact'**
  String get layoutCompact;

  /// No description provided for @widgetTransparency.
  ///
  /// In en, this message translates to:
  /// **'Background opacity'**
  String get widgetTransparency;

  /// No description provided for @setWttrServer.
  ///
  /// In en, this message translates to:
  /// **'Custom wttr.in server'**
  String get setWttrServer;

  /// No description provided for @saveServer.
  ///
  /// In en, this message translates to:
  /// **'Save server'**
  String get saveServer;

  /// No description provided for @resetServer.
  ///
  /// In en, this message translates to:
  /// **'Reset to wttr.in'**
  String get resetServer;

  /// No description provided for @invalidUrl.
  ///
  /// In en, this message translates to:
  /// **'Invalid URL'**
  String get invalidUrl;

  /// No description provided for @urlSaved.
  ///
  /// In en, this message translates to:
  /// **'URL saved'**
  String get urlSaved;

  /// No description provided for @urlRestored.
  ///
  /// In en, this message translates to:
  /// **'URL restored and saved'**
  String get urlRestored;

  /// No description provided for @noChanges.
  ///
  /// In en, this message translates to:
  /// **'No changes to save'**
  String get noChanges;

  /// No description provided for @unsavedChanges.
  ///
  /// In en, this message translates to:
  /// **'Unsaved changes'**
  String get unsavedChanges;

  /// No description provided for @saveChangesPrompt.
  ///
  /// In en, this message translates to:
  /// **'Save the new wttr.in server or reset it before you leave the settings.'**
  String get saveChangesPrompt;

  /// No description provided for @serverSuccessNotice.
  ///
  /// In en, this message translates to:
  /// **'The weather now comes from this server. Open Clocks to check that it works.'**
  String get serverSuccessNotice;

  /// No description provided for @ok.
  ///
  /// In en, this message translates to:
  /// **'OK'**
  String get ok;

  /// No description provided for @aboutDescription.
  ///
  /// In en, this message translates to:
  /// **'World Clock shows the time and weather of your cities. Its colors follow your device or the color you choose.'**
  String get aboutDescription;

  /// No description provided for @licenseDescription.
  ///
  /// In en, this message translates to:
  /// **'This app is licensed under the GNU GPL 3.0. For more details, see the LICENSE file in the repository.'**
  String get licenseDescription;

  /// No description provided for @contactDescription.
  ///
  /// In en, this message translates to:
  /// **'If you have questions or suggestions, contact me on GitHub or open an issue in the app\'s repository.'**
  String get contactDescription;

  /// No description provided for @dataSources.
  ///
  /// In en, this message translates to:
  /// **'Data sources'**
  String get dataSources;

  /// No description provided for @dataSourcesDescription.
  ///
  /// In en, this message translates to:
  /// **'Tap a source to open its website.'**
  String get dataSourcesDescription;

  /// No description provided for @geoNamesCredit.
  ///
  /// In en, this message translates to:
  /// **'Cities with their coordinates, populations and names in other languages. CC BY 4.0'**
  String get geoNamesCredit;

  /// No description provided for @cldrCredit.
  ///
  /// In en, this message translates to:
  /// **'Country and city names in other languages. Unicode License v3'**
  String get cldrCredit;

  /// No description provided for @timeZonesCredit.
  ///
  /// In en, this message translates to:
  /// **'Time zones of the countries. Public domain'**
  String get timeZonesCredit;

  /// No description provided for @flagsCredit.
  ///
  /// In en, this message translates to:
  /// **'Flags'**
  String get flagsCredit;

  /// No description provided for @weatherCredit.
  ///
  /// In en, this message translates to:
  /// **'Weather, from the server chosen in the settings'**
  String get weatherCredit;

  /// No description provided for @fontsCredit.
  ///
  /// In en, this message translates to:
  /// **'Fonts Red Hat Display and Pacifico. SIL Open Font License'**
  String get fontsCredit;

  /// No description provided for @openWebsite.
  ///
  /// In en, this message translates to:
  /// **'Open website'**
  String get openWebsite;

  /// No description provided for @sortByCity.
  ///
  /// In en, this message translates to:
  /// **'City'**
  String get sortByCity;

  /// No description provided for @sortByCountry.
  ///
  /// In en, this message translates to:
  /// **'Country'**
  String get sortByCountry;

  /// No description provided for @sortByUtc.
  ///
  /// In en, this message translates to:
  /// **'UTC offset'**
  String get sortByUtc;

  /// No description provided for @sortByContinent.
  ///
  /// In en, this message translates to:
  /// **'Continent'**
  String get sortByContinent;

  /// No description provided for @searchHint.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =1{{count} result} other{{count} results}}'**
  String searchHint(int count);

  /// No description provided for @addCustomCity.
  ///
  /// In en, this message translates to:
  /// **'Add custom city'**
  String get addCustomCity;

  /// No description provided for @cityName.
  ///
  /// In en, this message translates to:
  /// **'City name'**
  String get cityName;

  /// No description provided for @country.
  ///
  /// In en, this message translates to:
  /// **'Country'**
  String get country;

  /// No description provided for @pickCountryFromList.
  ///
  /// In en, this message translates to:
  /// **'Pick a country from the list'**
  String get pickCountryFromList;

  /// No description provided for @ianaTimeZone.
  ///
  /// In en, this message translates to:
  /// **'IANA time zone'**
  String get ianaTimeZone;

  /// No description provided for @pickCountryFirst.
  ///
  /// In en, this message translates to:
  /// **'Pick a country first'**
  String get pickCountryFirst;

  /// No description provided for @timeZoneNotInCountry.
  ///
  /// In en, this message translates to:
  /// **'Not a time zone of this country'**
  String get timeZoneNotInCountry;

  /// No description provided for @customCityOfflineHint.
  ///
  /// In en, this message translates to:
  /// **'Time works offline. Weather may be unavailable if wttr.in does not know this city.'**
  String get customCityOfflineHint;

  /// No description provided for @add.
  ///
  /// In en, this message translates to:
  /// **'Add'**
  String get add;

  /// No description provided for @cancel.
  ///
  /// In en, this message translates to:
  /// **'Cancel'**
  String get cancel;

  /// No description provided for @linkFailed.
  ///
  /// In en, this message translates to:
  /// **'Could not open {url}'**
  String linkFailed(String url);

  /// No description provided for @editCustomCity.
  ///
  /// In en, this message translates to:
  /// **'Edit custom city'**
  String get editCustomCity;

  /// No description provided for @edit.
  ///
  /// In en, this message translates to:
  /// **'Edit'**
  String get edit;

  /// No description provided for @save.
  ///
  /// In en, this message translates to:
  /// **'Save'**
  String get save;

  /// No description provided for @ownName.
  ///
  /// In en, this message translates to:
  /// **'Custom name'**
  String get ownName;

  /// No description provided for @ownNameHelp.
  ///
  /// In en, this message translates to:
  /// **'Leave empty to show {city}.'**
  String ownNameHelp(String city);

  /// No description provided for @delete.
  ///
  /// In en, this message translates to:
  /// **'Delete'**
  String get delete;

  /// No description provided for @themeSystem.
  ///
  /// In en, this message translates to:
  /// **'System'**
  String get themeSystem;

  /// No description provided for @themeDark.
  ///
  /// In en, this message translates to:
  /// **'Dark'**
  String get themeDark;

  /// No description provided for @themeLight.
  ///
  /// In en, this message translates to:
  /// **'Light'**
  String get themeLight;

  /// No description provided for @sortList.
  ///
  /// In en, this message translates to:
  /// **'Sort by'**
  String get sortList;

  /// No description provided for @showList.
  ///
  /// In en, this message translates to:
  /// **'Show list'**
  String get showList;

  /// No description provided for @showMap.
  ///
  /// In en, this message translates to:
  /// **'Show map'**
  String get showMap;

  /// No description provided for @worldMap.
  ///
  /// In en, this message translates to:
  /// **'World map. The list has the same cities.'**
  String get worldMap;

  /// No description provided for @lastUpdated.
  ///
  /// In en, this message translates to:
  /// **'Last updated {time}'**
  String lastUpdated(String time);

  /// No description provided for @sunrise.
  ///
  /// In en, this message translates to:
  /// **'Sunrise'**
  String get sunrise;

  /// No description provided for @sunset.
  ///
  /// In en, this message translates to:
  /// **'Sunset'**
  String get sunset;

  /// No description provided for @polarDay.
  ///
  /// In en, this message translates to:
  /// **'Polar day'**
  String get polarDay;

  /// No description provided for @polarNight.
  ///
  /// In en, this message translates to:
  /// **'Polar night'**
  String get polarNight;

  /// No description provided for @forecast.
  ///
  /// In en, this message translates to:
  /// **'{count, plural, =1{1-day forecast} other{{count}-day forecast}}'**
  String forecast(int count);

  /// No description provided for @nextHours.
  ///
  /// In en, this message translates to:
  /// **'Next hours'**
  String get nextHours;

  /// No description provided for @today.
  ///
  /// In en, this message translates to:
  /// **'Today'**
  String get today;

  /// No description provided for @tomorrow.
  ///
  /// In en, this message translates to:
  /// **'Tomorrow'**
  String get tomorrow;

  /// No description provided for @yesterday.
  ///
  /// In en, this message translates to:
  /// **'Yesterday'**
  String get yesterday;

  /// No description provided for @showOverview.
  ///
  /// In en, this message translates to:
  /// **'Show all cities'**
  String get showOverview;

  /// No description provided for @showSingleCity.
  ///
  /// In en, this message translates to:
  /// **'Show one city'**
  String get showSingleCity;

  /// No description provided for @feelsLike.
  ///
  /// In en, this message translates to:
  /// **'Feels like'**
  String get feelsLike;

  /// No description provided for @humidity.
  ///
  /// In en, this message translates to:
  /// **'Humidity'**
  String get humidity;

  /// No description provided for @wind.
  ///
  /// In en, this message translates to:
  /// **'Wind'**
  String get wind;

  /// No description provided for @chanceOfRain.
  ///
  /// In en, this message translates to:
  /// **'Chance of rain'**
  String get chanceOfRain;

  /// No description provided for @weatherFor.
  ///
  /// In en, this message translates to:
  /// **'Weather for {place}'**
  String weatherFor(String place);

  /// No description provided for @chanceOfSnow.
  ///
  /// In en, this message translates to:
  /// **'Chance of snow'**
  String get chanceOfSnow;

  /// No description provided for @uvIndex.
  ///
  /// In en, this message translates to:
  /// **'UV index'**
  String get uvIndex;

  /// No description provided for @uvIndexValue.
  ///
  /// In en, this message translates to:
  /// **'{index} · {risk}'**
  String uvIndexValue(String index, String risk);

  /// No description provided for @uvRiskLow.
  ///
  /// In en, this message translates to:
  /// **'low'**
  String get uvRiskLow;

  /// No description provided for @uvRiskModerate.
  ///
  /// In en, this message translates to:
  /// **'moderate'**
  String get uvRiskModerate;

  /// No description provided for @uvRiskHigh.
  ///
  /// In en, this message translates to:
  /// **'high'**
  String get uvRiskHigh;

  /// No description provided for @uvRiskVeryHigh.
  ///
  /// In en, this message translates to:
  /// **'very high'**
  String get uvRiskVeryHigh;

  /// No description provided for @uvRiskExtreme.
  ///
  /// In en, this message translates to:
  /// **'extreme'**
  String get uvRiskExtreme;

  /// No description provided for @moonPhase.
  ///
  /// In en, this message translates to:
  /// **'Moon phase'**
  String get moonPhase;

  /// No description provided for @moonNew.
  ///
  /// In en, this message translates to:
  /// **'New moon'**
  String get moonNew;

  /// No description provided for @moonWaxingCrescent.
  ///
  /// In en, this message translates to:
  /// **'Waxing crescent'**
  String get moonWaxingCrescent;

  /// No description provided for @moonFirstQuarter.
  ///
  /// In en, this message translates to:
  /// **'First quarter'**
  String get moonFirstQuarter;

  /// No description provided for @moonWaxingGibbous.
  ///
  /// In en, this message translates to:
  /// **'Waxing gibbous'**
  String get moonWaxingGibbous;

  /// No description provided for @moonFull.
  ///
  /// In en, this message translates to:
  /// **'Full moon'**
  String get moonFull;

  /// No description provided for @moonWaningGibbous.
  ///
  /// In en, this message translates to:
  /// **'Waning gibbous'**
  String get moonWaningGibbous;

  /// No description provided for @moonLastQuarter.
  ///
  /// In en, this message translates to:
  /// **'Last quarter'**
  String get moonLastQuarter;

  /// No description provided for @moonWaningCrescent.
  ///
  /// In en, this message translates to:
  /// **'Waning crescent'**
  String get moonWaningCrescent;

  /// No description provided for @showForecast.
  ///
  /// In en, this message translates to:
  /// **'Show forecast'**
  String get showForecast;

  /// No description provided for @manageCities.
  ///
  /// In en, this message translates to:
  /// **'Manage cities'**
  String get manageCities;

  /// No description provided for @favorites.
  ///
  /// In en, this message translates to:
  /// **'Your cities'**
  String get favorites;

  /// No description provided for @allCities.
  ///
  /// In en, this message translates to:
  /// **'All cities'**
  String get allCities;

  /// No description provided for @keepOneCity.
  ///
  /// In en, this message translates to:
  /// **'At least one city must stay'**
  String get keepOneCity;

  /// No description provided for @removeFromFavorites.
  ///
  /// In en, this message translates to:
  /// **'Remove'**
  String get removeFromFavorites;

  /// No description provided for @reorderCity.
  ///
  /// In en, this message translates to:
  /// **'Drag to reorder'**
  String get reorderCity;

  /// No description provided for @cityAddedAt.
  ///
  /// In en, this message translates to:
  /// **'{city} added · {time}'**
  String cityAddedAt(String city, String time);

  /// No description provided for @cityRemovedAt.
  ///
  /// In en, this message translates to:
  /// **'{city} removed · {time}'**
  String cityRemovedAt(String city, String time);

  /// No description provided for @cityPosition.
  ///
  /// In en, this message translates to:
  /// **'City {index} of {count}'**
  String cityPosition(int index, int count);

  /// No description provided for @widgetCity.
  ///
  /// In en, this message translates to:
  /// **'City for this widget'**
  String get widgetCity;

  /// No description provided for @offsetChangeToday.
  ///
  /// In en, this message translates to:
  /// **'{direction, select, forward{Clocks go forward {amount} today} other{Clocks go back {amount} today}}'**
  String offsetChangeToday(String direction, String amount);

  /// No description provided for @offsetChangeTomorrow.
  ///
  /// In en, this message translates to:
  /// **'{direction, select, forward{Clocks go forward {amount} tomorrow} other{Clocks go back {amount} tomorrow}}'**
  String offsetChangeTomorrow(String direction, String amount);

  /// No description provided for @offsetChangeInDays.
  ///
  /// In en, this message translates to:
  /// **'{direction, select, forward{Clocks go forward {amount} in {days} days} other{Clocks go back {amount} in {days} days}}'**
  String offsetChangeInDays(int days, String direction, String amount);

  /// No description provided for @offsetChangeTooltip.
  ///
  /// In en, this message translates to:
  /// **'Daylight saving time change in this city'**
  String get offsetChangeTooltip;

  /// No description provided for @differenceChangeToday.
  ///
  /// In en, this message translates to:
  /// **'Time difference from today: {difference}'**
  String differenceChangeToday(String difference);

  /// No description provided for @differenceChangeTomorrow.
  ///
  /// In en, this message translates to:
  /// **'Time difference from tomorrow: {difference}'**
  String differenceChangeTomorrow(String difference);

  /// No description provided for @differenceChangeInDays.
  ///
  /// In en, this message translates to:
  /// **'Time difference in {days} days: {difference}'**
  String differenceChangeInDays(int days, String difference);

  /// No description provided for @differenceChangeTooltip.
  ///
  /// In en, this message translates to:
  /// **'The clocks change in only one of the two places'**
  String get differenceChangeTooltip;

  /// No description provided for @deviceTimeZone.
  ///
  /// In en, this message translates to:
  /// **'Your time zone'**
  String get deviceTimeZone;

  /// No description provided for @backupExport.
  ///
  /// In en, this message translates to:
  /// **'Export backup'**
  String get backupExport;

  /// No description provided for @backupExportSubtitle.
  ///
  /// In en, this message translates to:
  /// **'Save cities and settings as a JSON file'**
  String get backupExportSubtitle;

  /// No description provided for @backupImport.
  ///
  /// In en, this message translates to:
  /// **'Import backup'**
  String get backupImport;

  /// No description provided for @backupImportSubtitle.
  ///
  /// In en, this message translates to:
  /// **'Restore cities and settings from a JSON file'**
  String get backupImportSubtitle;

  /// No description provided for @backupExported.
  ///
  /// In en, this message translates to:
  /// **'Backup exported'**
  String get backupExported;

  /// No description provided for @backupExportFailed.
  ///
  /// In en, this message translates to:
  /// **'Could not export the backup.'**
  String get backupExportFailed;

  /// No description provided for @backupImportConfirmTitle.
  ///
  /// In en, this message translates to:
  /// **'Restore backup?'**
  String get backupImportConfirmTitle;

  /// No description provided for @backupImportConfirmBody.
  ///
  /// In en, this message translates to:
  /// **'This replaces your current cities and settings with those of the backup.\n\nYour cities: {favorites}\nCustom cities: {custom}'**
  String backupImportConfirmBody(int favorites, int custom);

  /// No description provided for @backupImportServer.
  ///
  /// In en, this message translates to:
  /// **'The wttr.in server changes to {server}.'**
  String backupImportServer(String server);

  /// No description provided for @backupImportWidgets.
  ///
  /// In en, this message translates to:
  /// **'Cities chosen for single widgets are not part of a backup.'**
  String get backupImportWidgets;

  /// No description provided for @backupRestoreAction.
  ///
  /// In en, this message translates to:
  /// **'Restore'**
  String get backupRestoreAction;

  /// No description provided for @backupRestored.
  ///
  /// In en, this message translates to:
  /// **'Backup restored'**
  String get backupRestored;

  /// No description provided for @backupInvalidFile.
  ///
  /// In en, this message translates to:
  /// **'The selected file is not a valid World Clock backup.'**
  String get backupInvalidFile;

  /// No description provided for @backupUnsupportedVersion.
  ///
  /// In en, this message translates to:
  /// **'This backup was created by a newer version of the app (schema v{version}). Please update the app first.'**
  String backupUnsupportedVersion(int version);

  /// No description provided for @backupImportFailed.
  ///
  /// In en, this message translates to:
  /// **'Could not read the backup file.'**
  String get backupImportFailed;

  /// No description provided for @backupRestoreFailed.
  ///
  /// In en, this message translates to:
  /// **'Could not restore the backup.'**
  String get backupRestoreFailed;

  /// No description provided for @backupExportInterrupted.
  ///
  /// In en, this message translates to:
  /// **'The app was closed during the last export, so the saved file may be empty. Please export the backup again.'**
  String get backupExportInterrupted;

  /// No description provided for @chipSunTimes.
  ///
  /// In en, this message translates to:
  /// **'Sunrise & sunset'**
  String get chipSunTimes;

  /// No description provided for @chipMoonPhase.
  ///
  /// In en, this message translates to:
  /// **'Moon phase'**
  String get chipMoonPhase;

  /// No description provided for @chipTimeDiff.
  ///
  /// In en, this message translates to:
  /// **'Time difference'**
  String get chipTimeDiff;

  /// No description provided for @chipCalendarWeek.
  ///
  /// In en, this message translates to:
  /// **'Calendar week'**
  String get chipCalendarWeek;

  /// No description provided for @chipDayOfYear.
  ///
  /// In en, this message translates to:
  /// **'Day of year'**
  String get chipDayOfYear;

  /// No description provided for @chipUtcOffset.
  ///
  /// In en, this message translates to:
  /// **'UTC offset'**
  String get chipUtcOffset;

  /// No description provided for @chipIanaZone.
  ///
  /// In en, this message translates to:
  /// **'IANA time zone'**
  String get chipIanaZone;

  /// No description provided for @chipCoordinates.
  ///
  /// In en, this message translates to:
  /// **'Coordinates'**
  String get chipCoordinates;

  /// No description provided for @navClocks.
  ///
  /// In en, this message translates to:
  /// **'Clocks'**
  String get navClocks;

  /// No description provided for @navMap.
  ///
  /// In en, this message translates to:
  /// **'Map'**
  String get navMap;

  /// No description provided for @resetMapZoom.
  ///
  /// In en, this message translates to:
  /// **'Reset map view'**
  String get resetMapZoom;

  /// No description provided for @navCities.
  ///
  /// In en, this message translates to:
  /// **'Cities'**
  String get navCities;

  /// No description provided for @navSettings.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get navSettings;
}

class _AppLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const _AppLocalizationsDelegate();

  @override
  Future<AppLocalizations> load(Locale locale) {
    return SynchronousFuture<AppLocalizations>(lookupAppLocalizations(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['de', 'en', 'es', 'fr', 'pt'].contains(locale.languageCode);

  @override
  bool shouldReload(_AppLocalizationsDelegate old) => false;
}

AppLocalizations lookupAppLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'de':
      return AppLocalizationsDe();
    case 'en':
      return AppLocalizationsEn();
    case 'es':
      return AppLocalizationsEs();
    case 'fr':
      return AppLocalizationsFr();
    case 'pt':
      return AppLocalizationsPt();
  }

  throw FlutterError(
    'AppLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
