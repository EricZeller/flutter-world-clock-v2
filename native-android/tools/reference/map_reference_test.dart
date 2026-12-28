// Writes the reference values of the world map: what its Dart code
// calculates, which the tests of the native map compare their results with.
//
//   flutter test native-android/tools/reference/map_reference_test.dart
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/widgets/world_map/land_mask.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
import 'package:world_clock_v2/widgets/world_map/time_strip.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_data.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_painter.dart';

import '../../../test/helpers/time_zones.dart';

const folder = 'native-android/app/src/test/resources/reference';

/// Zoom levels around those at which the map changes.
const scales = [1.0, 1.59, 1.6, 1.99, 2.0, 2.99, 3.0, 4.99, 5.0, 20.0];

final bundledCities = [
  for (final json
      in jsonDecode(File('assets/data/cities.json').readAsStringSync()) as List)
    City.fromJson(json as Map<String, dynamic>),
];

void main() {
  setUpAll(initializeAppTimeZones);

  test('geometry', () {
    write('map_geometry', {
      'projection': [
        for (final size in const [
          Size(2500, 1000),
          Size(2000, 800),
          Size(891.4285714285714, 356.57142857142856),
        ])
          {
            'size': [size.width, size.height],
            'points': [
              for (final point in const [
                (latitude: 84.0, longitude: -180.0),
                (latitude: -60.0, longitude: 180.0),
                (latitude: 52.52, longitude: 13.4),
                (latitude: -41.28, longitude: 174.77),
                (latitude: 0.0, longitude: 0.0),
              ])
                _point(MapProjection(size), point),
            ],
            'dots': {
              for (final (name, grid) in grids)
                name: [
                  for (final scale in scales)
                    MapProjection(size).dotDiameter(grid: grid, scale: scale),
                ],
            },
          },
      ],
      'grids': {
        for (final (name, grid) in grids)
          name: {
            'columns': grid.columns,
            'rows': grid.rows,
            'step': grid.step,
            'drawnFrom': grid.drawnFrom,
            'cells': grid.data.length,
            'bandStarts': grid.data.bandStarts,
            'rowHashes': _rowHashes(grid),
            'samples': [
              for (var i = 0; i < grid.data.length; i += 997)
                [
                  grid.data.latitudes[i],
                  grid.data.longitudes[i],
                  grid.data.sinLatitudes[i],
                  grid.data.cosLatitudes[i],
                  grid.data.sinLongitudes[i],
                  grid.data.cosLongitudes[i],
                  grid.data.coarseCells[i],
                ],
            ],
          },
      },
      'coarseCells': [
        for (final latitude in const [
          90.0,
          84.0,
          82.8,
          82.7,
          0.0,
          -59.9,
          -90.0,
        ])
          for (final longitude in const [-200.0, -180.0, -178.8, 0.1, 180.0])
            [latitude, longitude, coarseCellAt(latitude, longitude)],
      ],
      'timeZones': {
        for (final MapEntry(:key, :value) in timeZoneCoordinates.entries)
          key: [value.$1, value.$2],
      },
      'regions': {
        for (final zone in const [
          'America/Nuuk', 'Europe/Jersey', 'Africa/Ceuta', 'Asia/Urumqi', //
          'Australia/Darwin', 'Pacific/Guam', 'UTC', 'europe/berlin', '',
        ])
          zone: [regionPoint(zone).$1, regionPoint(zone).$2],
      },
    });
  });

  test('cities', () {
    final nearest = NearestCities(bundledCities);
    final indexes = Map<City, int>.identity()
      ..addAll({
        for (final (index, city) in bundledCities.indexed) city: index,
      });
    write('map_cities', {
      'count': bundledCities.length,
      // The first zoom level of `scales` with a marker and a label.
      'scales': scales,
      'markersFrom': _firstScales(isMarkerVisible),
      'labelsFrom': _firstScales(isLabelVisible),
      'nearestRowHashes': [
        for (var row = 0; row < landMaskRows; row++)
          hash([
            for (var column = 0; column < landMaskColumns; column++)
              indexes[nearest.at(row * landMaskColumns + column)]!,
          ]),
      ],
      'strips': [
        for (final name in const [
          'Berlin', 'London', 'New York', 'Phoenix', 'Kathmandu', //
          'Mumbai', 'Tokyo', 'Sydney', 'Auckland', 'Honolulu',
        ])
          for (final now in [
            DateTime.utc(2026),
            DateTime.utc(2026, 3, 29, 0, 59, 59),
            DateTime.utc(2026, 3, 29, 1),
            DateTime.utc(2026, 7),
          ])
            _strip(nearest, name, now),
      ],
    });
  });
}

const grids = [('coarse', LandGrid.coarse), ('fine', LandGrid.fine)];

List<double> _point(MapProjection projection, LatLng point) {
  final Offset(:dx, :dy) = projection.project(point);
  return [point.latitude, point.longitude, dx, dy];
}

/// The hash of the columns with land for each row of [grid].
List<int> _rowHashes(LandGrid grid) {
  final rows = List.generate(grid.rows, (_) => <int>[]);
  for (var i = 0; i < grid.data.length; i++) {
    final row = ((landMaskNorth - grid.data.latitudes[i]) / grid.step).floor();
    rows[row].add(((grid.data.longitudes[i] + 180) / grid.step).floor());
  }
  return [for (final columns in rows) hash(columns)];
}

/// The index in [scales] from which each bundled city is drawn, one digit
/// per city.
String _firstScales(
  bool Function(City city, {required bool isSelected, required double scale})
  isVisible,
) => [
  for (final city in bundledCities)
    scales.indexWhere(
      (scale) => isVisible(city, isSelected: false, scale: scale),
    ),
].join();

Map<String, Object> _strip(NearestCities nearest, String name, DateTime now) {
  final city = bundledCities.firstWhere((city) => city.name == name);
  final cells = nearest.stripOf(city, now: now).cells;
  return {
    'city': name,
    'now': now.toIso8601String(),
    'cells': cells.where((cell) => cell != 0).length,
    'hash': hash(cells),
  };
}

/// The 32-bit FNV-1a hash of numbers of 32 bits each.
int hash(Iterable<int> values) {
  var hash = 0x811c9dc5;
  for (final value in values) {
    for (final byte in Uint8List.sublistView(Int32List.fromList([value]))) {
      hash = ((hash ^ byte) * 0x01000193) & 0xffffffff;
    }
  }
  return hash;
}

/// Writes [values] with a line for each entry of its first two levels.
void write(String name, Map<String, Object?> values) {
  String lines(Object? value, int levels) => switch (value) {
    Map() when levels > 0 && value.isNotEmpty =>
      '{\n${[for (final MapEntry(:key, :value) in value.entries) '${jsonEncode(key)}: ${lines(value, levels - 1)}'].join(',\n')}\n}',
    List() when levels > 0 && value.isNotEmpty =>
      '[\n${[for (final item in value) lines(item, levels - 1)].join(',\n')}\n]',
    _ => jsonEncode(value),
  };
  final file = File('$folder/$name.json');
  file.parent.createSync(recursive: true);
  file.writeAsStringSync('${lines(values, 2)}\n');
  stdout.writeln('Wrote ${file.path} (${file.lengthSync()} bytes)');
}
