import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/place_names.dart';

/// The flag of [city], or a star for a custom city without one.
Widget cityFlag(City city) => SizedBox(
      width: 40,
      child: city.flag.isEmpty
          ? const Icon(Icons.star_rounded)
          : Image.asset(
              'assets/flags/${city.flag}',
              errorBuilder: (_, _, _) => const Icon(Icons.star_rounded),
            ),
    );

/// List entry of the city list; the check box adds it to the favorites.
class CityTile extends StatelessWidget {
  const CityTile({
    super.key,
    required this.city,
    required this.isFavorite,
    required this.onToggleFavorite,
    required this.onEdit,
    required this.onDelete,
  });

  final City city;
  final bool isFavorite;
  final VoidCallback onToggleFavorite;
  final VoidCallback onEdit;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final tile = CheckboxListTile(
      isThreeLine: true,
      contentPadding: city.isCustom
          ? const EdgeInsetsDirectional.only(start: 16)
          : null,
      controlAffinity: ListTileControlAffinity.leading,
      value: isFavorite,
      onChanged: (_) => onToggleFavorite(),
      title: Text(
        PlaceNames.of(context).name(city),
        style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
      ),
      subtitle: Text(
        '${PlaceNames.of(context).details(city)} \n${city.timeZone}',
      ),
      secondary: cityFlag(city),
    );
    if (!city.isCustom) return tile;
    // Beside the tile, not in it: the tile is a single check box to screen
    // readers, which could not open the menu.
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Expanded(child: tile),
        Padding(
          padding: const EdgeInsetsDirectional.only(end: 24),
          child: PopupMenuButton<String>(
            onSelected: (action) {
              if (action == 'edit') onEdit();
              if (action == 'delete') onDelete();
            },
            itemBuilder: (context) => [
              PopupMenuItem(value: 'edit', child: Text(l10n.edit)),
              PopupMenuItem(value: 'delete', child: Text(l10n.delete)),
            ],
          ),
        ),
      ],
    );
  }
}

/// Suggests the city of the device's time zone as a favorite.
class DeviceCityTile extends StatelessWidget {
  const DeviceCityTile({super.key, required this.city, required this.onAdd});

  final City city;
  final VoidCallback onAdd;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    return Card(
      margin: const EdgeInsets.fromLTRB(8, 8, 8, 0),
      child: ListTile(
        leading: cityFlag(city),
        title: Text(
          PlaceNames.of(context).name(city),
          style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
        ),
        subtitle: Text(l10n.deviceTimeZone),
        trailing: IconButton(
          tooltip: l10n.add,
          icon: const Icon(Icons.add_circle_outline),
          onPressed: onAdd,
        ),
      ),
    );
  }
}

/// Entry of the favorites; must be placed in a reorderable list at [index].
/// A tap edits the name.
class FavoriteTile extends StatelessWidget {
  const FavoriteTile({
    super.key,
    required this.city,
    required this.index,
    required this.onEdit,
    required this.onRemove,
  });

  final City city;
  final int index;
  final VoidCallback onEdit;
  final VoidCallback onRemove;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    return Material(
      color: Colors.transparent,
      child: Semantics(
        onTapHint: l10n.edit,
        child: ListTile(
          onTap: onEdit,
          leading: cityFlag(city),
          title: Row(
            children: [
              Flexible(
                child: Text(
                  PlaceNames.of(context).name(city),
                  style:
                      const TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
                ),
              ),
              const SizedBox(width: 8),
              Icon(
                Icons.edit_outlined,
                size: 16,
                color: Theme.of(context).colorScheme.onSurfaceVariant,
              ),
            ],
          ),
          subtitle: Text(PlaceNames.of(context).details(city)),
          trailing: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              IconButton(
                tooltip: l10n.removeFromFavorites,
                icon: const Icon(Icons.remove_circle_outline),
                onPressed: onRemove,
              ),
              ReorderableDragStartListener(
                index: index,
                child: Tooltip(
                  message: l10n.reorderCity,
                  excludeFromSemantics: true,
                  child: Padding(
                    padding: const EdgeInsets.all(12),
                    child: Icon(
                      Icons.drag_handle,
                      semanticLabel: l10n.reorderCity,
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
