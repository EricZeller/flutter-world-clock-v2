import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/fact_list.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';
import 'package:world_clock_v2/widgets/second_ticker.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';

/// Local device time and the difference to the selected city.
class LocalTimeSection extends StatelessWidget {
  const LocalTimeSection({
    super.key,
    required this.city,
    this.clock = DateTime.now,
  });

  final City city;
  final DateTime Function() clock;

  /// E.g. "Clocks change in 3 days: +01:00", or `null` without a change in
  /// the next two weeks.
  String? _offsetChangeText(AppLocalizations l10n, DateTime now) {
    final next = nextOffsetChange(city.timeZone, now: now);
    if (next == null) return null;
    final change = formatOffset(next.change);
    final days = calendarDaysBetween(
      wallClockIn(city.timeZone, now: now),
      wallClockIn(city.timeZone, now: next.at),
    );
    return switch (days) {
      0 => l10n.offsetChangeToday(change),
      1 => l10n.offsetChangeTomorrow(change),
      _ => l10n.offsetChangeInDays(days, change),
    };
  }

  /// The extra info chosen in the settings, in the order they list it.
  List<(String, String)> _facts(
      AppLocalizations l10n, SettingsProvider settings, DateTime now) {
    final cityDate = wallClockIn(city.timeZone, now: now);
    final position = cityPosition(city);
    return [
      if (settings.showTimeDiff)
        (
          l10n.chipTimeDiff,
          formatOffset(differenceToLocal(city.timeZone, now: now)),
        ),
      if (settings.showCalendarWeek)
        (l10n.chipCalendarWeek, '${isoWeekNumber(cityDate)}'),
      if (settings.showDayOfYear)
        (l10n.chipDayOfYear, '${dayOfYear(cityDate)}'),
      if (settings.showUtcOffset)
        (l10n.chipUtcOffset, liveUtcOffset(city.timeZone, now: now)),
      if (settings.showIanaZone) (l10n.chipIanaZone, city.timeZone),
      // A custom city only knows the main location of its time zone.
      if (settings.showCoordinates && !city.isCustom)
        (
          l10n.chipCoordinates,
          formatCoordinates(position.latitude, position.longitude),
        ),
    ];
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final settings = context.watch<SettingsProvider>();
    return SecondTicker(builder: (context) {
      final now = clock();
      final localTime = clockFormat(
        use24hr: settings.use24hr,
        showSeconds: settings.showSecondsLocal,
      ).format(now);
      final offsetChange =
          settings.showMoreInfo ? _offsetChangeText(l10n, now) : null;
      final facts = settings.showMoreInfo
          ? _facts(l10n, settings, now)
          : const <(String, String)>[];
      return Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            l10n.localTime(localTime),
            textAlign: TextAlign.center,
            style: TextStyle(
              fontSize: 30.0,
              color: Theme.of(context).colorScheme.primary,
            ),
          ),
          if (offsetChange != null)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
              child: InfoChip(
                icon: Icons.more_time_rounded,
                tooltip: l10n.offsetChangeTooltip,
                label: offsetChange,
              ),
            ),
          if (facts.isNotEmpty) ...[
            Divider(
              height: 48,
              thickness: 2,
              indent: 30,
              endIndent: 30,
              color: Theme.of(context).colorScheme.primary,
            ),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 30),
              child: FactList(facts: facts),
            ),
          ],
        ],
      );
    });
  }
}
