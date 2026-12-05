import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

/// The UTC offset of the device's time zone at [instant].
Duration deviceTimeZoneOffset(DateTime instant) =>
    instant.toLocal().timeZoneOffset;

/// The city of [cities] that most likely lies in the device's time zone, or
/// `null` if none is known to.
///
/// The device only tells its UTC offset, not the name of its zone. So a
/// city matches if its zone has the offset of the device ([deviceOffset])
/// at [now], on 1 January and on 1 July of this year, which tells Berlin
/// from Lagos and New York from Bogotá. Only the cities in the country of
/// the device's locale ([countryCode], such as `DE`) count: the same
/// offsets are shared by many countries, and guessing among them would
/// offer Havana to New York. Of the matching cities a capital is preferred,
/// then the city with the most inhabitants.
City? deviceCity(
  List<City> cities, {
  required String? countryCode,
  DateTime? now,
  Duration Function(DateTime instant) deviceOffset = deviceTimeZoneOffset,
}) {
  final instant = now ?? DateTime.now();
  final instants = [
    instant,
    DateTime.utc(instant.year, 1),
    DateTime.utc(instant.year, 7),
  ];
  final offsets = instants.map(deviceOffset).toList();
  final matches = <String, bool>{};
  bool matchesDevice(String timeZone) {
    final location = findLocation(timeZone);
    for (final (index, instant) in instants.indexed) {
      final offset = tz.TZDateTime.from(instant, location).timeZoneOffset;
      if (offset != offsets[index]) return false;
    }
    return true;
  }

  final country = countryCode?.toLowerCase();
  if (country == null || country.isEmpty) return null;
  City? best;
  for (final city in cities) {
    if (CountryZone.countryCode(city.flag) != country) continue;
    if (!(matches[city.timeZone] ??= matchesDevice(city.timeZone))) continue;
    if (best == null || _isPreferred(city, best)) best = city;
  }
  return best;
}

/// Whether [city] is a better guess than [other] of the same country.
bool _isPreferred(City city, City other) {
  if (city.isCapital != other.isCapital) return city.isCapital;
  return (city.population ?? 0) > (other.population ?? 0);
}
