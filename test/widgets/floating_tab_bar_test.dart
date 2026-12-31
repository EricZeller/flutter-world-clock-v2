import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:world_clock_v2/widgets/floating_tab_bar.dart';

void main() {
  const items = [
    FloatingTabItem(
      icon: Icons.schedule_outlined,
      selectedIcon: Icons.schedule,
      label: 'Clocks',
    ),
    FloatingTabItem(
      icon: Icons.explore_outlined,
      selectedIcon: Icons.explore,
      label: 'Map',
    ),
    FloatingTabItem(
      icon: Icons.location_city_outlined,
      selectedIcon: Icons.location_city,
      label: 'Cities',
    ),
    FloatingTabItem(
      icon: Icons.settings_outlined,
      selectedIcon: Icons.settings,
      label: 'Settings',
    ),
  ];

  Widget buildBar({
    required int initial,
    required ValueChanged<int> onSelected,
    bool rejectSelection = false,
  }) {
    var current = initial;
    return MaterialApp(
      home: Scaffold(
        bottomNavigationBar: StatefulBuilder(
          builder: (context, setState) => FloatingTabBar(
            selectedIndex: current,
            items: items,
            onSelected: (index) {
              onSelected(index);
              if (!rejectSelection) {
                setState(() => current = index);
              }
            },
          ),
        ),
      ),
    );
  }

  testWidgets('tapping a destination selects it', (tester) async {
    final selected = <int>[];
    await tester.pumpWidget(buildBar(initial: 0, onSelected: selected.add));

    await tester.tap(find.text('Cities'));
    await tester.pumpAndSettle();

    expect(selected, [2]);
  });

  testWidgets('dragging the lens across the bar selects the destination',
      (tester) async {
    final selected = <int>[];
    await tester.pumpWidget(buildBar(initial: 0, onSelected: selected.add));

    final start = tester.getCenter(find.text('Clocks'));
    final end = tester.getCenter(find.text('Settings'));
    final gesture = await tester.startGesture(start);
    await tester.pump();
    await gesture.moveTo(end);
    await tester.pump();
    await gesture.up();
    await tester.pumpAndSettle();

    expect(selected, [3]);
  });

  testWidgets('dragging to a rejected tab springs back cleanly',
      (tester) async {
    final selected = <int>[];
    await tester.pumpWidget(buildBar(
      initial: 3,
      onSelected: selected.add,
      rejectSelection: true,
    ));

    final start = tester.getCenter(find.text('Settings'));
    final end = tester.getCenter(find.text('Clocks'));
    final gesture = await tester.startGesture(start);
    await tester.pump();
    await gesture.moveTo(end);
    await tester.pump();
    await gesture.up();
    await tester.pumpAndSettle();

    expect(selected, [0]);
    expect(
      tester.getSemantics(find.bySemanticsLabel('Settings')),
      matchesSemantics(
        isSelected: true,
        hasSelectedState: true,
        isButton: true,
        isFocusable: true,
        hasTapAction: true,
        hasFocusAction: true,
        label: 'Settings',
      ),
    );
  });

  testWidgets('drops lift immediately on drag end when animations are disabled',
      (tester) async {
    final selected = <int>[];
    await tester.pumpWidget(
      MediaQuery(
        data: const MediaQueryData(disableAnimations: true),
        child: buildBar(initial: 0, onSelected: selected.add),
      ),
    );

    final start = tester.getCenter(find.text('Clocks'));
    final end = tester.getCenter(find.text('Map'));
    final gesture = await tester.startGesture(start);
    await tester.pump();
    await gesture.moveTo(end);
    await tester.pump();
    await gesture.up();
    await tester.pump();

    expect(selected, [1]);
    expect(tester.binding.hasScheduledFrame, isFalse);
  });
}
