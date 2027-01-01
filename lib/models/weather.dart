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
  });

  final CurrentWeather current;
  final List<DailyForecast> days;
  final DateTime fetchedAt;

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

  /// One-line summary like `☀️ Sunny +18°C`, also used by the home widget.
  String summary({required bool fahrenheit}) => _summary(current.symbol,
      current.description, current.temperature(fahrenheit), fahrenheit);

  /// [lang] selects the translated descriptions requested via `&lang=`.
  factory WeatherReport.fromWttr(
    Map<String, dynamic> json, {
    required DateTime fetchedAt,
    String? lang,
  }) {
    final current = (json['current_condition'] as List).first;
    final area = (json['nearest_area'] as List?)?.firstOrNull;
    final latitude = double.tryParse('${area?['latitude'] ?? ''}');
    final longitude = double.tryParse('${area?['longitude'] ?? ''}');
    final location = latitude == null || longitude == null
        ? null
        : (latitude: latitude, longitude: longitude);
    return WeatherReport(
      current: CurrentWeather.fromWttr(current, lang, location: location),
      days: [
        for (final day in json['weather'] as List? ?? const [])
          DailyForecast.fromWttr(day, lang, location: location),
      ],
      fetchedAt: fetchedAt,
    );
  }

  factory WeatherReport.fromJson(Map<String, dynamic> json) {
    final current = CurrentWeather.fromJson(json['current']);
    return WeatherReport(
      current: current,
      days: [
        for (final day in json['days'] as List)
          DailyForecast.fromJson(day, location: current.location),
      ],
      fetchedAt: DateTime.parse(json['fetchedAt']),
    );
  }

  Map<String, dynamic> toJson() => {
        'current': current.toJson(),
        'days': days.map((day) => day.toJson()).toList(),
        'fetchedAt': fetchedAt.toIso8601String(),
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

  /// Where wttr.in found the weather; tells whether it is night there.
  final LatLng? location;

  /// Symbol for right now; a clear sky shows the moon after sunset.
  String get symbol => symbolAt(DateTime.now());

  String symbolAt(DateTime time) {
    final location = this.location;
    return weatherSymbol(code,
        night: location != null && isNightAt(location, time));
  }
  int temperature(bool fahrenheit) => fahrenheit ? tempF : tempC;
  int feelsLike(bool fahrenheit) => fahrenheit ? feelsLikeF : feelsLikeC;

  factory CurrentWeather.fromWttr(Map<String, dynamic> json, String? lang,
          {LatLng? location}) =>
      CurrentWeather(
        location: location,
        code: _int(json['weatherCode']),
        description: _description(json, lang),
        tempC: _int(json['temp_C']),
        tempF: _int(json['temp_F']),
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
    required this.sunrise,
    required this.sunset,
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

  /// Local times as sent by wttr.in, e.g. `07:11 AM` or `No sunrise`; empty
  /// if there is none.
  final String sunrise;
  final String sunset;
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

  factory DailyForecast.fromWttr(Map<String, dynamic> json, String? lang,
      {LatLng? location}) {
    final astronomy = (json['astronomy'] as List?)?.firstOrNull ?? const {};
    final (sunrise, sunset) =
        _sunTimes(astronomy['sunrise'], astronomy['sunset']);
    return DailyForecast(
      date: DateTime.parse(json['date']),
      minC: _int(json['mintempC']),
      maxC: _int(json['maxtempC']),
      minF: _int(json['mintempF']),
      maxF: _int(json['maxtempF']),
      sunrise: sunrise,
      sunset: sunset,
      hours: [
        for (final hour in json['hourly'] as List? ?? const [])
          HourlyForecast.fromWttr(hour, lang),
      ],
      uvIndex: _nonNegative(json['uvIndex']),
      moonPhase: MoonPhase.fromWttr(astronomy['moon_phase']),
      moonIllumination: _nonNegative(astronomy['moon_illumination']),
    ).._markNight(location);
  }

  factory DailyForecast.fromJson(Map<String, dynamic> json,
      {LatLng? location}) {
    final (sunrise, sunset) = _sunTimes(json['sunrise'], json['sunset']);
    return DailyForecast(
      date: DateTime.parse(json['date']),
      minC: json['minC'],
      maxC: json['maxC'],
      minF: json['minF'],
      maxF: json['maxF'],
      sunrise: sunrise,
      sunset: sunset,
      hours: [
        for (final hour in json['hours'] as List) HourlyForecast.fromJson(hour),
      ],
      uvIndex: json['uvIndex'],
      moonPhase: MoonPhase.values.asNameMap()[json['moonPhase']],
      moonIllumination: json['moonIllumination'],
    ).._markNight(location);
  }

  /// Where the sun does not rise or set, wttr.in sends midnight for both.
  static (String, String) _sunTimes(Object? sunrise, Object? sunset) =>
      sunrise == sunset ? ('', '') : ('${sunrise ?? ''}', '${sunset ?? ''}');

  /// Marks the hours before sunrise and after sunset of this day.
  ///
  /// The hours, sunrise and sunset are all wall-clock times of the city, so
  /// they are compared as they are; wttr.in does not tell the UTC offset.
  void _markNight(LatLng? location) {
    final sunrise = _minutesOfDay(this.sunrise);
    final sunset = _minutesOfDay(this.sunset);
    final bool Function(int minutes) isNight;
    if (sunrise != null && sunset != null) {
      isNight = sunset < sunrise
          // Near the midnight sun the sun sets shortly after midnight and
          // rises again soon after.
          ? (minutes) => minutes >= sunset && minutes < sunrise
          : (minutes) => minutes < sunrise || minutes >= sunset;
    } else if (sunrise != null) {
      // The sun rises and stays up past midnight, e.g. when the midnight
      // sun begins.
      isNight = (minutes) => minutes < sunrise;
    } else if (sunset != null) {
      // The sun, up since the day before, sets and rises after midnight.
      isNight = (minutes) => minutes >= sunset;
    } else {
      // Polar day or night: the sun stays above or below the horizon all
      // day. It is polar day when the sun is over the same half of the
      // world as [location]. Without a location every hour stays day.
      if (location == null) return;
      final sun = subsolarPoint(DateTime.utc(date.year, date.month, date.day));
      final polarNight = sun.latitude * location.latitude < 0;
      isNight = (_) => polarNight;
    }
    for (final hour in hours) {
      hour.isNight = isNight(hour.hour * 60);
    }
  }

  Map<String, dynamic> toJson() => {
        'date': date.toIso8601String(),
        'minC': minC,
        'maxC': maxC,
        'minF': minF,
        'maxF': maxF,
        'sunrise': sunrise,
        'sunset': sunset,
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
  HourlyForecast({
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

  /// Set by the day from its sunrise and sunset.
  bool isNight = false;

  String get symbol => weatherSymbol(code, night: isNight);
  int temperature(bool fahrenheit) => fahrenheit ? tempF : tempC;

  /// Like [WeatherReport.summary].
  String summary({required bool fahrenheit}) =>
      _summary(symbol, description, temperature(fahrenheit), fahrenheit);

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

int _int(Object? value) => _intOrNull(value) ?? 0;

int? _intOrNull(Object? value) => int.tryParse('${value ?? ''}'.trim());

/// `null` for a missing or negative value, e.g. a broken UV index.
int? _nonNegative(Object? value) {
  final number = _intOrNull(value);
  return number == null || number < 0 ? null : number;
}

/// Prefers the translation (`lang_de`, ...) and falls back to English.
String _description(Map<String, dynamic> json, String? lang) {
  final translated = lang == null ? null : json['lang_$lang'] as List?;
  final values = translated ?? json['weatherDesc'] as List? ?? const [];
  final value = values.isEmpty ? '' : '${values.first['value'] ?? ''}';
  return value.trim();
}

/// Minutes since midnight of a wttr.in time like `07:11 AM`, or `null`.
int? _minutesOfDay(String raw) {
  final match = RegExp(r'^(\d{1,2}):(\d{2}) ([AP]M)$').firstMatch(raw.trim());
  if (match == null) return null;
  final hour = int.parse(match.group(1)!) % 12 + (match.group(3) == 'PM' ? 12 : 0);
  return hour * 60 + int.parse(match.group(2)!);
}
