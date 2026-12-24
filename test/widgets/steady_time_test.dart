import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/widgets/steady_time.dart';

void main() {
  testWidgets('does not move while the seconds change', (tester) async {
    // The test font has digits of one width, so a letter stands for a
    // narrower one.
    Future<Rect> place(String text) async {
      await tester.pumpWidget(MaterialApp(
        home: Center(
          child: SteadyTime(text, style: const TextStyle(fontSize: 20)),
        ),
      ));
      return tester.getRect(find.byType(SteadyTime));
    }

    final semantics = tester.ensureSemantics();
    expect(await place('21:11:09'), await place('21:11:11'));
    expect(find.text('21:11:00', skipOffstage: false), findsOneWidget);
    expect(find.bySemanticsLabel('21:11:11'), findsOneWidget);
    expect(find.bySemanticsLabel('21:11:00'), findsNothing,
        reason: 'only reserves the room');
    semantics.dispose();
  });

  testWidgets('leaves a time without seconds as it is', (tester) async {
    await tester.pumpWidget(const MaterialApp(
      home: SteadyTime('Local time: 09:41 PM', style: TextStyle()),
    ));

    expect(find.text('Local time: 09:41 PM'), findsNWidgets(2));
  });
}
