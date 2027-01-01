import 'package:flutter/material.dart';

/// Labels on the left and their values on the right, one pair per line. A
/// pair too long for one line has its value below the label.
class FactList extends StatelessWidget {
  const FactList({super.key, required this.facts, this.color});

  final List<(String label, String value)> facts;

  /// Text color for labels and values; defaults to
  /// [ColorScheme.onPrimaryContainer].
  final Color? color;

  // Wider lines only move the value away from its label.
  static const _maxWidth = 352.0;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final style = theme.textTheme.bodyLarge
        ?.copyWith(color: color ?? theme.colorScheme.onPrimaryContainer);
    return ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: _maxWidth),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final (label, value) in facts)
            MergeSemantics(
              child: Padding(
                padding: const EdgeInsets.symmetric(vertical: 6),
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  spacing: 16,
                  children: [
                    Text(label, style: style),
                    Text(value,
                        style: style?.copyWith(fontWeight: FontWeight.w600)),
                  ],
                ),
              ),
            ),
        ],
      ),
    );
  }
}
