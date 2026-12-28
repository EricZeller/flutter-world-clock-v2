// Writes the dot grids of the world map to a binary asset of the native app,
// from lib/widgets/world_map/land_mask.dart, the source both apps share.
//
//   dart run native-android/tools/generate_land_mask.dart
//
// The coarse grid comes first, then the fine one. Each starts with its
// columns and rows as 16-bit numbers, high byte first, followed by the bits
// of its cells as in the source: row by row from the north, least
// significant bit first.
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:world_clock_v2/widgets/world_map/land_mask.dart';

void main() {
  final root = File.fromUri(Platform.script).parent.parent.parent.path;
  final file = File(
    '$root/native-android/app/src/main/assets/data/land_mask.bin',
  );
  final bytes = BytesBuilder();
  for (final (columns, rows, step, base64) in const [
    (landMaskColumns, landMaskRows, landMaskStep, landMaskBase64),
    (
      landMaskFineColumns,
      landMaskFineRows,
      landMaskFineStep,
      landMaskFineBase64,
    ),
  ]) {
    // The app derives the size of a cell from the number of columns.
    if (360 / columns != step || rows * step != landMaskNorth - landMaskSouth) {
      stderr.writeln('$columns x $rows cells of $step degrees miss the map');
      exit(1);
    }
    final bits = base64Decode(base64);
    if (bits.length != (columns * rows + 7) ~/ 8) {
      stderr.writeln('${bits.length} bytes for $columns x $rows cells');
      exit(1);
    }
    final size = ByteData(4)
      ..setUint16(0, columns)
      ..setUint16(2, rows);
    bytes
      ..add(size.buffer.asUint8List())
      ..add(bits);
  }
  file.parent.createSync(recursive: true);
  file.writeAsBytesSync(bytes.takeBytes());
  stdout.writeln('Wrote ${file.path} (${file.lengthSync()} bytes)');
}
