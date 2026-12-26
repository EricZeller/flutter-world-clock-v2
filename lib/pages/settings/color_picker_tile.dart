import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';

/// The colors to choose from, as circles.
class ColorPickerTile extends StatelessWidget {
  const ColorPickerTile({
    super.key,
    required this.colors,
    required this.selectedIndex,
    required this.onSelected,
  });

  final List<Color> colors;
  final int selectedIndex;
  final ValueChanged<int> onSelected;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 0, 12, 12),
      child: Wrap(
        children: [
          for (final (index, color) in colors.indexed)
            Semantics(
              button: true,
              selected: index == selectedIndex,
              label: l10n.colorPosition(index + 1, colors.length),
              child: InkResponse(
                radius: 24,
                onTap: () {
                  HapticFeedback.lightImpact();
                  onSelected(index);
                },
                child: Padding(
                  padding: const EdgeInsets.all(8),
                  child: CircleAvatar(
                    radius: 16,
                    backgroundColor: color,
                    child: index == selectedIndex
                        ? Icon(
                            Icons.check,
                            size: 20,
                            color: ThemeData.estimateBrightnessForColor(color) ==
                                    Brightness.dark
                                ? Colors.white
                                : Colors.black,
                          )
                        : null,
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
