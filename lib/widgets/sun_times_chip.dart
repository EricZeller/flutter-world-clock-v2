import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';

/// Sunrise and sunset as one span, e.g. `07:11 – 18:39`. Near the poles one
/// of them can be missing.
class SunTimesChip extends StatelessWidget {
  const SunTimesChip({super.key, required this.sunrise, required this.sunset})
      : assert(sunrise != null || sunset != null);

  final String? sunrise;
  final String? sunset;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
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
