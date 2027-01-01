import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';

/// Opens [url] and tells the user its address if no app can do that.
Future<void> openLink(
  BuildContext context,
  Uri url, {
  LaunchMode mode = LaunchMode.platformDefault,
}) async {
  var opened = false;
  try {
    opened = await launchUrl(url, mode: mode);
  } catch (e) {
    debugPrint('Could not open $url: $e');
  }
  if (opened || !context.mounted) return;
  ScaffoldMessenger.of(context).showSnackBar(
    SnackBar(content: Text(AppLocalizations.of(context)!.linkFailed('$url'))),
  );
}
