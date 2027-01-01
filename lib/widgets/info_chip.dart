import 'package:flutter/material.dart';

/// Small quiet label with an icon for extra info on the home screen and in
/// the forecast.
class InfoChip extends StatelessWidget {
  const InfoChip({
    super.key,
    this.icon,
    this.symbol,
    this.tooltip,
    required this.label,
  }) : assert((icon == null) != (symbol == null));

  final IconData? icon;

  /// Emoji shown instead of an [icon].
  final String? symbol;

  /// What the [label] is, shown on tap.
  final String? tooltip;
  final String label;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colorScheme = theme.colorScheme;
    final chip = DecoratedBox(
      decoration: BoxDecoration(
        color: colorScheme.onPrimaryContainer.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (symbol case final symbol?)
              ExcludeSemantics(
                child: Text(
                  symbol,
                  style: const TextStyle(fontSize: 14, height: 1),
                ),
              )
            else
              Icon(
                icon,
                size: 18,
                color: colorScheme.primary,
                applyTextScaling: true,
              ),
            const SizedBox(width: 8),
            // Wraps long labels, e.g. moon phases with large fonts.
            Flexible(
              child: Text(
                label,
                style: theme.textTheme.labelLarge
                    ?.copyWith(color: colorScheme.onPrimaryContainer),
              ),
            ),
          ],
        ),
      ),
    );
    if (tooltip == null) return chip;
    return Tooltip(
      triggerMode: TooltipTriggerMode.tap,
      message: tooltip,
      child: chip,
    );
  }
}
