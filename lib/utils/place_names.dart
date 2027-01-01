import 'package:flutter/widgets.dart';
import 'package:world_clock_v2/data/place_names.g.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';
import 'package:world_clock_v2/utils/search.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

/// Countries and cities in an app language. Cities are stored with their
/// English name and the English name of their country, which are translated
/// when they are shown ([name], [country]), and can be found by the names of
/// [cityExonyms] besides their own.
@immutable
class PlaceNames {
  const PlaceNames(this.languageCode);

  /// The names of the app's language.
  factory PlaceNames.of(BuildContext context) =>
      PlaceNames(Localizations.localeOf(context).languageCode);

  static const english = PlaceNames('en');

  final String languageCode;

  /// The country of [city] in the language: Deutschland for Germany in
  /// German. Cities name their country in English and are translated by the
  /// ISO code of their flag, as long as they name that flag's country: older
  /// versions could save a custom city with any flag and any country, which
  /// is shown as it was entered.
  String country(City city) {
    if (city.flag.isEmpty) return city.country;
    final code = CountryZone.countryCode(city.flag);
    if (countryNames['en']![code] != city.country) return city.country;
    return countryNames[languageCode]?[code] ?? city.country;
  }

  /// The name [city] is shown with: the one the user gave it, or else its
  /// [cityName].
  String name(City city) => city.label ?? cityName(city);

  /// The name of [city] itself: München for Munich in German. A custom city
  /// is called as it was entered.
  String cityName(City city) => city.isCustom
      ? city.name
      : cityNames[languageCode]?[key(city)] ?? city.name;

  /// What [cityNames] and [cityExonyms] list a bundled city under: its name
  /// and the ISO code of its flag, `Hyderabad|in`, since the Hyderabads of
  /// India and Pakistan have names of their own in other languages.
  static String key(City city) =>
      '${city.name}|${CountryZone.countryCode(city.flag)}';

  /// The country and current offset shown below a city, such as
  /// `Deutschland, UTC+01:00` in winter. A city the user gave a name comes
  /// with its own: `Toronto, Kanada, UTC-05:00` below `Mama`.
  String details(City city, {DateTime? now}) => [
        if (city.label != null) cityName(city),
        country(city),
        liveUtcOffset(city.timeZone, now: now),
      ].where((part) => part.isNotEmpty).join(', ');

  /// Other names of the bundled [city] in the language, such as München for
  /// Munich. A custom city is only found by its own name.
  List<String> otherNames(City city) => city.isCustom
      ? const []
      : cityExonyms[languageCode]?[key(city)] ?? const [];

  /// Everything [city] is found by: its names, the one the user gave it, its
  /// country in English and in the language and its time zone. See
  /// [matchesSearch].
  String searchText(City city) {
    final localized = cityName(city);
    final others = otherNames(city);
    final localizedCountry = country(city);
    return searchTextOf([
      city.name,
      if (localized != city.name && !others.contains(localized)) localized,
      ...others,
      ?city.label,
      city.country,
      if (localizedCountry != city.country) localizedCountry,
      city.timeZone,
    ]);
  }

  @override
  bool operator ==(Object other) =>
      other is PlaceNames && other.languageCode == languageCode;

  @override
  int get hashCode => languageCode.hashCode;
}
