// Generates the time zone data of the app from a release of the tz database:
//
// - assets/data/country_zones.json: the time zones of every country of
//   assets/data/cities.json, keyed by the ISO code of the country's flag
//   (`de` for `de.webp`), each as `[zone, latitude, longitude]` with the
//   zone.tab comment appended if there is one. The coordinates are those of
//   the zone's principal location. A zone.tab zone that is an alias of a
//   zone used by the country's cities is listed under the cities' name.
//   A zone that has shown the same time as another zone of the country
//   since [sameTimeSince] is folded into that one, see [foldSameTime]: it
//   is appended as a map of its id to its comment, so it can still be found
//   by its name and a custom city saved with it can be moved to the zone it
//   was folded into. The only zone left of a country has no comment.
//   Countries without a zone.tab entry (Kosovo) are left out; the app falls
//   back to the zones of their cities.
// - assets/data/timezones.tzf: the time zone rules of all zones of
//   cities.json and of country_zones.json, limited to transitions from 2000
//   on. The full database of package:timezone adds about 450 KB to the app.
//
// The rules are compiled from the release itself rather than taken from
// package:timezone, which can be weeks behind it. Run this after changing
// cities.json, with the directory of the unpacked release [tzdataVersion]:
//
//   mkdir tzdata
//   curl https://data.iana.org/time-zones/releases/tzdata2026f.tar.gz |
//     tar -xz -C tzdata
//   dart run tool/generate_time_zones.dart tzdata
//
// For a newer release (https://data.iana.org/time-zones/tzdb/NEWS), first
// update [tzdataVersion] and copy its zone.tab to tool/data/zone.tab. If a
// country changed its offset, also update [utcYear] and the utc of its
// cities in cities.json.
//
// Needs zic, which macOS and Linux bring along.
//
// ignore_for_file: implementation_imports, avoid_print

import 'dart:convert';
import 'dart:io';

import 'package:timezone/src/tools.dart';
import 'package:timezone/src/tzdb.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:timezone/tzdata.dart' as tzfile;

/// The tzdata release of the rules and of tool/data/zone.tab.
const tzdataVersion = '2026f';

/// The year whose 1 July gives the utc of the cities in cities.json. Fixed,
/// so that a rule for a coming year does not outdate them on New Year.
const utcYear = 2027;

const citiesPath = 'assets/data/cities.json';
const zoneTabPath = 'tool/data/zone.tab';
const timeZonesPath = 'assets/data/timezones.tzf';
const countryZonesPath = 'assets/data/country_zones.json';

void main(List<String> args) {
  final database = compileTimeZones(Directory(args.single));

  final cities = jsonDecode(File(citiesPath).readAsStringSync()) as List;
  final cityZones = {for (final city in cities) city['timeZone'] as String};
  final zonesByCountry = <String, Set<String>>{};
  for (final city in cities) {
    zonesByCountry
        .putIfAbsent(countryCode(city['flag'] as String), () => {})
        .add(city['timeZone'] as String);
  }

  final zoneTab = readZoneTab(File(zoneTabPath).readAsLinesSync());
  final missing = {
    ...cityZones,
    for (final zones in zoneTab.values)
      for (final zone in zones) zone.name,
  }.where((zone) => !database.locations.containsKey(zone));
  if (missing.isNotEmpty) {
    stderr.writeln('Unknown time zones: ${missing.join(', ')}');
    exit(1);
  }

  final countryZones = <String, List<ZoneTabEntry>>{};
  for (final MapEntry(key: code, value: ownZones)
      in (zonesByCountry.entries.toList()
        ..sort((a, b) => a.key.compareTo(b.key)))) {
    final zones = zoneTab[code];
    if (zones == null) {
      print(
        'No zone.tab entry for "$code", the app uses the zones of its '
        'cities: ${ownZones.join(', ')}',
      );
      continue;
    }
    countryZones[code] = foldSameTime(database, [
      for (final zone in zones)
        zone.renamed(
          ownZones.firstWhere(
            (own) => sameRules(database, own, zone.name),
            orElse: () => zone.name,
          ),
        ),
    ], ownZones);
    final folded = [
      for (final entry in countryZones[code]!)
        for (final zone in entry.sameTime.keys) '$zone (${entry.name})',
    ];
    if (folded.isNotEmpty) {
      print(
        '"$code": ${zones.length} -> ${countryZones[code]!.length} zones, '
        'folded ${folded.join(', ')}',
      );
    }
  }

  // The folded zones stay, for the custom cities that were saved with them.
  final zones = {
    ...cityZones,
    for (final entries in countryZones.values)
      for (final entry in entries) ...[entry.name, ...entry.sameTime.keys],
  };
  final filtered = filterTimeZoneData(
    database,
    dateFrom: DateTime.utc(2000).millisecondsSinceEpoch,
    locations: zones.toList(),
  );
  final data = tzdbSerialize(filtered.db);
  File(timeZonesPath).writeAsBytesSync(data);
  print(
    'Wrote ${zones.length} zones (${data.length} bytes) to '
    '$timeZonesPath',
  );

  // One country per line keeps the diffs readable.
  final json = [
    for (final MapEntry(key: code, value: entries) in countryZones.entries)
      '${jsonEncode(code)}:${jsonEncode(entries)}',
  ].join(',\n');
  File(countryZonesPath).writeAsStringSync('{\n$json\n}\n');
  print(
    'Wrote the zones of ${countryZones.length} countries '
    '(${File(countryZonesPath).lengthSync()} bytes) to $countryZonesPath',
  );
}

/// The source files of a tzdata release with its zones and their aliases.
const tzdataFiles = [
  'africa',
  'antarctica',
  'asia',
  'australasia',
  'europe',
  'northamerica',
  'southamerica',
  'etcetera',
  'backward',
];

/// Compiles the unpacked tzdata release in [tzdata] with the system's zic.
/// Fails unless it is release [tzdataVersion]. The fat format has all
/// transitions up to 2037 as a list, the only form package:timezone reads.
tz.LocationDatabase compileTimeZones(Directory tzdata) {
  final version = File('${tzdata.path}/version').readAsStringSync().trim();
  if (version != tzdataVersion) {
    stderr.writeln(
      '${tzdata.path} is tzdata $version, but $zoneTabPath is from '
      '$tzdataVersion. Replace it with the zone.tab of tzdata $version and '
      'update tzdataVersion.',
    );
    exit(1);
  }
  final zoneinfo = Directory.systemTemp.createTempSync('zoneinfo');
  try {
    final zic = Process.runSync('zic', [
      '-b',
      'fat',
      '-d',
      zoneinfo.path,
      for (final file in tzdataFiles) '${tzdata.path}/$file',
    ]);
    if (zic.exitCode != 0) {
      stderr.write(zic.stderr);
      exit(1);
    }
    final database = tz.LocationDatabase();
    for (final file in zoneinfo.listSync(recursive: true).whereType<File>()) {
      final name = file.path.substring(zoneinfo.path.length + 1);
      database.add(
        tzfileLocationToNativeLocation(
          tzfile.Location.fromBytes(name, file.readAsBytesSync()),
        ),
      );
    }
    return database;
  } finally {
    zoneinfo.deleteSync(recursive: true);
  }
}

/// `de` for the flag `de.webp`.
String countryCode(String flag) => flag.split('.').first.toLowerCase();

/// Whether [a] and [b] are the same zone under two names, such as
/// `Europe/Kiev` and `Europe/Kyiv`.
bool sameRules(tz.LocationDatabase database, String a, String b) {
  if (a == b) return true;
  final first = database.locations[a]!;
  final second = database.locations[b]!;
  bool sameList<T>(List<T> x, List<T> y) =>
      x.length == y.length &&
      Iterable.generate(x.length).every((i) => x[i] == y[i]);
  return sameList(first.transitionAt, second.transitionAt) &&
      sameList(first.transitionZone, second.transitionZone) &&
      sameList(first.zones, second.zones);
}

/// Zones of a country that have had the same UTC offset as another of its
/// zones at every instant since then are folded into that one. Their
/// differences before are history that the app does not show: it only
/// ships the transitions from 2000 on and shows the current time. 1981 is
/// the first year in which the EC countries and Switzerland began summer
/// time on the same day. Since then Europe/Busingen, which follows Swiss
/// time, has been Europe/Berlin; in 1980 Germany had summer time but
/// Switzerland did not.
final sameTimeSince = DateTime.utc(1981);

/// Folds each zone of a country's [entries] into the first zone kept before
/// it that has shown the same time since [sameTimeSince]. The zones of the
/// country's bundled cities, [ownZones], are kept first and always, as the
/// app offers them anyway; then the others in the order of zone.tab. The
/// kept zones are returned in that order, a single one without comment.
List<ZoneTabEntry> foldSameTime(
  tz.LocationDatabase database,
  List<ZoneTabEntry> entries,
  Set<String> ownZones,
) {
  final kept = <ZoneTabEntry>[];
  for (final entry in [
    ...entries.where((entry) => ownZones.contains(entry.name)),
    ...entries.where((entry) => !ownZones.contains(entry.name)),
  ]) {
    final same = ownZones.contains(entry.name)
        ? null
        : kept
              .where((zone) => showSameTime(database, zone.name, entry.name))
              .firstOrNull;
    if (same == null) {
      kept.add(entry);
    } else {
      same.sameTime[entry.name] = entry.comment;
    }
  }
  kept.sort((a, b) => entries.indexOf(a).compareTo(entries.indexOf(b)));
  return kept.length == 1 ? [kept.single.withComment('')] : kept;
}

/// Whether the zones [a] and [b] have had the same UTC offset at every
/// instant since [sameTimeSince]. The offsets only change at transitions, so
/// comparing them there is enough.
bool showSameTime(tz.LocationDatabase database, String a, String b) {
  final first = database.locations[a]!;
  final second = database.locations[b]!;
  final since = sameTimeSince.millisecondsSinceEpoch;
  return {
    since,
    ...first.transitionAt.where((at) => at > since),
    ...second.transitionAt.where((at) => at > since),
  }.every((at) => first.timeZone(at).offset == second.timeZone(at).offset);
}

class ZoneTabEntry {
  ZoneTabEntry(this.name, this.latitude, this.longitude, this.comment);

  final String name;
  final double latitude;
  final double longitude;
  final String comment;

  /// The zones folded into this one, by id, with their comments, see
  /// [foldSameTime].
  final sameTime = <String, String>{};

  ZoneTabEntry renamed(String name) =>
      ZoneTabEntry(name, latitude, longitude, comment)
        ..sameTime.addAll(sameTime);

  ZoneTabEntry withComment(String comment) =>
      ZoneTabEntry(name, latitude, longitude, comment)
        ..sameTime.addAll(sameTime);

  List<Object> toJson() => [
    name,
    latitude,
    longitude,
    if (comment.isNotEmpty || sameTime.isNotEmpty) comment,
    if (sameTime.isNotEmpty) sameTime,
  ];
}

/// The zones of zone.tab by lowercase country code, in the file's order.
Map<String, List<ZoneTabEntry>> readZoneTab(List<String> lines) {
  final result = <String, List<ZoneTabEntry>>{};
  for (final line in lines) {
    if (line.startsWith('#') || line.trim().isEmpty) continue;
    final columns = line.split('\t');
    final coordinates = RegExp(r'^([+-]\d+)([+-]\d+)$').firstMatch(columns[1])!;
    result
        .putIfAbsent(columns[0].toLowerCase(), () => [])
        .add(
          ZoneTabEntry(
            columns[2],
            parseCoordinate(coordinates.group(1)!, degreeDigits: 2),
            parseCoordinate(coordinates.group(2)!, degreeDigits: 3),
            columns.length > 3 ? columns[3].trim() : '',
          ),
        );
  }
  return result;
}

/// Parses `+4916` or `-0913718` (ISO 6709 degrees, minutes and optional
/// seconds) into decimal degrees, rounded to 4 places (about 10 m).
double parseCoordinate(String value, {required int degreeDigits}) {
  final sign = value.startsWith('-') ? -1 : 1;
  final digits = value.substring(1);
  final degrees = int.parse(digits.substring(0, degreeDigits));
  final minutes = int.parse(digits.substring(degreeDigits, degreeDigits + 2));
  final seconds = digits.length > degreeDigits + 2
      ? int.parse(digits.substring(degreeDigits + 2))
      : 0;
  final decimal = degrees + minutes / 60 + seconds / 3600;
  return sign * (decimal * 10000).round() / 10000;
}
