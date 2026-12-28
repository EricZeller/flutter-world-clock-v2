// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for German (`de`).
class AppLocalizationsDe extends AppLocalizations {
  AppLocalizationsDe([String locale = 'de']) : super(locale);

  @override
  String get appTitle => 'World Clock v2';

  @override
  String get settings => 'Einstellungen';

  @override
  String get about => 'Über';

  @override
  String get sourceCode => 'Quellcode';

  @override
  String get reportBug => 'Fehler melden';

  @override
  String localTime(String time) {
    return 'Lokale Zeit: $time';
  }

  @override
  String get weatherLoading => 'Lädt...';

  @override
  String get connectionError => 'Verbindungsfehler';

  @override
  String get apiError => 'Wetter nicht verfügbar';

  @override
  String get searchCity => 'Stadt suchen';

  @override
  String get aboutThisApp => 'Über diese App';

  @override
  String get license => 'Lizenz';

  @override
  String get contact => 'Kontakt';

  @override
  String currentVersion(String version) {
    return 'Aktuelle Version: v$version';
  }

  @override
  String get defaultTheme => 'Standard-Design';

  @override
  String get customMaterialColor => 'Eigene Material Farbe';

  @override
  String get selectColor => 'Farbe wählen';

  @override
  String get showSeconds => 'Sekunden anzeigen';

  @override
  String get worldClock => 'Weltuhr';

  @override
  String get local => 'Lokal';

  @override
  String get use24hrFormat => '24h-Format nutzen';

  @override
  String get useFahrenheit => '°F nutzen';

  @override
  String get displayMoreInfo => 'Mehr Infos auf Startbildschirm';

  @override
  String get widgetSettings => 'Widget-Einstellungen';

  @override
  String get widgetPreview => 'Vorschau';

  @override
  String get widgetLayout => 'Layout';

  @override
  String get layoutDetailed => 'Detailliert';

  @override
  String get layoutCompact => 'Kompakt';

  @override
  String get widgetTransparency => 'Widget Transparenz';

  @override
  String get setWttrServer => 'Eigener wttr.in Server';

  @override
  String get invalidUrl => 'Ungültige URL';

  @override
  String get urlSaved => 'URL gespeichert';

  @override
  String get urlRestored => 'URL wiederhergestellt und gespeichert';

  @override
  String get noChanges => 'Keine Änderungen zum Speichern';

  @override
  String get unsavedChanges => 'Ungespeicherte Änderungen';

  @override
  String get saveChangesPrompt =>
      'Bitte speichere die Änderungen am wttr.in Server';

  @override
  String get apiUpdateNotice => 'API wird in maximal 30 Sekunden aktualisiert.';

  @override
  String get serverSuccessNotice =>
      'wttr.in Server gesetzt. \nBitte prüfe den Startbildschirm um sicherzugehen, dass der Server korrekt arbeitet. \nAPI wird in maximal 30 Sekunden aktualisiert.';

  @override
  String get ok => 'OK';

  @override
  String get aboutDescription =>
      'Weltuhr ist eine Flutter-App, die die aktuelle Zeit und das Wetter für verschiedene Städte anzeigt. Die App nutzt das Material You Theme, um eine moderne und anpassbare Benutzererfahrung zu bieten.\nSchau dir die zahlreichen Einstellungen für eine noch persönlichere Erfahrung an.';

  @override
  String get licenseDescription =>
      'Diese App ist unter der GNU GPL 3.0 lizenziert. Weitere Details findest du in der LICENSE-Datei im Repository.';

  @override
  String get contactDescription =>
      'Wenn du Fragen oder Vorschläge hast, kontaktiere mich gerne über GitHub oder öffne ein Issue im Repository dieser App.';

  @override
  String get dataSources => 'Datenquellen';

  @override
  String get dataSourcesDescription =>
      'Tippe auf eine Quelle, um ihre Website zu öffnen.';

  @override
  String get geoNamesCredit =>
      'Städte mit Koordinaten, Einwohnerzahlen und Namen in anderen Sprachen. CC BY 4.0';

  @override
  String get cldrCredit =>
      'Länder- und Städtenamen in anderen Sprachen. Unicode License v3';

  @override
  String get timeZonesCredit => 'Zeitzonen der Länder. Gemeinfrei';

  @override
  String get flagsCredit => 'Flaggen';

  @override
  String get weatherCredit =>
      'Wetter, vom in den Einstellungen gewählten Server';

  @override
  String get fontsCredit =>
      'Schriften Red Hat Display und Pacifico. SIL Open Font License';

  @override
  String get openWebsite => 'Website öffnen';

  @override
  String get sortByCity => 'Nach Stadt sortieren';

  @override
  String get sortByCountry => 'Nach Land sortieren';

  @override
  String get sortByUtc => 'Nach UTC-Zeitzone sortieren';

  @override
  String get sortByContinent => 'Nach Kontinent/Region sortieren';

  @override
  String searchHint(int count) {
    return 'Stadt oder Land suchen ($count gefunden)';
  }

  @override
  String get addCustomCity => 'Eigene Stadt hinzufügen';

  @override
  String get cityName => 'Stadtname';

  @override
  String get country => 'Land';

  @override
  String get pickCountryFromList => 'Wähle ein Land aus der Liste';

  @override
  String get ianaTimeZone => 'IANA-Zeitzone';

  @override
  String get pickCountryFirst => 'Wähle zuerst ein Land';

  @override
  String get timeZoneNotInCountry => 'Keine Zeitzone dieses Landes';

  @override
  String get customCityOfflineHint =>
      'Die Uhrzeit funktioniert offline. Das Wetter ist möglicherweise nicht verfügbar, wenn wttr.in diese Stadt nicht kennt.';

  @override
  String get add => 'Hinzufügen';

  @override
  String get cancel => 'Abbrechen';

  @override
  String linkFailed(String url) {
    return '$url konnte nicht geöffnet werden';
  }

  @override
  String get editCustomCity => 'Eigene Stadt bearbeiten';

  @override
  String get edit => 'Bearbeiten';

  @override
  String get ownName => 'Eigener Name';

  @override
  String ownNameHelp(String city) {
    return 'Leer lassen, um $city anzuzeigen.';
  }

  @override
  String get delete => 'Löschen';

  @override
  String get themeSystem => 'System';

  @override
  String get themeDark => 'Dunkel';

  @override
  String get themeLight => 'Hell';

  @override
  String get sortList => 'Liste sortieren';

  @override
  String get showList => 'Liste anzeigen';

  @override
  String get showMap => 'Karte anzeigen';

  @override
  String lastUpdated(String time) {
    return 'Zuletzt aktualisiert $time';
  }

  @override
  String get sunrise => 'Sonnenaufgang';

  @override
  String get sunset => 'Sonnenuntergang';

  @override
  String get polarDay => 'Polartag';

  @override
  String get polarNight => 'Polarnacht';

  @override
  String forecast(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count-Tage-Vorhersage',
      one: '1-Tages-Vorhersage',
    );
    return '$_temp0';
  }

  @override
  String get nextHours => 'Nächste Stunden';

  @override
  String get today => 'Heute';

  @override
  String get tomorrow => 'Morgen';

  @override
  String get yesterday => 'Gestern';

  @override
  String get showOverview => 'Alle Städte anzeigen';

  @override
  String get showSingleCity => 'Einzelne Stadt anzeigen';

  @override
  String feelsLike(String temperature) {
    return 'Gefühlt $temperature';
  }

  @override
  String get humidity => 'Luftfeuchtigkeit';

  @override
  String get wind => 'Wind';

  @override
  String get chanceOfRain => 'Regenwahrscheinlichkeit';

  @override
  String weatherFor(String place) {
    return 'Wetter für $place';
  }

  @override
  String get chanceOfSnow => 'Schneewahrscheinlichkeit';

  @override
  String get uvIndex => 'UV-Index';

  @override
  String uvIndexValue(String index, String risk) {
    return 'UV $index · $risk';
  }

  @override
  String get uvRiskLow => 'niedrig';

  @override
  String get uvRiskModerate => 'mäßig';

  @override
  String get uvRiskHigh => 'hoch';

  @override
  String get uvRiskVeryHigh => 'sehr hoch';

  @override
  String get uvRiskExtreme => 'extrem';

  @override
  String get moonPhase => 'Mondphase';

  @override
  String get moonNew => 'Neumond';

  @override
  String get moonWaxingCrescent => 'Zunehmende Sichel';

  @override
  String get moonFirstQuarter => 'Erstes Viertel';

  @override
  String get moonWaxingGibbous => 'Zunehmender Mond';

  @override
  String get moonFull => 'Vollmond';

  @override
  String get moonWaningGibbous => 'Abnehmender Mond';

  @override
  String get moonLastQuarter => 'Letztes Viertel';

  @override
  String get moonWaningCrescent => 'Abnehmende Sichel';

  @override
  String get showForecast => 'Vorhersage anzeigen';

  @override
  String get manageCities => 'Städte verwalten';

  @override
  String get favorites => 'Deine Städte';

  @override
  String get allCities => 'Alle Städte';

  @override
  String get keepOneCity => 'Mindestens eine Stadt muss bleiben';

  @override
  String get removeFromFavorites => 'Entfernen';

  @override
  String get reorderCity => 'Zum Sortieren ziehen';

  @override
  String cityAddedAt(String city, String time) {
    return '$city hinzugefügt · $time';
  }

  @override
  String cityRemovedAt(String city, String time) {
    return '$city entfernt · $time';
  }

  @override
  String cityPosition(int index, int count) {
    return 'Stadt $index von $count';
  }

  @override
  String get widgetCity => 'Stadt für dieses Widget';

  @override
  String offsetChangeToday(String change) {
    return 'Zeitumstellung heute: $change';
  }

  @override
  String offsetChangeTomorrow(String change) {
    return 'Zeitumstellung morgen: $change';
  }

  @override
  String offsetChangeInDays(int days, String change) {
    return 'Zeitumstellung in $days Tagen: $change';
  }

  @override
  String get offsetChangeTooltip => 'Zeitumstellung in dieser Stadt';

  @override
  String differenceChangeToday(String difference) {
    return 'Zeitunterschied ab heute: $difference';
  }

  @override
  String differenceChangeTomorrow(String difference) {
    return 'Zeitunterschied ab morgen: $difference';
  }

  @override
  String differenceChangeInDays(int days, String difference) {
    return 'Zeitunterschied in $days Tagen: $difference';
  }

  @override
  String get differenceChangeTooltip =>
      'Nur an einem der beiden Orte wird die Uhr umgestellt';

  @override
  String get deviceTimeZone => 'Deine Zeitzone';

  @override
  String get backupExport => 'Backup exportieren';

  @override
  String get backupExportSubtitle =>
      'Städte und Einstellungen als JSON-Datei speichern';

  @override
  String get backupImport => 'Backup importieren';

  @override
  String get backupImportSubtitle =>
      'Städte und Einstellungen aus einer JSON-Datei wiederherstellen';

  @override
  String get backupExported => 'Backup exportiert';

  @override
  String get backupExportFailed => 'Das Backup konnte nicht exportiert werden.';

  @override
  String get backupImportConfirmTitle => 'Backup wiederherstellen?';

  @override
  String backupImportConfirmBody(int favorites, int custom) {
    return 'Dies ersetzt deine aktuellen Städte und Einstellungen durch die aus dem Backup.\n\nFavoriten: $favorites\nEigene Städte: $custom';
  }

  @override
  String backupImportServer(String server) {
    return 'Der wttr.in Server ändert sich zu $server.';
  }

  @override
  String get backupImportWidgets =>
      'Städte, die du für einzelne Widgets gewählt hast, sind nicht Teil des Backups.';

  @override
  String get backupRestoreAction => 'Wiederherstellen';

  @override
  String get backupRestored => 'Backup wiederhergestellt';

  @override
  String get backupInvalidFile =>
      'Die ausgewählte Datei ist kein gültiges World-Clock-Backup.';

  @override
  String backupUnsupportedVersion(int version) {
    return 'Dieses Backup wurde mit einer neueren App-Version erstellt (Schema v$version). Bitte aktualisiere zuerst die App.';
  }

  @override
  String get backupImportFailed =>
      'Die Backup-Datei konnte nicht gelesen werden.';

  @override
  String get backupRestoreFailed =>
      'Das Backup konnte nicht wiederhergestellt werden.';

  @override
  String get backupExportInterrupted =>
      'Die App wurde während des letzten Exports beendet, die gespeicherte Datei ist daher möglicherweise leer. Bitte exportiere das Backup noch einmal.';

  @override
  String get chipSunTimes => 'Sonnenauf- & -untergang';

  @override
  String get chipMoonPhase => 'Mondphase';

  @override
  String get chipTimeDiff => 'Zeitunterschied';

  @override
  String get chipCalendarWeek => 'Kalenderwoche';

  @override
  String get chipDayOfYear => 'Tag des Jahres';

  @override
  String get chipUtcOffset => 'UTC-Versatz';

  @override
  String get chipIanaZone => 'IANA-Zeitzone';

  @override
  String get chipCoordinates => 'Koordinaten';

  @override
  String get navClocks => 'Uhren';

  @override
  String get navCities => 'Städte';

  @override
  String get navSettings => 'Einstellungen';
}
