import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/services.dart';

/// A destination displayed in [FloatingTabBar].
class FloatingTabItem {
  const FloatingTabItem({
    required this.icon,
    required this.selectedIcon,
    required this.label,
  });

  final IconData icon;
  final IconData selectedIcon;
  final String label;
}

/// A Material 3 Expressive floating pill bottom navigation bar with a draggable
/// lens indicator that tracks the finger, gives haptic feedback across tab
/// boundaries, and snaps into place with spring physics.
class FloatingTabBar extends StatefulWidget {
  const FloatingTabBar({
    super.key,
    required this.selectedIndex,
    required this.onSelected,
    required this.items,
  });

  final int selectedIndex;
  final ValueChanged<int> onSelected;
  final List<FloatingTabItem> items;

  @override
  State<FloatingTabBar> createState() => _FloatingTabBarState();
}

class _FloatingTabBarState extends State<FloatingTabBar>
    with TickerProviderStateMixin {
  static const _spring = SpringDescription(mass: 1.0, stiffness: 420.0, damping: 28.0);
  static const _flickVelocity = 350.0;

  late final AnimationController _position;
  late final AnimationController _lift;
  bool _dragging = false;
  double _dragRawPosition = 0;
  int _lastDetent = 0;
  double _slotWidth = 1;

  int get _maxIndex => (widget.items.length - 1).clamp(0, 100);

  @override
  void initState() {
    super.initState();
    final initial = widget.selectedIndex.clamp(0, _maxIndex).toDouble();
    _position = AnimationController.unbounded(vsync: this, value: initial);
    _lift = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 160),
      reverseDuration: const Duration(milliseconds: 220),
    );
    _lastDetent = initial.round();
  }

  @override
  void didUpdateWidget(covariant FloatingTabBar oldWidget) {
    super.didUpdateWidget(oldWidget);
    final target = widget.selectedIndex.clamp(0, _maxIndex).toDouble();
    if (!_dragging &&
        (oldWidget.selectedIndex != widget.selectedIndex ||
            oldWidget.items.length != widget.items.length)) {
      _lastDetent = target.round();
      _animateTo(target);
    }
  }

  @override
  void dispose() {
    _position.dispose();
    _lift.dispose();
    super.dispose();
  }

  void _animateTo(double target, {double velocity = 0}) {
    if (MediaQuery.disableAnimationsOf(context)) {
      _position.value = target;
      return;
    }
    final simulation = SpringSimulation(
      _spring,
      _position.value,
      target,
      velocity,
    );
    _position.animateWith(simulation);
  }

  double _rubberBand(double raw) {
    final max = _maxIndex.toDouble();
    if (raw < 0) return (raw * 0.25).clamp(-0.18, 0.0);
    if (raw > max) return max + ((raw - max) * 0.25).clamp(0.0, 0.18);
    return raw;
  }

  void _handleDragStart(DragStartDetails details, bool isRtl) {
    if (widget.items.length <= 1 || _slotWidth <= 0) return;
    _position.stop();
    final localX = details.localPosition.dx;
    final logicalX = isRtl ? (_slotWidth * widget.items.length) - localX : localX;
    final tappedSlot = (logicalX / _slotWidth - 0.5).clamp(0.0, _maxIndex.toDouble());
    // If dragging starts directly on the current pill, keep its position so
    // the lens never jumps; if dragging starts from another tab, pull the lens
    // under the finger right away.
    final startPos = (tappedSlot - _position.value).abs() < 0.75
        ? _position.value.clamp(0.0, _maxIndex.toDouble())
        : tappedSlot;
    _dragging = true;
    _dragRawPosition = startPos;
    _position.value = startPos;
    _lastDetent = startPos.round().clamp(0, _maxIndex);
    if (!MediaQuery.disableAnimationsOf(context)) {
      _lift.forward();
    } else {
      _lift.value = 1.0;
    }
    HapticFeedback.selectionClick();
  }

  void _handleDragUpdate(DragUpdateDetails details, bool isRtl) {
    if (!_dragging || _slotWidth <= 0) return;
    final delta = (isRtl ? -details.delta.dx : details.delta.dx) / _slotWidth;
    _dragRawPosition += delta;
    _position.value = _rubberBand(_dragRawPosition);
    final detent = _position.value.round().clamp(0, _maxIndex);
    if (detent != _lastDetent) {
      _lastDetent = detent;
      HapticFeedback.selectionClick();
    }
  }

  void _dropLift() {
    if (MediaQuery.disableAnimationsOf(context)) {
      _lift.value = 0.0;
    } else {
      _lift.reverse();
    }
  }

  void _handleDragEnd(DragEndDetails details, bool isRtl) {
    if (!_dragging) return;
    _dragging = false;
    _dropLift();

    final rawVelocity = details.velocity.pixelsPerSecond.dx;
    final logicalVelocity = isRtl ? -rawVelocity : rawVelocity;
    var target = _position.value.round().clamp(0, _maxIndex);
    if (logicalVelocity.abs() > _flickVelocity) {
      final step = logicalVelocity > 0 ? 1 : -1;
      final base = _position.value.round();
      // Only step past the current slot when the flick aims away from it.
      if ((step > 0 && target <= widget.selectedIndex) ||
          (step < 0 && target >= widget.selectedIndex)) {
        target = (base + step).clamp(0, _maxIndex);
      }
    }

    final normalizedVelocity =
        _slotWidth > 0 ? (logicalVelocity / _slotWidth).clamp(-8.0, 8.0) : 0.0;
    if (target != _lastDetent) {
      _lastDetent = target;
      HapticFeedback.selectionClick();
    }

    _animateTo(target.toDouble(), velocity: normalizedVelocity);
    if (target != widget.selectedIndex) {
      widget.onSelected(target);
      // If the parent rejects the tab change (e.g. unsaved settings dialog),
      // spring the lens back to the still-selected tab.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted || _dragging) return;
        final current = widget.selectedIndex.clamp(0, _maxIndex).toDouble();
        if ((_position.value - current).abs() > 0.01 &&
            widget.selectedIndex != target) {
          _lastDetent = widget.selectedIndex;
          _animateTo(current);
        }
      });
    }
  }

  void _handleDragCancel() {
    if (!_dragging) return;
    _dragging = false;
    _dropLift();
    _animateTo(widget.selectedIndex.clamp(0, _maxIndex).toDouble());
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colorScheme = theme.colorScheme;
    final isRtl = Directionality.of(context) == TextDirection.rtl;
    final isDark = theme.brightness == Brightness.dark;

    return SafeArea(
      top: false,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 0, 20, 12),
        child: Center(
          heightFactor: 1,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 440, minHeight: 64),
            child: Material(
              elevation: 4,
              shadowColor: colorScheme.shadow.withValues(alpha: 0.25),
              color: colorScheme.surfaceContainerHigh,
              shape: StadiumBorder(
                side: BorderSide(
                  color: colorScheme.outlineVariant.withValues(alpha: 0.5),
                ),
              ),
              clipBehavior: Clip.antiAlias,
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 6),
                child: LayoutBuilder(
                  builder: (context, constraints) {
                    final count = widget.items.length;
                    _slotWidth = count > 0 ? constraints.maxWidth / count : 0;

                    return GestureDetector(
                      behavior: HitTestBehavior.translucent,
                      onHorizontalDragStart: (d) => _handleDragStart(d, isRtl),
                      onHorizontalDragUpdate: (d) =>
                          _handleDragUpdate(d, isRtl),
                      onHorizontalDragEnd: (d) => _handleDragEnd(d, isRtl),
                      onHorizontalDragCancel: _handleDragCancel,
                      child: AnimatedBuilder(
                        animation: Listenable.merge([_position, _lift]),
                        builder: (context, _) {
                          final pos = _position.value;
                          final lift = Curves.easeOutCubic.transform(_lift.value);
                          final visualIndex =
                              isRtl ? (_maxIndex - pos) : pos;
                          final lensLeft = visualIndex * _slotWidth;
                          final lensScaleX = 1.0 + 0.05 * lift;
                          final lensScaleY = 1.0 + 0.08 * lift;

                          return Stack(
                            clipBehavior: Clip.none,
                            alignment: Alignment.centerLeft,
                            children: [
                              if (count > 0)
                                Positioned(
                                  left: lensLeft,
                                  top: 0,
                                  bottom: 0,
                                  width: _slotWidth,
                                  child: IgnorePointer(
                                    child: Transform.scale(
                                      scaleX: lensScaleX,
                                      scaleY: lensScaleY,
                                      child: DecoratedBox(
                                        decoration: BoxDecoration(
                                          color: colorScheme.secondaryContainer
                                              .withValues(
                                            alpha: 1.0 - 0.12 * lift,
                                          ),
                                          borderRadius:
                                              BorderRadius.circular(26),
                                          border: Border.all(
                                            color: (isDark
                                                    ? Colors.white
                                                    : colorScheme
                                                        .onSecondaryContainer)
                                                .withValues(
                                              alpha: 0.06 + 0.16 * lift,
                                            ),
                                            width: 1.0,
                                          ),
                                          boxShadow: lift > 0.01
                                              ? [
                                                  BoxShadow(
                                                    color: colorScheme.shadow
                                                        .withValues(
                                                      alpha: 0.14 * lift,
                                                    ),
                                                    blurRadius: 10 * lift,
                                                    offset:
                                                        Offset(0, 2 * lift),
                                                  ),
                                                ]
                                              : null,
                                        ),
                                      ),
                                    ),
                                  ),
                                ),
                              Row(
                                children: [
                                  for (var i = 0; i < count; i++)
                                    Expanded(
                                      child: _FloatingTabDestination(
                                        item: widget.items[i],
                                        isSelected: i == widget.selectedIndex,
                                        focusAmount:
                                            (1.0 - (i - pos).abs()).clamp(0, 1),
                                        liftAmount: lift,
                                        onTap: () {
                                          HapticFeedback.selectionClick();
                                          widget.onSelected(i);
                                        },
                                      ),
                                    ),
                                ],
                              ),
                            ],
                          );
                        },
                      ),
                    );
                  },
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _FloatingTabDestination extends StatelessWidget {
  const _FloatingTabDestination({
    required this.item,
    required this.isSelected,
    required this.focusAmount,
    required this.liftAmount,
    required this.onTap,
  });

  final FloatingTabItem item;
  final bool isSelected;
  final double focusAmount;
  final double liftAmount;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colorScheme = theme.colorScheme;
    final foregroundColor = Color.lerp(
      colorScheme.onSurfaceVariant,
      colorScheme.onSecondaryContainer,
      focusAmount,
    )!;
    final magnified = 1.0 + 0.08 * focusAmount * liftAmount;

    return Semantics(
      selected: isSelected,
      button: true,
      label: item.label,
      child: InkWell(
        onTap: onTap,
        customBorder: const StadiumBorder(),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 6),
          child: ExcludeSemantics(
            child: Transform.scale(
              scale: magnified,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(
                    focusAmount >= 0.5 ? item.selectedIcon : item.icon,
                    size: 22,
                    color: foregroundColor,
                  ),
                  const SizedBox(height: 2),
                  // The scale is limited as in Material's NavigationBar; a
                  // label that is still too long shrinks.
                  MediaQuery.withClampedTextScaling(
                    maxScaleFactor: 1.3,
                    child: FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text(
                        item.label,
                        maxLines: 1,
                        style: theme.textTheme.labelSmall?.copyWith(
                          color: foregroundColor,
                          fontWeight: focusAmount >= 0.5
                              ? FontWeight.w700
                              : FontWeight.w500,
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
