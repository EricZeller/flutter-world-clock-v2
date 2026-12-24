import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/theme/app_theme.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/second_ticker.dart';
import 'package:world_clock_v2/widgets/steady_time.dart';

/// Whether the window is as low as that of a phone in landscape, where the
/// clock needs all the room there is.
bool isLowWindow(BuildContext context) =>
    MediaQuery.sizeOf(context).height < 480;

/// City name, optional country/UTC line and the large clock.
class CityClock extends StatelessWidget {
  const CityClock({super.key, required this.city});

  final City city;

  @override
  Widget build(BuildContext context) {
    final settings = context.watch<SettingsProvider>();
    final color = Theme.of(context).colorScheme.onPrimaryContainer;
    final isLow = isLowWindow(context);
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(
              PlaceNames.of(context).name(city),
              style: TextStyle(
                fontSize: isLow ? 40.0 : 55.0,
                fontFamily: AppTheme.accentFontFamily,
                color: color,
              ),
            ),
          ),
        ),
        if (settings.showMoreInfo)
          Padding(
            padding: EdgeInsets.fromLTRB(24, isLow ? 0 : 24, 24, 0),
            child: SecondTicker(
              builder: (context) => Text(
                PlaceNames.of(context).details(city),
                textAlign: TextAlign.center,
                style: TextStyle(letterSpacing: 1, fontSize: 18, color: color),
              ),
            ),
          ),
        SizedBox(
          height: isLow ? 88 : 120,
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: FittedBox(
              fit: BoxFit.scaleDown,
              child: SecondTicker(
                builder: (context) => _Time(
                  time: formatTimeInZone(
                    city.timeZone,
                    use24hr: settings.use24hr,
                    showSeconds: settings.showSeconds,
                  ),
                  color: color,
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

/// The digits as large as they fit, with a small AM or PM beside them.
class _Time extends StatelessWidget {
  const _Time({required this.time, required this.color});

  final String time;
  final Color color;

  @override
  Widget build(BuildContext context) {
    final [digits, ...dayHalf] = time.split(' ');
    return MergeSemantics(
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.baseline,
        textBaseline: TextBaseline.alphabetic,
        children: [
          SteadyTime(digits, style: TextStyle(fontSize: 80, color: color)),
          for (final half in dayHalf)
            Padding(
              padding: const EdgeInsets.only(left: 10),
              child: Text(half, style: TextStyle(fontSize: 28, color: color)),
            ),
        ],
      ),
    );
  }
}
