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

  /// What the [times] are and themselves, such as `Sunrise & sunset` and
  /// `07:11 – 18:39`.
  static (String title, String value) describe(
    AppLocalizations l10n,
    SunTimes times, {
    required String timeZone,
    required bool use24hr,
  }) {
    String? format(DateTime? time) => time == null
        ? null
        : formatTimeInZone(
            timeZone,
            use24hr: use24hr,
            showSeconds: false,
            // To the nearest minute.
            now: time.add(const Duration(seconds: 30)),
          );

    return switch ((format(times.sunrise), format(times.sunset))) {
      (null, null) => (
          l10n.chipSunTimes,
          times.isPolarDay ? l10n.polarDay : l10n.polarNight,
        ),
      (null, final sunset?) => (l10n.sunset, sunset),
      (final sunrise?, null) => (l10n.sunrise, sunrise),
      (final sunrise?, final sunset?) => (
          l10n.chipSunTimes,
          '$sunrise – $sunset',
        ),
    };
  }

  @override
  Widget build(BuildContext context) {
    final (title, value) = describe(
      AppLocalizations.of(context)!,
      times,
      timeZone: timeZone,
      use24hr: context.watch<SettingsProvider>().use24hr,
    );
    return InfoChip(
      icon: times.sunrise != null
          ? Icons.wb_twilight_rounded
          : times.isPolarDay && times.sunset == null
              ? Icons.wb_sunny_rounded
              : Icons.nights_stay_rounded,
      tooltip: title,
      label: value,
    );
  }
}
