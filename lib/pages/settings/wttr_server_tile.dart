import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';

/// Text field to configure a custom wttr.in server.
class WttrServerTile extends StatelessWidget {
  const WttrServerTile({
    super.key,
    required this.controller,
    required this.isValid,
    required this.hint,
    required this.onChanged,
    required this.onSave,
    required this.onReset,
  });

  final TextEditingController controller;
  final bool isValid;
  final String hint;
  final ValueChanged<String> onChanged;
  final VoidCallback onSave;
  final VoidCallback onReset;

  static const maxUrlLength = 2048;

  static final _disallowedChars = RegExp(r'[\s\x00-\x1f\x7f@]');
  static final _hostLabel = RegExp(r'^[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?$');
  static final _digitsOnly = RegExp(r'^\d+$');

  static bool isValidUrl(String url) {
    if (url.isEmpty ||
        url.length > maxUrlLength ||
        url.endsWith('/') ||
        url.endsWith(':') ||
        _disallowedChars.hasMatch(url)) {
      return false;
    }
    final uri = Uri.tryParse(url);
    if (uri == null ||
        (uri.scheme != 'http' && uri.scheme != 'https') ||
        !uri.hasAuthority ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty ||
        uri.path.isNotEmpty ||
        uri.hasQuery ||
        uri.hasFragment) {
      return false;
    }
    if (uri.hasPort && (uri.port < 1 || uri.port > 65535)) {
      return false;
    }
    final host = uri.host;
    if (host.contains(':')) {
      try {
        Uri.parseIPv6Address(host);
        return true;
      } on FormatException {
        return false;
      }
    }
    final labels = host.split('.');
    if (!labels.every(_hostLabel.hasMatch)) return false;
    if (labels.every(_digitsOnly.hasMatch)) {
      try {
        Uri.parseIPv4Address(host);
      } on FormatException {
        return false;
      }
    }
    return true;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final colorScheme = Theme.of(context).colorScheme;
    final errorBorder = OutlineInputBorder(
      borderSide: BorderSide(color: colorScheme.error),
    );
    return ListTile(
      leading: const Icon(Icons.link),
      title: TextField(
        controller: controller,
        keyboardType: TextInputType.url,
        decoration: InputDecoration(
          suffixIcon: IconButton(
            tooltip: l10n.resetServer,
            onPressed: () {
              HapticFeedback.mediumImpact();
              onReset();
            },
            icon: const Icon(Icons.restart_alt_rounded),
          ),
          labelText: l10n.setWttrServer,
          hintText: hint,
          errorText: isValid ? null : l10n.invalidUrl,
          border: const OutlineInputBorder(),
          errorBorder: errorBorder,
          focusedErrorBorder: errorBorder,
        ),
        onChanged: onChanged,
        onSubmitted: (_) {
          HapticFeedback.lightImpact();
          onSave();
        },
      ),
      trailing: IconButton.filled(
        tooltip: l10n.saveServer,
        // The tile would give the icon its own color, unreadable on this one.
        style: IconButton.styleFrom(foregroundColor: colorScheme.onPrimary),
        icon: const Icon(Icons.save_outlined),
        onPressed: () {
          HapticFeedback.lightImpact();
          onSave();
        },
      ),
    );
  }
}
