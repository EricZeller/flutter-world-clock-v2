import 'dart:io';

import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/utils/time_utils.dart';

/// Loads the time zone database the app ships with.
void initializeAppTimeZones() =>
    tz.initializeDatabase(File(timeZoneAsset).readAsBytesSync());

/// The UTC offsets of a device in [timeZone], whatever zone the tests run in.
Duration Function(DateTime instant) offsetsOf(String timeZone) =>
    (instant) =>
        tz.TZDateTime.from(instant, tz.getLocation(timeZone)).timeZoneOffset;
