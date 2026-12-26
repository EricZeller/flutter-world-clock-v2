import 'package:flutter/material.dart';

/// A running time that does not move while its seconds change. The digits
/// differ in width, and those of equal width have slashed zeros in this font,
/// so the room of the widest seconds is reserved.
class SteadyTime extends StatelessWidget {
  const SteadyTime(this.text, {super.key, required this.style, this.textAlign});

  /// Contains a time such as `12:34:56`, or one without seconds.
  final String text;
  final TextStyle style;
  final TextAlign? textAlign;

  static final _seconds = RegExp(r'(\d\d:\d\d:)\d\d');

  @override
  Widget build(BuildContext context) {
    final match = _seconds.firstMatch(text);
    if (match == null) {
      return Text(text, style: style, textAlign: textAlign);
    }
    final time = match.group(0)!;
    final widestTime = '${match.group(1)}00';
    final steadyToken = Stack(
      children: [
        Visibility.maintain(
          visible: false,
          child: ExcludeSemantics(
            child: Text(widestTime, style: style),
          ),
        ),
        Text(time, style: style),
      ],
    );
    if (match.start == 0 && match.end == text.length && textAlign == null) {
      return steadyToken;
    }
    final prefix = text.substring(0, match.start);
    final suffix = text.substring(match.end);
    return Semantics(
      label: text,
      excludeSemantics: true,
      child: Text.rich(
        TextSpan(
          style: style,
          children: [
            if (prefix.isNotEmpty) TextSpan(text: prefix),
            WidgetSpan(
              alignment: PlaceholderAlignment.baseline,
              baseline: TextBaseline.alphabetic,
              child: MediaQuery.withNoTextScaling(child: steadyToken),
            ),
            if (suffix.isNotEmpty) TextSpan(text: suffix),
          ],
        ),
        textAlign: textAlign,
      ),
    );
  }
}
