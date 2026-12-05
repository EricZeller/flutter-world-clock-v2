import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/widgets/second_ticker.dart';

void main() {
  testWidgets('rebuilds once per second until disposed', (tester) async {
    var builds = 0;
    await tester.pumpWidget(SecondTicker(builder: (_) {
      builds++;
      return const SizedBox();
    }));
    expect(builds, 1);

    for (var second = 0; second < 3; second++) {
      await tester.pump(const Duration(seconds: 1));
    }
    expect(builds, 4);

    await tester.pumpWidget(const SizedBox());
    for (var second = 0; second < 3; second++) {
      await tester.pump(const Duration(seconds: 1));
    }
    expect(builds, 4);
  });

  testWidgets('pauses while tickers are off and shows the time afterwards',
      (tester) async {
    var builds = 0;
    // The same widget every time, so only the mode can rebuild it.
    final clock = SecondTicker(builder: (_) {
      builds++;
      return const SizedBox();
    });
    Widget ticker({required bool enabled}) =>
        TickerMode(enabled: enabled, child: clock);
    await tester.pumpWidget(ticker(enabled: false));
    expect(builds, 1);
    for (var second = 0; second < 3; second++) {
      await tester.pump(const Duration(seconds: 1));
    }
    expect(builds, 1);

    await tester.pumpWidget(ticker(enabled: true));
    expect(builds, 2, reason: 'the current time at once');
    await tester.pump(const Duration(seconds: 1));
    expect(builds, 3);

    await tester.pumpWidget(ticker(enabled: false));
    final paused = builds;
    for (var second = 0; second < 3; second++) {
      await tester.pump(const Duration(seconds: 1));
    }
    expect(builds, paused);
  });
}
