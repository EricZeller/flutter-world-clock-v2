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
  String get searchCity => 'Pesquisar cidade ou país';

  @override
  String get aboutThisApp => 'Sobre';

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
  String get customMaterialColor => 'Cor personalizada';

  @override
  String colorPosition(int index, int count) {
    return 'Cor $index de $count';
  }

  @override
  String get use24hrFormat => 'Formato de 24 horas';

  @override
  String get showSecondsCities => 'Segundos das cidades';

  @override
  String get showSecondsLocal => 'Segundos da hora local';

  @override
  String get useFahrenheit => 'Usar °F';

  @override
  String get displayMoreInfo => 'Mostrar mais informações';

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
  String get widgetTransparency => 'Opacidade do fundo';

  @override
  String get setWttrServer => 'Servidor wttr.in próprio';

  @override
  String get saveServer => 'Salvar servidor';

  @override
  String get resetServer => 'Redefinir para wttr.in';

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
      'Salve o novo servidor wttr.in ou redefina-o antes de sair das configurações.';

  @override
  String get serverSuccessNotice =>
      'O clima agora vem deste servidor. Abra Relógios para ver se funciona.';

  @override
  String get ok => 'OK';

  @override
  String get aboutDescription =>
      'O World Clock mostra a hora e o clima das suas cidades. As cores seguem as do seu dispositivo ou a cor que você escolher.';

  @override
  String get licenseDescription =>
      'Este aplicativo está licenciado sob a GNU GPL 3.0. Para mais detalhes, consulte o arquivo LICENSE no repositório.';

  @override
  String get contactDescription =>
      'Se tiver dúvidas ou sugestões, fale comigo no GitHub ou abra uma issue no repositório do aplicativo.';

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
  String get weatherCredit => 'Clima, do servidor escolhido nas configurações';

  @override
  String get fontsCredit =>
      'Fontes Red Hat Display e Pacifico. SIL Open Font License';

  @override
  String get openWebsite => 'Abrir site';

  @override
  String get sortByCity => 'Cidade';

  @override
  String get sortByCountry => 'País';

  @override
  String get sortByUtc => 'Desvio UTC';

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
  String get save => 'Salvar';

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
  String get sortList => 'Ordenar por';

  @override
  String get showList => 'Mostrar lista';

  @override
  String get showMap => 'Mostrar mapa';

  @override
  String get worldMap => 'Mapa-múndi. A lista tem as mesmas cidades.';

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
  String get feelsLike => 'Sensação térmica';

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
    return '$index · $risk';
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
  String offsetChangeToday(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Hoje o relógio é adiantado em $amount',
      'other': 'Hoje o relógio é atrasado em $amount',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeTomorrow(String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Amanhã o relógio é adiantado em $amount',
      'other': 'Amanhã o relógio é atrasado em $amount',
    });
    return '$_temp0';
  }

  @override
  String offsetChangeInDays(int days, String direction, String amount) {
    String _temp0 = intl.Intl.selectLogic(direction, {
      'forward': 'Em $days dias o relógio é adiantado em $amount',
      'other': 'Em $days dias o relógio é atrasado em $amount',
    });
    return '$_temp0';
  }

  @override
  String get offsetChangeTooltip => 'Mudança de horário nesta cidade';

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
    return 'Isso substitui suas cidades e configurações atuais pelas do backup.\n\nSuas cidades: $favorites\nCidades personalizadas: $custom';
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
  String get navMap => 'Mapa';

  @override
  String get resetMapZoom => 'Redefinir visualização do mapa';

  @override
  String get navCities => 'Cidades';

  @override
  String get navSettings => 'Configurações';
}
