import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/widgets/sun_times_chip.dart';

void main() {
  Future<void> pumpChip(WidgetTester tester, String? sunrise, String? sunset) =>
      tester.pumpWidget(
        MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: Center(child: SunTimesChip(sunrise: sunrise, sunset: sunset)),
        ),
      );

  testWidgets('shows both times as one span', (tester) async {
    await pumpChip(tester, '07:11', '18:39');

    expect(find.text('07:11 – 18:39'), findsOneWidget);
    expect(find.byTooltip('Sunrise & sunset'), findsOneWidget);
  });

  testWidgets('says which time it is when the other is missing',
      (tester) async {
    await pumpChip(tester, '07:11', null);
    expect(find.text('07:11'), findsOneWidget);
    expect(find.byTooltip('Sunrise'), findsOneWidget);
    expect(find.byIcon(Icons.wb_twilight_rounded), findsOneWidget);

    await pumpChip(tester, null, '18:39');
    expect(find.text('18:39'), findsOneWidget);
    expect(find.byTooltip('Sunset'), findsOneWidget);
    expect(find.byIcon(Icons.nights_stay_rounded), findsOneWidget);
  });
}
