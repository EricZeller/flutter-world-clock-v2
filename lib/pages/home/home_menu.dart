import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/utils/open_link.dart';

class HomeMenu extends StatelessWidget {
  const HomeMenu({
    super.key,
    this.onOpenSettings,
    this.onChangeCity,
  });

  final VoidCallback? onOpenSettings;
  final VoidCallback? onChangeCity;

  static final Uri _githubUrl =
      Uri.parse('https://github.com/EricZeller/flutter-world-clock-v2');
  static final Uri _issueUrl =
      Uri.parse('https://github.com/EricZeller/flutter-world-clock-v2/issues');

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    return PopupMenuButton<String>(
      onSelected: (String result) {
        HapticFeedback.lightImpact();
        switch (result) {
          case 'settings':
            onOpenSettings?.call();
          case 'changeCity':
            onChangeCity?.call();
          case 'about':
            Navigator.pushNamed(context, '/about');
          case 'source_code':
            openLink(context, _githubUrl);
          case 'bug_report':
            openLink(context, _issueUrl);
        }
      },
      icon: const Icon(Icons.more_vert),
      itemBuilder: (BuildContext context) => <PopupMenuEntry<String>>[
        if (onOpenSettings != null)
          _item('settings', l10n.settings, Icons.settings),
        if (onChangeCity != null)
          _item('changeCity', l10n.manageCities, Icons.edit_location_alt),
        _item('about', l10n.about, Icons.info),
        _item('source_code', l10n.sourceCode, Icons.code),
        _item('bug_report', l10n.reportBug, Icons.bug_report),
      ],
    );
  }

  PopupMenuItem<String> _item(String value, String label, IconData icon) {
    return PopupMenuItem<String>(
      value: value,
      child: ListTile(
        title: Text(label),
        leading: Icon(icon, semanticLabel: label),
      ),
    );
  }
}
