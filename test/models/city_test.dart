import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';

void main() {
  group('City', () {
    test('is created from JSON', () {
      const cityJson = {
        'name': 'Berlin',
        'country': 'Germany',
        'timeZone': 'Europe/Berlin',
        'flag': 'de.webp',
        'utc': '+02:00',
        'weatherZone': 'Berlin'
      };

      final city = City.fromJson(cityJson);

      expect(city.name, equals('Berlin'));
      expect(city.country, equals('Germany'));
      expect(city.timeZone, equals('Europe/Berlin'));
      expect(city.flag, equals('de.webp'));
      expect(city.utc, equals('+02:00'));
      expect(city.weatherZone, equals('Berlin'));
      expect(city.latitude, isNull);
      expect(city.isCustom, isFalse);
    });

    test('reads population and capital of a bundled city', () {
      final city = City.fromJson({
        ...City.berlin.toJson(),
        'population': 3426354,
        'capital': true,
      });
      expect(city.population, 3426354);
      expect(city.isCapital, isTrue);
      expect(city.toJson(), containsPair('population', 3426354));
      expect(city.toJson(), containsPair('capital', true));

      final older = City.fromJson(City.berlin.toJson());
      expect(older.population, isNull);
      expect(older.isCapital, isFalse);
      expect(older.toJson().keys, isNot(contains('population')));
      expect(older.toJson().keys, isNot(contains('capital')));
    });

    test('maps flags of older versions to the bundled WebP files', () {
      expect(City.migrateFlag('de.png'), 'de.webp');
      expect(City.migrateFlag('de.webp'), 'de.webp');
      expect(City.migrateFlag(''), '');

      final legacy = City.fromJson({...City.berlin.toJson(), 'flag': 'de.png'});
      expect(legacy.flag, 'de.webp');
      expect(legacy.toJson()['flag'], 'de.webp');
    });

    test('is converted to JSON', () {
      final json = City.berlin.toJson();

      expect(json['name'], equals('Berlin'));
      expect(json['country'], equals('Germany'));
      expect(json['timeZone'], equals('Europe/Berlin'));
      expect(json['flag'], equals('de.webp'));
      expect(json['utc'], equals('+02:00'));
      expect(json['weatherZone'], equals('Berlin'));
    });

    test('survives a JSON round trip including custom fields', () {
      const city = City(
        name: 'Home',
        country: '',
        timeZone: 'Europe/Berlin',
        flag: '',
        utc: '+02:00',
        weatherZone: 'Home',
        latitude: 52.5,
        longitude: 13.4,
        isCustom: true,
      );

      final restored = City.fromJson(city.toJson());

      expect(restored, equals(city));
      expect(restored.latitude, 52.5);
      expect(restored.longitude, 13.4);
      expect(restored.isCustom, isTrue);
    });

    test('keeps the name the user gave it, which does not identify it', () {
      final city = City.berlin.withLabel('Oma');
      final restored = City.fromJson(city.toJson());

      expect(restored.label, 'Oma');
      expect(restored.name, 'Berlin');
      expect(restored, equals(City.berlin));
      expect(restored.hashCode, City.berlin.hashCode);
      expect(restored.withLabel(null).toJson(), City.berlin.toJson(),
          reason: 'nothing else is lost or stored');
    });

    test('compares by identity fields, not by reference', () {
      final restored = City.fromJson(City.berlin.toJson());
      const custom = City(
        name: 'Berlin',
        country: 'Germany',
        timeZone: 'Europe/Berlin',
        flag: 'de.webp',
        utc: '+02:00',
        weatherZone: 'Berlin',
        isCustom: true,
      );

      expect(restored, equals(City.berlin));
      expect(restored.hashCode, equals(City.berlin.hashCode));
      expect(custom, isNot(equals(City.berlin)));
    });
  });
}
