import 'dart:math' as math;
import 'dart:typed_data';

import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/world_map/land_mask.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';

/// The city nearest to every cell of the coarse grid of the map. The app
/// knows no borders of time zones, so a place is taken to have the time of
/// its nearest city, which is right wherever cities are not far apart.
class NearestCities {
  NearestCities(List<City> cities)
    : _cities = List.of(cities),
      _source = cities {
    final count = _cities.length;
    final latitudes = Float64List(count);
    final longitudes = Float64List(count);
    for (var i = 0; i < count; i++) {
      final position = cityPosition(_cities[i]);
      latitudes[i] = position.latitude;
      longitudes[i] = position.longitude;
    }
    for (var row = 0; row < landMaskRows; row++) {
      final latitude = landMaskNorth - (row + 0.5) * landMaskStep;
      // A degree of longitude is shorter the further from the equator.
      final shrink = math.cos(latitude * math.pi / 180);
      for (var column = 0; column < landMaskColumns; column++) {
        final longitude = -180 + (column + 0.5) * landMaskStep;
        var nearest = -1;
        var best = double.infinity;
        for (var i = 0; i < count; i++) {
          final dy = latitudes[i] - latitude;
          if (dy * dy >= best) continue;
          var dx = (longitudes[i] - longitude).abs();
          if (dx > 180) dx = 360 - dx;
          dx *= shrink;
          final distance = dx * dx + dy * dy;
          if (distance < best) {
            best = distance;
            nearest = i;
          }
        }
        _nearest[row * landMaskColumns + column] = nearest;
      }
    }
  }

  final List<City> _cities;
  final List<City> _source;
  final _nearest = Int32List(landMaskRows * landMaskColumns);

  /// Whether this was made from [cities] as they are now: the list may
  /// have got or lost a custom city since.
  bool isOf(List<City> cities) =>
      identical(cities, _source) && cities.length == _cities.length;

  /// The city nearest to the coarse cell [cell], see [coarseCellAt], or
  /// `null` without any city.
  City? at(int cell) => _nearest[cell] < 0 ? null : _cities[_nearest[cell]];

  /// The part of the map where it is as late as in [city] at [now].
  TimeStrip stripOf(City city, {DateTime? now}) {
    final instant = now ?? DateTime.now();
    Duration offset(City city) => tz.TZDateTime.from(
      instant,
      findLocation(city.timeZone),
    ).timeZoneOffset;
    final wanted = offset(city);
    final same = Uint8List(_cities.length);
    for (var i = 0; i < _cities.length; i++) {
      if (offset(_cities[i]) == wanted) same[i] = 1;
    }
    final cells = Uint8List(_nearest.length);
    for (var cell = 0; cell < cells.length; cell++) {
      final nearest = _nearest[cell];
      if (nearest >= 0) cells[cell] = same[nearest];
    }
    return TimeStrip(cells);
  }
}

/// The part of the map that shares the time of a city: 1 for each cell of
/// the coarse grid in it, see [coarseCellAt].
class TimeStrip {
  const TimeStrip(this.cells);

  final Uint8List cells;

  bool contains(double latitude, double longitude) =>
      cells[coarseCellAt(latitude, longitude)] != 0;
}
