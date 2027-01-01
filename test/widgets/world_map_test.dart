import 'dart:math' as math;
import 'dart:ui';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/widgets/world_map/land_mask.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
import 'package:world_clock_v2/widgets/world_map/time_strip.dart';
import 'package:world_clock_v2/widgets/world_map/world_map.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_painter.dart';

import '../helpers/test_app.dart';
import '../helpers/time_zones.dart';

const funafuti = City(
  name: 'Funafuti',
  country: 'Tuvalu',
  timeZone: 'Pacific/Funafuti',
  flag: '',
  utc: '+12:00',
  weatherZone: 'Funafuti',
);

City _city(String name, String timeZone, {int? population}) => City(
  name: name,
  country: '',
  timeZone: timeZone,
  flag: '',
  utc: '',
  weatherZone: name,
  population: population,
);

void main() {
  setUpAll(initializeAppTimeZones);

  const viewport = Size(400, 800);
  final cities = [City.berlin, tokyo, funafuti];

  Future<List<City>> pumpMap(WidgetTester tester, City selected) async {
    tester.view.physicalSize = viewport;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final tapped = <City>[];
    await tester.pumpWidget(MaterialApp(
      home: WorldMap(
        cities: cities,
        selectedCities: [selected],
        onCityTap: tapped.add,
      ),
    ));
    return tapped;
  }

  Matrix4 transform(WidgetTester tester) => tester
      .widget<InteractiveViewer>(find.byType(InteractiveViewer))
      .transformationController!
      .value;

  testWidgets('keeps proportions and covers the screen', (tester) async {
    await pumpMap(tester, City.berlin);

    final mapSize = tester.getSize(_land);
    expect(mapSize.height, viewport.height);
    expect(mapSize.width, viewport.height * mapAspectRatio);
  });

  testWidgets('opens centered on the selected city', (tester) async {
    await pumpMap(tester, tokyo);

    final mapSize = Size(viewport.height * mapAspectRatio, viewport.height);
    final tokyoOnMap = MapProjection(mapSize).project(cityPosition(tokyo));
    final onScreen = MatrixUtils.transformPoint(transform(tester), tokyoOnMap);
    expect(onScreen.dx, closeTo(viewport.width / 2, 0.01));
  });

  testWidgets('does not scroll past the edge of the map', (tester) async {
    await pumpMap(tester, funafuti);

    final mapWidth = viewport.height * mapAspectRatio;
    expect(transform(tester).getTranslation().x,
        closeTo(viewport.width - mapWidth, 0.01));
  });

  testWidgets('draws the fine land grid once zoomed in', (tester) async {
    await pumpMap(tester, tokyo);
    LandPainter painter() =>
        tester.widget<CustomPaint>(_land).painter as LandPainter;
    expect(LandGrid.fineShare(painter().scale), 0);

    tester
        .widget<InteractiveViewer>(find.byType(InteractiveViewer))
        .transformationController!
        .value = Matrix4.diagonal3Values(4, 4, 1);
    await tester.pump();
    expect(LandGrid.fineShare(painter().scale), 1);
    expect(painter().shouldRepaint(LandPainter(
        sun: painter().sun, color: painter().color, scale: 2)), isTrue);
  });

  testWidgets('tapping a marker selects its city', (tester) async {
    final tapped = await pumpMap(tester, tokyo);

    await tester.tapAt(Offset(viewport.width / 2, 0) +
        Offset(0, _screenY(tester, tokyo)));

    expect(tapped, [tokyo]);
  });

  testWidgets('tapping next to all markers selects nothing', (tester) async {
    final tapped = await pumpMap(tester, tokyo);

    await tester.tapAt(Offset(viewport.width / 2 + 60, _screenY(tester, tokyo)));

    expect(tapped, isEmpty);
  });
  group('the land with the time of the tapped city', () {
    final lagos = _city('Lagos', 'Africa/Lagos');
    final johannesburg = _city('Johannesburg', 'Africa/Johannesburg');
    final all = [City.berlin, tokyo, lagos, johannesburg];
    bool inStrip(TimeStrip strip, City city) {
      final position = cityPosition(city);
      return strip.contains(position.latitude, position.longitude);
    }

    test('belongs to the nearest city', () {
      final nearest = NearestCities(all);
      expect(nearest.at(coarseCellAt(48.1, 11.6)), City.berlin,
          reason: 'Munich');
      expect(nearest.at(coarseCellAt(43.1, 141.3)), tokyo, reason: 'Sapporo');
      expect(nearest.at(coarseCellAt(-33.9, 18.4)), johannesburg,
          reason: 'Cape Town');
      expect(nearest.at(coarseCellAt(-13.8, -171.8)), tokyo,
          reason: 'Samoa: 48 degrees across the date line, not 312');
      expect(NearestCities(const []).at(coarseCellAt(0, 0)), isNull);
    });

    test('is the same as when every city is compared', () {
      final cities = [
        for (var i = 0; i < 60; i++)
          City(
            name: 'City $i',
            country: '',
            timeZone: 'Europe/Berlin',
            flag: '',
            utc: '',
            weatherZone: '',
            latitude: -58 + (i * 37 % 140).toDouble(),
            longitude: -179 + (i * 101 % 358).toDouble(),
          ),
      ];
      final nearest = NearestCities(cities);
      for (var cell = 0; cell < landMaskRows * landMaskColumns; cell += 53) {
        final latitude =
            landMaskNorth - (cell ~/ landMaskColumns + 0.5) * landMaskStep;
        final longitude = -180 + (cell % landMaskColumns + 0.5) * landMaskStep;
        double distance(City city) {
          var dx = (city.longitude! - longitude).abs();
          if (dx > 180) dx = 360 - dx;
          dx *= math.cos(latitude * math.pi / 180);
          final dy = city.latitude! - latitude;
          return dx * dx + dy * dy;
        }

        final closest = cities.map(distance).reduce(math.min);
        expect(distance(nearest.at(cell)!), closeTo(closest, 1e-9),
            reason: 'cell $cell');
      }
    });

    test('is found fast enough for a tap', () {
      final cities = [
        for (var i = 0; i < 850; i++)
          City(
            name: 'City $i',
            country: '',
            timeZone: 'Europe/Berlin',
            flag: '',
            utc: '',
            weatherZone: '',
            latitude: -58 + (i * 37 % 140).toDouble(),
            longitude: -179 + (i * 101 % 358).toDouble(),
          ),
      ];
      final watch = Stopwatch()..start();
      NearestCities(cities);
      expect(watch.elapsedMilliseconds, lessThan(500),
          reason: 'comparing every city with every cell takes seconds here');
    });

    test('shares its offset right now, whatever the zone', () {
      final nearest = NearestCities(all);
      final summer = nearest.stripOf(City.berlin, now: DateTime.utc(2026, 7));
      expect(inStrip(summer, City.berlin), isTrue);
      expect(inStrip(summer, johannesburg), isTrue,
          reason: 'summer time in Berlin');
      expect(inStrip(summer, lagos), isFalse);
      expect(inStrip(summer, tokyo), isFalse);

      final winter = nearest.stripOf(City.berlin, now: DateTime.utc(2026));
      expect(inStrip(winter, lagos), isTrue);
      expect(inStrip(winter, johannesburg), isFalse);
    });

    test('is found again once the list of cities changed', () {
      final cities = [City.berlin, tokyo];
      final nearest = NearestCities(cities);
      expect(nearest.isOf(cities), isTrue);
      expect(nearest.isOf([City.berlin, tokyo]), isFalse);
      cities[1] = lagos;
      expect(nearest.isOf(cities), isFalse, reason: 'a city was edited');
      expect(NearestCities(cities).isOf(cities), isTrue);
      cities.add(johannesburg);
      expect(nearest.isOf(cities), isFalse, reason: 'a city was added');
    });

    Future<void> pumpWithTapped(WidgetTester tester, City? tapped) async {
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(MaterialApp(
        home: WorldMap(
          cities: cities,
          selectedCities: const [City.berlin],
          highlighted: tapped,
          onCityTap: (_) {},
        ),
      ));
    }

    LandPainter land(WidgetTester tester) =>
        tester.widget<CustomPaint>(_land).painter as LandPainter;

    testWidgets('is marked once a city is tapped', (tester) async {
      await pumpWithTapped(tester, null);
      expect(land(tester).strip, isNull);
      final untouched = land(tester);

      await pumpWithTapped(tester, tokyo);
      final strip = land(tester).strip!;
      expect(inStrip(strip, tokyo), isTrue);
      expect(inStrip(strip, City.berlin), isFalse);
      expect(land(tester).shouldRepaint(untouched), isTrue);

      await pumpWithTapped(tester, City.berlin);
      expect(inStrip(land(tester).strip!, City.berlin), isTrue);
      expect(inStrip(land(tester).strip!, tokyo), isFalse);

      await pumpWithTapped(tester, null);
      expect(land(tester).strip, isNull);
    });

    testWidgets('is painted on both grids without errors', (tester) async {
      await pumpWithTapped(tester, tokyo);
      expect(LandGrid.fineShare(land(tester).scale), 0);
      expect(tester.takeException(), isNull);
      tester
          .widget<InteractiveViewer>(find.byType(InteractiveViewer))
          .transformationController!
          .value = Matrix4.diagonal3Values(4, 4, 1);
      await tester.pump();
      expect(LandGrid.fineShare(land(tester).scale), 1);
      expect(tester.takeException(), isNull);
      tester
          .widget<InteractiveViewer>(find.byType(InteractiveViewer))
          .transformationController!
          .value = Matrix4.diagonal3Values(3, 3, 1);
      await tester.pump();
      expect(LandGrid.fineShare(land(tester).scale), closeTo(0.5, 0.001));
      expect(tester.takeException(), isNull);
    });
  });

  testWidgets('the sun stands still while tickers are off', (tester) async {
    // The same widget every time, so only the mode can rebuild it.
    final map = WorldMap(
      cities: cities,
      selectedCities: const [City.berlin],
      onCityTap: (_) {},
    );
    Future<void> pumpTicker({required bool enabled}) => tester.pumpWidget(
          MaterialApp(home: TickerMode(enabled: enabled, child: map)),
        );
    CustomPainter? painter() => tester.widget<CustomPaint>(_land).painter;

    await pumpTicker(enabled: true);
    var last = painter();
    await tester.pump(const Duration(minutes: 1));
    expect(painter(), isNot(same(last)));

    await pumpTicker(enabled: false);
    last = painter();
    await tester.pump(const Duration(minutes: 3));
    expect(painter(), same(last));

    await pumpTicker(enabled: true);
    expect(painter(), isNot(same(last)), reason: 'the current sun at once');
    last = painter();
    await tester.pump(const Duration(minutes: 1));
    expect(painter(), isNot(same(last)));
  });

  testWidgets('keeps the zoom and the place when its size changes',
      (tester) async {
    await pumpMap(tester, City.berlin);
    final controller = tester
        .widget<InteractiveViewer>(find.byType(InteractiveViewer))
        .transformationController!;
    // Tokyo in the middle, six times as big.
    Offset tokyoOnMap() => MapProjection(tester.getSize(_land))
        .project(cityPosition(tokyo));
    final middle = tester.view.physicalSize.center(Offset.zero);
    controller.value =
        Matrix4.translationValues(middle.dx, middle.dy, 0)
          ..scaleByDouble(6, 6, 1, 1)
          ..translateByDouble(-tokyoOnMap().dx, -tokyoOnMap().dy, 0, 1);
    await tester.pump();

    for (final size in const [Size(400, 480), Size(401, 480), Size(900, 700)]) {
      tester.view.physicalSize = size;
      await tester.pumpAndSettle();

      expect(controller.value.getMaxScaleOnAxis(), closeTo(6, 0.001));
      final shown = MatrixUtils.transformPoint(controller.value, tokyoOnMap());
      expect((shown - size.center(Offset.zero)).distance, lessThan(1),
          reason: '$size');
    }
  });

  testWidgets('taps go through cities at the same place in turn',
      (tester) async {
    final kassel = _city('Kassel', 'Europe/Berlin');
    final fulda = _city('Fulda', 'Europe/Berlin');
    City? tapped;
    tester.view.physicalSize = viewport;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(
      home: StatefulBuilder(
        builder: (context, setState) => WorldMap(
          cities: [kassel, fulda],
          selectedCities: [kassel],
          highlighted: tapped,
          onCityTap: (city) => setState(() => tapped = city),
        ),
      ),
    ));

    final names = <String>[];
    for (var i = 0; i < 3; i++) {
      await tester.tapAt(
          Offset(viewport.width / 2, _screenY(tester, kassel)));
      await tester.pumpAndSettle();
      names.add(tapped!.name);
    }
    expect(names, ['Kassel', 'Fulda', 'Kassel']);
  });

  testWidgets('a name at the right edge is left of its marker',
      (tester) async {
    await pumpMap(tester, funafuti);
    final markers = find.byWidgetPredicate(
        (widget) => widget is CustomPaint && widget.painter is MarkerPainter);

    expect(
        markers,
        paints
          ..something((method, arguments) =>
              method == #drawRRect && (arguments.first as RRect).right < 0));
  });

  testWidgets('wide screens never crash while centering', (tester) async {
    // At this width the map rounds to a hair narrower than the screen.
    tester.view.physicalSize = const Size(3120, 900);
    tester.view.devicePixelRatio = 3.5;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(MaterialApp(
      home: WorldMap(
        cities: cities,
        selectedCities: const [tokyo],
        onCityTap: (_) {},
      ),
    ));

    expect(tester.takeException(), isNull);
    expect(transform(tester).getTranslation().x, closeTo(0, 0.001));
  });

  testWidgets('highlighted city is painted on top of co-located favorites',
      (tester) async {
    final first = _city('Alpha', 'Europe/Berlin');
    final second = _city('Beta', 'Europe/Berlin');
    final recorded = <String>[];
    final painter = MarkerPainter(
      cities: [first, second],
      selectedCities: {first, second},
      highlighted: first,
      nameOf: (city) {
        recorded.add(city.name);
        return city.name;
      },
      language: 'en',
      scale: 1,
      markerColor: Colors.blue,
      labelBackground: Colors.black,
      labelColor: Colors.white,
    );
    final recorder = PictureRecorder();
    painter.paint(Canvas(recorder), const Size(800, 400));
    recorder.endRecording().dispose();

    expect(recorded, ['Beta', 'Alpha'],
        reason: 'highlighted city is drawn last even when listed first');
  });

  testWidgets('handles empty viewport and empty selectedCities without error',
      (tester) async {
    await tester.pumpWidget(MaterialApp(
      home: SizedBox.shrink(
        child: WorldMap(
          cities: cities,
          selectedCities: const [],
          onCityTap: (_) {},
        ),
      ),
    ));
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(MaterialApp(
      home: SizedBox(
        width: 400,
        height: 400,
        child: WorldMap(
          cities: cities,
          selectedCities: const [],
          onCityTap: (_) {},
        ),
      ),
    ));
    expect(tester.takeException(), isNull);
  });

  testWidgets('resetView smoothly returns zoom to 1.0 on the first favorite',
      (tester) async {
    final mapKey = GlobalKey<WorldMapState>();
    await tester.pumpWidget(MaterialApp(
      home: SizedBox(
        width: 400,
        height: 400,
        child: WorldMap(
          key: mapKey,
          cities: cities,
          selectedCities: [City.berlin],
          onCityTap: (_) {},
        ),
      ),
    ));

    final viewer =
        tester.widget<InteractiveViewer>(find.byType(InteractiveViewer));
    final initial = viewer.transformationController!.value.clone();
    viewer.transformationController!.value = Matrix4.identity()
      ..scaleByDouble(4.0, 4.0, 1.0, 1.0);
    await tester.pump();
    expect(
      viewer.transformationController!.value.getMaxScaleOnAxis(),
      closeTo(4.0, 0.01),
    );

    mapKey.currentState!.resetView();
    await tester.pumpAndSettle();

    expect(
      viewer.transformationController!.value.getMaxScaleOnAxis(),
      closeTo(1.0, 0.01),
    );
    expect(
      viewer.transformationController!.value.getTranslation().x,
      closeTo(initial.getTranslation().x, 1.0),
    );
  });
}

final _land = find.byWidgetPredicate(
    (widget) => widget is CustomPaint && widget.painter is LandPainter);

double _screenY(WidgetTester tester, City city) {
  final viewer = tester.widget<InteractiveViewer>(find.byType(InteractiveViewer));
  final mapSize = tester.getSize(_land);
  final point = MapProjection(mapSize).project(cityPosition(city));
  return MatrixUtils.transformPoint(
          viewer.transformationController!.value, point)
      .dy;
}
