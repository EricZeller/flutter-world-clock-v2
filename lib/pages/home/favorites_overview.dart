import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/location/city_tile.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/widgets/second_ticker.dart';
import 'package:world_clock_v2/widgets/world_map/map_geometry.dart';
import 'package:world_clock_v2/widgets/world_map/world_map_data.dart';

/// All favorite cities at a glance: their time, whether that is today for
/// the device, the difference to the local time and day or night. Tapping a
/// city selects it.
class FavoritesOverview extends StatelessWidget {
  const FavoritesOverview({
    super.key,
    required this.cities,
    required this.onSelected,
    this.selectedIndex,
    this.clock = DateTime.now,
    this.padding,
    this.isPrimary = false,
  });

  final List<City> cities;
  final ValueChanged<int> onSelected;
  final int? selectedIndex;
  final DateTime Function() clock;
  final EdgeInsetsGeometry? padding;

  /// Whether this list attaches to the route's [PrimaryScrollController].
  final bool isPrimary;

  // Wider rows only move the time away from the name.
  static const _maxWidth = 600.0;

  /// Today, or the day before or after, as the city's date differs from the
  /// device's. Two days apart, as between Pago Pago and Kiritimati around
  /// midnight, it is the weekday.
  static String dayLabel(AppLocalizations l10n, City city, DateTime now) {
    final cityNow = wallClockIn(city.timeZone, now: now);
    final days = calendarDaysBetween(
      DateTime.utc(now.year, now.month, now.day),
      cityNow,
    );
    return switch (days) {
      -1 => l10n.yesterday,
      0 => l10n.today,
      1 => l10n.tomorrow,
      _ => DateFormat.EEEE(l10n.localeName).format(cityNow),
    };
  }

  /// Sun or moon for [city], or `null` when its position is unknown: a
  /// custom city of an older version in a time zone without coordinates.
  static IconData? daylightIcon(City city, DateTime now) {
    if (city.latitude == null &&
        !timeZoneCoordinates.containsKey(city.timeZone)) {
      return null;
    }
    return switch (daylightAt(cityPosition(city), subsolarPoint(now))) {
      Daylight.day => Icons.light_mode_outlined,
      Daylight.twilight => Icons.wb_twilight_outlined,
      Daylight.night => Icons.dark_mode_outlined,
    };
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final settings = context.watch<SettingsProvider>();
    final names = PlaceNames.of(context);
    final colorScheme = Theme.of(context).colorScheme;
    final hasSelection = selectedIndex != null;
    return SecondTicker(builder: (context) {
      final now = clock();
      return ListView.builder(
        primary: isPrimary,
        // Room for the settings button below the last city.
        padding: padding ?? const EdgeInsets.only(top: 8, bottom: 96),
        itemCount: cities.length,
        itemBuilder: (context, index) {
          final city = cities[index];
          final daylight = daylightIcon(city, now);
          final isSelected = selectedIndex == index;
          final color = isSelected
              ? colorScheme.onPrimary
              : colorScheme.onPrimaryContainer;
          return Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: _maxWidth),
              child: LayoutBuilder(
                builder: (context, constraints) => MergeSemantics(
                  child: Semantics(
                    selected: hasSelection ? isSelected : null,
                    child: hasSelection
                        ? Padding(
                            padding: const EdgeInsets.symmetric(
                                horizontal: 8, vertical: 2),
                            child: Material(
                              color: isSelected
                                  ? colorScheme.primary
                                  : Colors.transparent,
                              borderRadius: BorderRadius.circular(16),
                              clipBehavior: Clip.antiAlias,
                              child: InkWell(
                                borderRadius: BorderRadius.circular(16),
                                onTap: () => onSelected(index),
                                child: _buildRow(
                                  city: city,
                                  daylight: daylight,
                                  now: now,
                                  l10n: l10n,
                                  settings: settings,
                                  names: names,
                                  color: color,
                                  maxWidth: constraints.maxWidth,
                                  horizontalPadding: 12,
                                ),
                              ),
                            ),
                          )
                        : InkWell(
                            onTap: () => onSelected(index),
                            child: _buildRow(
                              city: city,
                              daylight: daylight,
                              now: now,
                              l10n: l10n,
                              settings: settings,
                              names: names,
                              color: color,
                              maxWidth: constraints.maxWidth,
                              horizontalPadding: 16,
                            ),
                          ),
                  ),
                ),
              ),
            ),
          );
        },
      );
    });
  }

  Widget _buildRow({
    required City city,
    required IconData? daylight,
    required DateTime now,
    required AppLocalizations l10n,
    required SettingsProvider settings,
    required PlaceNames names,
    required Color color,
    required double maxWidth,
    required double horizontalPadding,
  }) {
    return Padding(
      padding: EdgeInsets.symmetric(
        horizontal: horizontalPadding,
        vertical: 10,
      ),
      child: Row(
        children: [
          cityFlag(city),
          const SizedBox(width: 16),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  names.name(city),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    fontSize: 20,
                    fontWeight: FontWeight.bold,
                    color: color,
                  ),
                ),
                Text(
                  '${dayLabel(l10n, city, now)} · '
                  '${formatOffset(differenceToLocal(city.timeZone, now: now))}',
                  style: TextStyle(color: color),
                ),
              ],
            ),
          ),
          const SizedBox(width: 12),
          // A long time with large fonts shrinks instead of
          // pushing the name off a small screen.
          ConstrainedBox(
            constraints: BoxConstraints(maxWidth: maxWidth * 0.42),
            child: FittedBox(
              fit: BoxFit.scaleDown,
              child: Row(
                children: [
                  if (daylight != null) ...[
                    // Decorative indicator; the local time beside it carries
                    // the accessible information.
                    ExcludeSemantics(
                      child: Icon(daylight, size: 20, color: color),
                    ),
                    const SizedBox(width: 8),
                  ],
                  Text(
                    formatTimeInZone(
                      city.timeZone,
                      use24hr: settings.use24hr,
                      // They would leave no room for the names.
                      showSeconds: false,
                      now: now,
                    ),
                    style: TextStyle(
                      fontSize: 24,
                      color: color,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
