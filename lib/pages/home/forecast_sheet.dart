import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/place_names.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/theme/app_theme.dart';
import 'package:world_clock_v2/utils/city_sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/utils/weather_labels.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';
import 'package:world_clock_v2/widgets/sun_times_chip.dart';

Future<void> showForecastSheet(
  BuildContext context, {
  required City city,
  required WeatherReport report,
  required bool isOffline,
}) {
  return showModalBottomSheet(
    context: context,
    showDragHandle: true,
    isScrollControlled: true,
    useSafeArea: true,
    builder: (context) =>
        ForecastSheet(city: city, report: report, isOffline: isOffline),
  );
}

/// Current conditions, the next hours and the coming days for one city.
class ForecastSheet extends StatelessWidget {
  const ForecastSheet({
    super.key,
    required this.city,
    required this.report,
    required this.isOffline,
  });

  final City city;
  final WeatherReport report;
  final bool isOffline;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final settings = context.watch<SettingsProvider>();
    final fahrenheit = settings.useFahrenheit;
    final textTheme = Theme.of(context).textTheme;
    final colorScheme = Theme.of(context).colorScheme;
    final current = report.current;
    final cityNow = wallClockIn(city.timeZone);
    final today = report.dayOf(cityNow);
    final sunTimes = citySunTimes(city, weatherLocation: current.location);
    final uvIndex = current.uvIndex;
    final moonPhase = today?.moonPhase;
    final days = report.upcomingDays(cityNow);
    final hours = report.upcomingHours(cityNow);
    // By the sun of the sun times below; wttr.in has old time zones for some
    // cities.
    bool isNight(DateTime wallClock) => isNightIn(
          city,
          instantIn(city.timeZone, wallClock),
          weatherLocation: current.location,
        );
    final wind = fahrenheit
        ? '${current.windMph} mph'
        : '${current.windKmph} km/h';

    return SingleChildScrollView(
      padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            PlaceNames.of(context).name(city),
            style: TextStyle(
              fontFamily: AppTheme.accentFontFamily,
              fontSize: 28,
              color: colorScheme.onSurface,
            ),
          ),
          if (city.isCustom && report.place != null)
            Text(
              l10n.weatherFor(report.place!),
              style: textTheme.bodySmall
                  ?.copyWith(color: colorScheme.onSurfaceVariant),
            ),
          const SizedBox(height: 8),
          Row(
            children: [
              Text(current.symbol(night: isNight(cityNow)),
                  style: const TextStyle(fontSize: 48)),
              const SizedBox(width: 16),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      formatTemperature(current.temperature(fahrenheit),
                          fahrenheit: fahrenheit),
                      style: textTheme.displaySmall
                          ?.copyWith(color: colorScheme.onSurface),
                    ),
                    Text(current.description, style: textTheme.titleMedium),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 16),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              InfoChip(
                icon: Icons.thermostat_rounded,
                label: l10n.feelsLike(formatTemperature(
                    current.feelsLike(fahrenheit),
                    fahrenheit: fahrenheit)),
              ),
              InfoChip(
                icon: Icons.water_drop_outlined,
                tooltip: l10n.humidity,
                label: '${current.humidity}%',
              ),
              InfoChip(
                icon: Icons.air_rounded,
                tooltip: l10n.wind,
                label: wind,
              ),
              if (uvIndex != null)
                InfoChip(
                  icon: Icons.wb_sunny_rounded,
                  tooltip: l10n.uvIndex,
                  label: uvIndexText(l10n, uvIndex),
                ),
              if (sunTimes != null)
                SunTimesChip(times: sunTimes, timeZone: city.timeZone),
              if (moonPhase != null)
                InfoChip(
                  symbol: moonPhase.symbol,
                  tooltip: l10n.moonPhase,
                  label: moonPhaseText(l10n, moonPhase,
                      illumination: today?.moonIllumination),
                ),
            ],
          ),
          if (hours.isNotEmpty) ...[
            const SizedBox(height: 24),
            Text(l10n.nextHours, style: textTheme.titleMedium),
            const SizedBox(height: 8),
            SizedBox(
              height: 112,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: hours.length,
                separatorBuilder: (context, index) => const SizedBox(width: 8),
                itemBuilder: (context, index) => _HourTile(
                  slot: hours[index],
                  isNight: isNight(hours[index].time),
                  use24hr: settings.use24hr,
                ),
              ),
            ),
          ],
          if (days.isNotEmpty) ...[
            const SizedBox(height: 24),
            Text(l10n.forecast(days.length), style: textTheme.titleMedium),
            const SizedBox(height: 8),
            Card(
              elevation: 0,
              color: colorScheme.primaryContainer,
              margin: EdgeInsets.zero,
              child: Column(
                children: [
                  for (final day in days)
                    _DayTile(
                      day: day,
                      cityToday: cityNow,
                      // At midday, for which its symbol stands.
                      isNight: isNight(DateTime.utc(
                          day.date.year, day.date.month, day.date.day, 12)),
                    ),
                ],
              ),
            ),
          ],
          const SizedBox(height: 16),
          Row(
            children: [
              Icon(
                isOffline ? Icons.cloud_off_rounded : Icons.update_rounded,
                size: 14,
                color: colorScheme.onSurfaceVariant,
              ),
              const SizedBox(width: 4),
              Text(
                l10n.lastUpdated(formatUpdateTime(
                  report.fetchedAt,
                  use24hr: settings.use24hr,
                  locale: l10n.localeName,
                )),
                style: textTheme.bodySmall
                    ?.copyWith(color: colorScheme.onSurfaceVariant),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _HourTile extends StatelessWidget {
  const _HourTile({
    required this.slot,
    required this.isNight,
    required this.use24hr,
  });

  final HourlySlot slot;
  final bool isNight;
  final bool use24hr;

  @override
  Widget build(BuildContext context) {
    final fahrenheit = context.watch<SettingsProvider>().useFahrenheit;
    final colorScheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final forecast = slot.forecast;
    final time = (use24hr ? DateFormat('HH:mm') : DateFormat('h a'))
        .format(slot.time);

    return Tooltip(
      message: forecast.description,
      child: Container(
        width: 68,
        padding: const EdgeInsets.symmetric(vertical: 8),
        decoration: BoxDecoration(
          color: colorScheme.primaryContainer,
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text(time, style: textTheme.labelMedium),
            Text(forecast.symbol(night: isNight),
                style: const TextStyle(fontSize: 24)),
            Text('${forecast.temperature(fahrenheit)}°',
                style: textTheme.titleMedium?.copyWith(
                    color: colorScheme.onPrimaryContainer,
                    fontWeight: FontWeight.w600)),
            _RainOrSnowChance(
              rain: forecast.chanceOfRain,
              snow: forecast.chanceOfSnow,
            ),
          ],
        ),
      ),
    );
  }
}

class _DayTile extends StatelessWidget {
  const _DayTile({
    required this.day,
    required this.cityToday,
    required this.isNight,
  });

  final DailyForecast day;
  final DateTime cityToday;
  final bool isNight;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final fahrenheit = context.watch<SettingsProvider>().useFahrenheit;
    final colorScheme = Theme.of(context).colorScheme;
    final label = switch (calendarDaysBetween(cityToday, day.date)) {
      0 => l10n.today,
      1 => l10n.tomorrow,
      _ => DateFormat.EEEE(l10n.localeName).format(day.date),
    };
    final representative = day.representative;

    return ListTile(
      leading: Text(representative?.symbol(night: isNight) ?? '✨',
          style: const TextStyle(fontSize: 28)),
      title: Text(label, style: const TextStyle(fontWeight: FontWeight.bold)),
      subtitle: representative == null
          ? null
          : Text(representative.description,
              maxLines: 1, overflow: TextOverflow.ellipsis),
      textColor: colorScheme.onPrimaryContainer,
      trailing: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Text(
            '${day.min(fahrenheit)}° / ${day.max(fahrenheit)}°',
            style: TextStyle(
              fontSize: 16,
              fontWeight: FontWeight.w600,
              color: colorScheme.onPrimaryContainer,
            ),
          ),
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              _RainOrSnowChance(
                rain: day.chanceOfRain,
                snow: day.chanceOfSnow,
              ),
              if (day.uvIndex case final uvIndex?) ...[
                const SizedBox(width: 8),
                _UvIndex(value: uvIndex),
              ],
            ],
          ),
        ],
      ),
    );
  }
}

class _UvIndex extends StatelessWidget {
  const _UvIndex({required this.value});

  final int value;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final color = Theme.of(context).colorScheme.primary;
    return Semantics(
      label: uvIndexText(l10n, value),
      excludeSemantics: true,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(Icons.wb_sunny_rounded, size: 12, color: color),
          const SizedBox(width: 2),
          Text('UV $value',
              style: TextStyle(
                  fontSize: 12, color: color, fontWeight: FontWeight.w600)),
        ],
      ),
    );
  }
}

/// The chance of rain in percent, or that of snow if it is more likely.
class _RainOrSnowChance extends StatelessWidget {
  const _RainOrSnowChance({required this.rain, required this.snow});

  final int rain;
  final int snow;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final color = Theme.of(context).colorScheme.primary;
    final isSnow = snow > rain;
    final percent = isSnow ? snow : rain;
    return Semantics(
      label: '${isSnow ? l10n.chanceOfSnow : l10n.chanceOfRain} $percent%',
      excludeSemantics: true,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(isSnow ? Icons.ac_unit_rounded : Icons.umbrella_rounded,
              size: 12, color: color),
          const SizedBox(width: 2),
          Text('$percent%',
              style: TextStyle(
                  fontSize: 12, color: color, fontWeight: FontWeight.w600)),
        ],
      ),
    );
  }
}
