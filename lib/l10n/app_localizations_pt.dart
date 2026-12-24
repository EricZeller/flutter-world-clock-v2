// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Portuguese (`pt`).
class AppLocalizationsPt extends AppLocalizations {
  AppLocalizationsPt([String locale = 'pt']) : super(locale);

  @override
  String get appTitle => 'World Clock v2';

  @override
  String get settings => 'Configurações';

  @override
  String get about => 'Sobre';

  @override
  String get sourceCode => 'Código-fonte';

  @override
  String get reportBug => 'Relatar um erro';

  @override
  String localTime(String time) {
    return 'Hora local: $time';
  }

  @override
  String get weatherLoading => 'Carregando...';

  @override
  String get connectionError => 'Erro de conexão';

  @override
  String get apiError => 'Clima indisponível';

  @override
  String get searchCity => 'Pesquisar cidade';

  @override
  String get aboutThisApp => 'Sobre este aplicativo';

  @override
  String get license => 'Licença';

  @override
  String get contact => 'Contato';

  @override
  String currentVersion(String version) {
    return 'Versão atual: v$version';
  }

  @override
  String get defaultTheme => 'Tema padrão';

  @override
  String get customMaterialColor => 'Cor Material personalizada';

  @override
  String get selectColor => 'Selecionar cor';

  @override
  String get showSeconds => 'Mostrar segundos';

  @override
  String get worldClock => 'Relógio mundial';

  @override
  String get local => 'Local';

  @override
  String get use24hrFormat => 'Usar formato de 24 horas';

  @override
  String get useFahrenheit => 'Usar °F';

  @override
  String get displayMoreInfo => 'Mostrar mais informações na tela inicial';

  @override
  String get widgetSettings => 'Configurações do widget';

  @override
  String get widgetPreview => 'Pré-visualização';

  @override
  String get widgetLayout => 'Layout';

  @override
  String get layoutDetailed => 'Detalhado';

  @override
  String get layoutCompact => 'Compacto';

  @override
  String get widgetTransparency => 'Transparência do widget';

  @override
  String get setWttrServer => 'Definir servidor wttr.in';

  @override
  String get invalidUrl => 'URL inválida';

  @override
  String get urlSaved => 'URL salva';

  @override
  String get urlRestored => 'URL restaurada e salva';

  @override
  String get noChanges => 'Nenhuma alteração para salvar';

  @override
  String get unsavedChanges => 'Alterações não salvas';

  @override
  String get saveChangesPrompt =>
      'Salve as alterações feitas no servidor wttr.in';

  @override
  String get apiUpdateNotice =>
      'A API será atualizada em no máximo 30 segundos.';

  @override
  String get serverSuccessNotice =>
      'Servidor wttr.in configurado. \nVerifique a tela inicial para confirmar que o servidor está funcionando corretamente. \nA API será atualizada em no máximo 30 segundos.';

  @override
  String get ok => 'OK';

  @override
  String get aboutDescription =>
      'O World Clock é um aplicativo Flutter que mostra a hora atual e o clima de várias cidades. O aplicativo usa o tema Material You para oferecer uma experiência moderna e personalizável.\nConfira as diversas configurações para uma experiência ainda mais personalizada.';

  @override
  String get licenseDescription =>
      'Este aplicativo está licenciado sob a GNU GPL 3.0. Para mais detalhes, consulte o arquivo LICENSE no repositório.';

  @override
  String get contactDescription =>
      'Se tiver alguma dúvida ou sugestão, entre em contato pelo GitHub ou abra uma issue no repositório deste aplicativo.';

  @override
  String get dataSources => 'Fontes de dados';

  @override
  String get dataSourcesDescription => 'Toque em uma fonte para abrir o site.';

  @override
  String get geoNamesCredit =>
      'Cidades com coordenadas, populações e nomes em outros idiomas. CC BY 4.0';

  @override
  String get cldrCredit =>
      'Nomes de países e cidades em outros idiomas. Unicode License v3';

  @override
  String get timeZonesCredit => 'Fusos horários dos países. Domínio público';

  @override
  String get flagsCredit => 'Bandeiras';

  @override
  String get weatherCredit => 'Tempo, do servidor escolhido nas configurações';

  @override
  String get fontsCredit =>
      'Fontes Red Hat Display e Pacifico. SIL Open Font License';

  @override
  String get openWebsite => 'Abrir site';

  @override
  String get sortByCity => 'Ordenar por cidade';

  @override
  String get sortByCountry => 'Ordenar por país';

  @override
  String get sortByUtc => 'Ordenar por fuso horário UTC';

  @override
  String get sortByContinent => 'Ordenar por continente/região';

  @override
  String searchHint(int count) {
    return 'Pesquisar cidade ou país ($count encontrados)';
  }

  @override
  String get addCustomCity => 'Adicionar cidade personalizada';

  @override
  String get cityName => 'Nome da cidade';

  @override
  String get country => 'País';

  @override
  String get pickCountryFromList => 'Escolha um país da lista';

  @override
  String get ianaTimeZone => 'Fuso horário IANA';

  @override
  String get pickCountryFirst => 'Escolha primeiro um país';

  @override
  String get timeZoneNotInCountry => 'Não é um fuso horário deste país';

  @override
  String get customCityOfflineHint =>
      'O horário funciona offline. O clima pode não estar disponível se o wttr.in não reconhecer esta cidade.';

  @override
  String get add => 'Adicionar';

  @override
  String get cancel => 'Cancelar';

  @override
  String linkFailed(String url) {
    return 'Não foi possível abrir $url';
  }

  @override
  String get editCustomCity => 'Editar cidade personalizada';

  @override
  String get edit => 'Editar';

  @override
  String get ownName => 'Nome personalizado';

  @override
  String ownNameHelp(String city) {
    return 'Deixe em branco para mostrar $city.';
  }

  @override
  String get delete => 'Excluir';

  @override
  String get themeSystem => 'Sistema';

  @override
  String get themeDark => 'Escuro';

  @override
  String get themeLight => 'Claro';

  @override
  String get sortList => 'Ordenar a lista';

  @override
  String get showList => 'Mostrar lista';

  @override
  String get showMap => 'Mostrar mapa';

  @override
  String lastUpdated(String time) {
    return 'Última atualização $time';
  }

  @override
  String get sunrise => 'Nascer do sol';

  @override
  String get sunset => 'Pôr do sol';

  @override
  String get polarDay => 'Dia polar';

  @override
  String get polarNight => 'Noite polar';

  @override
  String forecast(int count) {
    String _temp0 = intl.Intl.pluralLogic(
      count,
      locale: localeName,
      other: 'Previsão de $count dias',
      one: 'Previsão de 1 dia',
    );
    return '$_temp0';
  }

  @override
  String get nextHours => 'Próximas horas';

  @override
  String get today => 'Hoje';

  @override
  String get tomorrow => 'Amanhã';

  @override
  String get yesterday => 'Ontem';

  @override
  String get showOverview => 'Mostrar todas as cidades';

  @override
  String get showSingleCity => 'Mostrar uma cidade';

  @override
  String feelsLike(String temperature) {
    return 'Sensação $temperature';
  }

  @override
  String get humidity => 'Umidade';

  @override
  String get wind => 'Vento';

  @override
  String get chanceOfRain => 'Chance de chuva';

  @override
  String weatherFor(String place) {
    return 'Clima de $place';
  }

  @override
  String get chanceOfSnow => 'Chance de neve';

  @override
  String get uvIndex => 'Índice UV';

  @override
  String uvIndexValue(String index, String risk) {
    return 'UV $index · $risk';
  }

  @override
  String get uvRiskLow => 'baixo';

  @override
  String get uvRiskModerate => 'moderado';

  @override
  String get uvRiskHigh => 'alto';

  @override
  String get uvRiskVeryHigh => 'muito alto';

  @override
  String get uvRiskExtreme => 'extremo';

  @override
  String get moonPhase => 'Fase da lua';

  @override
  String get moonNew => 'Lua nova';

  @override
  String get moonWaxingCrescent => 'Lua crescente';

  @override
  String get moonFirstQuarter => 'Quarto crescente';

  @override
  String get moonWaxingGibbous => 'Crescente gibosa';

  @override
  String get moonFull => 'Lua cheia';

  @override
  String get moonWaningGibbous => 'Minguante gibosa';

  @override
  String get moonLastQuarter => 'Quarto minguante';

  @override
  String get moonWaningCrescent => 'Lua minguante';

  @override
  String get showForecast => 'Mostrar previsão';

  @override
  String get manageCities => 'Gerenciar cidades';

  @override
  String get favorites => 'Suas cidades';

  @override
  String get allCities => 'Todas as cidades';

  @override
  String get keepOneCity => 'Pelo menos uma cidade deve ficar';

  @override
  String get removeFromFavorites => 'Remover';

  @override
  String get reorderCity => 'Arraste para ordenar';

  @override
  String cityAddedAt(String city, String time) {
    return '$city adicionada · $time';
  }

  @override
  String cityRemovedAt(String city, String time) {
    return '$city removida · $time';
  }

  @override
  String cityPosition(int index, int count) {
    return 'Cidade $index de $count';
  }

  @override
  String get widgetCity => 'Cidade do widget';

  @override
  String offsetChangeToday(String change) {
    return 'Mudança de horário hoje: $change';
  }

  @override
  String offsetChangeTomorrow(String change) {
    return 'Mudança de horário amanhã: $change';
  }

  @override
  String offsetChangeInDays(int days, String change) {
    return 'Mudança de horário em $days dias: $change';
  }

  @override
  String get offsetChangeTooltip => 'Mudança de horário de verão nesta cidade';

  @override
  String differenceChangeToday(String difference) {
    return 'Diferença horária a partir de hoje: $difference';
  }

  @override
  String differenceChangeTomorrow(String difference) {
    return 'Diferença horária a partir de amanhã: $difference';
  }

  @override
  String differenceChangeInDays(int days, String difference) {
    return 'Diferença horária em $days dias: $difference';
  }

  @override
  String get differenceChangeTooltip =>
      'A mudança de horário ocorre em apenas um dos dois lugares';

  @override
  String get deviceTimeZone => 'Seu fuso horário';

  @override
  String get backupExport => 'Exportar backup';

  @override
  String get backupExportSubtitle =>
      'Salvar cidades e configurações em um arquivo JSON';

  @override
  String get backupImport => 'Importar backup';

  @override
  String get backupImportSubtitle =>
      'Restaurar cidades e configurações de um arquivo JSON';

  @override
  String get backupExported => 'Backup exportado';

  @override
  String get backupExportFailed => 'Não foi possível exportar o backup.';

  @override
  String get backupImportConfirmTitle => 'Restaurar backup?';

  @override
  String backupImportConfirmBody(int favorites, int custom) {
    return 'Isso substitui suas cidades e configurações atuais pelas do backup.\n\nFavoritos: $favorites\nCidades personalizadas: $custom';
  }

  @override
  String backupImportServer(String server) {
    return 'O servidor wttr.in muda para $server.';
  }

  @override
  String get backupImportWidgets =>
      'As cidades escolhidas para widgets específicos não fazem parte do backup.';

  @override
  String get backupRestoreAction => 'Restaurar';

  @override
  String get backupRestored => 'Backup restaurado';

  @override
  String get backupInvalidFile =>
      'O arquivo selecionado não é um backup válido do World Clock.';

  @override
  String backupUnsupportedVersion(int version) {
    return 'Este backup foi criado por uma versão mais recente do aplicativo (esquema v$version). Atualize o aplicativo primeiro.';
  }

  @override
  String get backupImportFailed => 'Não foi possível ler o arquivo de backup.';

  @override
  String get backupRestoreFailed => 'Não foi possível restaurar o backup.';

  @override
  String get backupExportInterrupted =>
      'O aplicativo foi fechado durante a última exportação, por isso o arquivo salvo pode estar vazio. Exporte o backup novamente.';

  @override
  String get chipSunTimes => 'Nascer e pôr do sol';

  @override
  String get chipMoonPhase => 'Fase da lua';

  @override
  String get chipTimeDiff => 'Diferença horária';

  @override
  String get chipCalendarWeek => 'Semana do ano';

  @override
  String get chipDayOfYear => 'Dia do ano';

  @override
  String get chipUtcOffset => 'Desvio UTC';

  @override
  String get chipIanaZone => 'Fuso horário IANA';

  @override
  String get chipCoordinates => 'Coordenadas';

  @override
  String get navClocks => 'Relógios';

  @override
  String get navCities => 'Cidades';

  @override
  String get navSettings => 'Configurações';
}
