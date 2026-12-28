// Writes what the dialog for custom cities offers, finds and saves, what it
// shows for the cities of older versions, how it reacts to a user step by step,
// and where the parts of it and of the dialog for a name are on the screen:
//
//   flutter test native-android/tools/reference/dialogs_reference_test.dart
//
// The rules are private to the dialog, so they are read from its menus and
// fields. See reference.dart.
import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:timezone/timezone.dart' as tz;
import 'package:world_clock_v2/l10n/app_localizations.dart';
import 'package:world_clock_v2/models/city.dart';
import 'package:world_clock_v2/models/country_zone.dart';
import 'package:world_clock_v2/pages/location/custom_city_dialog.dart';
import 'package:world_clock_v2/pages/location/rename_city_dialog.dart';
import 'package:world_clock_v2/services/city_repository.dart';
import 'package:world_clock_v2/utils/time_utils.dart';

import 'design.dart';
import 'reference.dart';

const languages = ['en', 'de', 'es', 'fr', 'pt'];

const inputs = [
  CityRepository.citiesAsset,
  CityRepository.countryZonesAsset,
  'lib/data/place_names.g.dart',
  timeZoneAsset,
];

final cities = [
  for (final city
      in jsonDecode(File(CityRepository.citiesAsset).readAsStringSync())
          as List)
    City.fromJson(city as Map<String, dynamic>),
];

final countryZones = CountryZone.parseAll(
  File(CityRepository.countryZonesAsset).readAsStringSync(),
);

/// What was typed to search: words of several languages, with and without
/// diacritics, parts of words and words in another order.
const queries = [
  '', ' ', 'states', 'staaten', 'etats', 'new york', 'york new', 'seattle', //
  'china', 'chine', 'beijing', 'peking', 'pekin', 'hong', 'hongkong', 'macau',
  'cote', 'côte', "d'iv", 'div', 'sao', 'São', 'aland', 'åland', 'österreich',
  'oesterreich', 'osterreich', 'united', 'kor', 'guinea', 'saint', 'st', //
  'köln', 'muenchen', 'münchen', 'berlin', 'rom', 'roma', 'wien', 'vienna', //
  'atlantis', 'a b', 'ch (', ')', 'republic', 'kongo', 'congo', 'kiew', 'kyiv',
];

const zoneQueries = [
  '', 'america/st_j', 'st j', 'bc', 'mst bc most', 'seattle', 'alaska', //
  'vancouver', 'detroit', 'boise', 'dawson cr', 'busingen', 'büsingen', 'kyiv',
  'berlin', 'münchen', 'munich', 'perth', 'sydney', 'novosibirsk', 'bali', //
  'canary', 'los angeles', 'tokyo', 'las palmas', '_', '/', 'america', 'most',
];

const letters = 'abcdefghijklmnopqrstuvwxyz';

final menus = find.byType(DropdownMenu<String>);

DropdownMenu<String> countryMenu(WidgetTester tester) =>
    tester.widget(menus.first);

DropdownMenu<String> zoneMenu(WidgetTester tester) => tester.widget(menus.last);

VoidCallback? addButton(WidgetTester tester) =>
    tester.widget<FilledButton>(find.byType(FilledButton)).onPressed;

/// Shows the dialog and returns what it saved, once it is closed.
Future<List<City?>> openDialog(
  WidgetTester tester, {
  String language = 'en',
  City? editing,
}) async {
  final saved = <City?>[];
  appLanguage.value = language;
  await openApp(
    tester,
    (context) async => saved.add(
      await showCustomCityDialog(
        context,
        cities: cities,
        countryZones: countryZones,
        editing: editing,
      ),
    ),
  );
  return saved;
}

final appLanguage = ValueNotifier('en');

Future<void> openApp(
  WidgetTester tester,
  void Function(BuildContext context) open, {
  TextScaler textScaler = TextScaler.noScaling,
}) async {
  await tester.pumpWidget(
    ValueListenableBuilder(
      key: UniqueKey(),
      valueListenable: appLanguage,
      builder: (context, language, _) => MaterialApp(
        theme: appTheme(),
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        locale: Locale(language),
        builder: (context, child) => MediaQuery(
          data: MediaQuery.of(context).copyWith(textScaler: textScaler),
          child: child!,
        ),
        home: Builder(
          builder: (context) => Center(
            child: TextButton(
              onPressed: () => open(context),
              child: const Text('open'),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.tap(find.text('open'));
  await tester.pumpAndSettle();
}

/// The line below a zone in the menu.
String comment(DropdownMenuEntry<String> entry) {
  final label = entry.labelWidget;
  return label == null ? '' : ((label as Column).children.last as Text).data!;
}

List<String> found(DropdownMenu<String> menu, String query) => [
  for (final entry in menu.filterCallback!(menu.dropdownMenuEntries, query))
    entry.value,
];

Iterable<String> get pairs sync* {
  for (final first in letters.split('')) {
    for (final second in letters.split('')) {
      yield '$first$second';
    }
  }
}

/// What a user does, step by step, see [act]. Each starts in a new dialog.
const traces = [
  // Typing opens the menu and filters it, enter picks what is highlighted.
  ['type country g', 'type country ge', 'type country ger', 'enter'],
  ['type country a', 'type country an', 'type country and', 'type country '],
  // Found by other names than the label, which highlights nothing.
  ['type country new york', 'enter', 'tap country', 'type country united'],
  ['type country seattle', 'enter', 'type country', 'escape', 'enter'],
  // The label of a picked country is part of another one.
  ['type country sudan', 'pick Sudan', 'enter'],
  ['language es', 'type country rusia', 'pick Rusia', 'tap country', 'enter'],
  // A tap opens and closes the menu, with all entries.
  ['tap country', 'tap country', 'tap country', 'escape', 'enter'],
  ['type country chin', 'tap country', 'tap country', 'pick Germany'],
  // The arrow keys write labels but pick nothing until enter.
  ['type country china', 'down', 'down', 'down', 'down', 'up', 'up', 'enter'],
  ['tap country', 'down', 'down', 'down', 'enter'],
  ['tap country', 'up', 'up', 'enter'],
  ['type country china', 'down', 'escape', 'tap country', 'down', 'enter'],
  // With a country picked, the first arrow key forgets it.
  [
    'type country germ', 'pick Germany', 'tap country', 'down', 'down', 'down',
    'enter', //
  ],
  // The arrow button gives the keys to the menu, but not to the field.
  ['arrow country', 'down', 'down', 'enter'],
  ['arrow country', 'arrow country', 'arrow country', 'escape'],
  ['type country ger', 'arrow country', 'arrow country', 'down', 'enter'],
  // The zones of a country.
  [
    'name Ort', 'type country united st', 'enter', 'tap zone', 'type zone new',
    'enter', 'type zone seattle', 'enter', 'type zone', //
  ],
  [
    'type country canada', 'enter', 'type zone bc', 'down', 'enter',
    'type country spain', 'enter', 'tap zone', 'pick Africa/Ceuta', 'tap zone',
    'down', 'down', 'enter', //
  ],
  [
    'type country japan', 'enter', 'name Ort', 'tap zone', 'down', 'down',
    'enter', 'type country jap', 'outside', 'enter', //
  ],
  // Another field or a tap beside the menu closes it.
  ['type country germ', 'outside', 'name Ort', 'type country fra', 'name X'],
  ['type country germ', 'enter', 'tap zone', 'tap country', 'tap country'],
  // The app language changes.
  [
    'type country germ', 'enter', 'language de', 'tap country', 'language fr',
    'type country alle', 'enter', 'language en', //
  ],
  ['type country chin', 'language de', 'type country chin', 'enter'],
];

/// Traces of the dialog for a city of an older version: its country, flag and
/// time zone, then the steps.
const editingTraces = [
  [
    'Atlantis||Asia/Tokyo', 'tap country', 'enter', 'type country Atlanti',
    'type country jap', 'enter', //
  ],
  ['Atlantis||Asia/Tokyo', 'tap country', 'down', 'up', 'enter', 'enter'],
  ['Germany|jp.webp|America/New_York', 'tap zone', 'enter', 'enter'],
  ['Germany|jp.webp|America/New_York', 'type zone asia', 'pick Asia/Tokyo'],
  ['Germany|de.webp|Europe/Busingen', 'tap zone', 'down', 'enter'],
  ['||America/Detroit', 'type country canada', 'enter', 'tap zone'],
];

/// The part of the dialog of [name], the first of the two menus or the last.
Finder menuOf(String name) => name == 'country' ? menus.first : menus.last;

Finder inputOf(String name) =>
    find.descendant(of: menuOf(name), matching: find.byType(TextField));

IconButton arrowOf(WidgetTester tester, String name) => tester.widget(
  find.descendant(of: menuOf(name), matching: find.byType(IconButton)),
);

/// Taps [target], scrolled into view if it is not there.
Future<void> tap(WidgetTester tester, Finder target) async {
  if (target.hitTestable().evaluate().isEmpty) {
    await tester.ensureVisible(target);
    await tester.pumpAndSettle();
  }
  await tester.tap(target);
}

Future<void> act(WidgetTester tester, String step) async {
  final space = step.indexOf(' ');
  final action = space < 0 ? step : step.substring(0, space);
  final argument = space < 0 ? '' : step.substring(space + 1);
  switch (action) {
    case 'name':
      await tap(tester, find.byType(TextField).first);
      await tester.enterText(find.byType(TextField).first, argument);
    case 'type':
      final [field, ...text] = argument.split(' ');
      await tester.enterText(inputOf(field), text.join(' '));
    case 'tap':
      await tap(tester, inputOf(argument));
    case 'arrow':
      await tap(
        tester,
        find.descendant(
          of: menuOf(argument),
          matching: find.byType(IconButton),
        ),
      );
    case 'pick':
      await tap(tester, find.widgetWithText(MenuItemButton, argument));
    case 'outside':
      await tap(tester, find.byIcon(Icons.add_location_alt_outlined));
    case 'enter':
      // Android sends the key of a text field as the action of its keyboard.
      if (FocusManager.instance.primaryFocus?.context?.widget is EditableText ||
          tester.testTextInput.hasAnyClients) {
        await tester.testTextInput.receiveAction(TextInputAction.done);
      } else {
        await tester.sendKeyEvent(LogicalKeyboardKey.enter);
      }
    case 'up':
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowUp);
    case 'down':
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowDown);
    case 'escape':
      await tester.sendKeyEvent(LogicalKeyboardKey.escape);
    case 'language':
      appLanguage.value = argument;
  }
  // Longer than a double tap may take.
  await tester.pump(const Duration(milliseconds: 400));
  await tester.pumpAndSettle();
}

/// What the dialog shows now: the open menu with the number of its entries, the
/// first ones, the highlighted one and the one it is scrolled to, then the
/// texts, what is picked, the errors, whether it can be saved and what has the
/// focus.
List<Object?> look(WidgetTester tester) {
  String? open;
  for (final name in const ['country', 'zone']) {
    if (arrowOf(tester, name).isSelected!) open = name;
  }
  final items = find.byType(MenuItemButton).evaluate().toList();
  String labelOf(Element item) =>
      (find
                  .descendant(
                    of: find.byWidget(item.widget),
                    matching: find.byType(Text),
                  )
                  .evaluate()
                  .first
                  .widget
              as Text)
          .data!;
  final highlighted = items
      .where((item) => (item.widget as MenuItemButton).statesController != null)
      .firstOrNull;
  final scroll = items.isEmpty
      ? null
      : Scrollable.of(items.first).position.pixels / 48;
  bool hasFocus(Finder field) => tester
      .widget<EditableText>(
        find.descendant(of: field, matching: find.byType(EditableText)),
      )
      .focusNode
      .hasFocus;
  final focus = {
    'name': find.byType(TextField).first,
    'country': inputOf('country'),
    'zone': inputOf('zone'),
  }.entries.where((entry) => hasFocus(entry.value)).firstOrNull?.key;
  final country = countryMenu(tester);
  final zone = zoneMenu(tester);
  return [
    open, items.length, items.take(6).map(labelOf).join(', '), //
    highlighted == null ? null : labelOf(highlighted), scroll?.round(), //
    country.controller!.text, zone.controller!.text, //
    country.initialSelection, zone.initialSelection, //
    country.errorText != null, zone.errorText != null, //
    addButton(tester) != null, focus,
  ];
}

/// The dp that Android 14 makes of the sp of a text, by the font scale.
final fontScales = {
  1.3: [10.4, 13.0, 15.6, 18.8, 21.6, 23.6, 26.4, 30.0, 100.0],
  2.0: [16.0, 20.0, 24.0, 26.0, 30.0, 34.0, 36.0, 38.0, 100.0],
};

class AndroidTextScaler extends TextScaler {
  const AndroidTextScaler(this.textScaleFactor);

  static const _sp = [8.0, 10.0, 12.0, 14.0, 18.0, 20.0, 24.0, 30.0, 100.0];

  @override
  final double textScaleFactor;

  @override
  double scale(double fontSize) {
    final dp = fontScales[textScaleFactor];
    if (dp == null) return fontSize * textScaleFactor;
    final at = _sp.indexWhere((size) => size >= fontSize);
    if (_sp[at] == fontSize || at == 0) return dp[at] * fontSize / _sp[at];
    final share = (fontSize - _sp[at - 1]) / (_sp[at] - _sp[at - 1]);
    return dp[at - 1] + (dp[at] - dp[at - 1]) * share;
  }
}

/// A device: size, status bar, navigation bar and keyboard in dp.
typedef Device = ({Size size, double top, double bottom, double keyboard});

const devices = <String, Device>{
  'phone': (size: Size(411, 914), top: 48, bottom: 24, keyboard: 336),
  'narrow': (size: Size(320, 640), top: 34, bottom: 24, keyboard: 283),
  'landscape': (size: Size(914, 411), top: 24, bottom: 24, keyboard: 248),
  'medium': (size: Size(700, 900), top: 48, bottom: 60, keyboard: 320),
  'tablet': (size: Size(1280, 800), top: 43, bottom: 60, keyboard: 364),
};

/// The device, language, font scale and steps, of which `keyboard` opens the
/// keyboard. What is shown after one with a `~` is not noted: on small screens
/// the first letter scrolls the dialog, which closes the menu again.
const layouts = [
  (
    'phone',
    'en',
    1.0,
    [
      'keyboard',
      'name Testdorf',
      'type country austra',
      'pick Australia',
      'tap zone',
      'pick Australia/Adelaide',
    ],
  ),
  (
    'phone',
    'de',
    1.0,
    [
      'tap country',
      'keyboard',
      '~type country r',
      'type country russ',
      'enter',
      'tap zone',
    ],
  ),
  (
    'phone',
    'fr',
    1.0,
    [
      'tap country',
      'type country indon',
      'enter',
      'tap zone',
      'pick Asia/Makassar',
      'tap zone',
    ],
  ),
  (
    'narrow',
    'en',
    1.0,
    [
      'tap country',
      'keyboard',
      '~type country a',
      'type country austra',
      'pick Australia',
      'tap zone',
    ],
  ),
  (
    'narrow',
    'fr',
    1.3,
    ['tap country', 'keyboard', '~type country b', 'type country bosn'],
  ),
  (
    'narrow',
    'es',
    1.0,
    [
      'type country indo',
      'enter',
      'tap zone',
      'pick Asia/Makassar',
      'tap zone',
    ],
  ),
  (
    'narrow',
    'en',
    2.0,
    ['tap country', 'keyboard', '~type country a', 'type country austra'],
  ),
  (
    'phone',
    'de',
    2.0,
    [
      'tap country',
      'keyboard',
      '~type country a',
      'type country austra',
      'pick Australien',
      'tap zone',
    ],
  ),
  (
    'phone',
    'pt',
    2.0,
    ['tap country', 'type country canad', 'enter', 'tap zone'],
  ),
  (
    'landscape',
    'en',
    1.0,
    ['tap country', 'keyboard', '~type country a', 'type country austra'],
  ),
  (
    'landscape',
    'de',
    1.0,
    ['tap country', 'type country russ', 'enter', 'tap zone', 'type zone a'],
  ),
  (
    'medium',
    'en',
    1.0,
    [
      'tap country',
      'keyboard',
      '~type country a',
      'type country austra',
      'pick Australia',
      'tap zone',
    ],
  ),
  (
    'tablet',
    'en',
    1.0,
    [
      'tap country',
      'keyboard',
      '~type country a',
      'type country austra',
      'pick Australia',
      'tap zone',
    ],
  ),
  (
    'tablet',
    'de',
    2.0,
    ['tap country', 'type country indon', 'enter', 'tap zone'],
  ),
];

/// The dialog for an existing city, which has another title and button.
const editingLayouts = [
  ('phone', 'de', 1.0), ('narrow', 'fr', 1.3), ('phone', 'es', 2.0), //
];

const nameLayouts = [
  ('phone', 'en', 1.0), ('phone', 'de', 2.0), ('narrow', 'fr', 1.3), //
  ('narrow', 'en', 1.0), ('narrow', 'en', 2.0), ('medium', 'en', 1.0), //
  ('landscape', 'en', 1.0), ('tablet', 'de', 1.0),
];

/// The rectangles of what is shown, in dp: left, top, right and bottom.
Map<String, List<double>> rectangles(WidgetTester tester) {
  final result = <String, List<double>>{};
  void add(String name, Finder finder) {
    for (final (index, element) in finder.evaluate().take(3).indexed) {
      final rect = tester.getRect(find.byWidget(element.widget));
      result[index == 0 ? name : '$name $index'] = [
        for (final side in [rect.left, rect.top, rect.right, rect.bottom])
          rounded(side),
      ];
    }
  }

  Finder inside(Finder around, Finder what) =>
      find.descendant(of: around, matching: what);
  final dialog = find.byType(Dialog);
  add('dialog', inside(dialog, find.byType(Material)).first);
  add('title', inside(dialog, find.byType(Text)).first);
  add('field', inside(dialog, find.byType(TextField)));
  add('text', inside(dialog, find.byType(EditableText)));
  add('label', inside(find.byType(InputDecorator), find.byType(Text)));
  add('cancel', find.byType(TextButton).last);
  add('confirm', find.byType(FilledButton));
  add('content', inside(dialog, find.byType(SingleChildScrollView)));
  final items = find.byType(MenuItemButton);
  if (items.evaluate().isNotEmpty) {
    add(
      'menu',
      find.ancestor(of: items.first, matching: find.byType(Material)).first,
    );
    add('entry', items);
    add('entry label', inside(items, find.byType(Text)));
  }
  return result;
}

void main() {
  setUpAll(() async {
    tz.initializeDatabase(File(timeZoneAsset).readAsBytesSync());
    await loadFonts();
  });

  testWidgets('steps', (tester) async {
    tester.view.physicalSize = const Size(411, 914);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    Future<List<Object?>> run(List<String> steps) async {
      final rows = <Object?>[
        ['', ...look(tester)],
      ];
      for (final step in steps) {
        await act(tester, step);
        rows.add([step, ...look(tester)]);
      }
      return rows;
    }

    final editing = <String, Object>{};
    for (final [city, ...steps] in editingTraces) {
      final [country, flag, timeZone] = city.split('|');
      await openDialog(
        tester,
        editing: City(
          name: 'Zuhause',
          country: country,
          timeZone: timeZone,
          flag: flag,
          utc: '+09:00',
          weatherZone: 'Zuhause',
          isCustom: true,
        ),
      );
      editing['$city: ${steps.join(', ')}'] = await run(steps);
    }
    final adding = <Object>[];
    for (final steps in traces) {
      await openDialog(tester);
      adding.add(await run(steps));
    }

    // Android's back button does not know about an open menu.
    await openDialog(tester);
    await act(tester, 'type country g');
    // ignore: invalid_use_of_protected_member, invalid_use_of_visible_for_testing_member
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.byType(CustomCityDialog), findsNothing);

    writeReference('dialogs_steps', {
      'adding': adding,
      'editing': editing,
    }, inputs: inputs);
  });

  testWidgets('layout', (tester) async {
    addTearDown(tester.view.reset);
    void show(Device device, {required double keyboard}) => tester.view
      ..devicePixelRatio = 1
      ..physicalSize = device.size
      ..padding = FakeViewPadding(
        top: device.top,
        bottom: max(0, device.bottom - keyboard),
      )
      ..viewPadding = FakeViewPadding(top: device.top, bottom: device.bottom)
      ..viewInsets = FakeViewPadding(bottom: keyboard);

    final results = <Object>[];
    for (final (name, language, scale, steps) in layouts) {
      final device = devices[name]!;
      show(device, keyboard: 0);
      appLanguage.value = language;
      await openApp(
        tester,
        (context) => showCustomCityDialog(
          context,
          cities: cities,
          countryZones: countryZones,
        ),
        textScaler: AndroidTextScaler(scale),
      );
      final rows = <Object>[
        ['', rectangles(tester)],
      ];
      for (final step in steps) {
        if (step == 'keyboard') {
          for (var frame = 1; frame <= 20; frame++) {
            show(device, keyboard: device.keyboard * frame / 20);
            await tester.pump(const Duration(milliseconds: 16));
          }
          await tester.pumpAndSettle();
        } else {
          await act(tester, step.replaceFirst('~', ''));
        }
        rows.add([step, step.startsWith('~') ? null : rectangles(tester)]);
      }
      results.add([name, language, scale, rows]);
    }

    final editing = <Object>[];
    for (final (name, language, scale) in editingLayouts) {
      show(devices[name]!, keyboard: 0);
      appLanguage.value = language;
      await openApp(
        tester,
        (context) => showCustomCityDialog(
          context,
          cities: cities,
          countryZones: countryZones,
          editing: City(
            name: 'Zuhause',
            country: 'Japan',
            timeZone: 'Asia/Tokyo',
            flag: 'jp.webp',
            utc: '+09:00',
            weatherZone: 'Zuhause',
            isCustom: true,
          ),
        ),
        textScaler: AndroidTextScaler(scale),
      );
      editing.add([name, language, scale, rectangles(tester)]);
    }

    final names = <Object>[];
    for (final (name, language, scale) in nameLayouts) {
      final device = devices[name]!;
      show(device, keyboard: device.keyboard);
      appLanguage.value = language;
      await openApp(
        tester,
        (context) => showRenameCityDialog(
          context,
          cities
              .firstWhere((city) => city.name == 'Honolulu')
              .withLabel('Mama'),
        ),
        textScaler: AndroidTextScaler(scale),
      );
      // The field reports that it does not fit between title and buttons.
      tester.takeException();
      names.add([name, language, scale, rectangles(tester)]);
    }
    writeReference('dialogs_layout', {
      'devices': {
        for (final MapEntry(key: name, value: device) in devices.entries)
          name: [
            device.size.width, device.size.height, //
            device.top, device.bottom, device.keyboard,
          ],
      },
      'custom city': results,
      'editing': editing,
      'name': names,
    }, inputs: inputs);
  });

  testWidgets('countries, zones and saved cities', (tester) async {
    tester.view.physicalSize = const Size(1200, 3000);
    addTearDown(tester.view.reset);
    final labels = <String, Object>{};
    final searches = <String, Object>{};
    final everySearch = LineGroups('dialogs_countries/every search');
    final zones = <String, List<Object>>{};
    final preselected = <String, String?>{};
    final zoneSearches = <String, Object>{};
    final everyZoneSearch = LineGroups('dialogs_countries/every zone search');
    final savedCities = <Object>[];

    for (final language in languages) {
      await openDialog(tester, language: language);
      final countries = countryMenu(tester);
      labels[language] = [
        for (final entry in countries.dropdownMenuEntries)
          [entry.value, entry.label],
      ];
      searches[language] = [
        for (final query in queries) [query, found(countries, query).join(' ')],
      ];
      for (final query in pairs) {
        final result = found(countries, query);
        if (result.isEmpty) continue;
        everySearch.add(language, '$query ${result.join(' ')}');
      }
    }

    // The zones are the same in every language: their labels are IANA ids and
    // the comments those of the tz database.
    await openDialog(tester);
    final flags = [
      for (final entry in countryMenu(tester).dropdownMenuEntries) entry.value,
    ]..sort();
    for (final flag in flags) {
      // From a country with several zones, so that none is kept.
      countryMenu(tester).onSelected!('us.webp');
      await tester.pump();
      zoneMenu(tester).onSelected!(null);
      await tester.pump();
      countryMenu(tester).onSelected!(flag);
      await tester.pump();
      preselected[flag] = zoneMenu(tester).initialSelection;
      final menu = zoneMenu(tester);
      zones[flag] = [
        for (final entry in menu.dropdownMenuEntries)
          [entry.value, entry.label, comment(entry)],
      ];
      final results = {
        for (final query in zoneQueries)
          if (found(menu, query) case final result when result.isNotEmpty)
            query: result.join(' '),
      };
      if (menu.dropdownMenuEntries.length > 1) zoneSearches[flag] = results;
      for (final query in pairs) {
        final result = found(menu, query);
        if (result.isEmpty) continue;
        everyZoneSearch.add(flag, '$query ${result.join(' ')}');
      }
    }

    for (final MapEntry(key: flag, value: entries) in zones.entries) {
      for (final entry in entries) {
        final saved = await openDialog(tester);
        await tester.enterText(find.byType(TextField).first, ' Mein Ort ');
        countryMenu(tester).onSelected!(flag);
        await tester.pump();
        zoneMenu(tester).onSelected!((entry as List).first as String);
        await tester.pump();
        addButton(tester)!();
        await tester.pumpAndSettle();
        final city = saved.single!;
        savedCities.add([
          city.flag, city.timeZone, city.name, city.country, city.utc, //
          city.weatherZone, city.latitude, city.longitude, city.isCustom, //
        ]);
      }
    }

    writeReference('dialogs_countries', {
      // The offset of a zone without a city is the one of July of this year.
      'year': DateTime.now().year,
      'labels': labels,
      'searches': searches,
      'every search': everySearch.toJson(),
      'zones': zones,
      'preselected': preselected,
      'zone searches': zoneSearches,
      'every zone search': everyZoneSearch.toJson(),
      'saved': savedCities,
    }, inputs: inputs);
  });

  testWidgets('cities of older versions', (tester) async {
    tester.view.physicalSize = const Size(1200, 3000);
    addTearDown(tester.view.reset);
    const flags = [
      '', 'xx.webp', 'de.webp', 'jp.webp', 'us.webp', 'cn.webp', 'hk.webp', //
      'xk.webp', 'mc.webp', 'fr.webp',
    ];
    const countries = [
      '', ' ', 'Germany', ' germany ', 'Deutschland', 'Allemagne', 'China', //
      'China (Beijing)', 'Chine', 'United States', 'Vereinigte Staaten', //
      'Atlantis', 'Hong Kong', 'Kosovo', 'France', 'Frankreich', 'Japan',
    ];
    const timeZones = [
      'Europe/Berlin', 'Europe/Busingen', 'Asia/Tokyo', 'America/Detroit', //
      'America/New_York', 'Asia/Hong_Kong', 'Asia/Shanghai', 'Europe/Belgrade',
      'Europe/Paris', 'Europe/Kyiv', 'Europe/Kiev', 'Asia/Kolkata', 'Etc/UTC',
    ];
    final random = Random(7);
    T any<T>(List<T> values) => values[random.nextInt(values.length)];
    final shown = <String, Object>{};
    for (final language in ['en', 'de', 'fr']) {
      final rows = <Object>[];
      final seen = <String>{};
      while (rows.length < 250) {
        final (flag, country, zone) = (
          any(flags), any(countries), any(timeZones), //
        );
        if (!seen.add('$flag|$country|$zone')) continue;
        await openDialog(
          tester,
          language: language,
          editing: City(
            name: 'Zuhause',
            country: country,
            timeZone: zone,
            flag: flag,
            utc: '+09:00',
            weatherZone: 'Zuhause',
            isCustom: true,
          ),
        );
        final countryField = countryMenu(tester);
        final zoneField = zoneMenu(tester);
        rows.add([
          flag, country, zone, //
          countryField.initialSelection, countryField.controller!.text, //
          countryField.errorText != null, //
          zoneField.initialSelection, zoneField.controller!.text, //
          zoneField.enabled, zoneField.helperText, zoneField.errorText != null,
          addButton(tester) != null,
        ]);
      }
      shown[language] = rows;
    }
    writeReference('dialogs_editing', {'shown': shown}, inputs: inputs);
  });
}
