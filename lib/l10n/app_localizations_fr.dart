// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for French (`fr`).
class AppLocalizationsFr extends AppLocalizations {
  AppLocalizationsFr([String locale = 'fr']) : super(locale);

  @override
  String get appTitle => 'World Clock v2';

  @override
  String get settings => 'Paramètres';

  @override
  String get about => 'À propos';

  @override
  String get sourceCode => 'Code source';

  @override
  String get reportBug => 'Signaler un bug';

  @override
  String localTime(String time) {
    return 'Heure locale : $time';
  }

  @override
  String get weatherLoading => 'Chargement...';

  @override
  String get connectionError => 'Erreur de connexion';

  @override
  String get apiError => 'Météo indisponible';

  @override
  String get searchCity => 'Rechercher ville ou pays';

  @override
  String get aboutThisApp => 'À propos';

  @override
  String get license => 'Licence';

  @override
  String get contact => 'Contact';

  @override
  String currentVersion(String version) {
    return 'Version actuelle : v$version';
  }

  @override
  String get defaultTheme => 'Thème par défaut';

  @override
  String get customMaterialColor => 'Couleur personnalisée';

  @override
  String colorPosition(int index, int count) {
    return 'Couleur $index sur $count';
  }

  @override
  String get use24hrFormat => 'Format 24 heures';

  @override
  String get showSecondsCities => 'Secondes des villes';

  @override
  String get showSecondsLocal => 'Secondes de l\'heure locale';

  @override
  String get useFahrenheit => 'Utiliser °F';

  @override
  String get displayMoreInfo => 'Afficher plus d\'informations';

  @override
  String get widgetSettings => 'Paramètres du widget';

  @override
  String get widgetPreview => 'Aperçu';

  @override
  String get widgetLayout => 'Disposition';

  @override
  String get layoutDetailed => 'Détaillée';

  @override
  String get layoutCompact => 'Compacte';

  @override
  String get widgetTransparency => 'Opacité du fond';

  @override
  String get setWttrServer => 'Serveur wttr.in personnalisé';

  @override
  String get saveServer => 'Enregistrer le serveur';

  @override
  String get resetServer => 'Rétablir wttr.in';

  @override
  String get invalidUrl => 'URL invalide';

  @override
  String get urlSaved => 'URL enregistrée';

  @override
  String get urlRestored => 'URL restaurée et enregistrée';

  @override
  String get noChanges => 'Aucun changement à enregistrer';

  @override
  String get unsavedChanges => 'Changements non enregistrés';

  @override
  String get saveChangesPrompt =>
      'Enregistrez le nouveau serveur wttr.in ou réinitialisez-le avant de quitter les paramètres.';

  @override
  String get serverSuccessNotice =>
      'La météo vient désormais de ce serveur. Ouvrez Horloges pour vérifier qu\'il fonctionne.';

  @override
  String get ok => 'OK';

  @override
  String get aboutDescription =>
      'World Clock affiche l\'heure et la météo de vos villes. Ses couleurs suivent celles de votre appareil ou la couleur que vous choisissez.';

  @override
  String get licenseDescription =>
      'Cette application est sous licence GNU GPL 3.0. Pour plus de détails, consultez le fichier LICENSE dans le dépôt.';

  @override
  String get contactDescription =>
      'Si vous avez des questions ou des suggestions, écrivez-moi sur GitHub ou ouvrez un ticket dans le dépôt de l\'application.';

  @override
  String get dataSources => 'Sources des données';

  @override
  String get dataSourcesDescription =>
      'Touchez une source pour ouvrir son site web.';

  @override
  String get geoNamesCredit =>
      'Villes avec leurs coordonnées, populations et noms dans d\'autres langues. CC BY 4.0';

  @override
  String get cldrCredit =>
      'Noms des pays et des villes dans d\'autres langues. Unicode License v3';

  @override
  String get timeZonesCredit => 'Fuseaux horaires des pays. Domaine public';

  @override
  String get flagsCredit => 'Drapeaux';

  @override
  String get weatherCredit => 'Météo, du serveur choisi dans les paramètres';

  @override
  String get fontsCredit =>
      'Polices Red Hat Display et Pacifico. SIL Open Font License';

  @override
  String get openWebsite => 'Ouvrir le site web';

  @override
  String get sortByCity => 'Ville';

  @override
  String get sortByCountry => 'Pays';

  @override
  String get sortByUtc => 'Décalage UTC';

  @override
  String get sortByContinent => 'Continent';

  @override
  String searchHint(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count résultats',
      one: '$count résultat',
    );
    return '$_temp0';
  }

  @override
  String get addCustomCity => 'Ajouter une ville personnalisée';

  @override
  String get cityName => 'Nom de la ville';

  @override
  String get country => 'Pays';

  @override
  String get pickCountryFromList => 'Choisissez un pays dans la liste';

  @override
  String get ianaTimeZone => 'Fuseau horaire IANA';

  @override
  String get pickCountryFirst => 'Choisissez d\'abord un pays';

  @override
  String get timeZoneNotInCountry => 'Pas un fuseau horaire de ce pays';

  @override
  String get customCityOfflineHint =>
      'L\'heure fonctionne hors ligne. La météo peut être indisponible si wttr.in ne connaît pas cette ville.';

  @override
  String get add => 'Ajouter';

  @override
  String get cancel => 'Annuler';

  @override
  String linkFailed(String url) {
    return 'Impossible d\'ouvrir $url';
  }

  @override
  String get editCustomCity => 'Modifier la ville personnalisée';

  @override
  String get edit => 'Modifier';

  @override
  String get save => 'Enregistrer';

  @override
  String get ownName => 'Nom personnalisé';

  @override
  String ownNameHelp(String city) {
    return 'Laissez vide pour afficher $city.';
  }

  @override
  String get delete => 'Supprimer';

  @override
  String get themeSystem => 'Système';

  @override
  String get themeDark => 'Sombre';

  @override
  String get themeLight => 'Clair';

  @override
  String get sortList => 'Trier par';

  @override
  String get showList => 'Afficher la liste';

  @override
  String get showMap => 'Afficher la carte';

  @override
  String get worldMap => 'Carte du monde. La liste contient les mêmes villes.';

  @override
  String lastUpdated(String time) {
    return 'Dernière mise à jour $time';
  }

  @override
  String get sunrise => 'Lever du soleil';

  @override
  String get sunset => 'Coucher du soleil';

  @override
  String get polarDay => 'Jour polaire';

  @override
  String get polarNight => 'Nuit polaire';

  @override
  String forecast(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Prévisions sur $count jours',
      one: 'Prévisions sur 1 jour',
    );
    return '$_temp0';
  }

  @override
  String get nextHours => 'Prochaines heures';

  @override
  String get today => 'Aujourd\'hui';

  @override
  String get tomorrow => 'Demain';

  @override
  String get yesterday => 'Hier';

  @override
  String get showOverview => 'Afficher toutes les villes';

  @override
  String get showSingleCity => 'Afficher une seule ville';

  @override
  String get feelsLike => 'Ressenti';

  @override
  String get humidity => 'Humidité';

  @override
  String get wind => 'Vent';

  @override
  String get chanceOfRain => 'Risque de pluie';

  @override
  String weatherFor(String place) {
    return 'Météo pour $place';
  }

  @override
  String get chanceOfSnow => 'Risque de neige';

  @override
  String get uvIndex => 'Indice UV';

  @override
  String uvIndexValue(String index, String risk) {
    return '$index · $risk';
  }

  @override
  String get uvRiskLow => 'faible';

  @override
  String get uvRiskModerate => 'modéré';

  @override
  String get uvRiskHigh => 'élevé';

  @override
  String get uvRiskVeryHigh => 'très élevé';

  @override
  String get uvRiskExtreme => 'extrême';

  @override
  String get moonPhase => 'Phase de la lune';

  @override
  String get moonNew => 'Nouvelle lune';

  @override
  String get moonWaxingCrescent => 'Premier croissant';

  @override
  String get moonFirstQuarter => 'Premier quartier';

  @override
  String get moonWaxingGibbous => 'Gibbeuse croissante';

  @override
  String get moonFull => 'Pleine lune';

  @override
  String get moonWaningGibbous => 'Gibbeuse décroissante';

  @override
  String get moonLastQuarter => 'Dernier quartier';

  @override
  String get moonWaningCrescent => 'Dernier croissant';

  @override
  String get showForecast => 'Afficher les prévisions';

  @override
  String get manageCities => 'Gérer les villes';

  @override
  String get favorites => 'Vos villes';

  @override
  String get allCities => 'Toutes les villes';

  @override
  String get keepOneCity => 'Au moins une ville doit rester';

  @override
  String get removeFromFavorites => 'Retirer';

  @override
  String get reorderCity => 'Faites glisser pour trier';

  @override
  String cityAddedAt(String city, String time) {
    return '$city ajoutée · $time';
  }

  @override
  String cityRemovedAt(String city, String time) {
    return '$city retirée · $time';
  }

  @override
  String cityPosition(int index, int count) {
    return 'Ville $index sur $count';
  }

  @override
  String get widgetCity => 'Ville du widget';

  @override
  String offsetChangeToday(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Aujourd\'hui, on avance l\'heure de $amount',
      'other': 'Aujourd\'hui, on recule l\'heure de $amount',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeTomorrow(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Demain, on avance l\'heure de $amount',
      'other': 'Demain, on recule l\'heure de $amount',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeInDays(int days, String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Dans $days jours, on avance l\'heure de $amount',
      'other': 'Dans $days jours, on recule l\'heure de $amount',
    });
    return '$_temp0';
  }

  @override
  String get offsetChangeTooltip => 'Changement d\'heure dans cette ville';

  @override
  String differenceChangeToday(String difference) {
    return 'Décalage horaire dès aujourd\'hui : $difference';
  }

  @override
  String differenceChangeTomorrow(String difference) {
    return 'Décalage horaire dès demain : $difference';
  }

  @override
  String differenceChangeInDays(int days, String difference) {
    return 'Décalage horaire dans $days jours : $difference';
  }

  @override
  String get differenceChangeTooltip =>
      'Le changement d\'heure n\'a lieu que dans l\'un des deux endroits';

  @override
  String get deviceTimeZone => 'Votre fuseau horaire';

  @override
  String get backupExport => 'Exporter la sauvegarde';

  @override
  String get backupExportSubtitle =>
      'Enregistrer les villes et paramètres en fichier JSON';

  @override
  String get backupImport => 'Importer la sauvegarde';

  @override
  String get backupImportSubtitle =>
      'Restaurer les villes et paramètres depuis un fichier JSON';

  @override
  String get backupExported => 'Sauvegarde exportée';

  @override
  String get backupExportFailed => 'Impossible d\'exporter la sauvegarde.';

  @override
  String get backupImportConfirmTitle => 'Restaurer la sauvegarde ?';

  @override
  String backupImportConfirmBody(int favorites, int custom) {
    return 'Cela remplace vos villes et paramètres actuels par ceux de la sauvegarde.\n\nVos villes : $favorites\nVilles personnalisées : $custom';
  }

  @override
  String backupImportServer(String server) {
    return 'Le serveur wttr.in devient $server.';
  }

  @override
  String get backupImportWidgets =>
      'Les villes choisies pour certains widgets ne font pas partie de la sauvegarde.';

  @override
  String get backupRestoreAction => 'Restaurer';

  @override
  String get backupRestored => 'Sauvegarde restaurée';

  @override
  String get backupInvalidFile =>
      'Le fichier sélectionné n\'est pas une sauvegarde World Clock valide.';

  @override
  String backupUnsupportedVersion(int version) {
    return 'Cette sauvegarde a été créée par une version plus récente de l\'application (schéma v$version). Veuillez d\'abord mettre à jour l\'application.';
  }

  @override
  String get backupImportFailed =>
      'Impossible de lire le fichier de sauvegarde.';

  @override
  String get backupRestoreFailed => 'Impossible de restaurer la sauvegarde.';

  @override
  String get backupExportInterrupted =>
      'L\'application a été fermée pendant la dernière exportation, le fichier enregistré est donc peut-être vide. Veuillez exporter à nouveau la sauvegarde.';

  @override
  String get chipSunTimes => 'Lever et coucher du soleil';

  @override
  String get chipMoonPhase => 'Phase de la lune';

  @override
  String get chipTimeDiff => 'Décalage horaire';

  @override
  String get chipCalendarWeek => 'Semaine';

  @override
  String get chipDayOfYear => 'Jour de l\'année';

  @override
  String get chipUtcOffset => 'Décalage UTC';

  @override
  String get chipIanaZone => 'Fuseau horaire IANA';

  @override
  String get chipCoordinates => 'Coordonnées';

  @override
  String get navClocks => 'Horloges';

  @override
  String get navMap => 'Carte';

  @override
  String get resetMapZoom => 'Réinitialiser la vue';

  @override
  String get navCities => 'Villes';

  @override
  String get navSettings => 'Paramètres';
}
