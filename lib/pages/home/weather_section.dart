import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
import 'package:world_clock_v2/utils/city_sun.dart';
import 'package:world_clock_v2/utils/time_utils.dart';
import 'package:world_clock_v2/utils/weather_labels.dart';
import 'package:world_clock_v2/utils/weather_status.dart';
import 'package:world_clock_v2/widgets/info_chip.dart';
import 'package:world_clock_v2/widgets/sun_times_chip.dart';

/// Weather summary on the home screen. Tapping it opens the forecast.
class WeatherSection extends StatelessWidget {
  const WeatherSection({
    super.key,
    required this.city,
    required this.report,
    required this.failure,
    required this.isLoading,
    required this.onTap,
  });

  final City city;
  final WeatherReport? report;
  final WeatherFailure? failure;
  final bool isLoading;
  final VoidCallback onTap;

  /// After this the age of a report is shown while a newer one is loading.
  static const _currentFor = Duration(hours: 1);

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final settings = context.watch<SettingsProvider>();
    final colorScheme = Theme.of(context).colorScheme;
    final color = colorScheme.onPrimaryContainer;
    final report = this.report;

    final text = report?.summary(
          fahrenheit: settings.useFahrenheit,
          night: isNightIn(city, DateTime.now(),
              weatherLocation: report.current.location),
        ) ??
        weatherStatusText(l10n, failure: failure, isLoading: isLoading);

    final today = report?.dayOf(wallClockIn(city.timeZone));
    final sunTimes =
        citySunTimes(city, weatherLocation: report?.current.location);
    final moonPhase = today?.moonPhase;

    final showSunTimes = settings.showSunTimes && sunTimes != null;
    final showMoon = settings.showMoonPhase && moonPhase != null;

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Semantics(
            button: report != null,
            onTapHint: report != null ? l10n.showForecast : null,
            child: InkWell(
              customBorder: const StadiumBorder(),
              onTap: report == null
                  ? null
                  : () {
                      HapticFeedback.lightImpact();
                      onTap();
                    },
              child: Padding(
                padding:
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (report == null && failure != null) ...[
                      Icon(Icons.cloud_off_rounded, size: 20, color: color),
                      const SizedBox(width: 8),
                    ],
                    Flexible(
                      child: Text(
                        text,
                        textAlign: TextAlign.center,
                        style: TextStyle(fontSize: 20.0, color: color),
                      ),
                    ),
                    if (report != null) ...[
                      const SizedBox(width: 6),
                      Icon(
                        Icons.expand_more_rounded,
                        color: colorScheme.primary,
                      ),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        if (report != null &&
            (failure != null ||
                !report.isYoungerThan(_currentFor, DateTime.now())))
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(
                failure != null
                    ? Icons.cloud_off_rounded
                    : Icons.update_rounded,
                size: 14,
                color: color,
                semanticLabel: failure != null
                    ? weatherStatusText(
                        l10n,
                        failure: failure,
                        isLoading: false,
                      )
                    : null,
              ),
              const SizedBox(width: 4),
              Flexible(
                child: Text(
                  l10n.lastUpdated(formatUpdateTime(
                    report.fetchedAt,
                    use24hr: settings.use24hr,
                    locale: l10n.localeName,
                  )),
                  style: TextStyle(fontSize: 13, color: color),
                ),
              ),
            ],
          ),
        if (settings.showMoreInfo && (showSunTimes || showMoon))
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 0),
            child: Wrap(
              alignment: WrapAlignment.center,
              spacing: 8,
              runSpacing: 8,
              children: [
                if (showSunTimes)
                  SunTimesChip(times: sunTimes, timeZone: city.timeZone),
                if (showMoon)
                  InfoChip(
                    symbol: moonPhase.symbol,
                    tooltip: l10n.moonPhase,
                    label: moonPhaseText(l10n, moonPhase,
                        illumination: today?.moonIllumination),
                  ),
              ],
            ),
          ),
      ],
    );
  }
}
