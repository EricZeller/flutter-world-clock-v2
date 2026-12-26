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
    final widest =
        text.replaceFirstMapped(_seconds, (time) => '${time.group(1)}00');
    return Stack(
      children: [
        Visibility.maintain(
          visible: false,
          child: ExcludeSemantics(
            child: Text(widest, style: style, textAlign: textAlign),
          ),
        ),
        Text(text, style: style),
      ],
    );
  }
}
