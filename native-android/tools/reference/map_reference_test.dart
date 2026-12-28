// Writes the reference values of the world map: what its Dart code
// calculates, which the tests of the native map compare their results with.
//
//   flutter test native-android/tools/reference/map_reference_test.dart
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' show GestureSettings, PointMode;

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/widgets/world_map/land_mask.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
import 'package:world_clock_v2/widgets/world_map/time_strip.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_data.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_painter.dart';

import '../../../test/helpers/time_zones.dart';
import 'design.dart' show loadFonts;

const folder = 'native-android/app/src/test/resources/reference';

/// Zoom levels around those at which the map changes.
const scales = [1.0, 1.59, 1.6, 1.99, 2.0, 2.99, 3.0, 4.99, 5.0, 20.0];

final bundledCities = [
  for (final json
      in jsonDecode(File('assets/data/cities.json').readAsStringSync()) as List)
    City.fromJson(json as Map<String, dynamic>),
];

void main() {
  setUpAll(() {
    initializeAppTimeZones();
    // Before the first label, as the painter keeps them all.
    return loadFonts();
  });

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

  testWidgets('centering', (tester) async {
    final views = <Map<String, Object>>[];
    for (final (physicalSize, pixelRatio) in const [
      (Size(400, 800), 1.0),
      (Size(1080, 2201), 2.625),
      (Size(2400, 881), 2.625),
      (Size(3120, 900), 3.5),
      (Size(2560, 1500), 2.0),
      (Size(700, 280), 1.0),
    ]) {
      for (final name in const ['Berlin', 'Tokyo', 'Honolulu', 'Wellington']) {
        final city = bundledCities.firstWhere((city) => city.name == name);
        final map = await MapDriver.show(
          tester,
          selected: city,
          physicalSize: physicalSize,
          pixelRatio: pixelRatio,
        );
        views.add({
          'city': name,
          'viewport': map._list(tester.view.physicalSize / pixelRatio),
          'map': map._list(map.mapSize),
          'view': map.view,
        });
      }
    }
    write('map_centering', {'views': views});
  });

  test('painted land', () {
    final nearest = NearestCities(bundledCities);
    write('map_land', {
      'land': [
        for (final (scale, size) in const [
          (1.0, Size(2000, 800)),
          (3.0, Size(2000, 800)),
          (1.0, Size(2096.190476190476, 838.4761904761905)),
        ])
          for (final now in [
            DateTime.utc(2026),
            DateTime.utc(2026, 6, 21, 12),
            DateTime.utc(2026, 10, 3, 8, 52),
          ])
            for (final name in const [null, 'Tokyo', 'Berlin'])
              _paintedLand(nearest, scale, size, now, name),
      ],
    });
  });

  test('painted markers', () {
    write('map_markers', {
      'markers': [
        for (final (scale, drawnScale, x, y) in const [
          (1.0, 1.0, -874.5, 0.0),
          (1.65, 1.6, -1600.0, -80.0),
          (2.04, 2.0, -1900.0, -200.0),
          (3.02, 3.02, -3000.0, -350.0),
          (5.04, 5.0, -5100.0, -800.0),
          (16.0, 16.0, -17000.0, -2700.0),
        ])
          // Behind the favorite in the list of the cities and before it.
          for (final name in const [null, 'Dortmund', 'Prague'])
            _paintedMarkers(scale, drawnScale, x, y, name),
        _paintedMarkers(1.0, 1.0, -874.5, 0.0, 'Berlin', [
          'Berlin',
          'Dortmund',
        ]),
        // At the right edge, where the name is on the left.
        _paintedMarkers(1.0, 1.0, -1600.0, 0.0, 'Funafuti'),
      ],
    });
  });

  test('labels', () {
    write('map_labels', {
      'bubbles': {
        for (final name in const [
          'Berlin',
          'New York',
          'Reykjavik',
          'São Paulo',
          'Ürümqi',
          'Frankfurt am Main',
          'The house by the lake behind the mountains',
        ])
          name: [
            _bubbleOf(name, isSelected: false),
            _bubbleOf(name, isSelected: true),
          ],
      },
    });
  });

  testWidgets('taps', (tester) async {
    final small = bundledCities.firstWhere((city) => city.name == 'Dortmund');
    final map = await MapDriver.show(tester, highlighted: small);
    final taps = <Object>[];
    for (final scale in const [1.0, 1.9, 2.0, 5.0, 12.0]) {
      await map.zoom(scale);
      for (var i = 0; i < 40; i++) {
        // Up to 29 pixels off a city, in all directions.
        final city = i == 0 ? small : bundledCities[i * 211 % 852];
        final place =
            MapProjection(map.mapSize).project(cityPosition(city)) +
            Offset.fromDirection(i * 0.7, i * 7 % 30 / scale);
        taps.add([scale, place.dx, place.dy, ?map.cityAt(place)?.name]);
      }
    }
    write('map_taps', {
      'highlighted': small.name,
      'map': [map.mapSize.width, map.mapSize.height],
      'taps': taps,
    });
  });

  testWidgets('gestures', (tester) async {
    final sequences = <String, Object>{};
    for (final MapEntry(key: name, value: play) in gestures.entries) {
      final map = await MapDriver.show(tester);
      await play(map);
      await map.settle();
      sequences[name] = {'start': map.start, 'steps': map.steps};
    }
    write('map_gestures', {
      'viewport': [400, 800],
      'touchSlop': 8,
      'sequences': sequences,
    });
  });
}

/// What fingers do on the map, by name. Positions are in a viewport of 400 by
/// 800, times in milliseconds.
final gestures = <String, Future<void> Function(MapDriver map)>{
  'slow pan': (map) async {
    await map.down(1, 200, 400);
    await map.glide({1: const Offset(-60, 25)}, events: 30);
    await map.wait(100);
    await map.up(1);
  },
  'fling': (map) async {
    await map.zoom(3);
    await map.down(1, 300, 300);
    await map.glide({1: const Offset(-150, 90)}, events: 10);
    await map.up(1);
  },
  'fling against an edge': (map) async {
    await map.zoom(1.5);
    await map.down(1, 100, 200);
    await map.glide({1: const Offset(90, 300)}, events: 8);
    await map.up(1);
  },
  'fling faster than allowed': (map) async {
    await map.zoom(15);
    await map.down(1, 390, 700);
    await map.glide({1: const Offset(-380, -600)}, events: 5);
    await map.up(1);
  },
  'too slow for a fling': (map) async {
    await map.down(1, 200, 400);
    await map.glide({1: const Offset(-60, 0)}, events: 12);
    await map.glide({1: const Offset(-2, 0)}, events: 14);
    await map.up(1);
  },
  'lift without a move after the slop': (map) async {
    await map.down(1, 200, 400);
    await map.wait(8);
    await map.move(1, const Offset(4, 0));
    await map.wait(8);
    await map.move(1, const Offset(3, 0));
    await map.wait(8);
    await map.move(1, const Offset(6, 0));
    await map.wait(8);
    await map.up(1);
  },
  'one long first move': (map) async {
    await map.down(1, 200, 400);
    await map.wait(8);
    await map.move(1, const Offset(-40, 0));
    await map.wait(8);
    await map.move(1, const Offset(-40, 0));
    await map.wait(8);
    await map.move(1, const Offset(-40, 0));
    await map.wait(8);
    await map.up(1);
  },
  // Two moves tell Flutter no speed, whether they are all or follow a rest.
  'two moves only': (map) async {
    await map.down(1, 200, 400);
    await map.wait(8);
    await map.move(1, const Offset(-40, 0));
    await map.wait(8);
    await map.move(1, const Offset(-40, 0));
    await map.wait(8);
    await map.up(1);
  },
  'two moves after a rest': (map) async {
    await map.down(1, 300, 400);
    await map.glide({1: const Offset(-80, 0)}, events: 10);
    await map.wait(60);
    await map.move(1, const Offset(-15, 0));
    await map.wait(8);
    await map.move(1, const Offset(-15, 0));
    await map.wait(8);
    await map.up(1);
  },
  'three moves after a rest': (map) async {
    await map.down(1, 300, 400);
    await map.glide({1: const Offset(-80, 0)}, events: 10);
    await map.wait(60);
    await map.move(1, const Offset(-15, 0));
    await map.wait(8);
    await map.move(1, const Offset(-15, 0));
    await map.wait(8);
    await map.move(1, const Offset(-15, 0));
    await map.wait(8);
    await map.up(1);
  },
  'two moves of a pinch': (map) async {
    await map.down(1, 180, 380);
    await map.down(2, 220, 420);
    await map.wait(8);
    await map.move(1, const Offset(-30, -30));
    await map.wait(8);
    await map.move(2, const Offset(30, 30));
    await map.wait(8);
    await map.up(1);
    await map.up(2);
  },
  'drag during a fling': (map) async {
    await map.zoom(4);
    await map.down(1, 300, 300);
    await map.glide({1: const Offset(-200, 0)}, events: 8);
    await map.up(1);
    await map.frames(4);
    await map.down(1, 100, 500);
    await map.frames(2);
    await map.glide({1: const Offset(0, 40)}, events: 10);
    await map.wait(60);
    await map.up(1);
  },
  'cancel during a pan': (map) async {
    await map.zoom(3);
    await map.down(1, 300, 300);
    await map.glide({1: const Offset(-150, 90)}, events: 10);
    await map.cancel(1);
  },
  'pinch': (map) async {
    await map.down(1, 150, 350);
    await map.wait(16);
    await map.down(2, 250, 450);
    await map.glide({
      1: const Offset(-80, -100),
      2: const Offset(60, 120),
    }, events: 20);
    await map.up(2);
    await map.up(1);
  },
  'pinch that rests before it ends': (map) async {
    await map.down(1, 150, 350);
    await map.down(2, 250, 450);
    await map.glide({
      1: const Offset(-80, -100),
      2: const Offset(60, 120),
    }, events: 20);
    await map.wait(60);
    await map.up(1);
    await map.up(2);
  },
  'pinch with one finger at rest': (map) async {
    await map.down(1, 150, 350);
    await map.down(2, 250, 450);
    await map.glide({2: const Offset(100, 200)}, events: 20);
    await map.up(1);
    await map.up(2);
  },
  'zoom in to the limit': (map) async {
    await map.zoom(12);
    await map.down(1, 190, 390);
    await map.down(2, 210, 410);
    await map.glide({
      1: const Offset(-150, -200),
      2: const Offset(150, 200),
    }, events: 16);
    await map.glide({
      1: const Offset(120, 160),
      2: const Offset(-120, -160),
    }, events: 16);
    await map.up(1);
    await map.up(2);
  },
  'zoom out to the limit at an edge': (map) async {
    await map.zoom(2);
    await map.down(1, 20, 60);
    await map.down(2, 380, 700);
    await map.glide({
      1: const Offset(150, 300),
      2: const Offset(-150, -300),
    }, events: 20);
    await map.up(1);
    await map.up(2);
  },
  'zoom out quickly': (map) async {
    await map.zoom(9);
    await map.down(1, 60, 200);
    await map.down(2, 340, 600);
    await map.glide({
      1: const Offset(100, 140),
      2: const Offset(-100, -140),
    }, events: 8);
    await map.up(2);
    await map.up(1);
  },
  'two fingers side by side': (map) async {
    await map.zoom(2);
    await map.down(1, 150, 400);
    await map.down(2, 250, 400);
    await map.glide({
      1: const Offset(60, 80),
      2: const Offset(60, 80),
    }, events: 16);
    await map.up(1);
    await map.up(2);
  },
  'pan, pinch and pan again': (map) async {
    await map.down(1, 200, 300);
    await map.glide({1: const Offset(-40, 10)}, events: 10);
    await map.down(2, 260, 460);
    await map.glide({
      1: const Offset(-40, -60),
      2: const Offset(50, 90),
    }, events: 14);
    await map.up(1);
    await map.glide({2: const Offset(-70, -40)}, events: 12);
    await map.up(2);
  },
  'a finger back on the map before the other moves': (map) async {
    await map.down(1, 150, 350);
    await map.down(2, 250, 450);
    await map.glide({
      1: const Offset(-40, -60),
      2: const Offset(40, 60),
    }, events: 12);
    await map.up(1);
    await map.wait(8);
    await map.down(1, 100, 300);
    await map.glide({
      1: const Offset(40, 60),
      2: const Offset(-20, -30),
    }, events: 12);
    await map.up(1);
    await map.up(2);
  },
  'three fingers': (map) async {
    await map.down(1, 150, 350);
    await map.down(2, 250, 450);
    await map.glide({
      1: const Offset(-40, -60),
      2: const Offset(40, 60),
    }, events: 12);
    await map.down(3, 320, 200);
    await map.glide({
      1: const Offset(-20, 0),
      2: const Offset(0, 40),
      3: const Offset(40, -60),
    }, events: 12);
    await map.up(2);
    await map.up(1);
    await map.up(3);
  },
  'taps': (map) async {
    // Prague, 5 pixels off, and the Atlantic.
    await map.tapCity('Prague', const Offset(5, 0));
    await map.down(1, 30, 300);
    await map.wait(30);
    await map.up(1);
    // As long as the finger rests, and with a move within the slop.
    await map.down(1, 200, 175);
    await map.wait(3000);
    await map.move(1, const Offset(0, 7));
    await map.up(1);
  },
  'tap with a second finger': (map) async {
    await map.down(1, 200, 175);
    await map.wait(20);
    await map.down(2, 300, 500);
    await map.wait(20);
    await map.up(1);
    await map.glide({2: const Offset(30, 0)}, events: 10);
    await map.wait(60);
    await map.up(2);
  },
  'tap during a fling': (map) async {
    // Where Warsaw was when the finger touched it counts, not where it went.
    await map.zoom(5, at: const Offset(200, 175));
    await map.down(1, 300, 300);
    await map.glide({1: const Offset(-200, 0)}, events: 8);
    await map.up(1);
    await map.frames(3);
    await map.tapCity('Warsaw', const Offset(3, 2), frames: 3);
  },
  'canceled tap': (map) async {
    await map.down(1, 200, 175);
    await map.wait(20);
    await map.cancel(1);
  },
  'mouse': (map) async {
    await map.down(1, 200, 400, kind: PointerDeviceKind.mouse);
    await map.glide({1: const Offset(-30, 5)}, events: 20);
    await map.wait(60);
    await map.up(1);
    await map.scroll(120, 300, -64);
    await map.frames(1);
    await map.scroll(120, 300, -64);
    await map.scroll(300, 700, 64);
    await map.scroll(20, 20, 640);
    await map.scroll(200, 400, -2000);
    await map.frames(1);
  },
};

/// Shows the real map and notes what it does with gestures.
class MapDriver {
  MapDriver._(this.tester);

  static Future<MapDriver> show(
    WidgetTester tester, {
    City? selected,
    City? highlighted,
    Size physicalSize = const Size(400, 800),
    double pixelRatio = 1,
  }) async {
    final map = MapDriver._(tester);
    tester.view
      ..physicalSize = physicalSize
      ..devicePixelRatio = pixelRatio
      // Android's touch slop of 8 dp instead of Flutter's 18.
      ..gestureSettings = GestureSettings(physicalTouchSlop: 8 * pixelRatio);
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        home: WorldMap(
          key: UniqueKey(),
          cities: bundledCities,
          selectedCities: [selected ?? City.berlin],
          highlighted: highlighted,
          onCityTap: (city) => map._tapped = city.name,
        ),
      ),
    );
    map.start = map.view;
    return map;
  }

  final WidgetTester tester;

  /// The view before the first of the [steps].
  late List<double> start;

  /// What happened when and the [view] after it, for a tap also the city.
  final steps = <List<Object>>[];
  final _fingers = <int, TestGesture>{};
  final _positions = <int, Offset>{};
  int _time = 0;
  String? _tapped;

  TransformationController get _controller => tester
      .widget<InteractiveViewer>(find.byType(InteractiveViewer))
      .transformationController!;

  Size get mapSize => tester.getSize(
    find.byWidgetPredicate(
      (widget) => widget is CustomPaint && widget.painter is LandPainter,
    ),
  );

  /// The city that a tap on a [place] of the map is for.
  City? cityAt(Offset place) =>
      // The method is public, its class is not.
      // ignore: avoid_dynamic_calls
      (tester.state(find.byType(WorldMap)) as dynamic).nearestCity(
            place,
            mapSize,
          )
          as City?;

  /// The zoom level and the place of the map's north west corner.
  List<double> get view {
    final matrix = _controller.value;
    final translation = matrix.getTranslation();
    return [
      for (final value in [
        matrix.getMaxScaleOnAxis(),
        translation.x,
        translation.y,
      ])
        double.parse(value.toStringAsFixed(6)),
    ];
  }

  List<double> _list(Size size) => [size.width, size.height];

  Duration get _timeStamp => Duration(milliseconds: _time);

  void _note(String what, [List<Object> details = const []]) {
    steps.add([what, _time, ...details, ...view, ?_tapped]);
    _tapped = null;
  }

  /// Zooms with a place of the screen staying where it is.
  Future<void> zoom(double scale, {Offset at = const Offset(200, 400)}) async {
    final [_, x, y] = view;
    _controller.value = Matrix4.translationValues(
      at.dx - scale * (at.dx - x),
      at.dy - scale * (at.dy - y),
      0,
    )..scaleByDouble(scale, scale, scale, 1);
    await tester.pump();
    start = view;
  }

  Future<void> wait(int milliseconds) async {
    _time += milliseconds;
    await tester.binding.delayed(Duration(milliseconds: milliseconds));
  }

  Future<void> down(
    int id,
    double x,
    double y, {
    PointerDeviceKind kind = PointerDeviceKind.touch,
  }) async {
    final finger = _fingers[id] = await tester.createGesture(
      pointer: 100 * steps.length + id,
      kind: kind,
    );
    _positions[id] = Offset(x, y);
    await finger.down(_positions[id]!, timeStamp: _timeStamp);
    _note(kind == PointerDeviceKind.mouse ? 'mouse down' : 'down', [id, x, y]);
  }

  Future<void> move(int id, Offset by) async {
    final position = _positions[id] = _positions[id]! + by;
    await _fingers[id]!.moveTo(position, timeStamp: _timeStamp);
    _note('move', [id, position.dx, position.dy]);
  }

  Future<void> up(int id) async {
    await _fingers.remove(id)!.up(timeStamp: _timeStamp);
    _note('up', [id]);
  }

  Future<void> cancel(int id) async {
    await _fingers.remove(id)!.cancel(timeStamp: _timeStamp);
    _note('cancel', [id]);
  }

  Future<void> scroll(double x, double y, double delta) async {
    final mouse = TestPointer(9, PointerDeviceKind.mouse);
    await tester.sendEventToBinding(mouse.hover(Offset(x, y)));
    await tester.sendEventToBinding(mouse.scroll(Offset(0, delta)));
    _note('scroll', [x, y, delta]);
    await tester.sendEventToBinding(mouse.removePointer());
  }

  /// Moves fingers at an even speed, an event every 8 and a frame every 16
  /// milliseconds.
  Future<void> glide(Map<int, Offset> ways, {required int events}) async {
    for (var event = 1; event <= events; event++) {
      await wait(8);
      for (final MapEntry(key: id, value: way) in ways.entries) {
        await move(id, way / events.toDouble());
      }
      if (event.isEven) await frames(1, every: 0);
    }
  }

  /// Frames also tell the zoom level the map is drawn for.
  Future<void> frames(int count, {int every = 16}) async {
    for (var i = 0; i < count; i++) {
      await wait(every);
      await tester.pump();
      final painter = tester
          .widgetList<CustomPaint>(find.byType(CustomPaint))
          .map((paint) => paint.painter)
          .whereType<LandPainter>()
          .single;
      steps.add(['frame', _time, ...view, painter.scale]);
    }
  }

  /// Taps [offset] next to a city as it is on screen now.
  Future<void> tapCity(String name, Offset offset, {int frames = 1}) async {
    final city = bundledCities.firstWhere((city) => city.name == name);
    final position = MatrixUtils.transformPoint(
      _controller.value,
      MapProjection(mapSize).project(cityPosition(city)),
    );
    await down(1, position.dx + offset.dx, position.dy + offset.dy);
    await this.frames(frames);
    await up(1);
  }

  /// Lets the map come to rest.
  Future<void> settle() async {
    do {
      await frames(1);
    } while (tester.binding.hasScheduledFrame);
    await frames(1);
  }
}

const grids = [('coarse', LandGrid.coarse), ('fine', LandGrid.fine)];

/// What a painter draws, noted instead of drawn.
class Sketch implements Canvas {
  final points = <(Paint, Float32List)>[];

  /// Circles with their color, center and radius, and the bubbles of labels
  /// with their color, their end beside the marker, which does not depend on
  /// the font, and the radius of their corners.
  final shapes = <(Color, Offset, double)>[];
  final bubbles = <Size>[];
  Offset _origin = Offset.zero;
  double _scale = 1;

  @override
  void drawRawPoints(PointMode pointMode, Float32List points, Paint paint) =>
      this.points.add((paint, Float32List.fromList(points)));

  @override
  void drawCircle(Offset c, double radius, Paint paint) =>
      shapes.add((paint.color, c, radius));

  @override
  void drawRRect(RRect rrect, Paint paint) {
    bubbles.add(rrect.outerRect.size);
    shapes.add((
      paint.color,
      _origin + Offset(rrect.left > 0 ? rrect.left : rrect.right, rrect.center.dy) * _scale,
      rrect.tlRadiusX * _scale,
    ));
  }

  @override
  void translate(double dx, double dy) => _origin = Offset(dx, dy);

  @override
  void scale(double sx, [double? sy]) => _scale = sx;

  @override
  void restore() {
    _origin = Offset.zero;
    _scale = 1;
  }

  @override
  void noSuchMethod(Invocation invocation) {}
}

const landColor = Color(0xff112233);
const stripColor = Color(0xff445566);
const markerColor = Color(0xff778899);
const labelBackground = Color(0xffaabbcc);
const labelColor = Color(0xffddeeff);

/// Which of the colors above [color] is, whatever its opacity.
String _nameOf(Color color) => const {
  0x112233: 'land',
  0x445566: 'strip',
  0x778899: 'marker',
  0xaabbcc: 'label',
}[color.toARGB32() & 0xffffff]!;

/// The dots of the land: for each call its color, the opacity in hundredths,
/// the number of dots and a hash of them in any order.
Map<String, Object?> _paintedLand(
  NearestCities nearest,
  double scale,
  Size size,
  DateTime now,
  String? tapped,
) {
  final sketch = Sketch();
  final strip = tapped == null
      ? null
      : nearest.stripOf(
          bundledCities.firstWhere((city) => city.name == tapped),
          now: now,
        );
  LandPainter(
    sun: subsolarPoint(now),
    color: landColor,
    scale: scale,
    strip: strip,
    stripColor: stripColor,
  ).paint(sketch, size);
  return {
    'scale': scale,
    'size': [size.width, size.height],
    'now': now.toIso8601String(),
    'tapped': tapped,
    'strokeWidth': sketch.points.first.$1.strokeWidth,
    'dots': [
      for (final (paint, points) in sketch.points)
        [
          _nameOf(paint.color),
          (paint.color.a * 100).round(),
          points.length ~/ 2,
          _hashInAnyOrder(points),
        ],
    ],
  };
}

int _hashInAnyOrder(Float32List points) {
  final bits = Int32List.sublistView(points);
  var sum = 0;
  for (var i = 0; i < bits.length; i += 2) {
    sum = (sum + hash([bits[i], bits[i + 1]])) & 0xffffffff;
  }
  return sum;
}

/// The markers whose middle is on a screen of 400 by 800, as they are there:
/// for each shape its color, the opacity in hundredths, x, y and radius.
Map<String, Object?> _paintedMarkers(
  double scale,
  double drawnScale,
  double x,
  double y,
  String? highlighted, [
  List<String> favorites = const ['Berlin'],
]) {
  final sketch = Sketch();
  City cityOf(String name) =>
      bundledCities.firstWhere((city) => city.name == name);
  MarkerPainter(
    cities: [
      ...bundledCities,
      const City(
        name: 'Cabin',
        country: '',
        timeZone: 'Europe/Oslo',
        flag: '',
        utc: '',
        weatherZone: '',
        latitude: 47.0,
        longitude: 17.0,
        isCustom: true,
      ),
    ],
    selectedCities: {for (final name in favorites) cityOf(name)},
    highlighted: highlighted == null ? null : cityOf(highlighted),
    nameOf: (city) => city.name,
    language: 'en',
    scale: drawnScale,
    markerColor: markerColor,
    labelBackground: labelBackground,
    labelColor: labelColor,
  ).paint(sketch, const Size(2000, 800));
  double round(double value) => double.parse(value.toStringAsFixed(3));
  return {
    'scale': scale,
    'drawnScale': drawnScale,
    'x': x,
    'y': y,
    'favorites': favorites,
    'highlighted': highlighted,
    'shapes': [
      for (final (color, center, radius) in sketch.shapes)
        if (_isOnScreen(center * scale + Offset(x, y)))
          [
            _nameOf(color),
            (color.a * 100).round(),
            round(center.dx * scale + x),
            round(center.dy * scale + y),
            round(radius * scale),
          ],
    ],
  };
}

/// The width and height of the bubble behind [name] on screen.
List<double> _bubbleOf(String name, {required bool isSelected}) {
  final sketch = Sketch();
  final city = City(
    name: name,
    country: '',
    timeZone: 'Europe/Berlin',
    flag: '',
    utc: '',
    weatherZone: '',
  );
  MarkerPainter(
    cities: [city],
    selectedCities: {if (isSelected) city},
    nameOf: (city) => city.name,
    language: 'en',
    scale: 5,
    markerColor: markerColor,
    labelBackground: labelBackground,
    labelColor: labelColor,
  ).paint(sketch, const Size(2000, 800));
  final Size(:width, :height) = sketch.bubbles.single;
  return [double.parse(width.toStringAsFixed(3)), height];
}

bool _isOnScreen(Offset place) =>
    place.dx >= 0 && place.dx <= 400 && place.dy >= 0 && place.dy <= 800;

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
