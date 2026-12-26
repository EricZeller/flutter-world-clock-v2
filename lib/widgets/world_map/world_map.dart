import 'dart:async';
import 'dart:math' as math;

import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
import 'package:world_clock_v2/widgets/world_map/time_strip.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_painter.dart';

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

  /// The city last tapped, highlighted as well, along with the land where
  /// it is as late as there.
  final City? highlighted;
  final ValueChanged<City> onCityTap;

  @override
  State<WorldMap> createState() => WorldMapState();
}

class WorldMapState extends State<WorldMap>
    with SingleTickerProviderStateMixin {
  /// How close (in logical pixels on screen) a tap must be to a marker.
  static const tapRadius = 24.0;

  final _controller = TransformationController();
  late final _resetController = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 260),
  );
  Animation<Matrix4>? _resetAnimation;
  double _scale = 1.0;

  /// How far the map zooms in: enough to tell cities 20 km apart on a
  /// phone, with the fine dot grid from [fineLandFrom] on.
  static const maxMapScale = 20.0;
  Size? _viewport;
  late LatLng _sun;
  Timer? _sunTimer;

  /// Which city is nearest to each part of the map, found once per list of
  /// cities when the first one is tapped.
  NearestCities? _nearest;

  /// The land with the time of the highlighted city.
  TimeStrip? _strip;

  @override
  void initState() {
    super.initState();
    _controller.addListener(() {
      final scale = _controller.value.getMaxScaleOnAxis();
      if ((scale - _scale).abs() > .05) setState(() => _scale = scale);
    });
    _resetController.addListener(() {
      final animation = _resetAnimation;
      if (animation != null) _controller.value = animation.value;
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // Also called when the tickers of a hidden tab are turned off or on; the
    // rebuild that follows shows the current sun again.
    _sun = subsolarPoint(DateTime.now());
    // The clocks may have changed meanwhile.
    _updateStrip();
    _sunTimer?.cancel();
    _sunTimer = null;
    if (!TickerMode.valuesOf(context).enabled) return;
    // The day/night boundary moves a quarter degree per minute.
    _sunTimer = Timer.periodic(const Duration(minutes: 1), (_) {
      setState(() => _sun = subsolarPoint(DateTime.now()));
    });
  }

  @override
  void didUpdateWidget(WorldMap oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.highlighted != widget.highlighted ||
        _nearest?.isOf(widget.cities) == false) {
      _updateStrip();
    }
  }

  void _updateStrip() {
    final highlighted = widget.highlighted;
    if (highlighted == null) {
      _strip = null;
      return;
    }
    var nearest = _nearest;
    if (nearest == null || !nearest.isOf(widget.cities)) {
      nearest = _nearest = NearestCities(widget.cities);
    }
    _strip = nearest.stripOf(highlighted);
  }

  @override
  void dispose() {
    _sunTimer?.cancel();
    _resetController.dispose();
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
    final target = _defaultMatrix(viewport, mapSize);
    if (target != null) _controller.value = target;
  }

  /// Smoothly resets zoom to `1.0` and re-centers on the first selected city.
  void resetView() {
    final viewport = _viewport;
    if (viewport == null || viewport.isEmpty) return;
    final target = _defaultMatrix(viewport, mapSizeFor(viewport));
    if (target == null) return;
    if (MediaQuery.disableAnimationsOf(context)) {
      _resetController.stop();
      _controller.value = target;
      return;
    }
    _resetAnimation = Matrix4Tween(
      begin: _controller.value.clone(),
      end: target,
    ).animate(CurvedAnimation(
      parent: _resetController,
      curve: Curves.easeOutCubic,
    ));
    _resetController.forward(from: 0);
  }

  Matrix4? _defaultMatrix(Size viewport, Size mapSize) {
    if (widget.selectedCities.isEmpty) return null;
    final point = MapProjection(
      mapSize,
    ).project(cityPosition(widget.selectedCities.first));
    return _matrixFor(point, 1, viewport, mapSize);
  }

  /// Keeps the zoom and the place in the middle when the size of the map
  /// changes, such as with the keyboard or the window.
  void _keepCenter(Size from, Size to) {
    if (from.isEmpty || to.isEmpty) return;
    final before = mapSizeFor(from);
    final after = mapSizeFor(to);
    final middle = _controller.toScene(from.center(Offset.zero));
    _centerOn(
      Offset(
        middle.dx / before.width * after.width,
        middle.dy / before.height * after.height,
      ),
      _controller.value.getMaxScaleOnAxis(),
      to,
      after,
    );
  }

  /// Shows [point] of the map in the middle of [viewport], or as close to it
  /// as its edges allow.
  void _centerOn(Offset point, double scale, Size viewport, Size mapSize) {
    _controller.value = _matrixFor(point, scale, viewport, mapSize);
  }

  Matrix4 _matrixFor(Offset point, double scale, Size viewport, Size mapSize) {
    // math.min: rounding can make the map a hair narrower than the viewport,
    // and clamp() throws if its lower limit ends up above the upper one.
    final dx = (viewport.width / 2 - point.dx * scale)
        .clamp(math.min(0.0, viewport.width - mapSize.width * scale), 0.0)
        .toDouble();
    final dy = (viewport.height / 2 - point.dy * scale)
        .clamp(math.min(0.0, viewport.height - mapSize.height * scale), 0.0)
        .toDouble();
    return Matrix4.translationValues(dx, dy, 0)
      ..scaleByDouble(scale, scale, 1, 1);
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = Theme.of(context).colorScheme;
    return LayoutBuilder(
      builder: (context, constraints) {
        final viewport = constraints.biggest;
        if (viewport.isEmpty) return const SizedBox.shrink();
        final mapSize = mapSizeFor(viewport);
        final previous = _viewport;
        if (viewport != previous) {
          _viewport = viewport;
          if (previous == null) {
            // Nothing listens to the controller yet, so it can be set now.
            _centerOnSelectedCity(viewport, mapSize);
          } else {
            WidgetsBinding.instance.addPostFrameCallback((_) {
              if (mounted) _keepCenter(previous, viewport);
            });
          }
        }

        return Semantics(
          label: AppLocalizations.of(context)?.worldMap,
          child: InteractiveViewer(
            transformationController: _controller,
            onInteractionStart: (_) => _resetController.stop(),
            constrained: false,
            minScale: 1.0,
            maxScale: maxMapScale,
            child: GestureDetector(
              behavior: HitTestBehavior.opaque,
              // Not a button of the size of the world, see the label below.
              excludeFromSemantics: true,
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
                          strip: _strip,
                          stripColor: colorScheme.tertiary,
                        ),
                      ),
                    ),
                    CustomPaint(
                      size: mapSize,
                      painter: MarkerPainter(
                        cities: widget.cities,
                        selectedCities: widget.selectedCities.toSet(),
                        highlighted: widget.highlighted,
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
          ),
        );
      },
    );
  }

  /// The drawn marker closest to [position] within [tapRadius], if any. Of
  /// several at the same place, such as custom cities of one time zone, the
  /// one after the city last tapped.
  @visibleForTesting
  City? nearestCity(Offset position, Size mapSize) {
    final projection = MapProjection(mapSize);
    var nearest = <City>[];
    var distance = tapRadius / _scale;
    for (final city in widget.cities) {
      if (!isMarkerVisible(
        city,
        isSelected:
            widget.selectedCities.contains(city) || city == widget.highlighted,
        scale: _scale,
      )) {
        continue;
      }
      final current =
          (projection.project(cityPosition(city)) - position).distance;
      if (nearest.isNotEmpty && current == distance) {
        nearest.add(city);
      } else if (current < distance) {
        distance = current;
        nearest = [city];
      }
    }
    if (nearest.isEmpty) return null;
    final last = widget.highlighted;
    final next = last == null ? 0 : nearest.indexOf(last) + 1;
    return nearest[next % nearest.length];
  }
}
