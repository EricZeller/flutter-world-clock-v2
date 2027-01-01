import 'package:flutter/material.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/utils/place_names.dart';

/// Asks for a name of the user's own for [city]. Returns the name, which is
/// empty to show the city's name again, or `null` if the dialog was canceled.
Future<String?> showRenameCityDialog(BuildContext context, City city) =>
    showDialog<String>(
      context: context,
      builder: (context) => _RenameCityDialog(city: city),
    );

class _RenameCityDialog extends StatefulWidget {
  const _RenameCityDialog({required this.city});

  final City city;

  @override
  State<_RenameCityDialog> createState() => _RenameCityDialogState();
}

class _RenameCityDialogState extends State<_RenameCityDialog> {
  static const _maxLength = 40;

  late final _controller = TextEditingController(text: widget.city.label);

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _submit() => Navigator.pop(context, _controller.text.trim());

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final cityName = PlaceNames.of(context).cityName(widget.city);
    return AlertDialog(
      title: Text(l10n.ownName),
      content: TextField(
        controller: _controller,
        autofocus: true,
        maxLength: _maxLength,
        textCapitalization: TextCapitalization.sentences,
        decoration: InputDecoration(
          border: const OutlineInputBorder(),
          hintText: cityName,
          helperText: l10n.ownNameHelp(cityName),
          helperMaxLines: 3,
          counterText: '',
        ),
        onSubmitted: (_) => _submit(),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: Text(l10n.cancel),
        ),
        FilledButton(onPressed: _submit, child: Text(l10n.ok)),
      ],
    );
  }
}
