import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/pages/home/city_page.dart';

/// The city of a home screen widget that is no favorite, opened by a tap on
/// the widget.
class WidgetCityPage extends StatelessWidget {
  const WidgetCityPage({
    super.key,
    required this.city,
    required this.onWeatherUpdated,
  });

  final City city;
  final VoidCallback onWeatherUpdated;

  @override
  Widget build(BuildContext context) {
    final colorScheme = Theme.of(context).colorScheme;
    return Scaffold(
      backgroundColor: colorScheme.primaryContainer,
      appBar: AppBar(
        backgroundColor: colorScheme.primaryContainer,
        foregroundColor: colorScheme.onPrimaryContainer,
        title: Text(AppLocalizations.of(context)!.appTitle),
        centerTitle: true,
      ),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 600),
            child: CityPage(
              city: city,
              isActive: true,
              isShown: true,
              refreshGeneration: 0,
              onWeatherUpdated: onWeatherUpdated,
              onManageCities: () {},
              showManageButton: false,
              bottomPadding: 32,
            ),
          ),
        ),
      ),
    );
  }
}
