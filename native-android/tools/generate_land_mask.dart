// Writes the dot grids of the world map to a binary asset of the native app:
// the two of lib/widgets/world_map/land_mask.dart, the source both apps share,
// and a third one, again nine times as fine, which only the native app has.
// That one is made from the land data named in tool/generate_land_mask.dart:
//
//   dart run native-android/tools/generate_land_mask.dart path/to/ne_50m_land.geojson
//
// The coarse grid comes first, then the finer ones. Each starts with its
// columns and rows as 16-bit numbers, high byte first, followed by the bits
// of its cells as in the source: row by row from the north, least
// significant bit first.
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:world_clock_v2/widgets/world_map/land_mask.dart';

import '../../tool/generate_land_mask.dart' show rasterize, readCoastlines;

/// Degrees per cell of the third grid.
const finestStep = landMaskFineStep / 3;

void main(List<String> args) {
  if (args.length != 1) {
    stderr.writeln(
      'Usage: dart run native-android/tools/generate_land_mask.dart '
      '<land.geojson>',
    );
    exit(64);
  }
  final finest = rasterize(readCoastlines(args.single), finestStep);
  final root = File.fromUri(Platform.script).parent.parent.parent.path;
  final file = File(
    '$root/native-android/app/src/main/assets/data/land_mask.bin',
  );
  final bytes = BytesBuilder();
  for (final (columns, rows, step, bits) in [
    (landMaskColumns, landMaskRows, landMaskStep, base64Decode(landMaskBase64)),
    (
      landMaskFineColumns,
      landMaskFineRows,
      landMaskFineStep,
      base64Decode(landMaskFineBase64),
    ),
    (finest.columns, finest.rows, finestStep, finest.bits),
  ]) {
    // The app derives the size of a cell from the number of columns.
    final height = landMaskNorth - landMaskSouth;
    if ((columns * step - 360).abs() > 1e-6 ||
        (rows * step - height).abs() > 1e-6) {
      stderr.writeln('$columns x $rows cells of $step degrees miss the map');
      exit(1);
    }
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
