import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/utils/city_sorting.dart';

class SortMenu extends StatelessWidget {
  const SortMenu({super.key, required this.selected, required this.onSelected});

  final CitySort selected;
  final ValueChanged<CitySort> onSelected;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    return PopupMenuButton<CitySort>(
      tooltip: l10n.sortList,
      icon: const Icon(Icons.sort),
      onSelected: (sort) {
        HapticFeedback.lightImpact();
        onSelected(sort);
      },
      itemBuilder: (context) => [
        PopupMenuItem(enabled: false, child: Text(l10n.sortList)),
        for (final (sort, label) in [
          (CitySort.city, l10n.sortByCity),
          (CitySort.country, l10n.sortByCountry),
          (CitySort.utc, l10n.sortByUtc),
          (CitySort.continent, l10n.sortByContinent),
        ])
          CheckedPopupMenuItem(
            value: sort,
            checked: sort == selected,
            child: Text(label),
          ),
      ],
    );
  }
}
