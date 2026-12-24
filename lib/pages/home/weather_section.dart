import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:provider/provider.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/weather.dart';
import 'package:world_clock_v2/services/settings_provider.dart';
import 'package:world_clock_v2/services/weather_service.dart';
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

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final settings = context.watch<SettingsProvider>();
    final colorScheme = Theme.of(context).colorScheme;
    final color = colorScheme.onPrimaryContainer;
    final report = this.report;

    final text = report?.summary(fahrenheit: settings.useFahrenheit) ??
        weatherStatusText(l10n, failure: failure, isLoading: isLoading);

    final today = report?.dayOf(wallClockIn(city.timeZone));
    final sunrise = today == null
        ? null
        : formatWttrTime(today.sunrise, use24hr: settings.use24hr);
    final sunset = today == null
        ? null
        : formatWttrTime(today.sunset, use24hr: settings.use24hr);
    final moonPhase = today?.moonPhase;

    final showSunTimes =
        settings.showSunTimes && (sunrise != null || sunset != null);
    final showMoon = settings.showMoonPhase && moonPhase != null;

    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Semantics(
            button: report != null,
            onTapHint: l10n.showForecast,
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
                    const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                child: FittedBox(
                  fit: BoxFit.scaleDown,
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(text, style: TextStyle(fontSize: 20.0, color: color)),
                      if (report != null) ...[
                        const SizedBox(width: 6),
                        Icon(
                          Icons.expand_more_rounded,
                          color: colorScheme.primary,
                          semanticLabel: l10n.showForecast,
                        ),
                      ],
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
        if (report != null && failure != null)
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(Icons.cloud_off_rounded,
                  size: 14, color: color.withValues(alpha: 0.7)),
              const SizedBox(width: 4),
              Text(
                l10n.lastUpdated(formatUpdateTime(
                  report.fetchedAt,
                  use24hr: settings.use24hr,
                  locale: l10n.localeName,
                )),
                style: TextStyle(
                    fontSize: 13, color: color.withValues(alpha: 0.7)),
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
                if (showSunTimes) SunTimesChip(sunrise: sunrise, sunset: sunset),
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
