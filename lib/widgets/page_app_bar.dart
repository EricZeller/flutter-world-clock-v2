import 'package:flutter/material.dart';
import 'package:world_clock_v2/theme/app_theme.dart';

/// The header all pages of the app share.
class PageAppBar extends AppBar {
  PageAppBar({
    super.key,
    required String title,
    super.leading,
    super.actions,
    super.automaticallyImplyLeading,
    super.bottom,
  }) : super(
          centerTitle: true,
          title: FittedBox(
            fit: BoxFit.scaleDown,
            child: Text(
              title,
              style: const TextStyle(
                fontFamily: AppTheme.accentFontFamily,
                fontSize: 24,
              ),
            ),
          ),
        );
}
