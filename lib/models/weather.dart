import 'package:world_clock_v2/utils/sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/utils/weather_symbols.dart';

/// Formats a temperature like wttr.in does, e.g. `+18°C` or `-3°F`.
String formatTemperature(int value, {required bool fahrenheit}) =>
    '${value > 0 ? '+' : ''}$value°${fahrenheit ? 'F' : 'C'}';

String _summary(
        String symbol, String description, int temperature, bool fahrenheit) =>
    '$symbol $description '
    '${formatTemperature(temperature, fahrenheit: fahrenheit)}';

typedef HourlySlot = ({DateTime time, HourlyForecast forecast});

/// Current weather and a short forecast for one location, parsed from the
/// wttr.in JSON format (`?format=j1`).
class WeatherReport {
  const WeatherReport({
    required this.current,
    required this.days,
    required this.fetchedAt,
    this.place,
  });

  final CurrentWeather current;
  final List<DailyForecast> days;
  final DateTime fetchedAt;

  /// The place wttr.in found, such as `Steinrode, Thuringen`; `null` if it
  /// or an older cache did not tell.
  final String? place;

  /// Whether the report is younger than [age] at [now]. One from the future
  /// is not: the clock was set back since.
  bool isYoungerThan(Duration age, DateTime now) =>
      isWithin(age, since: fetchedAt, now: now);

  /// The days from the one of [cityNow] (the city's wall-clock time from
  /// `wallClockIn`) on. The first day of [days] may be over: after midnight,
  /// or while offline.
  List<DailyForecast> upcomingDays(DateTime cityNow) => [
        for (final day in days)
          if (calendarDaysBetween(cityNow, day.date) >= 0) day,
      ];

  /// The forecast for the day of [cityNow], if there is one.
  DailyForecast? dayOf(DateTime cityNow) => days
      .where((day) => calendarDaysBetween(cityNow, day.date) == 0)
      .firstOrNull;

  /// The next [count] three-hourly slots after [cityNow] (the city's
  /// wall-clock time from `wallClockIn`), starting with the running slot.
  /// Slot times are wall-clock times stored as UTC, like [cityNow].
  List<HourlySlot> upcomingHours(DateTime cityNow, {int count = 8}) {
    final earliest = cityNow.subtract(const Duration(minutes: 90));
    return [
      for (final day in days)
        for (final hour in day.hours)
          (
            time: DateTime.utc(
                day.date.year, day.date.month, day.date.day, hour.hour),
            forecast: hour,
          ),
    ].where((slot) => slot.time.isAfter(earliest)).take(count).toList();
  }

  /// One-line summary like `☀️ Sunny +18°C`, at [night] with the moon.
  String summary({required bool fahrenheit, required bool night}) =>
      current.summary(fahrenheit: fahrenheit, night: night);

  /// [lang] selects the translated descriptions requested via `&lang=`.
  factory WeatherReport.fromWttr(
    Map<String, dynamic> json, {
    required DateTime fetchedAt,
    String? lang,
  }) {
    final current = (json['current_condition'] as List).first;
    final area = (json['nearest_area'] as List?)?.firstOrNull;
    final areaMap = area is Map ? area : null;
    final latitude = double.tryParse('${areaMap?['latitude'] ?? ''}'.trim());
    final longitude = double.tryParse('${areaMap?['longitude'] ?? ''}'.trim());
    final location = latitude != null &&
            longitude != null &&
            latitude.isFinite &&
            longitude.isFinite &&
            latitude >= -90 &&
            latitude <= 90 &&
            longitude >= -180 &&
            longitude <= 180
        ? (latitude: latitude, longitude: longitude)
        : null;
    return WeatherReport(
      current: CurrentWeather.fromWttr(current, lang, location: location),
      days: [
        for (final day in json['weather'] as List? ?? const [])
          DailyForecast.fromWttr(day, lang),
      ],
      fetchedAt: fetchedAt,
      place: _place(area),
    );
  }

  static String? _place(Object? area) {
    if (area is! Map) return null;
    final names = [
      for (final key in ['areaName', 'region'])
        if (area[key] case [{'value': final String name}, ...]
            when name.trim().isNotEmpty)
          name.trim(),
    ];
    return names.isEmpty ? null : names.toSet().join(', ');
  }

  factory WeatherReport.fromJson(Map<String, dynamic> json) {
    final current = CurrentWeather.fromJson(json['current']);
    return WeatherReport(
      current: current,
      days: [
        for (final day in json['days'] as List)
          DailyForecast.fromJson(day),
      ],
      // Older versions stored the time of the device without its offset.
      fetchedAt: DateTime.parse(json['fetchedAt']).toLocal(),
      place: json['place'],
    );
  }

  Map<String, dynamic> toJson() => {
        'current': current.toJson(),
        'days': days.map((day) => day.toJson()).toList(),
        'fetchedAt': fetchedAt.toUtc().toIso8601String(),
        if (place != null) 'place': place,
      };
}

class CurrentWeather {
  const CurrentWeather({
    required this.code,
    required this.description,
    required this.tempC,
    required this.tempF,
    required this.feelsLikeC,
    required this.feelsLikeF,
    required this.humidity,
    required this.windKmph,
    required this.windMph,
    this.uvIndex,
    this.location,
  });

  final int code;
  final String description;
  final int tempC;
  final int tempF;
  final int feelsLikeC;
  final int feelsLikeF;
  final int humidity;
  final int windKmph;
  final int windMph;

  /// `null` when wttr.in or an older cache did not send it.
  final int? uvIndex;

  /// Where wttr.in found the weather.
  final LatLng? location;

  /// At [night] a clear sky shows the moon.
  String symbol({required bool night}) => weatherSymbol(code, night: night);
  int temperature(bool fahrenheit) => fahrenheit ? tempF : tempC;
  /// See [WeatherReport.summary].
  String summary({required bool fahrenheit, required bool night}) => _summary(
      symbol(night: night), description, temperature(fahrenheit), fahrenheit);
  int feelsLike(bool fahrenheit) => fahrenheit ? feelsLikeF : feelsLikeC;

  factory CurrentWeather.fromWttr(Map<String, dynamic> json, String? lang,
          {LatLng? location}) =>
      CurrentWeather(
        location: location,
        code: _int(json['weatherCode']),
        description: _description(json, lang),
        tempC: _required(json, 'temp_C'),
        tempF: _required(json, 'temp_F'),
        feelsLikeC: _int(json['FeelsLikeC']),
        feelsLikeF: _int(json['FeelsLikeF']),
        humidity: _int(json['humidity']),
        windKmph: _int(json['windspeedKmph']),
        windMph: _int(json['windspeedMiles']),
        uvIndex: _nonNegative(json['uvIndex']),
      );

  factory CurrentWeather.fromJson(Map<String, dynamic> json) => CurrentWeather(
        code: json['code'],
        description: json['description'],
        tempC: json['tempC'],
        tempF: json['tempF'],
        feelsLikeC: json['feelsLikeC'],
        feelsLikeF: json['feelsLikeF'],
        humidity: json['humidity'],
        windKmph: json['windKmph'],
        windMph: json['windMph'],
        uvIndex: json['uvIndex'],
        location: json['latitude'] == null || json['longitude'] == null
            ? null
            : (
                latitude: (json['latitude'] as num).toDouble(),
                longitude: (json['longitude'] as num).toDouble(),
              ),
      );

  Map<String, dynamic> toJson() => {
        'code': code,
        'description': description,
        'tempC': tempC,
        'tempF': tempF,
        'feelsLikeC': feelsLikeC,
        'feelsLikeF': feelsLikeF,
        'humidity': humidity,
        'windKmph': windKmph,
        'windMph': windMph,
        'uvIndex': uvIndex,
        'latitude': location?.latitude,
        'longitude': location?.longitude,
      };
}

class DailyForecast {
  const DailyForecast({
    required this.date,
    required this.minC,
    required this.maxC,
    required this.minF,
    required this.maxF,
    required this.hours,
    this.uvIndex,
    this.moonPhase,
    this.moonIllumination,
  });

  /// Local date of the city.
  final DateTime date;
  final int minC;
  final int maxC;
  final int minF;
  final int maxF;

  final List<HourlyForecast> hours;

  /// The day's highest UV index. Like the moon, `null` when wttr.in or an
  /// older cache did not send it.
  final int? uvIndex;
  final MoonPhase? moonPhase;

  /// Lit part of the moon in percent.
  final int? moonIllumination;

  int min(bool fahrenheit) => fahrenheit ? minF : minC;
  int max(bool fahrenheit) => fahrenheit ? maxF : maxC;

  /// The midday forecast represents the day; falls back to the first slot.
  HourlyForecast? get representative {
    if (hours.isEmpty) return null;
    return hours.firstWhere((hour) => hour.hour == 12,
        orElse: () => hours.first);
  }

  int get chanceOfRain => _highest((hour) => hour.chanceOfRain);
  int get chanceOfSnow => _highest((hour) => hour.chanceOfSnow);

  int _highest(int Function(HourlyForecast hour) chance) => hours.fold(
      0, (highest, hour) => chance(hour) > highest ? chance(hour) : highest);

  factory DailyForecast.fromWttr(Map<String, dynamic> json, String? lang) {
    final astronomy = (json['astronomy'] as List?)?.firstOrNull ?? const {};
    return DailyForecast(
      date: DateTime.parse(json['date']),
      minC: _int(json['mintempC']),
      maxC: _int(json['maxtempC']),
      minF: _int(json['mintempF']),
      maxF: _int(json['maxtempF']),
      hours: [
        for (final hour in json['hourly'] as List? ?? const [])
          HourlyForecast.fromWttr(hour, lang),
      ],
      uvIndex: _nonNegative(json['uvIndex']),
      moonPhase: MoonPhase.fromWttr(astronomy['moon_phase']),
      moonIllumination: _nonNegative(astronomy['moon_illumination']),
    );
  }

  factory DailyForecast.fromJson(Map<String, dynamic> json) {
    return DailyForecast(
      date: DateTime.parse(json['date']),
      minC: json['minC'],
      maxC: json['maxC'],
      minF: json['minF'],
      maxF: json['maxF'],
      hours: [
        for (final hour in json['hours'] as List) HourlyForecast.fromJson(hour),
      ],
      uvIndex: json['uvIndex'],
      moonPhase: MoonPhase.values.asNameMap()[json['moonPhase']],
      moonIllumination: json['moonIllumination'],
    );
  }

  Map<String, dynamic> toJson() => {
        'date': date.toIso8601String(),
        'minC': minC,
        'maxC': maxC,
        'minF': minF,
        'maxF': maxF,
        'hours': hours.map((hour) => hour.toJson()).toList(),
        'uvIndex': uvIndex,
        'moonPhase': moonPhase?.name,
        'moonIllumination': moonIllumination,
      };
}

enum MoonPhase {
  newMoon('New Moon', '🌑'),
  waxingCrescent('Waxing Crescent', '🌒'),
  firstQuarter('First Quarter', '🌓'),
  waxingGibbous('Waxing Gibbous', '🌔'),
  fullMoon('Full Moon', '🌕'),
  waningGibbous('Waning Gibbous', '🌖'),
  lastQuarter('Last Quarter', '🌗'),
  waningCrescent('Waning Crescent', '🌘');

  const MoonPhase(this.wttrName, this.symbol);

  /// The English name wttr.in sends as `moon_phase`.
  final String wttrName;
  final String symbol;

  /// Ignores the case; `null` for a missing or unknown name.
  static MoonPhase? fromWttr(Object? name) {
    final normalized = '${name ?? ''}'.trim().toLowerCase();
    for (final phase in values) {
      if (phase.wttrName.toLowerCase() == normalized) return phase;
    }
    return null;
  }
}

/// Risk levels of the WHO UV index scale.
enum UvRisk {
  low,
  moderate,
  high,
  veryHigh,
  extreme;

  factory UvRisk.of(int uvIndex) => switch (uvIndex) {
        <= 2 => low,
        <= 5 => moderate,
        <= 7 => high,
        <= 10 => veryHigh,
        _ => extreme,
      };
}

class HourlyForecast {
  const HourlyForecast({
    required this.hour,
    required this.code,
    required this.description,
    required this.tempC,
    required this.tempF,
    required this.chanceOfRain,
    this.chanceOfSnow = 0,
  });

  /// Hour of the day (0-23) in the city's local time.
  final int hour;
  final int code;
  final String description;
  final int tempC;
  final int tempF;
  final int chanceOfRain;
  final int chanceOfSnow;

  String symbol({required bool night}) => weatherSymbol(code, night: night);
  int temperature(bool fahrenheit) => fahrenheit ? tempF : tempC;

  /// Like [WeatherReport.summary].
  String summary({required bool fahrenheit, required bool night}) => _summary(
      symbol(night: night), description, temperature(fahrenheit), fahrenheit);

  factory HourlyForecast.fromWttr(Map<String, dynamic> json, String? lang) =>
      HourlyForecast(
        // wttr.in encodes the time as `0`, `300`, ..., `2100`.
        hour: _int(json['time']) ~/ 100,
        code: _int(json['weatherCode']),
        description: _description(json, lang),
        tempC: _int(json['tempC']),
        tempF: _int(json['tempF']),
        chanceOfRain: _int(json['chanceofrain']),
        chanceOfSnow: _int(json['chanceofsnow']),
      );

  factory HourlyForecast.fromJson(Map<String, dynamic> json) => HourlyForecast(
        hour: json['hour'],
        code: json['code'],
        description: json['description'],
        tempC: json['tempC'],
        tempF: json['tempF'],
        chanceOfRain: json['chanceOfRain'],
        // Missing in the cache of older versions.
        chanceOfSnow: json['chanceOfSnow'] ?? 0,
      );

  Map<String, dynamic> toJson() => {
        'hour': hour,
        'code': code,
        'description': description,
        'tempC': tempC,
        'tempF': tempF,
        'chanceOfRain': chanceOfRain,
        'chanceOfSnow': chanceOfSnow,
      };
}

int _int(Object? value) => _rounded(value) ?? 0;

int? _rounded(Object? value) {
  final number = num.tryParse('${value ?? ''}'.trim());
  return number == null || !number.isFinite ? null : number.round();
}

/// A missing temperature must not be shown as zero degrees.
int _required(Map<String, dynamic> json, String key) =>
    _rounded(json[key]) ??
    (throw FormatException('No $key in the answer of the server'));

/// `null` for a missing or negative value, e.g. a broken UV index.
int? _nonNegative(Object? value) {
  final number = int.tryParse('${value ?? ''}'.trim());
  return number == null || number < 0 ? null : number;
}

/// Prefers the translation (`lang_de`, ...) and falls back to English.
String _description(Map<String, dynamic> json, String? lang) {
  for (final key in [if (lang != null) 'lang_$lang', 'weatherDesc']) {
    if (json[key] case [{'value': final Object value}, ...]
        when '$value'.trim().isNotEmpty) {
      return '$value'.trim();
    }
  }
  return '';
}
