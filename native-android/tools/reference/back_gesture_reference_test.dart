// Writes where Flutter has a page while a back gesture moves it, once the finger is lifted and when the
// gesture is taken back:
//
//   flutter test native-android/tools/reference/back_gesture_reference_test.dart
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import 'reference.dart';

const _page = Key('page');
const _density = 2.625;

void main() {
  final steps = <Map<String, Object>>[];
  tearDownAll(() => writeReference('back_gesture', {'steps': steps}));

  Future<void> send(WidgetTester tester, String method, [Object? arguments]) async {
    await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
      SystemChannels.backGesture.name,
      const StandardMethodCodec().encodeMethodCall(MethodCall(method, arguments)),
      (_) {},
    );
  }

  Map<String, Object> look(WidgetTester tester, Key key) {
    final box = tester.renderObject<RenderBox>(find.byKey(key));
    final corners = [Offset.zero, box.size.bottomRight(Offset.zero)].map(box.localToGlobal);
    final opacity = tester
        .widgetList<Opacity>(find.ancestor(of: find.byKey(key), matching: find.byType(Opacity)))
        .fold(1.0, (product, widget) => product * widget.opacity);
    return {
      'bounds': [
        for (final corner in corners) ...[corner.dx * _density, corner.dy * _density],
      ],
      'opacity': opacity,
    };
  }

  for (final (screen, edge) in [
    (const Size(1078, 2399), 'left'),
    (const Size(1078, 2399), 'right'),
    (const Size(2399, 1078), 'left'),
  ]) {
    for (final isTakenBack in [false, true]) {
      testWidgets('$screen from the $edge, taken back: $isTakenBack', (tester) async {
        tester.view.physicalSize = screen;
        tester.view.devicePixelRatio = _density;
        addTearDown(tester.view.reset);
        await tester.pumpWidget(
          const MaterialApp(home: ColoredBox(key: Key('below'), color: Colors.white)),
        );
        tester
            .state<NavigatorState>(find.byType(Navigator))
            .push(MaterialPageRoute<void>(builder: (_) => const ColoredBox(key: _page, color: Colors.black)));
        await tester.pumpAndSettle();

        void expectBelowInPlace() => expect(look(tester, const Key('below')), {
          'bounds': [0, 0, moreOrLessEquals(screen.width), moreOrLessEquals(screen.height)],
          'opacity': 1.0,
        });
        void write(double progress, double moved, int milliseconds) => steps.add({
          'width': screen.width,
          'height': screen.height,
          'edge': edge,
          'phase': milliseconds < 0 ? 'moved' : (isTakenBack ? 'taken back' : 'lifted'),
          'progress': progress,
          'moved': moved,
          'milliseconds': milliseconds < 0 ? 0 : milliseconds,
          ...look(tester, _page),
        });
        Map<String, Object> event(double progress, double moved) => {
          'touchOffset': [edge == 'left' ? 4.0 : screen.width - 4, screen.height / 2 + moved],
          'progress': progress,
          'swipeEdge': edge == 'left' ? 0 : 1,
        };

        await send(tester, 'startBackGesture', event(0, 0));
        await tester.pump();
        for (final (progress, moved) in [(0.2, 0.0), (0.5, 40.0), (0.8, -150.0), (1.0, 900.0), (0.6, -60.0)]) {
          await send(tester, 'updateBackGestureProgress', event(progress, moved));
          await tester.pump();
          write(progress, moved, -1);
          expectBelowInPlace();
        }

        await send(tester, isTakenBack ? 'cancelBackGesture' : 'commitBackGesture');
        await tester.pump();
        for (var time = 0; time < (isTakenBack ? 270 : 450); time += 50) {
          write(0.6, isTakenBack ? 0 : -60, time);
          expectBelowInPlace();
          await tester.pump(const Duration(milliseconds: 50));
        }
        await tester.pumpAndSettle();
        expect(find.byKey(_page), isTakenBack ? findsOneWidget : findsNothing);
      });
    }
  }
}
