import 'dart:async';

import 'package:flutter/widgets.dart';

/// Rebuilds [builder] at the start of every second, so clocks change in sync
/// with the device clock without rebuilding the rest of the page. It
/// pauses where a [TickerMode] turns animations off, such as on a page
/// that is kept but not shown.
class SecondTicker extends StatefulWidget {
  const SecondTicker({super.key, required this.builder});

  final WidgetBuilder builder;

  @override
  State<SecondTicker> createState() => _SecondTickerState();
}

class _SecondTickerState extends State<SecondTicker> {
  Timer? _timer;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // Also called when the mode changes; the rebuild that follows shows
    // the current time again.
    _timer?.cancel();
    _timer = null;
    if (TickerMode.valuesOf(context).enabled) _scheduleTick();
  }

  void _scheduleTick() {
    final untilNextSecond =
        Duration(milliseconds: 1000 - DateTime.now().millisecond);
    _timer = Timer(untilNextSecond, () {
      if (!mounted) return;
      setState(() {});
      _scheduleTick();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.builder(context);
}
