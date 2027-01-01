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
      home: SteadyTime(
        'Local time: 09:41 PM',
        style: TextStyle(),
        textAlign: TextAlign.center,
      ),
    ));

    final text = tester.widget<Text>(find.text('Local time: 09:41 PM'));
    expect(text.textAlign, TextAlign.center);
  });

  testWidgets('centers wrapped multi-line text and keeps 12h suffix steady',
      (tester) async {
    Future<({Rect outer, Rect token})> pump(String text) async {
      await tester.pumpWidget(MaterialApp(
        home: Center(
          child: SizedBox(
            width: 240,
            child: SteadyTime(
              text,
              textAlign: TextAlign.center,
              style: const TextStyle(fontSize: 20),
            ),
          ),
        ),
      ));
      return (
        outer: tester.getRect(find.byType(SteadyTime)),
        token: tester.getRect(find.descendant(
          of: find.byType(SteadyTime),
          matching: find.byType(Stack),
        )),
      );
    }

    final semantics = tester.ensureSemantics();
    final first = await pump('Local time: 09:34:09 PM');
    final second = await pump('Local time: 09:34:11 PM');

    expect(first.outer, second.outer);
    expect(first.token, second.token);
    expect(first.token.left, greaterThan(first.outer.left),
        reason: 'wrapped line with the time is centered, not left-aligned');
    expect(find.text('09:34:00', skipOffstage: false), findsOneWidget);
    expect(find.bySemanticsLabel('Local time: 09:34:11 PM'), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('09:34:00')), findsNothing);
    semantics.dispose();
  });

  testWidgets('scales the time token once under large text scaling',
      (tester) async {
    tester.view.physicalSize = const Size(1200, 400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      const MaterialApp(
        home: MediaQuery(
          data: MediaQueryData(textScaler: TextScaler.linear(2)),
          child: Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text('09:34:56', style: TextStyle(fontSize: 20)),
                SteadyTime(
                  'Local time: 09:34:56 PM',
                  textAlign: TextAlign.center,
                  style: TextStyle(fontSize: 20),
                ),
              ],
            ),
          ),
        ),
      ),
    );

    final referenceSize = tester.getSize(find.text('09:34:56').first);
    final steadyHeight = tester.getSize(find.byType(SteadyTime)).height;
    final tokenRect = tester.getRect(find.descendant(
      of: find.byType(SteadyTime),
      matching: find.byType(Stack),
    ));
    expect(steadyHeight, closeTo(referenceSize.height, 4),
        reason: 'line height matches 2x text');
    expect(tokenRect.height, closeTo(referenceSize.height, 4),
        reason: 'WidgetSpan scales once (2x), neither 1x nor 4x');
    expect(tokenRect.width, closeTo(referenceSize.width, 4),
        reason: 'WidgetSpan width scales once (2x)');
  });
}
