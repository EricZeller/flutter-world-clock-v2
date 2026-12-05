import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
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
    expect(painter().grid, LandGrid.coarse);

    tester
        .widget<InteractiveViewer>(find.byType(InteractiveViewer))
        .transformationController!
        .value = Matrix4.diagonal3Values(4, 4, 1);
    await tester.pump();
    expect(painter().grid, LandGrid.fine);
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
  group('cities with the time of the tapped one', () {
    final lagos = _city('Lagos', 'Africa/Lagos');
    final johannesburg = _city('Johannesburg', 'Africa/Johannesburg');
    final all = [City.berlin, tokyo, lagos, johannesburg];

    test('share its offset right now, whatever their zone', () {
      expect(
        citiesWithTimeOf(City.berlin, all, now: DateTime.utc(2026, 7, 1)),
        {City.berlin, johannesburg},
        reason: 'summer time in Berlin',
      );
      expect(
        citiesWithTimeOf(City.berlin, all, now: DateTime.utc(2026, 1, 1)),
        {City.berlin, lagos},
      );
      expect(citiesWithTimeOf(tokyo, all), {tokyo});
    });

    // A town too small for a marker on the whole map, 20 degrees south of
    // Berlin and in its time zone.
    final town = City(
      name: 'Town',
      country: '',
      timeZone: 'Europe/Berlin',
      flag: '',
      utc: '',
      weatherZone: 'Town',
      latitude: 32.52,
      longitude: 13.40,
      population: 600000,
    );

    Future<List<City>> pumpWithTapped(WidgetTester tester, City? tapped) async {
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final taps = <City>[];
      await tester.pumpWidget(MaterialApp(
        home: WorldMap(
          cities: [City.berlin, tokyo, town],
          selectedCities: const [City.berlin],
          highlighted: tapped,
          onCityTap: taps.add,
        ),
      ));
      return taps;
    }

    MarkerPainter markers(WidgetTester tester) => tester
        .widgetList<CustomPaint>(find.byType(CustomPaint))
        .map((paint) => paint.painter)
        .whereType<MarkerPainter>()
        .single;

    testWidgets('stand out once a city is tapped', (tester) async {
      await pumpWithTapped(tester, null);
      expect(markers(tester).sameTime, isEmpty);

      await pumpWithTapped(tester, City.berlin);
      expect(markers(tester).sameTime, {City.berlin, town});

      await pumpWithTapped(tester, tokyo);
      expect(markers(tester).sameTime, {tokyo});
      expect(
        markers(tester).shouldRepaint(MarkerPainter(
          cities: markers(tester).cities,
          selectedCities: markers(tester).selectedCities,
          highlighted: tokyo,
          sameTime: {tokyo, town},
          nameOf: markers(tester).nameOf,
          language: markers(tester).language,
          scale: markers(tester).scale,
          markerColor: markers(tester).markerColor,
          labelBackground: markers(tester).labelBackground,
          labelColor: markers(tester).labelColor,
        )),
        isTrue,
      );
    });

    testWidgets('can be tapped even when too small for the whole map',
        (tester) async {
      Future<void> tapTown() => tester.tapAt(
          Offset(viewport.width / 2, _screenY(tester, town)));

      final ignored = await pumpWithTapped(tester, tokyo);
      await tapTown();
      expect(ignored, isEmpty, reason: 'no marker at this zoom');

      final taps = await pumpWithTapped(tester, City.berlin);
      await tapTown();
      expect(taps, [town]);
    });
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
