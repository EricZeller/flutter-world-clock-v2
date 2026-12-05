import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_painter.dart';

/// The [cities] where it is as late as in [city] at [now]: the strip of the
/// map with its time, wherever the borders of the time zones run.
Set<City> citiesWithTimeOf(City city, List<City> cities, {DateTime? now}) {
  final instant = now ?? DateTime.now();
  Duration offset(City city) => tz.TZDateTime.from(
    instant,
    findLocation(city.timeZone),
  ).timeZoneOffset;
  final wanted = offset(city);
  return {
    for (final other in cities)
      if (offset(other) == wanted) other,
  };
}

/// Dot matrix world map with day and night shading. The map keeps its
/// proportions, covers the available space and can be panned and zoomed;
/// it opens centered on the selected city.
class WorldMap extends StatefulWidget {
  const WorldMap({
    super.key,
    required this.cities,
    required this.selectedCities,
    this.highlighted,
    required this.onCityTap,
  });

  final List<City> cities;

  /// Highlighted cities; the map opens centered on the first one.
  final List<City> selectedCities;

  /// The city last tapped, highlighted as well, along with the cities
  /// where it is as late as there.
  final City? highlighted;
  final ValueChanged<City> onCityTap;

  @override
  State<WorldMap> createState() => _WorldMapState();
}

class _WorldMapState extends State<WorldMap> {
  /// How close (in logical pixels on screen) a tap must be to a marker.
  static const tapRadius = 24.0;

  final _controller = TransformationController();
  double _scale = 1.0;

  /// How far the map zooms in: enough to tell cities 20 km apart on a
  /// phone, with the fine dot grid from [fineLandFrom] on.
  static const maxMapScale = 20.0;
  Size? _viewport;
  late LatLng _sun;
  late final Timer _sunTimer;

  /// The cities with the time of the highlighted one.
  Set<City> _sameTime = const {};

  @override
  void initState() {
    super.initState();
    _sun = subsolarPoint(DateTime.now());
    _updateSameTime();
    // The day/night boundary moves a quarter degree per minute.
    _sunTimer = Timer.periodic(const Duration(minutes: 1), (_) {
      setState(() => _sun = subsolarPoint(DateTime.now()));
    });
    _controller.addListener(() {
      final scale = _controller.value.getMaxScaleOnAxis();
      if ((scale - _scale).abs() > .05) setState(() => _scale = scale);
    });
  }

  @override
  void didUpdateWidget(WorldMap oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.highlighted != widget.highlighted ||
        oldWidget.cities != widget.cities) {
      _updateSameTime();
    }
  }

  void _updateSameTime() {
    final highlighted = widget.highlighted;
    _sameTime = highlighted == null
        ? const {}
        : citiesWithTimeOf(highlighted, widget.cities);
  }

  @override
  void dispose() {
    _sunTimer.cancel();
    _controller.dispose();
    super.dispose();
  }

  /// The smallest map size that still covers the whole [viewport].
  static Size mapSizeFor(Size viewport) {
    final height = viewport.height > viewport.width / mapAspectRatio
        ? viewport.height
        : viewport.width / mapAspectRatio;
    return Size(height * mapAspectRatio, height);
  }

  void _centerOnSelectedCity(Size viewport, Size mapSize) {
    final point = MapProjection(
      mapSize,
    ).project(cityPosition(widget.selectedCities.first));
    // math.min: rounding can make the map a hair narrower than the viewport,
    // and clamp() throws if its lower limit ends up above the upper one.
    final dx = (viewport.width / 2 - point.dx)
        .clamp(math.min(0.0, viewport.width - mapSize.width), 0.0)
        .toDouble();
    final dy = (viewport.height / 2 - point.dy)
        .clamp(math.min(0.0, viewport.height - mapSize.height), 0.0)
        .toDouble();
    _controller.value = Matrix4.translationValues(dx, dy, 0);
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = Theme.of(context).colorScheme;
    return LayoutBuilder(
      builder: (context, constraints) {
        final viewport = constraints.biggest;
        final mapSize = mapSizeFor(viewport);
        if (viewport != _viewport) {
          final isFirstLayout = _viewport == null;
          _viewport = viewport;
          if (isFirstLayout) {
            // Nothing listens to the controller yet, so it can be set now.
            _centerOnSelectedCity(viewport, mapSize);
          } else {
            WidgetsBinding.instance.addPostFrameCallback((_) {
              if (mounted) _centerOnSelectedCity(viewport, mapSize);
            });
          }
        }

        return InteractiveViewer(
          transformationController: _controller,
          constrained: false,
          minScale: 1.0,
          maxScale: maxMapScale,
          child: GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTapUp: (details) {
              final city = nearestCity(details.localPosition, mapSize);
              if (city != null) widget.onCityTap(city);
            },
            child: SizedBox.fromSize(
              size: mapSize,
              child: Stack(
                children: [
                  RepaintBoundary(
                    child: CustomPaint(
                      size: mapSize,
                      painter: LandPainter(
                        sun: _sun,
                        color: colorScheme.primary,
                        scale: _scale,
                      ),
                    ),
                  ),
                  CustomPaint(
                    size: mapSize,
                    painter: MarkerPainter(
                      cities: widget.cities,
                      selectedCities: widget.selectedCities.toSet(),
                      highlighted: widget.highlighted,
                      sameTime: _sameTime,
                      nameOf: PlaceNames.of(context).name,
                      language: Localizations.localeOf(context).languageCode,
                      scale: _scale,
                      markerColor: colorScheme.secondary,
                      labelBackground: colorScheme.inverseSurface,
                      labelColor: colorScheme.onInverseSurface,
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }

  /// The drawn marker closest to [position] within [tapRadius], if any.
  @visibleForTesting
  City? nearestCity(Offset position, Size mapSize) {
    final projection = MapProjection(mapSize);
    City? nearest;
    var distance = tapRadius / _scale;
    for (final city in widget.cities) {
      if (!isMarkerVisible(
        city,
        isSelected:
            widget.selectedCities.contains(city) || _sameTime.contains(city),
        scale: _scale,
      )) {
        continue;
      }
      final current =
          (projection.project(cityPosition(city)) - position).distance;
      if (current < distance) {
        distance = current;
        nearest = city;
      }
    }
    return nearest;
  }
}
