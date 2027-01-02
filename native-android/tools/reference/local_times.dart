// Writes for the time zone in the environment variable TZ which instant Dart
// takes a local time for, around the changes of the clocks in 2026. Started by
// data_reference_test.dart for each zone.
import 'dart:convert';
import 'dart:io';

void main() {
  final times = <String, int>{};
  final day = DateTime.utc(2026, 1, 1);
  for (var hour = 0; hour < 365 * 24; hour++) {
    final at = day.add(Duration(hours: hour));
    final before = at.toLocal().timeZoneOffset;
    final change = at.add(const Duration(hours: 1)).toLocal().timeZoneOffset - before;
    if (change == Duration.zero) continue;
    for (var minutes = -90; minutes <= 180; minutes += 15) {
      final text = at
          .add(before + Duration(minutes: minutes))
          .toIso8601String()
          .replaceFirst('Z', '');
      times[text] = DateTime.parse(text).millisecondsSinceEpoch;
    }
  }
  stdout.writeln(jsonEncode(times));
}
