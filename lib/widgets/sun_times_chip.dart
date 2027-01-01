import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';

/// Sunrise and sunset as one span, e.g. `07:11 – 18:39`. Near the poles one
/// of them can be missing, or both: then it is polar day or night.
class SunTimesChip extends StatelessWidget {
  const SunTimesChip({super.key, required this.times, required this.timeZone});

  final SunTimes times;

  /// The time zone the times are shown in.
  final String timeZone;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final use24hr = context.watch<SettingsProvider>().use24hr;
    String? format(DateTime? time) => time == null
        ? null
        : formatTimeInZone(
            timeZone,
            use24hr: use24hr,
            showSeconds: false,
            // To the nearest minute.
            now: time.add(const Duration(seconds: 30)),
          );

    final sunrise = format(times.sunrise);
    final sunset = format(times.sunset);
    if (sunrise == null && sunset == null) {
      return InfoChip(
        icon: times.isPolarDay
            ? Icons.wb_sunny_rounded
            : Icons.nights_stay_rounded,
        tooltip: l10n.chipSunTimes,
        label: times.isPolarDay ? l10n.polarDay : l10n.polarNight,
      );
    }
    return InfoChip(
      icon: sunrise == null
          ? Icons.nights_stay_rounded
          : Icons.wb_twilight_rounded,
      tooltip: sunrise == null
          ? l10n.sunset
          : sunset == null
              ? l10n.sunrise
              : l10n.chipSunTimes,
      label: [?sunrise, ?sunset].join(' – '),
    );
  }
}
