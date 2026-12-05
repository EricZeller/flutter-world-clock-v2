import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/device_city.dart';

import '../helpers/time_zones.dart';

City city(
  String name,
  String timeZone,
  String code, {
  int population = 0,
  bool isCapital = false,
}) => City(
  name: name,
  country: code,
  timeZone: timeZone,
  flag: '$code.webp',
  utc: '',
  weatherZone: name,
  population: population,
  isCapital: isCapital,
);

void main() {
  setUpAll(initializeAppTimeZones);

  final hamburg = city('Hamburg', 'Europe/Berlin', 'de', population: 1800000);
  final berlin = city('Berlin', 'Europe/Berlin', 'de',
      population: 3400000, isCapital: true);
  final munich = city('Munich', 'Europe/Berlin', 'de', population: 1500000);
  final marseille = city('Marseille', 'Europe/Paris', 'fr', population: 870000);
  final paris = city('Paris', 'Europe/Paris', 'fr',
      population: 2100000, isCapital: true);
  final lagos = city('Lagos', 'Africa/Lagos', 'ng', population: 15000000);
  final newYork = city('New York', 'America/New_York', 'us',
      population: 8800000);
  final bogota = city('Bogotá', 'America/Bogota', 'co',
      population: 7700000, isCapital: true);
  final cities = [
    hamburg,
    berlin,
    munich,
    marseille,
    paris,
    lagos,
    newYork,
    bogota,
  ];

  final winter = DateTime.utc(2026, 1, 15, 12);
  final summer = DateTime.utc(2026, 7, 15, 12);

  City? find(
    String? countryCode,
    Duration Function(DateTime) deviceOffset, {
    DateTime? now,
    List<City>? among,
  }) => deviceCity(
    among ?? cities,
    countryCode: countryCode,
    now: now ?? winter,
    deviceOffset: deviceOffset,
  );

  test('prefers the capital of the locale\'s country', () {
    final berlinTime = offsetsOf('Europe/Berlin');
    expect(find('DE', berlinTime), berlin);
    expect(find('DE', berlinTime, now: summer), berlin);
    expect(find('FR', berlinTime), paris);
  });

  test('prefers the largest city if the country has no capital in the zone',
      () {
    expect(
      find('DE', offsetsOf('Europe/Berlin'), among: [munich, hamburg, paris]),
      hamburg,
    );
    expect(find('US', offsetsOf('America/New_York')), newYork);
  });

  test('tells zones with and without daylight saving time apart', () {
    expect(find('NG', (_) => const Duration(hours: 1)), lagos);
    expect(find('DE', (_) => const Duration(hours: 1)), isNull);
    expect(find('CO', (_) => const Duration(hours: -5)), bogota);
    expect(find('US', (_) => const Duration(hours: -5)), isNull);
    expect(find('US', offsetsOf('America/New_York'), now: summer), newYork);
  });

  test('does not guess a city of another country', () {
    final berlinTime = offsetsOf('Europe/Berlin');
    expect(find('US', berlinTime), isNull,
        reason: 'many countries share the time of Berlin');
    expect(find(null, berlinTime), isNull);
    expect(find('', berlinTime, among: [city('Home', 'Europe/Berlin', '')]),
        isNull, reason: 'a locale without a country');
    expect(find('de', berlinTime), berlin, reason: 'in any case');
  });

  test('is null if no city matches', () {
    expect(find('DE', offsetsOf('Asia/Tokyo')), isNull);
    expect(find('DE', offsetsOf('Europe/Berlin'), among: []), isNull);
  });
}
