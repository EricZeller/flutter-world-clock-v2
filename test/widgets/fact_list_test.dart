import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/widgets/fact_list.dart';

void main() {
  Future<void> pumpList(WidgetTester tester, double width, double scale) =>
      tester.pumpWidget(
        MaterialApp(
          home: MediaQuery(
            data: MediaQueryData(textScaler: TextScaler.linear(scale)),
            child: Scaffold(
              body: Center(
                child: SizedBox(
                  width: width,
                  child: const FactList(
                    facts: [
                      ('Week', '52'),
                      ('IANA time zone', 'America/Argentina/Buenos_Aires'),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      );

  testWidgets('a short pair shares a line, a long one is stacked',
      (tester) async {
    await pumpList(tester, 352, 1);

    final label = tester.getRect(find.text('Week'));
    final value = tester.getRect(find.text('52'));
    expect(value.top, label.top);
    expect(value.right, tester.getRect(find.byType(FactList)).right);

    expect(
      tester.getRect(find.text('America/Argentina/Buenos_Aires')).top,
      greaterThanOrEqualTo(tester.getRect(find.text('IANA time zone')).bottom),
    );
  });

  testWidgets('long values with large fonts wrap instead of overflowing',
      (tester) async {
    await pumpList(tester, 280, 2);

    expect(tester.takeException(), isNull);
  });
}
