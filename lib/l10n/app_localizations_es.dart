// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Spanish Castilian (`es`).
class AppLocalizationsEs extends AppLocalizations {
  AppLocalizationsEs([String locale = 'es']) : super(locale);

  @override
  String get appTitle => 'World Clock v2';

  @override
  String get settings => 'Ajustes';

  @override
  String get about => 'Acerca de';

  @override
  String get sourceCode => 'Código fuente';

  @override
  String get reportBug => 'Reportar un error';

  @override
  String localTime(String time) {
    return 'Hora local: $time';
  }

  @override
  String get weatherLoading => 'Cargando...';

  @override
  String get connectionError => 'Error de conexión';

  @override
  String get apiError => 'Clima no disponible';

  @override
  String get searchCity => 'Buscar ciudad o país';

  @override
  String get aboutThisApp => 'Acerca de';

  @override
  String get license => 'Licencia';

  @override
  String get contact => 'Contacto';

  @override
  String currentVersion(String version) {
    return 'Versión actual: v$version';
  }

  @override
  String get defaultTheme => 'Tema predeterminado';

  @override
  String get customMaterialColor => 'Color personalizado';

  @override
  String colorPosition(int index, int count) {
    return 'Color $index de $count';
  }

  @override
  String get use24hrFormat => 'Formato de 24 horas';

  @override
  String get showSecondsCities => 'Segundos de las ciudades';

  @override
  String get showSecondsLocal => 'Segundos de la hora local';

  @override
  String get useFahrenheit => 'Usar °F';

  @override
  String get displayMoreInfo => 'Mostrar más información';

  @override
  String get widgetSettings => 'Ajustes del widget';

  @override
  String get widgetPreview => 'Vista previa';

  @override
  String get widgetLayout => 'Diseño';

  @override
  String get layoutDetailed => 'Detallado';

  @override
  String get layoutCompact => 'Compacto';

  @override
  String get widgetTransparency => 'Opacidad del fondo';

  @override
  String get setWttrServer => 'Servidor wttr.in propio';

  @override
  String get saveServer => 'Guardar servidor';

  @override
  String get resetServer => 'Restablecer a wttr.in';

  @override
  String get invalidUrl => 'URL no válida';

  @override
  String get urlSaved => 'URL guardada';

  @override
  String get urlRestored => 'URL restaurada y guardada';

  @override
  String get noChanges => 'No hay cambios para guardar';

  @override
  String get unsavedChanges => 'Cambios sin guardar';

  @override
  String get saveChangesPrompt =>
      'Guarda el nuevo servidor wttr.in o restablécelo antes de salir de los ajustes.';

  @override
  String get serverSuccessNotice =>
      'El clima viene ahora de este servidor. Abre Relojes para comprobar que funciona.';

  @override
  String get ok => 'Aceptar';

  @override
  String get aboutDescription =>
      'World Clock muestra la hora y el clima de tus ciudades. Sus colores siguen los de tu dispositivo o el color que elijas.';

  @override
  String get licenseDescription =>
      'Esta aplicación está bajo la licencia GNU GPL 3.0. Para más detalles, consulta el archivo LICENSE en el repositorio.';

  @override
  String get contactDescription =>
      'Si tienes preguntas o sugerencias, escríbeme en GitHub o abre una incidencia en el repositorio de la aplicación.';

  @override
  String get dataSources => 'Fuentes de datos';

  @override
  String get dataSourcesDescription =>
      'Toca una fuente para abrir su sitio web.';

  @override
  String get geoNamesCredit =>
      'Ciudades con sus coordenadas, poblaciones y nombres en otros idiomas. CC BY 4.0';

  @override
  String get cldrCredit =>
      'Nombres de países y ciudades en otros idiomas. Unicode License v3';

  @override
  String get timeZonesCredit => 'Zonas horarias de los países. Dominio público';

  @override
  String get flagsCredit => 'Banderas';

  @override
  String get weatherCredit => 'Clima, del servidor elegido en los ajustes';

  @override
  String get fontsCredit =>
      'Fuentes Red Hat Display y Pacifico. SIL Open Font License';

  @override
  String get openWebsite => 'Abrir sitio web';

  @override
  String get sortByCity => 'Ciudad';

  @override
  String get sortByCountry => 'País';

  @override
  String get sortByUtc => 'Desfase UTC';

  @override
  String get sortByContinent => 'Continente';

  @override
  String searchHint(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: '$count resultados',
      one: '$count resultado',
    );
    return '$_temp0';
  }

  @override
  String get addCustomCity => 'Añadir ciudad personalizada';

  @override
  String get cityName => 'Nombre de la ciudad';

  @override
  String get country => 'País';

  @override
  String get pickCountryFromList => 'Elige un país de la lista';

  @override
  String get ianaTimeZone => 'Zona horaria IANA';

  @override
  String get pickCountryFirst => 'Elige primero un país';

  @override
  String get timeZoneNotInCountry => 'No es una zona horaria de este país';

  @override
  String get customCityOfflineHint =>
      'La hora funciona sin conexión. Es posible que el clima no esté disponible si wttr.in no reconoce esta ciudad.';

  @override
  String get add => 'Añadir';

  @override
  String get cancel => 'Cancelar';

  @override
  String linkFailed(String url) {
    return 'No se pudo abrir $url';
  }

  @override
  String get editCustomCity => 'Editar ciudad personalizada';

  @override
  String get edit => 'Editar';

  @override
  String get save => 'Guardar';

  @override
  String get ownName => 'Nombre personalizado';

  @override
  String ownNameHelp(String city) {
    return 'Déjalo vacío para mostrar $city.';
  }

  @override
  String get delete => 'Eliminar';

  @override
  String get themeSystem => 'Sistema';

  @override
  String get themeDark => 'Oscuro';

  @override
  String get themeLight => 'Claro';

  @override
  String get sortList => 'Ordenar por';

  @override
  String get showList => 'Mostrar lista';

  @override
  String get showMap => 'Mostrar mapa';

  @override
  String get worldMap => 'Mapa del mundo. La lista tiene las mismas ciudades.';

  @override
  String lastUpdated(String time) {
    return 'Última actualización $time';
  }

  @override
  String get sunrise => 'Amanecer';

  @override
  String get sunset => 'Atardecer';

  @override
  String get polarDay => 'Día polar';

  @override
  String get polarNight => 'Noche polar';

  @override
  String forecast(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Pronóstico de $count días',
      one: 'Pronóstico de 1 día',
    );
    return '$_temp0';
  }

  @override
  String get nextHours => 'Próximas horas';

  @override
  String get today => 'Hoy';

  @override
  String get tomorrow => 'Mañana';

  @override
  String get yesterday => 'Ayer';

  @override
  String get showOverview => 'Mostrar todas las ciudades';

  @override
  String get showSingleCity => 'Mostrar una ciudad';

  @override
  String get feelsLike => 'Sensación térmica';

  @override
  String get humidity => 'Humedad';

  @override
  String get wind => 'Viento';

  @override
  String get chanceOfRain => 'Probabilidad de lluvia';

  @override
  String weatherFor(String place) {
    return 'Clima de $place';
  }

  @override
  String get chanceOfSnow => 'Probabilidad de nieve';

  @override
  String get uvIndex => 'Índice UV';

  @override
  String uvIndexValue(String index, String risk) {
    return '$index · $risk';
  }

  @override
  String get uvRiskLow => 'bajo';

  @override
  String get uvRiskModerate => 'moderado';

  @override
  String get uvRiskHigh => 'alto';

  @override
  String get uvRiskVeryHigh => 'muy alto';

  @override
  String get uvRiskExtreme => 'extremo';

  @override
  String get moonPhase => 'Fase lunar';

  @override
  String get moonNew => 'Luna nueva';

  @override
  String get moonWaxingCrescent => 'Luna creciente';

  @override
  String get moonFirstQuarter => 'Cuarto creciente';

  @override
  String get moonWaxingGibbous => 'Gibosa creciente';

  @override
  String get moonFull => 'Luna llena';

  @override
  String get moonWaningGibbous => 'Gibosa menguante';

  @override
  String get moonLastQuarter => 'Cuarto menguante';

  @override
  String get moonWaningCrescent => 'Luna menguante';

  @override
  String get showForecast => 'Mostrar pronóstico';

  @override
  String get manageCities => 'Gestionar ciudades';

  @override
  String get favorites => 'Tus ciudades';

  @override
  String get allCities => 'Todas las ciudades';

  @override
  String get keepOneCity => 'Debe quedar al menos una ciudad';

  @override
  String get removeFromFavorites => 'Quitar';

  @override
  String get reorderCity => 'Arrastra para ordenar';

  @override
  String cityAddedAt(String city, String time) {
    return '$city añadida · $time';
  }

  @override
  String cityRemovedAt(String city, String time) {
    return '$city quitada · $time';
  }

  @override
  String cityPosition(int index, int count) {
    return 'Ciudad $index de $count';
  }

  @override
  String get widgetCity => 'Ciudad del widget';

  @override
  String offsetChangeToday(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Hoy el reloj se adelanta $amount',
      'other': 'Hoy el reloj se atrasa $amount',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeTomorrow(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Mañana el reloj se adelanta $amount',
      'other': 'Mañana el reloj se atrasa $amount',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeInDays(int days, String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'En $days días el reloj se adelanta $amount',
      'other': 'En $days días el reloj se atrasa $amount',
    });
    return '$_temp0';
  }

  @override
  String get offsetChangeTooltip => 'Cambio de hora en esta ciudad';

  @override
  String differenceChangeToday(String difference) {
    return 'Diferencia horaria a partir de hoy: $difference';
  }

  @override
  String differenceChangeTomorrow(String difference) {
    return 'Diferencia horaria a partir de mañana: $difference';
  }

  @override
  String differenceChangeInDays(int days, String difference) {
    return 'Diferencia horaria en $days días: $difference';
  }

  @override
  String get differenceChangeTooltip =>
      'El cambio de hora solo ocurre en uno de los dos lugares';

  @override
  String get deviceTimeZone => 'Tu zona horaria';

  @override
  String get backupExport => 'Exportar copia de seguridad';

  @override
  String get backupExportSubtitle =>
      'Guardar ciudades y ajustes como archivo JSON';

  @override
  String get backupImport => 'Importar copia de seguridad';

  @override
  String get backupImportSubtitle =>
      'Restaurar ciudades y ajustes desde un archivo JSON';

  @override
  String get backupExported => 'Copia de seguridad exportada';

  @override
  String get backupExportFailed => 'No se pudo exportar la copia de seguridad.';

  @override
  String get backupImportConfirmTitle => '¿Restaurar copia de seguridad?';

  @override
  String backupImportConfirmBody(int favorites, int custom) {
    return 'Esto reemplazará tus ciudades y ajustes actuales por los de la copia de seguridad.\n\nTus ciudades: $favorites\nCiudades personalizadas: $custom';
  }

  @override
  String backupImportServer(String server) {
    return 'El servidor wttr.in cambiará a $server.';
  }

  @override
  String get backupImportWidgets =>
      'Las ciudades elegidas para widgets concretos no forman parte de la copia de seguridad.';

  @override
  String get backupRestoreAction => 'Restaurar';

  @override
  String get backupRestored => 'Copia de seguridad restaurada';

  @override
  String get backupInvalidFile =>
      'El archivo seleccionado no es una copia de seguridad válida de World Clock.';

  @override
  String backupUnsupportedVersion(int version) {
    return 'Esta copia de seguridad se creó con una versión más reciente de la aplicación (esquema v$version). Actualiza la aplicación primero.';
  }

  @override
  String get backupImportFailed =>
      'No se pudo leer el archivo de copia de seguridad.';

  @override
  String get backupRestoreFailed =>
      'No se pudo restaurar la copia de seguridad.';

  @override
  String get backupExportInterrupted =>
      'La aplicación se cerró durante la última exportación, por lo que el archivo guardado puede estar vacío. Exporta la copia de seguridad de nuevo.';

  @override
  String get chipSunTimes => 'Amanecer y atardecer';

  @override
  String get chipMoonPhase => 'Fase lunar';

  @override
  String get chipTimeDiff => 'Diferencia horaria';

  @override
  String get chipCalendarWeek => 'Semana del año';

  @override
  String get chipDayOfYear => 'Día del año';

  @override
  String get chipUtcOffset => 'Desfase UTC';

  @override
  String get chipIanaZone => 'Zona horaria IANA';

  @override
  String get chipCoordinates => 'Coordenadas';

  @override
  String get navClocks => 'Relojes';

  @override
  String get navMap => 'Mapa';

  @override
  String get resetMapZoom => 'Restablecer vista del mapa';

  @override
  String get navCities => 'Ciudades';

  @override
  String get navSettings => 'Ajustes';
}
