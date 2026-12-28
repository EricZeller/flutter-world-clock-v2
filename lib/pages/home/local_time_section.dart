import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/device_city.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/fact_list.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';
import 'package:world_clock_v2/widgets/second_ticker.dart';
import 'package:world_clock_v2/widgets/steady_time.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';

/// Local device time and the difference to the selected city.
class LocalTimeSection extends StatelessWidget {
  const LocalTimeSection({
    super.key,
    required this.city,
    this.clock = DateTime.now,
    this.deviceOffset = deviceTimeZoneOffset,
  });

  final City city;
  final DateTime Function() clock;

  /// The UTC offset of the device's time zone at an instant.
  final Duration Function(DateTime instant) deviceOffset;

  /// E.g. "Time difference in 3 days: -05:00", or `null` if it stays the same
  /// for the next two weeks.
  String? _differenceChangeText(AppLocalizations l10n, DateTime now) {
    final next = nextDifferenceChange(
      city.timeZone,
      deviceOffset: deviceOffset,
      now: now,
    );
    if (next == null) return null;
    final difference = formatOffset(next.difference);
    return switch (_daysUntil(next.at, now)) {
      <= 0 => l10n.differenceChangeToday(difference),
      1 => l10n.differenceChangeTomorrow(difference),
      final days => l10n.differenceChangeInDays(days, difference),
    };
  }

  /// E.g. "Clocks go forward 1 h in 3 days", or `null` without a change in
  /// the next two weeks.
  String? _offsetChangeText(AppLocalizations l10n, DateTime now) {
    final next = nextOffsetChange(city.timeZone, now: now);
    if (next == null) return null;
    final direction = next.change.isNegative ? 'back' : 'forward';
    final minutes = next.change.inMinutes.abs();
    final amount = minutes % 60 == 0 ? '${minutes ~/ 60} h' : '$minutes min';
    return switch (_daysUntil(next.at, now)) {
      <= 0 => l10n.offsetChangeToday(direction, amount),
      1 => l10n.offsetChangeTomorrow(direction, amount),
      final days => l10n.offsetChangeInDays(days, direction, amount),
    };
  }

  /// How many days from now [instant] is by the date of the device, which
  /// the city can be a day ahead of or behind.
  int _daysUntil(DateTime instant, DateTime now) {
    DateTime dayHere(DateTime instant) =>
        instant.toUtc().add(deviceOffset(instant));
    return calendarDaysBetween(dayHere(now), dayHere(instant));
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
      final differenceChange =
          settings.showMoreInfo && settings.showTimeDiff
              ? _differenceChangeText(l10n, now)
              : null;
      // Of interest on its own when the clocks here change along, or without
      // the time difference.
      final offsetChange = settings.showMoreInfo && differenceChange == null
          ? _offsetChangeText(l10n, now)
          : null;
      final facts = settings.showMoreInfo
          ? _facts(l10n, settings, now)
          : const <(String, String)>[];
      return Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: SteadyTime(
              l10n.localTime(localTime),
              textAlign: TextAlign.center,
              style: TextStyle(
                fontSize: 30.0,
                color: Theme.of(context).colorScheme.primary,
              ),
            ),
          ),
          if (differenceChange ?? offsetChange case final change?)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
              child: InfoChip(
                icon: Icons.more_time_rounded,
                tooltip: differenceChange == null
                    ? l10n.offsetChangeTooltip
                    : l10n.differenceChangeTooltip,
                label: change,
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
