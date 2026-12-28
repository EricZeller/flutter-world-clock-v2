# Parity checklist

Everything the Flutter app (World Clock v2, `de.ericz.worldclockv2`, 1.14.1+41) does on Android and the native app has to do as well. The Dart code and its tests are the specification. Written at commit `2de90ab`; line numbers refer to it.

## How to use

- One row is one thing to check: 405 rows in 27 tables. IDs are stable; never renumber them, add new ones at the end of a table.
- **T**: the Kotlin test named in the row is green. **E**: seen working on the emulator. A row is done when both boxes are ticked.
- A "–" in place of a box means there is nothing to tick: the row describes code that the shipped app cannot reach, or something that only Flutter has. "Not seen on the emulator" in the column "Kotlin test" says why E is still open or what it stands on instead.
- Rows marked with \* have no UI of their own. They only need the test; tick E together with T.
- "none" in the column "Dart test" means the Dart tests do not cover the row; it needs a new Kotlin test or, for pure looks, a screenshot comparison.
- The column "Dart test" lists the tests that touch a row; often they check only part of it. Tick T only when the Kotlin test covers the whole text of the row.
- Fill in the column "Kotlin test" when the test exists. Tick the ported Dart tests in the test catalogue as well.
- Paths are relative to the root of the checkout; the Kotlin files without a path are in `android/app/src/main/kotlin/de/ericz/worldclockv2/`. "plugin" means the source of a package under `~/.pub-cache`. Tests are named `file:line “name”`, with long names cut.
- **[standalone]** marks code that the shipped app cannot reach (see START-04).
- Sizes are dp, font sizes sp; colors are roles of the Material 3 color scheme; icons are names of Flutter's `Icons.*`; words in backticks such as `keepOneCity` are message keys of `lib/l10n/app_en.arb`. Percentages of a color are its alpha.
- After a loss of context: read Status, Decisions and Deviations first, then the open rows.

## Status

2026-12-28, in progress. Done and tested against values from the real Dart code: time zones, times, sun, search, sorting, place names, weather, backup, preferences, repository, widget data and sync, colors, typography, geometry and drawing of the map. A first update test Flutter → native on Android 14 passed (all data kept, both widgets keep running, taps open the right city). Being written: the screens. After that: shell, comparison of the screens, update tests from the released 1.14.1 and from 2de90ab with the release build.

## Decisions

By the owner:

- Weather servers need `https://`; the Flutter app also takes `http://`. A stored `http://` server stays stored but is not asked, so the weather is offline until it is changed. A backup that names one gets the default server.
- The four permissions that came with WorkManager are gone: `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`.
- `aboutDescription` calls the app an Android app instead of a Flutter app, in all five languages. The ARB files stay as they are.
- Version 2.0.0, code 42.
- The open pull requests 82 to 84 are part of this port (it matches 2de90ab); 85 and 86 follow as branches of their own on top.

For the port:

- Only what the shipped app can reach is ported: the variants of the pages for `embedded: false` and the routes `/settings` and `/location` are not (rows marked **[standalone]**).
- No navigation library: `ui/PageHost.kt` keeps the tabs composed below About, the widget settings and the city of a tapped widget, as Flutter's navigator does. A library would drop their state.
- Data of the Flutter app are packaged from `../assets`; texts, names, icons and the land mask are generated from its sources and committed, see `docs/RELEASE.md`.
- The layout runs from left to right in every device language, as in the Flutter app, which is English on a device in Arabic or Hebrew.
- The font comes as static cuts (400, 500, 700) with the outlines of the variable font, whose default is weight 300 and which Android before 8 cannot vary. It draws 500 and 600 alike.
- Dates and weekdays come from the Dart package `intl`, not from Android, whose names differ between versions. Times have `AM`/`PM` in every language.
- Cities with the same offset or time zone keep the order of the list when sorted by them; in Dart that order is undefined.
- Requests carry the user agent `WorldClock`. Android's own would tell the server the model and build of the phone; the Flutter app sent the version of Dart.
- Weather requests use the proxy set on the device, as Android does by itself; the Flutter app ignored it.
- A preference of another type than expected counts as missing; the Flutter app would not start with one.
- The names on the map are drawn in the font of the system and do not grow with its font size, as in the Flutter app, whose painter names no font.
- Before Android 15 the navigation bar is black with light buttons, as in the Flutter app.
- Release builds are not obfuscated, see `docs/STORES.md`.

## Deviations and findings

What the native app does in another way than the Flutter app. Nothing of it was asked for; each entry is either how Android or Compose works or a fault that was not worth copying. Faults of the original that were kept are in the last table of this file.

### Behaviour

- Beside the rail the Flutter app takes the room of the keyboard twice: on a phone in landscape nothing is left of the city list while searching (BUG-25). This fault was not copied. Pull request 85 fixes it in the Flutter app.
- After an edit of a custom city the Flutter map can keep the old marker, because the list was changed in place (BUG-16). The native map draws the new one.
- Back closes an open country or time zone menu first and the dialog after that; in the Flutter app one Back closes the whole dialog. Escape closes the menu first in both.
- Where the keyboard leaves little room, the native dialog for a custom city scrolls the text of the field into view once the keyboard is up. In the Flutter app it stays half covered until something is typed, and that first letter then closes the open menu.
- The weather on the page follows the time once a minute: after sunset the sun of a clear sky becomes a moon within a minute, and at midnight sun times and moon phase change. The Flutter app draws them anew only with the next request, up to 15 minutes later.
- A redirect from `https://` to `http://` is not followed and counts as an error of the server, because the app loads nothing without encryption.
- Without a browser the menu of the clocks does nothing. The Flutter app then shows the website in a page of its own. The links of the About page do nothing in both.
- A finger that slides over a row and is lifted on it counts as a tap, as everywhere on Android; in the Flutter app it does not.
- When rows of the city list above the ones in sight come or go, the Flutter list keeps the distance scrolled and the native one the number of rows scrolled away. The two differ only if those rows are not equally high.
- A favorite held over the end of the list scrolls it; in the Flutter app this goes on while the dropped row settles (250 ms), natively it stops when the finger is lifted.
- When the dialog for a name opens, the Flutter app shows the round handle below the caret at once, the native app only after a tap on the text.
- The land with the time of a city tapped on the map is colored a moment after the marker is highlighted; in the Flutter app both come in the same frame.
- A new size of the map stops a fling that is still running. Two fingers on a touchpad that hardly move do nothing on the map; in the Flutter app they count as a tap. (Both found by reading, not tried in the Flutter app.)
- If a backup is saved under a name that exists, Android itself numbers the new file; in the Flutter app the file dialog plugin did.
- Before Android 10 the import offers all files, because Android does not know the type of JSON there.
- The home screen widgets are updated as soon as their data are written, the Flutter app waits 100 ms. When the theme changes they are updated once with the final colors, in the Flutter app with every frame of the 200 ms fade.
- Closing the quick settings counts as a return to the app, so a lost connection is tried again at once. While a sheet, dialog or menu is open, the native app notices that only when it is closed, the Flutter app at once.
- Pull to refresh asks the server when the finger is lifted, the Flutter app 150 ms later.
- When a menu or a dialog closes, the Flutter app opens the keyboard again if a field was used before; natively it stays closed until the field is tapped.
- On Android 9 the Enter key of a connected keyboard does nothing in a text field, while the check mark of the keyboard on the screen works. In the Flutter app both do. (Seen with Gboard 7.1; on Android 14 and 17 the key works.)
- The search also lower-cases the capitals of scripts that Unicode got after version 5.1, such as Cherokee. A search text of nothing but a byte order mark or a next line character finds nothing; for Dart it is blank and lists all cities.
- A backup, a cached report or an answer whose JSON is nested deeper than a few hundred levels counts as broken; Dart reads it. No real file is nested like that.
- The plugin of the Flutter app refuses to store a text that starts with one of its marks for doubles, lists and big integers; the native app stores it, and it counts as missing when it is read. The app has no such text to store.

- On Android 7 to 14 in landscape the window counts as wider than in the Flutter app, which did not reach behind a cutout there, nor behind a navigation bar at the side before Android 10. Phones whose width is just below 600 or 840 dp without that part show the rail or the list beside the city, as every phone does from Android 15 on.
- A mouse over a button shows no tooltip. A tap on an open tooltip does nothing; in the Flutter app it closes it and reaches what is below.

### Screen readers

- The Flutter map is one element without a name, and a tap on it counts for the middle of the whole map: at zoom 1 it always taps Ouagadougou. The native map has no element.
- The items of the bar and the rail are announced as tabs with their position ("tab, 2 of 3"); in the Flutter app those of the bar are buttons.
- The names Dialog, Popup menu and Scrim, which Flutter gives to the sheet, to menus and to the dark area beside them, are missing; the native app has no texts for them.
- A row whose text lies completely behind the tab bar is read without its name ("checked, Check box") until it is scrolled up a little, because Compose leaves out what is covered. In the Flutter app the row itself has the text.
- The menu of a custom city (Edit, Delete) is an element of its own; in the Flutter app the row swallows it, so a screen reader cannot open it. The rows for theme and color are two elements each, in the Flutter app one. The titles of the pages are headings.

### Looks

- Compose begins texts and boxes at whole pixels and gives each line of text a whole number of pixels, Flutter does not. Rows of the city list can be a pixel higher, and at a density like 2.625 what is further down can be away from its place in the Flutter app: up to 3 dp at the end of the settings, up to 2.7 dp along a row of chips in the forecast, up to 1.1 dp in dialogs.
- A word that is longer than its line starts on a line of its own, as everywhere on Android; Flutter starts it behind the word before. This needs a narrow phone with very large fonts. Titles of list tiles and names of cities break after a hyphen, as in the Flutter app; in other texts, such as the German sort menu with large letters, a word with a hyphen moves to the next line as a whole.
- On a screen 320 dp wide with a text scale of 1.3, the French "Aujourd'hui" in the forecast takes two lines instead of three.
- What is pressed has the grey of the splash of the Flutter app, which lays a second grey over it while the finger stays; in the light theme that is about 8 of 255 darker. Holding the switch of a setting highlights the whole tile only in the Flutter app. On the rail the wave in the primary color stays as long as the finger, in the Flutter app 0.6 seconds.
- Before Android 12 the end of a list glows, as everywhere on those versions; the Flutter app stretches it on all.
- Before Android 15 the menus for theme and color are laid out without the navigation bar and a cutout at the side: in landscape beside a cutout they open a little too far to the left (calculated, not seen).
- The indicator of pull to refresh is that of Material for Compose with the colors and the movement of Flutter: 40 instead of 41 dp, and its arrow is drawn a little differently.

## App start, theme and colors

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| START-01 | Before the first frame the app loads the bundled time zone database, turns on edge-to-edge, loads all settings, reads a widget configuration request and the city of a widget tap. No default theme or value ever flashes. | lib/main.dart:11-38 | none |  | [ ] | [ ] |
| START-02 | Started with `APPWIDGET_CONFIGURE` and a valid widget ID, the app shows only the widget city picker as its root (no tabs). Otherwise it shows the shell. | lib/app.dart:54-57, lib/services/home_widget_service.dart:125-132 | none |  | [ ] | [ ] |
| START-03 | Started by a widget tap, the app opens that city at once and stores its index. Berlin is only requested as well because the widgets need the first favorite. | lib/main.dart:21, lib/app.dart:28,60, lib/pages/app_shell.dart:50 | widget_tap_test:78 “which starts the app” |  | [ ] | [ ] |
| START-04 | Routes: `/home`, `/about`, `/settings`, `/widget_settings`, `/location`. In the shipped UI only `/about` (home menu) and `/widget_settings` (Settings) are ever pushed: the shell always passes `embedded: true`, so the standalone variants of Home, Cities and Settings are unreachable. Rows about them are tagged **[standalone]**; port them only if a test needs them. | lib/app.dart:58-65, lib/pages/app_shell.dart:163-191 | none |  | [ ] | [ ] |
| START-05 | If the app was ended while the save dialog of an export was open, the first start after it shows an info dialog once: title `backupExport`, text `backupExportInterrupted`, button `OK`. | lib/pages/app_shell.dart:84-88, lib/services/backup_service.dart:87-95 | app_shell_test:859 “tells once that the last export was …” |  | [ ] | [ ] |
| START-06 | The name in the recent apps list is `World clock` (`MaterialApp.title`), while the launcher label is `World Clock v2`. Unsure whether current Android launchers show it. | lib/app.dart:48 | none |  | [ ] | [ ] |
| THEME-01 | On Android 12+ (API 31) the colors are the Material You colors of the device, unless "Custom Material color" is on. dynamic_color 1.9.0 reads the five tonal palettes `system_accent1/2/3`, `system_neutral1/2`, maps them with material_color_utilities `Scheme.lightFromCorePalette`/`darkFromCorePalette`, and takes the newer roles (`surfaceContainer*`, ...) from `ColorScheme.fromSeed(primary)`. Compose's `dynamicLightColorScheme` can differ slightly in these roles; compare on a screenshot. | lib/theme/app_theme.dart:33-44, lib/app.dart:36-44 | none |  | [ ] | [ ] |
| THEME-02 | Without dynamic colors (below API 31) or with the custom color on, the scheme is `ColorScheme.fromSeed(seedColor)` (default variant, tonal spot). The seed is the stored `customColor`, indigo `#3F51B5` by default, also while the custom color switch is off. | lib/theme/app_theme.dart:42-43, lib/services/settings_provider.dart:58,112 | none |  | [ ] | [ ] |
| THEME-03 | In both cases `error`, `onError`, `errorContainer`, `onErrorContainer` are harmonized with `primary` (`Blend.harmonize`). | lib/theme/app_theme.dart:40,43 | none |  | [ ] | [ ] |
| THEME-04 | Theme mode System, Dark or Light applies at once without a restart; every other setting as well. | lib/app.dart:53, lib/services/settings_provider.dart:125 | settings_page_test:56 “theme mode can be changed without …” |  | [ ] | [ ] |
| THEME-05 | All text uses Red Hat Display (variable `wght` font, one file for normal and italic). Pacifico is used for: city name on the clock page (55), title of the forecast sheet (28), app bar titles of Cities, Settings and the widget city picker (24), headings of About (24), city name in the widget preview (28/20) and in the Android widget bitmap. | lib/theme/app_theme.dart:28-29, lib/pages/home/city_clock.dart:28-32, lib/pages/home/forecast_sheet.dart:72-76 | none |  | [ ] | [ ] |
| THEME-06 | 19 seed colors in this order (index = stored `colorIndex`): red F44336, pink E91E63, purple 9C27B0, deepPurple 673AB7, indigo 3F51B5 (4, default), blue 2196F3, lightBlue 03A9F4, cyan 00BCD4, teal 009688, green 4CAF50, lightGreen 8BC34A, lime CDDC39, yellow FFEB3B, amber FFC107, orange FF9800, deepOrange FF5722, brown 795548, grey 9E9E9E, blueGrey 607D8B. | lib/theme/app_theme.dart:5-25 | settings_provider_test:110 “stored values survive a reload” |  | [ ] | [ ] |
| THEME-07 | Backgrounds: Home and the widget city page `primaryContainer` with `onPrimaryContainer` text; Cities, Settings and the picker `surfaceContainer` with a `primaryContainer` app bar; About `secondaryContainer`; widget settings the default surface. | lib/pages/home/home_page.dart:212,233, lib/pages/location/location_page.dart:416,429, lib/pages/settings/settings_page.dart:221,233, lib/pages/about.dart:50,61, lib/pages/widget_settings.dart:38 | none |  | [ ] | [ ] |
| THEME-08 | Edge-to-edge on every Android version: content draws behind status and navigation bar; status bar icons follow the brightness of the app bar color. | lib/main.dart:14 | none |  | [ ] | [ ] |

## Navigation shell

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| SHELL-01 | Three tabs in this order: Clocks (`schedule_outlined`/`schedule`), Cities (`public_outlined`/`public`), Settings (`settings_outlined`/`settings`), labels `navClocks`, `navCities`, `navSettings`. The app starts on Clocks; the tab is not stored. | lib/pages/app_shell.dart:39,226-242,283-299 | app_shell_test:82 “shows FloatingTabBar without …” |  | [ ] | [ ] |
| SHELL-02 | Window width below 600 dp: floating bar at the bottom. From 600 dp: navigation rail on the left, no bar. Changes live with the window. | lib/pages/app_shell.dart:37,157,196,260 | app_shell_test:82 “shows FloatingTabBar without …”<br>app_shell_test:143 “shows FloatingTabBar at 400x840 and …”<br>app_shell_test:375 “shows NavigationRail, HomePage …” |  | [ ] | [ ] |
| SHELL-03 | Floating bar: inside the safe area, outer padding 20 left and right, 12 bottom; centered, max width 420, min height 64; stadium shape, elevation 4, shadow `shadow` at 25 %, color `surfaceContainerHigh`, border `outlineVariant` at 50 %; inner padding 8 x 6; the three items share the width. | lib/widgets/floating_tab_bar.dart:36-75 | none |  | [ ] | [ ] |
| SHELL-04 | Bar item: icon 22 dp, gap 2, label `labelSmall`; padding 4 x 6; selected: background `secondaryContainer`, radius 24, filled icon, `onSecondaryContainer`, weight 700; else transparent, outlined icon, `onSurfaceVariant`, weight 500. The change animates 220 ms ease-out-cubic. Ripple in stadium shape. | lib/widgets/floating_tab_bar.dart:103-147 | none |  | [ ] | [ ] |
| SHELL-05 | Bar labels scale with the system font only up to 1.3 and shrink further if they are still too long; one line. | lib/widgets/floating_tab_bar.dart:127-143 | app_shell_test:164 “fits cleanly on a narrow 360 dp phone …”<br>app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| SHELL-06 | Rail: labels always shown, background `surfaceContainerLow`, indicator `secondaryContainer`, label `labelMedium` (selected 700, `onSurface`; else `onSurfaceVariant`), scrolls if too high; a 1 dp divider `outlineVariant` at 30 % separates it from the page. | lib/pages/app_shell.dart:200-248 | app_shell_test:375 “shows NavigationRail, HomePage …”<br>app_shell_test:1014 “the rail fits above the keyboard of a …” |  | [ ] | [ ] |
| SHELL-07 | Tapping a tab gives a selection haptic (`CLOCK_TICK`), also when it is already selected; tapping the selected tab does nothing else. | lib/pages/app_shell.dart:104,203-206, lib/widgets/floating_tab_bar.dart:63-66 | none |  | [ ] | [ ] |
| SHELL-08 | Cities and Settings are only built when first opened; afterwards every tab stays alive with its state (search text, scroll position, chosen sort, typed server). | lib/pages/app_shell.dart:41-42,142-151,159-193 | app_shell_test:207 “pauses TickerMode for hidden tabs and …” |  | [ ] | [ ] |
| SHELL-09 | A hidden tab pauses: its clocks, the sun timer of the map and its animations stand still; it shows the current time at once when it returns. | lib/pages/app_shell.dart:144-145 | app_shell_test:207 “pauses TickerMode for hidden tabs and …”<br>second_ticker_test:26 “pauses while tickers are off and shows …” |  | [ ] | [ ] |
| SHELL-10 | System back: in Cities or Settings it returns to Clocks; on Clocks it leaves the app. | lib/pages/app_shell.dart:304-308 | app_shell_test:316 “PopScope disables pop on …” |  | [ ] | [ ] |
| SHELL-11 | Unsaved server guard: while the server field differs from the stored server, neither a tab tap nor back leaves Settings; the info dialog `unsavedChanges` / `saveChangesPrompt` appears instead. After saving or resetting, leaving works. | lib/pages/app_shell.dart:103-106, lib/pages/settings/settings_page.dart:85-90 | app_shell_test:819 “an unsaved server keeps the Settings …”<br>widget_tap_test:136 “but does not throw away what is being …” |  | [ ] | [ ] |
| SHELL-12 | While the soft keyboard is open the floating bar is removed and the buttons of the page sit directly above the keyboard; the bar returns when it closes. | lib/pages/app_shell.dart:261-280 | app_shell_test:269 “hides FloatingTabBar and drops FAB …” |  | [ ] | [ ] |
| SHELL-13 | Each tab has its own snack bar host: a message appears above the floating bar, moves the buttons of its page up and is not visible in another tab. | lib/pages/app_shell.dart:140-151,265-277 | app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| SHELL-14 | Pages draw behind the floating bar; its whole height counts as their bottom inset, so dots, buttons, snack bars and the end of lists stay above it. Tested with text scale 1.0 and 2.0 and system bars of 0, 24 and 48 dp. | lib/pages/app_shell.dart:262-277 | app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| SHELL-15 | Phone in landscape with open keyboard (800 x 360, inset 220): the rail scrolls, nothing overflows. | lib/pages/app_shell.dart:201 | app_shell_test:1014 “the rail fits above the keyboard of a …” |  | [ ] | [ ] |
| SHELL-16 | A display cutout on the left is applied once, by the rail; the page beside it gets no left inset. | lib/pages/app_shell.dart:249-256 | app_shell_test:1023 “a cutout moves the pages beside the …” |  | [ ] | [ ] |
| SHELL-17 | Editing favorites does not reload Clocks at once. The reload (and the widget sync with it) happens when Clocks is shown again or the app is left (`inactive`); if saving finishes after Clocks is already shown, right then. | lib/pages/app_shell.dart:44-46,68,112-129 | app_shell_test:175 “adding a favorite on Cities tab updates …”<br>app_shell_test:561 “leaving the app from the Cities tab …”<br>app_shell_test:625 “editing the favorites costs none” |  | [ ] | [ ] |
| SHELL-18 | Leaving Settings triggers one widget sync (unit, clock format, server) without a weather request of its own. | lib/pages/app_shell.dart:47,110, lib/pages/home/home_page.dart:75-79 | app_shell_test:749 “leaving Settings costs none and updates …” |  | [ ] | [ ] |
| SHELL-19 | After a restored backup Clocks and Cities start anew (search cleared, stored index opened, all favorites listed) and the widgets are updated without leaving Settings first. | lib/pages/app_shell.dart:53-55,166,176,187-189 | app_shell_test:533 “is the one of a restored backup” |  | [ ] | [ ] |
| SHELL-20 | A widget tap while the app runs: closes pages and sheets above the shell, selects Clocks and shows the city. It is ignored while a dialog or menu is open in Cities, and stopped by the unsaved server guard in Settings. | lib/pages/app_shell.dart:90-101 | widget_tap_test:87 “while the app shows another city”<br>widget_tap_test:100 “from the overview, another tab and an …”<br>widget_tap_test:136 “but does not throw away what is being …” |  | [ ] | [ ] |
| SHELL-21 | A tap on the status bar scrolls only the shown tab to the top. iOS only; Android has no such gesture, so nothing to port. What stays relevant: each tab keeps its own scroll position. | lib/pages/app_shell.dart:131-138,309-315 | app_shell_test:919 “$name: a tap on the status bar scrolls …” |  | [ ] | [ ] |
| SHELL-22 | Everything fits at 360 dp and 400 dp width without overflow; also check 320 dp. | lib/widgets/floating_tab_bar.dart | app_shell_test:143 “shows FloatingTabBar at 400x840 and …”<br>app_shell_test:164 “fits cleanly on a narrow 360 dp phone …” |  | [ ] | [ ] |

## Home: pager, overview, city page

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| HOME-01 | App bar: centered `appTitle`, `primaryContainer`; left a button that toggles the overview (`view_agenda_outlined`, tooltip `showOverview`; in the overview `view_carousel_outlined`, tooltip `showSingleCity`), light haptic; right the menu (`more_vert`). | lib/pages/home/home_page.dart:213-237 | home_page_test:660 “the overview lists all cities and opens …”<br>home_page_test:691 “opens the overview when it was shown …” |  | [ ] | [ ] |
| HOME-02 | Menu entries with icon and text: About (`info`), Source Code (`code`), Report a bug (`bug_report`). Light haptic on selection. **[standalone]** also Settings and Manage cities on top. | lib/pages/home/home_menu.dart:24-61 | none |  | [ ] | [ ] |
| HOME-03 | Source Code opens `https://github.com/EricZeller/flutter-world-clock-v2`, Report a bug `.../issues`. The default launch mode of url_launcher opens https links in a Custom Tab (unlike About, which uses the external browser). | lib/pages/home/home_menu.dart:16-19,34-37,63-67 | none |  | [ ] | [ ] |
| HOME-04 | Until the favorites are loaded the body is empty; nothing is pushed to the widgets before. | lib/pages/home/home_page.dart:47,141,240-241 | home_page_test:302 “only receives the stored city, never …” |  | [ ] | [ ] |
| HOME-05 | Fresh install: one page with Berlin and its weather, no dots. | lib/services/city_repository.dart:143, lib/models/city.dart:38 | home_page_test:27 “shows Berlin and its weather when …” |  | [ ] | [ ] |
| HOME-06 | Below 840 dp: one page per favorite, swipe left and right. The shown index is stored on every change. | lib/pages/home/home_page.dart:148-151,299-319 | home_page_test:641 “swiping shows the next city and loads …” |  | [ ] | [ ] |
| HOME-07 | The app opens the city shown last (`currentCityIndex`, clamped to the list). | lib/pages/home/home_page.dart:97-119 | home_page_test:712 “opens the city shown last” |  | [ ] | [ ] |
| HOME-08 | After the list changed the page stays on the same city if it is still a favorite, otherwise on the clamped stored index; a changed index is stored. | lib/pages/home/home_page.dart:105-119 | home_page_test:733 “keeps showing the same city after the …”<br>home_page_test:781 “remembers the shown city after it moved …”<br>app_shell_test:517 “stays when a city before it is removed” |  | [ ] | [ ] |
| HOME-09 | Page dots only with more than one favorite and not in the overview: 8 dp circles, 4 dp margin on both sides, the active one 18 dp wide, radius 4, `primary` (inactive 35 %), 200 ms animation, centered. | lib/pages/home/home_page.dart:209,335-344,401-447 | home_page_test:641 “swiping shows the next city and loads …”<br>home_page_test:629 “migrates the single city of older …” |  | [ ] | [ ] |
| HOME-10 | If `count * 16 + 10` exceeds the width, the text `3 / 40` (`labelLarge`, `primary`, centered) replaces the dots (540 dp: dots up to 33 cities). | lib/pages/home/home_page.dart:408-427 | home_page_test:749 “shows the position as text when the …” |  | [ ] | [ ] |
| HOME-11 | The dots have their own strip below the pages (12 dp above, inset of the bar + 16 below; 28 **[standalone]**), never over the text. | lib/pages/home/home_page.dart:335-344 | app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| HOME-12 | The shown city stays the same when the layout changes between phone, rail and split view. | lib/pages/home/home_page.dart:51-52,156-159,363-399 | app_shell_test:489 “stays when the layout changes” |  | [ ] | [ ] |
| HOME-13 | The overview replaces the pager with a list of all favorites. The choice is stored (`homeOverview`) and used at the next start. The pages stay alive behind it (weather stays current) but stand still and take no focus. | lib/pages/home/home_page.dart:288-332 | home_page_test:660 “the overview lists all cities and opens …”<br>home_page_test:691 “opens the overview when it was shown …” |  | [ ] | [ ] |
| HOME-14 | The overview downloads no weather of its own. | lib/pages/home/home_page.dart:323-331 | home_page_test:660 “the overview lists all cities and opens …” |  | [ ] | [ ] |
| HOME-15 | Tapping a city in the overview shows its page and turns the overview off; light haptic. | lib/pages/home/home_page.dart:154-165 | home_page_test:660 “the overview lists all cities and opens …”<br>favorites_overview_test:181 “tapping a city selects it” |  | [ ] | [ ] |
| HOME-16 | Overview row: flag (40 dp wide, `star_rounded` without a flag), 16 gap, name 20 bold one line with ellipsis, below `<day> · <difference>`, right the day/night icon 20 dp and the time 24; padding 16 x 10; max width 600 centered. | lib/pages/home/favorites_overview.dart:89-141,147-221 | favorites_overview_test:49 “lists the cities with time and …” |  | [ ] | [ ] |
| HOME-17 | Day label compares the date in the city with the device date: `yesterday`, `today`, `tomorrow`; two days apart (Pago Pago/Kiritimati) the weekday name in the app language. The difference may be `+25:00`. | lib/pages/home/favorites_overview.dart:36-51 | favorites_overview_test:81 “says when it is another day in the city”<br>favorites_overview_test:100 “names the weekday of a city two days …” |  | [ ] | [ ] |
| HOME-18 | Icon by the sun at the city: `light_mode_outlined` day, `wb_twilight_outlined` twilight, `dark_mode_outlined` night; none for a custom city without coordinates in a zone missing from the coordinate table. | lib/pages/home/favorites_overview.dart:53-65 | favorites_overview_test:118 “shows day and night”<br>favorites_overview_test:129 “shows no sun for a city of unknown …” |  | [ ] | [ ] |
| HOME-19 | Overview times follow the 24-hour and "show seconds: world clock" settings and tick every second. | lib/pages/home/favorites_overview.dart:74-75,202-208 | favorites_overview_test:72 “uses the clock format of the settings” |  | [ ] | [ ] |
| HOME-20 | Icon and time together take at most 42 % of the row and shrink instead of pushing the name away (320 dp, text scale 1.3, `06:00:00 AM`). | lib/pages/home/favorites_overview.dart:189-217 | favorites_overview_test:156 “long names and long times fit on a …” |  | [ ] | [ ] |
| HOME-21 | Names and day labels in the app language; an own name comes first. | lib/pages/home/favorites_overview.dart:172, lib/utils/place_names.dart:38 | favorites_overview_test:148 “shows names and days in the app language” |  | [ ] | [ ] |
| HOME-22 | Overview list padding: 8 top, bar inset + 32 bottom on compact screens; 8 and 96 otherwise. | lib/pages/home/home_page.dart:327-330, lib/pages/home/favorites_overview.dart:80 | none |  | [ ] | [ ] |
| HOME-23 | From 840 dp: list of all favorites on the left (340 dp, padding 8 top, 24 bottom), 1 dp divider `outlineVariant` 40 %, city page on the right (max 600, centered). No overview button; `homeOverview` is ignored. | lib/pages/home/home_page.dart:205,242-282 | app_shell_test:375 “shows NavigationRail, HomePage …” |  | [ ] | [ ] |
| HOME-24 | Split view row: selected city `primary` background, `onPrimary` text, radius 16, outer padding 8 x 2, inner 12 x 10. A tap shows the city on the right, light haptic, stores the index. | lib/pages/home/favorites_overview.dart:84-122, lib/pages/home/home_page.dart:247-251 | app_shell_test:375 “shows NavigationRail, HomePage …” |  | [ ] | [ ] |
| HOME-25 | City page, scrollable, from top: 40, clock block, 12, weather, 24, local time section, bottom space (16 with dots; bar inset + 24 without; 32 in split view and on the widget city page). | lib/pages/home/city_page.dart:224-269, lib/pages/home/home_page.dart:276,313-317 | none |  | [ ] | [ ] |
| HOME-26 | City name: Pacifico 55, `onPrimaryContainer`, side padding 8, shrinks to fit one line; own name, else name in the app language. | lib/pages/home/city_clock.dart:22-35 | home_page_test:41 “shows the stored city” |  | [ ] | [ ] |
| HOME-27 | Line below the name only with "more info": 18, letter spacing 2, shrinks to fit: `[city name if it has an own name, ]country, UTC+02:00` (current offset; empty parts left out). 30 dp above it. | lib/pages/home/city_clock.dart:36-48, lib/utils/place_names.dart:52-59 | home_page_test:27 “shows Berlin and its weather when …”<br>home_page_test:41 “shows the stored city”<br>home_page_test:55 “shows the country in the app language”<br>home_page_test:110 “hides extra info when disabled” |  | [ ] | [ ] |
| HOME-28 | Large clock: 80, in a box 120 high, shrinks to the width; follows 24-hour and "show seconds: world clock"; changes in sync with the device second. | lib/pages/home/city_clock.dart:49-64, lib/widgets/second_ticker.dart:31-39 | second_ticker_test:6 “rebuilds once per second until disposed” |  | [ ] | [ ] |
| HOME-29 | City of a tapped widget that is no favorite: a page of its own above the shell with app bar (title `appTitle`, back button), one city page, max width 600, no dots, bottom 32. Favorites stay unchanged. A second tap replaces it instead of stacking. | lib/pages/home/widget_city_page.dart:8-49, lib/pages/home/home_page.dart:121-133 | widget_tap_test:121 “on a page of its own if it is no …” |  | [ ] | [ ] |
| HOME-30 | A widget tap on a favorite turns the overview off and shows its page, also when the same city is tapped twice. | lib/pages/home/home_page.dart:102-122,136-138 | widget_tap_test:87 “while the app shows another city”<br>widget_tap_test:100 “from the overview, another tab and an …” |  | [ ] | [ ] |
| HOME-31 | **[standalone]** settings button (`settings`, primary) and "Manage cities" button (`edit_location_alt_outlined`, bold, 20 above); returning from Settings refreshes the weather. | lib/pages/home/home_page.dart:167-179,348-358, lib/pages/home/city_page.dart:244-264 | home_page_test:282 “reloads the weather after returning …” |  | [ ] | [ ] |
| HOME-32 | The home widgets are synced: after the favorites are loaded, when the theme or language changes, on resume, when Settings was left, after every weather answer. Not for a window resize, the keyboard, a tab change or the overview toggle. | lib/pages/home/home_page.dart:62-87,120,140-146,181-195 | app_shell_test:642 “resizing the window or the keyboard …”<br>home_page_test:356 “a city chosen in the background gets …” |  | [ ] | [ ] |

## Home: weather section

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| WXUI-01 | Weather line, 20, shrinks to fit: `<symbol> <description> <signed temperature>`, e.g. `☁️ Cloudy +20°C`, `+68°F`; `expand_more_rounded` in `primary` 6 dp behind it. Padding 16 outside, 16 x 8 inside, stadium ripple. | lib/pages/home/weather_section.dart:41-91, lib/models/weather.dart:5-12,58-60 | home_page_test:27 “shows Berlin and its weather when …”<br>home_page_test:121 “uses Fahrenheit and 12h times when …”<br>weather_test:210 “matches the wttr.in one-line format” |  | [ ] | [ ] |
| WXUI-02 | State loading: `weatherLoading` (`🛰️ Loading...`), not tappable, no arrow. | lib/utils/weather_status.dart:10, lib/pages/home/weather_section.dart:62 | home_page_test:146 “shows a loading text until weather …” |  | [ ] | [ ] |
| WXUI-03 | State offline without a cached report: `connectionError` (`🛜 Connection error`), not tappable. | lib/utils/weather_status.dart:12 | home_page_test:185 “shows a connection error without cached …”<br>home_page_test:271 “weather is not tappable before it loaded” |  | [ ] | [ ] |
| WXUI-04 | State server error or unreadable answer without a cached report: `apiError` (`🛜 Couldn't connect to API`), not tappable. | lib/utils/weather_status.dart:11 | home_page_test:194 “shows an API error when wttr.in rejects …” |  | [ ] | [ ] |
| WXUI-05 | State failure with a cached report (offline or server error): the old report, tappable, and below it `cloud_off_rounded` 14 and `lastUpdated <time>` 13, both at 70 %. | lib/pages/home/weather_section.dart:92-109 | home_page_test:170 “shows outdated cached weather while …” |  | [ ] | [ ] |
| WXUI-06 | The time of the last update has a date in front if it was not today: `Oct 1, 09:30`, `1. Okt., 09:30`. | lib/utils/time_utils.dart:82-95 | time_utils_test:105 “shows only the time for today”<br>time_utils_test:118 “adds the date for older updates” |  | [ ] | [ ] |
| WXUI-07 | With "more info": chips for sunrise/sunset (if `showSunTimes` and the position is known) and moon phase (if `showMoonPhase` and today's phase is known), centered, 8 spacing, padding 16/10/16/0. No chips without more info. | lib/pages/home/weather_section.dart:44-50,110-129 | home_page_test:64 “shows sunrise and sunset with the extra …”<br>home_page_test:110 “hides extra info when disabled” |  | [ ] | [ ] |
| WXUI-08 | Sun chip of a bundled city works without any connection. A custom city has it only once a report tells where the weather is. | lib/utils/city_sun.dart:6-23 | home_page_test:73 “shows sunrise and sunset without a …”<br>sun_test:146 “of a custom city is that of the place …” |  | [ ] | [ ] |
| WXUI-09 | Sun chip texts: `07:11 – 18:39` (en dash with spaces, icon `wb_twilight_rounded`, tooltip `chipSunTimes`); only sunrise: `07:11`, tooltip `sunrise`; only sunset: icon `nights_stay_rounded`, tooltip `sunset`; none: `polarDay` (`wb_sunny_rounded`) or `polarNight` (`nights_stay_rounded`). Rounded to the nearest minute; clock format of the app without seconds. | lib/widgets/sun_times_chip.dart:19-55 | sun_times_chip_test:34 “shows both times as one span”<br>sun_times_chip_test:41 “follows the clock format”<br>sun_times_chip_test:48 “says which time it is when the other is …”<br>sun_times_chip_test:61 “says that it is polar day or night” |  | [ ] | [ ] |
| WXUI-10 | Moon chip: emoji and `Last quarter · 53%`, tooltip `moonPhase`; without illumination only the name; missing or unknown phase: no chip. | lib/pages/home/weather_section.dart:120-127, lib/utils/weather_labels.dart:16-30 | home_page_test:64 “shows sunrise and sunset with the extra …”<br>home_page_test:92 “shows the moon phase in the app language”<br>home_page_test:99 “hides the moon phase when wttr.in does …” |  | [ ] | [ ] |
| WXUI-11 | Info chip: background `onPrimaryContainer` 8 %, radius 8, padding 12 x 6, icon 18 `primary` (scales with the text) or emoji 14, gap 8, text `labelLarge` `onPrimaryContainer`; long labels wrap; the tooltip appears on tap. | lib/widgets/info_chip.dart:5-66 | info_chip_test:6 “a long label wraps instead of …” |  | [ ] | [ ] |
| WXUI-12 | Tapping the weather (light haptic) opens the forecast sheet with the shown report. | lib/pages/home/weather_section.dart:62-67, lib/pages/home/city_page.dart:209-218 | home_page_test:219 “tapping the weather opens the forecast” |  | [ ] | [ ] |
| WXUI-13 | Pull to refresh works on the whole city page, also when it is shorter than the screen; the indicator stays until the answer. | lib/pages/home/city_page.dart:224-227 | home_page_test:203 “recovers when the connection comes back”<br>home_page_test:519 “pulling down asks a server again that …” |  | [ ] | [ ] |

## Home: when the weather is requested

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| RFSH-01 | A page first shows the cached report of its request (server, place, language) and downloads only if that is at least 15 minutes old or missing. | lib/pages/home/city_page.dart:141-167, lib/services/weather_service.dart:52-53 | home_page_test:158 “shows recent cached weather without …”<br>home_page_test:170 “shows outdated cached weather while …” |  | [ ] | [ ] |
| RFSH-02 | Every 15 s the shown page checks whether its weather is due; no other page and no hidden tab does. | lib/pages/home/city_page.dart:68-72 | home_page_test:563 “returning to the app during a retry …”<br>app_shell_test:680 “$name: due weather waits until Clocks …” |  | [ ] | [ ] |
| RFSH-03 | Due means: no attempt yet; or 15 min since the last attempt; or 2 min after a connection failure. Within 2 min after a server error of the same request it is never due. After a server error a page that stays open waits the 15 min (see suspected bugs). | lib/pages/home/city_page.dart:130-139 | home_page_test:582 “returning to the app retries at once, …”<br>app_shell_test:797 “another layout does not ask a server …” |  | [ ] | [ ] |
| RFSH-04 | Pull to refresh asks at once, also a server that just failed and also a fresh report. | lib/pages/home/city_page.dart:169-182,225 | home_page_test:203 “recovers when the connection comes back”<br>home_page_test:519 “pulling down asks a server again that …” |  | [ ] | [ ] |
| RFSH-05 | Returning to the app after a failure makes the weather due as soon as the server may be asked: a lost connection at once, a failing server after 2 min. A running retry is not started twice. | lib/pages/home/city_page.dart:73-77 | home_page_test:563 “returning to the app during a retry …”<br>home_page_test:582 “returning to the app retries at once, …” |  | [ ] | [ ] |
| RFSH-06 | While another tab is shown nothing is requested. When Clocks returns: after a lost connection at once; otherwise, if due, from the cache first (a widget sync may have filled it), then from the server. | lib/pages/home/city_page.dart:101-109 | app_shell_test:680 “$name: due weather waits until Clocks …”<br>app_shell_test:694 “due weather waits as well if the hidden …”<br>app_shell_test:709 “returning to the app keeps the widgets …”<br>app_shell_test:732 “a report the widgets got meanwhile is …”<br>app_shell_test:785 “a lost connection is retried when …” |  | [ ] | [ ] |
| RFSH-07 | A changed server is asked at once (failures are forgotten), once, and a request still running for the old server does not answer for it. | lib/pages/home/city_page.dart:93-95,146-151,184-198 | home_page_test:433 “a changed server is not answered by a …”<br>home_page_test:535 “changing to a server that just failed …”<br>app_shell_test:765 “a server changed in Settings is asked …” |  | [ ] | [ ] |
| RFSH-08 | A changed app language requests translated weather (`lang=de`; English sends no `lang`). A recent report in another language is not reused. | lib/pages/home/city_page.dart:80-88 | home_page_test:133 “requests translated weather for the app …”<br>home_page_test:454 “a language change while loading …”<br>home_page_test:848 “a recent report in another language is …” |  | [ ] | [ ] |
| RFSH-09 | An answer to an outdated request never overwrites a newer answer or a recent cached report. | lib/pages/home/city_page.dart:157-158,192-198 | home_page_test:473 “an older answer does not overwrite a …”<br>home_page_test:494 “an older answer does not overwrite a …” |  | [ ] | [ ] |
| RFSH-10 | Other favorites load only when they are swiped to, also from a new server. | lib/pages/home/home_page.dart:304-318 | home_page_test:641 “swiping shows the next city and loads …”<br>home_page_test:819 “other cities load from a new server …” |  | [ ] | [ ] |
| RFSH-11 | Building the page anew in another layout does not ask a server that just failed; after 2 min it does. | lib/pages/home/city_page.dart:159-166 | app_shell_test:797 “another layout does not ask a server …” |  | [ ] | [ ] |
| RFSH-12 | No request is caused by editing favorites, resizing, opening the keyboard or leaving Settings unchanged. | lib/pages/app_shell.dart:115-117 | app_shell_test:625 “editing the favorites costs none”<br>app_shell_test:642 “resizing the window or the keyboard …”<br>app_shell_test:749 “leaving Settings costs none and updates …” |  | [ ] | [ ] |
| RFSH-13 | Every answer triggers one widget sync. | lib/pages/home/city_page.dart:206 | home_page_test:302 “only receives the stored city, never …” |  | [ ] | [ ] |

## Home: forecast sheet

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| FCST-01 | Modal bottom sheet with drag handle, as high as needed up to the safe area, scrollable, padding 24/0/24/24 (Material's default max width 640). It shows a snapshot; a later report does not change an open sheet. | lib/pages/home/forecast_sheet.dart:16-30,64-65 | home_page_test:219 “tapping the weather opens the forecast” |  | [ ] | [ ] |
| FCST-02 | Head: city name (Pacifico 28), symbol 48, temperature `displaySmall` with sign and unit, description `titleMedium`. | lib/pages/home/forecast_sheet.dart:70-98 | home_page_test:219 “tapping the weather opens the forecast” |  | [ ] | [ ] |
| FCST-03 | Chips in this order: feels like (`thermostat_rounded`, no tooltip), humidity `60%` (`water_drop_outlined`), wind (`air_rounded`, `5 km/h`; with °F `3 mph`), UV `UV 0 · low` (`wb_sunny_rounded`), sun times, moon phase. UV and moon are left out without data; sun and moon ignore the "more info" settings. | lib/pages/home/forecast_sheet.dart:60-62,100-136 | home_page_test:219 “tapping the weather opens the forecast”<br>home_page_test:234 “the forecast shows the UV index and the …”<br>home_page_test:254 “the forecast hides the UV index and …” |  | [ ] | [ ] |
| FCST-04 | "Next hours": up to 8 three-hour slots from the running one, horizontal list 112 high, 8 gap; tile 68 wide, radius 16, `primaryContainer`: time `HH:mm` or `h a` (`3 PM`), symbol 24, temperature without unit, chance of rain or snow; the description as tooltip (long press). Hidden if there are none. | lib/pages/home/forecast_sheet.dart:137-151,194-236 | weather_test:293 “starts with the running slot and …” |  | [ ] | [ ] |
| FCST-05 | Days from today in the city on; title `forecast` with the plural of the count (`3-day forecast`, `1-day forecast`); card `primaryContainer`, no elevation. Without days neither title nor card. | lib/pages/home/forecast_sheet.dart:152-167 | forecast_sheet_test:53 “leaves out the days that are over in …”<br>forecast_sheet_test:64 “shows no days of a forecast that is …”<br>home_page_test:219 “tapping the weather opens the forecast” |  | [ ] | [ ] |
| FCST-06 | Day row: symbol 28 of the midday slot (`✨` without slots), `today`, `tomorrow` or the weekday in bold, description one line, right `15° / 20°` 16 semibold, below chance of rain or snow and `UV 2`. | lib/pages/home/forecast_sheet.dart:238-294 | forecast_sheet_test:53 “leaves out the days that are over in …”<br>home_page_test:234 “the forecast shows the UV index and the …” |  | [ ] | [ ] |
| FCST-07 | The chance is that of snow (`ac_unit_rounded`) only if it is higher than that of rain, else rain (`umbrella_rounded`), 12, semibold, `primary`. | lib/pages/home/forecast_sheet.dart:322-351 | forecast_sheet_test:71 “shows the chance of snow where it is …” |  | [ ] | [ ] |
| FCST-08 | Last line: `update_rounded` or, after a failure, `cloud_off_rounded` 14, and `lastUpdated <time>` `bodySmall`. | lib/pages/home/forecast_sheet.dart:168-187 | none |  | [ ] | [ ] |

## Home: local time section

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| LOCT-01 | `localTime` with the device time, 30, `primary`, centered; seconds by "show seconds: local", format by 24-hour setting. | lib/pages/home/local_time_section.dart:97-120 | none |  | [ ] | [ ] |
| LOCT-02 | With "more info", if the difference between city and device changes within 14 days: chip `more_time_rounded` `differenceChangeInDays/Tomorrow/Today` with the new difference, tooltip `differenceChangeTooltip`. Days are counted on the device calendar. | lib/pages/home/local_time_section.dart:28-45,101-131 | local_time_section_test:53 “announces that the difference to the …” |  | [ ] | [ ] |
| LOCT-03 | Otherwise, if the clocks of the city change within 14 days (together with the device): `offsetChangeInDays/Tomorrow/Today` with the change (`-01:00`), tooltip `offsetChangeTooltip`. Days are counted on the city calendar. | lib/pages/home/local_time_section.dart:47-62,103-106 | local_time_section_test:38 “announces a daylight saving time change”<br>local_time_section_test:44 “says tomorrow and today” |  | [ ] | [ ] |
| LOCT-04 | Never both chips; none without a change or without "more info". Padding 16/12/16/0. | lib/pages/home/local_time_section.dart:101-131 | local_time_section_test:73 “announces only one of both changes”<br>local_time_section_test:82 “shows nothing without a change”<br>local_time_section_test:91 “is hidden without the extra info” |  | [ ] | [ ] |
| LOCT-05 | Facts below a divider (`primary`, 2 thick, 30 indent, 48 high), each only if chosen, always in this order: time difference, calendar week (ISO, date in the city), day of year, UTC offset `UTC+01:00`, IANA time zone, coordinates `52.52° N, 13.40° E`. Default: the first two. | lib/pages/home/local_time_section.dart:64-89,132-144 | local_time_section_test:99 “lists the info chosen in the settings …”<br>local_time_section_test:121 “shows the time difference and the week …” |  | [ ] | [ ] |
| LOCT-06 | No divider and no list if nothing is chosen or "more info" is off. | lib/pages/home/local_time_section.dart:107-109,132 | local_time_section_test:91 “is hidden without the extra info”<br>local_time_section_test:131 “leaves out the list when nothing is …” |  | [ ] | [ ] |
| LOCT-07 | A custom city shows no coordinates (only the place of its time zone is known). | lib/pages/home/local_time_section.dart:82-83 | local_time_section_test:141 “shows no coordinates for a custom city” |  | [ ] | [ ] |
| LOCT-08 | Fact row: label left, value right (semibold), `bodyLarge` `onPrimaryContainer`, vertical padding 6, max width 352, side padding 30; if both do not fit in one line (16 gap) the value goes below the label. Fits at 280 dp with text scale 2. | lib/widgets/fact_list.dart:3-42 | fact_list_test:28 “a short pair shares a line, a long one …”<br>fact_list_test:43 “long values with large fonts wrap …” |  | [ ] | [ ] |
| LOCT-09 | The whole section ticks every second. | lib/pages/home/local_time_section.dart:95 | second_ticker_test:6 “rebuilds once per second until disposed” |  | [ ] | [ ] |

## Cities: page, search, favorites, list

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| CITY-01 | App bar: title `manageCities` (Pacifico 24, centered, `onPrimaryContainer`), right the sort menu. No back button in the tab; **[standalone]** back (`arrow_back_ios_new`) and check button. | lib/pages/location/location_page.dart:415-436 | app_shell_test:82 “shows FloatingTabBar without …” |  | [ ] | [ ] |
| CITY-02 | Search field, outlined, `search` icon, padding 8/8/8/0; its label counts the matches: `Search city or country (852 found)` (custom cities included). Filters with every keystroke. | lib/pages/location/location_page.dart:342-358 | location_page_test:279 “search filters the list” |  | [ ] | [ ] |
| CITY-03 | While the query is not blank, the suggestion, the favorites and both headings are hidden; only the matches are listed. | lib/pages/location/location_page.dart:338,363-384 | location_page_test:279 “search filters the list”<br>location_page_test:777 “is not suggested while searching or on …” |  | [ ] | [ ] |
| CITY-04 | Matches by English and local names, exonyms, country, time zone, offset; the shown name is the local one. | lib/pages/location/location_page.dart:333-337, lib/utils/city_sorting.dart:39-51 | location_page_test:348 “search finds German names” |  | [ ] | [ ] |
| CITY-05 | The search keeps its text when the layout changes; it is cleared by a restored backup. | lib/pages/location/location_page.dart:60-61 | app_shell_test:847 “the search keeps its text when the …”<br>app_shell_test:533 “is the one of a restored backup” |  | [ ] | [ ] |
| CITY-06 | Sort menu (`sort` icon, tooltip `sortList`): by city (`location_city_rounded`), country (`flag_rounded`), UTC (`access_time_filled`), continent (`public`), bold, light haptic. Applies to the list of all cities only; the choice is not marked and not stored (starts with city). | lib/pages/location/sort_menu.dart:11-45, lib/pages/location/location_page.dart:55,419 | none |  | [ ] | [ ] |
| CITY-07 | List order: suggestion card, heading `favorites` ("Your cities"), favorites, heading `allCities`, all cities, 240 dp free space. Headings `titleSmall` bold `primary`, padding 16/16/16/4. | lib/pages/location/location_page.dart:306-317,359-404 | location_page_test:706 “is suggested and added on request” |  | [ ] | [ ] |
| CITY-08 | Suggestion card: flag, name 20 bold, `deviceTimeZone` ("Your time zone"), button `add_circle_outline` tooltip `add`; margin 8/8/8/0. Adding appends it to the favorites and the card disappears. | lib/pages/location/city_tile.dart:67-94, lib/pages/location/location_page.dart:364-370 | location_page_test:706 “is suggested and added on request” |  | [ ] | [ ] |
| CITY-09 | The suggestion is the bundled city of the device's time zone in the country of the device's first locale (not the app language). None if it is a favorite, if no city matches or the locale has no country. | lib/pages/location/location_page.dart:104-115 | location_page_test:731 “is the one of the device, not of the app”<br>location_page_test:748 “is not guessed in another country than …”<br>location_page_test:754 “is not suggested if it is a favorite”<br>location_page_test:772 “is not suggested if no city matches” |  | [ ] | [ ] |
| CITY-10 | The suggestion is worked out again whenever the app is resumed (travel), and returns when the city is unchecked. | lib/pages/location/location_page.dart:72-73 | location_page_test:736 “changes when the app is opened again …”<br>location_page_test:759 “is not suggested once it is checked in …” |  | [ ] | [ ] |
| CITY-11 | Favorite row: flag, name 20 bold with `edit_outlined` 16 behind it, details line, button `remove_circle_outline` (tooltip `removeFromFavorites`), drag handle `drag_handle` (padding 8). | lib/pages/location/city_tile.dart:96-159 | location_page_test:44 “shows the stored city as favorite” |  | [ ] | [ ] |
| CITY-12 | Tap on a favorite: a bundled city opens the rename dialog, a custom city its edit dialog. | lib/pages/location/location_page.dart:218-222 | location_page_test:471 “is shown for the favorite and its widget”<br>location_page_test:531 “of a custom city is edited with the …” |  | [ ] | [ ] |
| CITY-13 | Removing a favorite works from its button and from the check box; light haptic; stored at once. | lib/pages/location/location_page.dart:135-157 | location_page_test:57 “checking cities adds and removes …”<br>location_page_test:135 “favorites can be removed and reordered” |  | [ ] | [ ] |
| CITY-14 | The last favorite cannot be removed: snack bar `keepOneCity`, no haptic. | lib/pages/location/location_page.dart:140-144 | location_page_test:122 “the last city cannot be removed” |  | [ ] | [ ] |
| CITY-15 | Reordering by dragging the handle (starts at once, no long press); stored on drop. The first favorite is the one the widgets show. | lib/pages/location/location_page.dart:209-216,372-382, lib/pages/location/city_tile.dart:147-153 | location_page_test:135 “favorites can be removed and reordered” |  | [ ] | [ ] |
| CITY-16 | City row: check box left, name 20 bold, `details` and in a second line the IANA zone (three-line tile), right the flag and, for custom cities, a menu with `edit` and `delete`. The whole row toggles. | lib/pages/location/city_tile.dart:14-65 | location_page_test:57 “checking cities adds and removes …”<br>location_page_test:324 “the countries are shown in German” |  | [ ] | [ ] |
| CITY-17 | The list of all cities shows a city's own name of the language, never the user's label; it stays checked when the favorite has a label. | lib/pages/location/location_page.dart:385-400 | location_page_test:471 “is shown for the favorite and its widget”<br>location_page_test:336 “the cities are shown with their German …” |  | [ ] | [ ] |
| CITY-18 | Scroll anchoring: when a tap in the list adds or removes a favorite, the tapped row stays exactly where it is, without a single shifted frame. | lib/pages/location/anchored_scroll_controller.dart:9-104, lib/pages/location/location_page.dart:146-149 | location_page_test:195 “when it becomes a favorite”<br>location_page_test:223 “when it is no favorite anymore”<br>app_shell_test:954 “beside the rail a checked city keeps …” |  | [ ] | [ ] |
| CITY-19 | No anchoring at the very top of the list (the new favorite pushes the list down) and none while searching. | lib/pages/location/anchored_scroll_controller.dart:16-20, lib/pages/location/location_page.dart:146-147 | location_page_test:244 “but not at the top of the list” |  | [ ] | [ ] |
| CITY-20 | Status bar tap scrolls the list to the top: iOS only, nothing to port. | lib/pages/location/location_page.dart:320-327 | location_page_test:259 “and a tap on the status bar still …” |  | [ ] | [ ] |
| CITY-21 | Buttons at the bottom right below 840 dp: small tertiary button `add_location_alt_rounded` (tooltip `addCustomCity`), 12 gap, small primary button `map_rounded`/`list_rounded` (tooltip `showMap`/`showList`). From 840 dp: one normal-size tertiary add button, no map toggle. **[standalone]** plus a check button. | lib/pages/location/location_page.dart:458-519 | app_shell_test:375 “shows NavigationRail, HomePage …”<br>app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| CITY-22 | The map button swaps list and map in place; the search text stays; it dismisses the message of a tapped city. The button itself has no haptic. | lib/pages/location/location_page.dart:493-505 | location_page_test:77 “a city tapped on the map is added on …”<br>location_page_test:777 “is not suggested while searching or on …” |  | [ ] | [ ] |
| CITY-23 | From 840 dp the list (380 dp) and the map are side by side with a 1 dp divider `outlineVariant` 40 %. | lib/pages/location/location_page.dart:437-449 | app_shell_test:375 “shows NavigationRail, HomePage …” |  | [ ] | [ ] |
| CITY-24 | Tap on a map marker: the city is highlighted and a snack bar shows `Tokyo · 21:00` (no seconds) with the action `add` or `removeFromFavorites`. The tap alone changes nothing. The snack bar stays until it is used, replaced or dismissed. | lib/pages/location/location_page.dart:159-183,203-207 | location_page_test:77 “a city tapped on the map is added on …”<br>app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| CITY-25 | Its action adds or removes the city and shows `cityAddedAt` / `cityRemovedAt` with name and time (normal snack bar, 4 s). It does nothing if the list did the same meanwhile; the last city stays (CITY-14). | lib/pages/location/location_page.dart:185-201 | location_page_test:77 “a city tapped on the map is added on …” |  | [ ] | [ ] |
| CITY-26 | Editing or deleting a custom city takes back the message and the highlight, so its action cannot bring a deleted city back. | lib/pages/location/location_page.dart:117-122,255,283 | app_shell_test:579 “a city deleted beside the map does not …” |  | [ ] | [ ] |
| CITY-27 | **[standalone]** the check button adds the city tapped on the map before closing. | lib/pages/location/location_page.dart:295-304 | location_page_test:104 “the check button adds the city tapped …” |  | [ ] | [ ] |
| CITY-28 | Flags are 40 dp wide `assets/flags/<code>.webp`; a city without a flag gets `star_rounded`. | lib/pages/location/city_tile.dart:6-12 | city_repository_test:54 “every bundled city has a bundled flag …” |  | [ ] | [ ] |

## Cities: rename dialog

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| RENM-01 | Dialog `ownName`: one text field with the current label, focused, at most 40 characters with counter, sentence capitalization, hint = city name, help `ownNameHelp` (up to 3 lines); buttons `cancel` and `ok`. Enter confirms. | lib/pages/location/rename_city_dialog.dart:8-63 | location_page_test:510 “stays when the dialog is canceled” |  | [ ] | [ ] |
| RENM-02 | The trimmed name becomes the label of the favorite and of every widget with this city; one change is reported. | lib/pages/location/location_page.dart:223-236 | location_page_test:471 “is shown for the favorite and its widget” |  | [ ] | [ ] |
| RENM-03 | An empty or blank name, or the city's own name in the app language, removes the label. | lib/pages/location/location_page.dart:225-227 | location_page_test:493 “is gone when it is empty or the one of …” |  | [ ] | [ ] |
| RENM-04 | Cancel, back or a tap outside changes nothing. | lib/pages/location/location_page.dart:224 | location_page_test:510 “stays when the dialog is canceled” |  | [ ] | [ ] |
| RENM-05 | With a label the details line starts with the city name: `Tokyo, Japan, UTC+09:00`. | lib/utils/place_names.dart:52-59 | location_page_test:471 “is shown for the favorite and its widget”<br>utils/place_names_test:78 “the name the user gave a city comes …” |  | [ ] | [ ] |

## Cities: custom city dialog

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| CUST-01 | Dialog with icon `add_location_alt_rounded`, title `addCustomCity` or `editCustomCity`, radius 28; fields name (`location_city_rounded`), country, time zone; hint text `customCityOfflineHint`; buttons `cancel` and `add` (the text is `add` also when editing). | lib/pages/location/custom_city_dialog.dart:387-515 | location_page_test:378 “adds a custom city to the favorites” |  | [ ] | [ ] |
| CUST-02 | `add` is enabled only with a non-blank name, a picked country and a picked zone of this country. | lib/pages/location/custom_city_dialog.dart:344-348 | custom_city_dialog_test:382 “the time zone needs a country first”<br>custom_city_dialog_test:446 “saving needs a name, a country and a …” |  | [ ] | [ ] |
| CUST-03 | Countries come from the bundled cities by flag, sorted by label in the app language, with flag images (28 in the menu, 24 in the field; `public_rounded` before a pick). Custom cities offer no country. | lib/pages/location/custom_city_dialog.dart:196-268,413-450 | custom_city_dialog_test:191 “countries can be found by name or …”<br>custom_city_dialog_test:259 “the countries are labeled and found in …” |  | [ ] | [ ] |
| CUST-04 | Two flags with the same country name get the capital, else the most populous, else the first city in brackets: `China (Beijing)`, `China (Hong Kong)`, `China (Macau)`; localized. | lib/pages/location/custom_city_dialog.dart:67-72,215-251 | custom_city_dialog_test:191 “countries can be found by name or …”<br>custom_city_dialog_test:223 “the bundled countries can be told apart”<br>custom_city_dialog_test:259 “the countries are labeled and found in …”<br>custom_city_dialog_test:367 “French labels China and Hong Kong apart” |  | [ ] | [ ] |
| CUST-05 | Country search: label, English name and the names of its main city; other cities do not count. | lib/pages/location/custom_city_dialog.dart:258-264 | custom_city_dialog_test:191 “countries can be found by name or …”<br>custom_city_dialog_test:259 “the countries are labeled and found in …” |  | [ ] | [ ] |
| CUST-06 | Typing in the country field without picking drops the picked country and disables the zone field; help text `pickCountryFirst`. | lib/pages/location/custom_city_dialog.dart:177-187,455,464-465 | custom_city_dialog_test:382 “the time zone needs a country first”<br>custom_city_dialog_test:446 “saving needs a name, a country and a …” |  | [ ] | [ ] |
| CUST-07 | The zone menu offers the zones of zone.tab for the country and those of its bundled cities, sorted, `_` shown as space, second line = where it applies (`bodySmall`). The same comment appears as help text below the field of a picked zone. | lib/pages/location/custom_city_dialog.dart:225-257,452-502 | custom_city_dialog_test:391 “a country offers only its own time zones”<br>custom_city_dialog_test:679 “a country offers all its zones, not …”<br>custom_city_dialog_test:703 “zones are sorted and can be found by …”<br>custom_city_dialog_test:740 “the zone of the bundled cities is …” |  | [ ] | [ ] |
| CUST-08 | Zones are found by label, IANA ID with `_`, their cities, the comment and the zones folded into them (Detroit → America/New York, Busingen → Europe/Berlin). | lib/pages/location/custom_city_dialog.dart:238-247 | custom_city_dialog_test:391 “a country offers only its own time zones”<br>custom_city_dialog_test:703 “zones are sorted and can be found by …”<br>custom_city_dialog_test:783 “a zone with the time of another is …”<br>custom_city_dialog_test:888 “an alias zone of a city is offered once” |  | [ ] | [ ] |
| CUST-09 | Picking a country keeps the zone if it is (or is offered as) one of its zones, else preselects the zone of its bundled cities if they all share one, else clears it. | lib/pages/location/custom_city_dialog.dart:322-342 | custom_city_dialog_test:420 “a country with one time zone picks it”<br>custom_city_dialog_test:429 “changing the country clears a time zone …”<br>custom_city_dialog_test:727 “a country with a single zone still …”<br>custom_city_dialog_test:740 “the zone of the bundled cities is …”<br>custom_city_dialog_test:828 “a zone with the time of another finds …” |  | [ ] | [ ] |
| CUST-10 | A country with one zone shows no comment (Germany: only Europe/Berlin). Kosovo, without zones in zone.tab, offers the zone of its city. An alias zone is offered once (Ukraine: Europe/Kiev). | lib/pages/location/custom_city_dialog.dart:227-237 | custom_city_dialog_test:727 “a country with a single zone still …”<br>custom_city_dialog_test:770 “Germany offers only Europe/Berlin”<br>custom_city_dialog_test:888 “an alias zone of a city is offered once” |  | [ ] | [ ] |
| CUST-11 | Saved city: trimmed name, English country name, flag, zone; `utc` of the first bundled city in the zone, else the offset of 1 July; `weatherZone` = `<name>, <English country>`; coordinates of the zone from zone.tab, else of the bundled city; `isCustom: true`. | lib/pages/location/custom_city_dialog.dart:350-374 | custom_city_dialog_test:281 “the cities keep the English country”<br>custom_city_dialog_test:480 “saves the picked country with its flag …”<br>custom_city_dialog_test:898 “a zone without a bundled city saves its …”<br>custom_city_dialog_test:920 “a zone without a bundled city saves its …”<br>custom_city_dialog_test:934 “a zone with a bundled city keeps saving …”<br>location_page_test:406 “a custom city can get a zone of its …” |  | [ ] | [ ] |
| CUST-12 | Editing an old city: country found by flag or name (English or app language), preferring one that has the zone, then the flag; without country and known flag the only country of the zone. | lib/pages/location/custom_city_dialog.dart:158-168,270-290 | custom_city_dialog_test:297 “a city entered in German finds its …”<br>custom_city_dialog_test:506 “keeps a matching country and time zone”<br>custom_city_dialog_test:522 “without country takes the only country …”<br>custom_city_dialog_test:536 “with a flag of no country takes the …”<br>custom_city_dialog_test:551 “saves a typed country name as the one …”<br>custom_city_dialog_test:572 “prefers the flag or name whose country …”<br>custom_city_dialog_test:987 “a city of an older version keeps a zone …” |  | [ ] | [ ] |
| CUST-13 | Editing: an unknown country stays in the field with the error `pickCountryFromList` until another is picked or typed; saving is blocked. | lib/pages/location/custom_city_dialog.dart:127-129,166-168,183-186,422 | custom_city_dialog_test:627 “shows an unknown country until one of …” |  | [ ] | [ ] |
| CUST-14 | Editing: a zone that is none of the country is shown with the error `timeZoneNotInCountry` until a fitting one is picked; saving is blocked. | lib/pages/location/custom_city_dialog.dart:169-174,469-472 | custom_city_dialog_test:593 “shows a time zone of another country …”<br>custom_city_dialog_test:953 “a city of an older version gets the …” |  | [ ] | [ ] |
| CUST-15 | Editing: a zone folded into another is shown and saved as that one (Europe/Busingen → Europe/Berlin). | lib/pages/location/custom_city_dialog.dart:56-64,172-174 | custom_city_dialog_test:798 “a city saved with Europe/Busingen gets …”<br>custom_city_dialog_test:828 “a zone with the time of another finds …” |  | [ ] | [ ] |
| CUST-16 | A language change while the dialog is open relabels the picked country and keeps country and zone. | lib/pages/location/custom_city_dialog.dart:137-156 | custom_city_dialog_test:310 “a new app language relabels the picked …” |  | [ ] | [ ] |
| CUST-17 | Both menus are 30 % of the height above the keyboard high, between 120 and 300 dp, open below their field and end above the keyboard. | lib/pages/location/custom_city_dialog.dart:380-383,519-525 | custom_city_dialog_test:169 “the country menu stays below its field …”<br>custom_city_dialog_test:844 “the time zone menu stays below its …” |  | [ ] | [ ] |
| CUST-18 | Fits on 320 x 568 dp with long zone lists and comments (help text up to 2 lines). | lib/pages/location/custom_city_dialog.dart:292-297,400 | custom_city_dialog_test:868 “long lists of zones fit on a small phone” |  | [ ] | [ ] |
| CUST-19 | A new city is added to the list and appended to the favorites. An edited one keeps its place in the favorites, also when its country or flag changes, and does not become a favorite. Widgets with the old city get the new one. | lib/pages/location/location_page.dart:252-279 | location_page_test:378 “adds a custom city to the favorites”<br>location_page_test:551 “editing a favorite custom city keeps …”<br>location_page_test:587 “a favorite custom city whose country is …”<br>location_page_test:624 “editing a custom city does not make it …” |  | [ ] | [ ] |
| CUST-20 | The dialog waits for the zone data; if another tab is opened meanwhile it does not appear at all. | lib/pages/location/location_page.dart:238-251 | app_shell_test:606 “a custom city dialog that loads slowly …” |  | [ ] | [ ] |
| CUST-21 | Delete works without a confirmation: the city leaves list and favorites; if no favorite is left Berlin comes back; widgets with it return to the first favorite. | lib/pages/location/location_page.dart:281-293 | location_page_test:652 “deleting the selected custom city falls …”<br>app_shell_test:579 “a city deleted beside the map does not …” |  | [ ] | [ ] |

## World map

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| WMAP-01 | Equirectangular map from 84° N to 60° S, 180° W to 180° E, ratio 2.5. The map covers the whole space (`height = max(h, w / 2.5)`), keeps its ratio and fills it completely. | lib/widgets/world_map/map_geometry.dart:13-27, lib/widgets/world_map/world_map.dart:112-118 | world_map_test:60 “keeps proportions and covers the screen”<br>map_geometry_test:13 “maps the corners and the equator”<br>map_geometry_test:27 “keeps the proportions of the map” |  | [ ] | [ ] |
| WMAP-02 | Opens centered on the first selected city it is built with, clamped to the map edges: below 840 dp the first favorite (the map is built when it is switched to), from 840 dp in fact Berlin, because the map is laid out before the favorites are loaded (see BUG-21); again after a size change, which also sets the zoom back to 1. Never crashes when the map rounds narrower than the screen. Opens at zoom 1. | lib/widgets/world_map/world_map.dart:120-153, lib/pages/location/location_page.dart:50,93-102 | world_map_test:68 “opens centered on the selected city”<br>world_map_test:77 “does not scroll past the edge of the map”<br>world_map_test:298 “wide screens never crash while centering” |  | [ ] | [ ] |
| WMAP-03 | Pan and pinch zoom between 1 and 20, never beyond the edges. | lib/widgets/world_map/world_map.dart:44-46,155-160 | world_map_test:77 “does not scroll past the edge of the map” |  | [ ] | [ ] |
| WMAP-04 | Coarse grid 300 x 120 cells of 1.2°, 10,659 land dots; from zoom 3 the fine grid 900 x 360 of 0.4°, 95,996 dots. Same bit masks as in the Dart file (row by row from the north, least significant bit first). | lib/widgets/world_map/land_mask.dart, lib/widgets/world_map/map_geometry.dart:37-73,143-145 | world_map_test:85 “draws the fine land grid once zoomed in”<br>map_geometry_test:39 “contains continents but not oceans”<br>map_geometry_test:47 “covers about a third of the map”<br>map_geometry_test:78 “is coarse for the whole map and fine …”<br>map_geometry_test:138 “the fine grid shows the same …” |  | [ ] | [ ] |
| WMAP-05 | Dot diameter = 62 % of a cell at the zoom the grid starts at, then `* sqrt(start / zoom)` on the map (so it grows on screen with the root of the zoom); round dots. | lib/widgets/world_map/map_geometry.dart:29-35 | map_geometry_test:56 “is 62% of a cell at the zoom level the …”<br>map_geometry_test:62 “shrinks on the map as the zoom grows, …” |  | [ ] | [ ] |
| WMAP-06 | Dots are `primary` with alpha 0.5 by day, 0.3 in twilight, 0.14 at night. Twilight: sun down to 6° below the horizon. | lib/widgets/world_map/world_map_painter.dart:59-116, lib/utils/sun.dart:30-41 | map_geometry_test:196 “tells day, twilight and night apart” |  | [ ] | [ ] |
| WMAP-07 | Dots are drawn in latitude bands of 10° (8 coarse or 25 fine rows) so that bands off screen are skipped; panning redraws no dots. Zooming and panning must be fluid. | lib/widgets/world_map/map_geometry.dart:75-141, lib/widgets/world_map/world_map_painter.dart:16-17,78-109 | map_geometry_test:90 “decodes the cells with their sines and …” |  | [ ] | [ ] |
| WMAP-08 | The sun moves on every minute while the map is shown and stands still in a hidden tab; the current sun at once when it returns. | lib/widgets/world_map/world_map.dart:68-81 | world_map_test:269 “the sun stands still while tickers are …” |  | [ ] | [ ] |
| WMAP-09 | Time strip: with a highlighted city, all land whose nearest city has the same UTC offset right now is drawn in `tertiary`, alpha 1.0/0.9/0.8 for day/twilight/night, on both grids. Without a highlighted city there is none. | lib/widgets/world_map/time_strip.dart:96-127, lib/widgets/world_map/world_map_painter.dart:118-124 | world_map_test:191 “shares its offset right now, whatever …”<br>world_map_test:234 “is drawn in another color once a city …”<br>world_map_test:255 “is painted on both grids without errors” |  | [ ] | [ ] |
| WMAP-10 | Nearest city per coarse cell: longitude shrunk by the cosine of the latitude, across the date line; found once per list of cities (below 500 ms for 850 cities), again after the list changed. | lib/widgets/world_map/time_strip.dart:10-94 | world_map_test:126 “belongs to the nearest city”<br>world_map_test:138 “is the same as when every city is …”<br>world_map_test:171 “is found fast enough for a tap”<br>world_map_test:205 “is found again once the list of cities …”<br>map_geometry_test:118 “knows the coarse cell of every cell of …” |  | [ ] | [ ] |
| WMAP-11 | Markers: selected and highlighted cities radius 6 with a 14 halo (25 %), custom 5, big or capital 3.5, others 2.5; a 1.5 ring `inverseSurface`; fill `secondary` (selected full, custom 90 %, others 75 %). Sizes stay the same on screen at every zoom; selected ones are drawn on top. | lib/widgets/world_map/world_map_painter.dart:204-259, lib/widgets/world_map/world_map.dart:182-195 | none |  | [ ] | [ ] |
| WMAP-12 | Cities below 1,000,000 inhabitants (no capital, not custom, not selected) have a marker only from zoom 2. Unknown population counts as big. | lib/widgets/world_map/world_map_painter.dart:135-149 | world_map_labels_test:28 “draws big cities, capitals and custom …”<br>world_map_labels_test:39 “draws smaller cities once zoomed in” |  | [ ] | [ ] |
| WMAP-13 | Names: selected always; custom and from 5,000,000 inhabitants from zoom 1.6; from 1,000,000 and capitals from 3; the rest and unknown population from 5. | lib/widgets/world_map/world_map_painter.dart:151-173 | world_map_labels_test:48 “labels a selected city at every zoom …”<br>world_map_labels_test:55 “labels bigger cities sooner”<br>world_map_labels_test:61 “labels capitals like big cities”<br>world_map_labels_test:65 “labels custom cities like metropolises”<br>world_map_labels_test:69 “labels a city of an older version …” |  | [ ] | [ ] |
| WMAP-14 | Label: 8 dp right of the marker, vertically centered, text 11 medium (selected 13 bold) `onInverseSurface`, at most 140 wide with `…`, bubble radius 6, padding 5 x 2, `inverseSurface` 70 % (selected 90 %). Names in the app language, never the user's label. Labels may overlap. The font size does not follow the system font size. | lib/widgets/world_map/world_map_painter.dart:261-308 | none |  | [ ] | [ ] |
| WMAP-15 | A tap picks the nearest visible marker within 24 dp on screen; next to all markers nothing happens. | lib/widgets/world_map/world_map.dart:38-39,162-165,205-228 | world_map_test:101 “tapping a marker selects its city”<br>world_map_test:110 “tapping next to all markers selects …” |  | [ ] | [ ] |
| WMAP-16 | Position of a city: its own coordinates; else those of its time zone (table of 189 zones); else a rough point of the region. | lib/widgets/world_map/map_geometry.dart:168-177, lib/widgets/world_map/world_map_data.dart | map_geometry_test:160 “uses coordinates of the city or of its …” |  | [ ] | [ ] |

## Settings

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| SETT-01 | App bar `settings` (Pacifico 24, centered, `primaryContainer`), content max width 680, padding 12, five cards 12 apart (elevation 40, shadow `primary`), end space bar inset + 12. No back button in the tab. | lib/pages/settings/settings_page.dart:220-262,454-458, lib/pages/settings/settings_widgets.dart:5-18 | settings_page_test:314 “embedded mode hides back button and …” |  | [ ] | [ ] |
| SETT-02 | Card 1, row `defaultTheme` (`light_mode_outlined`): dropdown System, Light, Dark in this order (`themeSystem`, `themeLight`, `themeDark`); applies at once; light haptic. | lib/pages/settings/settings_page.dart:256-274 | settings_page_test:56 “theme mode can be changed without …” |  | [ ] | [ ] |
| SETT-03 | Card 1, switch `customMaterialColor` (`color_lens_outlined`). On: the row `selectColor` unfolds (0 → 70 dp, 750 ms ease-in-out); off: hidden. | lib/pages/settings/settings_page.dart:275-294 | settings_page_test:68 “shows the color picker only for custom …” |  | [ ] | [ ] |
| SETT-04 | Color row: `format_color_fill_rounded` in the chosen color; dropdown with a 20 dp circle and the English color name (13) for each of the 19 colors. Names from package colornames, first two words, see the reference table. A pick stores index and color. | lib/pages/settings/color_picker_tile.dart:5-47 | settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| SETT-05 | Card 2: `widgetSettings` (`widgets_outlined`, `arrow_forward_ios` 16) opens the widget settings, light haptic. | lib/pages/settings/settings_page.dart:299-309 | none |  | [ ] | [ ] |
| SETT-06 | Card 3, row `showSeconds` (`schedule`) with two switches in one line: `worldClock` (thumb `public`/`public_off`) and `local` (`location_on`/`location_off`). | lib/pages/settings/settings_page.dart:314-337 | none |  | [ ] | [ ] |
| SETT-07 | Card 3, switch `use24hrFormat` (`travel_explore`); also updates the clock format of the home screen widgets at once. | lib/pages/settings/settings_page.dart:338-346 | settings_page_test:23 “toggles update the settings immediately” |  | [ ] | [ ] |
| SETT-08 | Card 3, switch `useFahrenheit` (`thermostat`). | lib/pages/settings/settings_page.dart:347-352 | settings_page_test:23 “toggles update the settings immediately”<br>settings_page_test:37 “tapping the text of a setting toggles it” |  | [ ] | [ ] |
| SETT-09 | Card 3, switch `displayMoreInfo` (`info_outline`). While on, eight check boxes below it (indented 56, compact) in this order: sun times, moon phase, time difference, calendar week, day of year, UTC offset, IANA zone, coordinates. While off they are hidden but keep their values. | lib/pages/settings/settings_page.dart:353-415 | settings_page_test:293 “toggles the extra info and hides the …” |  | [ ] | [ ] |
| SETT-10 | Switch rows: tapping anywhere toggles; thumb icons `check`/`close`; light haptic on every change. | lib/pages/settings/settings_widgets.dart:20-83 | settings_page_test:37 “tapping the text of a setting toggles it” |  | [ ] | [ ] |
| SETT-11 | Card 4: server field (`link`, URL keyboard, label `setWttrServer`, hint = stored server), reset button `restart_alt_rounded` inside the field, round primary save button `save_outlined`. | lib/pages/settings/wttr_server_tile.dart:30-75 | settings_page_test:92 “saves a valid wttr.in server” |  | [ ] | [ ] |
| SETT-12 | Valid server: `^(https?:\/\/)([a-zA-Z0-9\-]+\.)+[a-zA-Z0-9\-]+$`, i.e. http or https, at least one dot, no port, path, trailing slash or `localhost`. Checked while typing: `invalidUrl` with red border. | lib/pages/settings/wttr_server_tile.dart:24-28,52-55, lib/pages/settings/settings_page.dart:427-429 | settings_page_test:81 “rejects an invalid wttr.in server” |  | [ ] | [ ] |
| SETT-13 | Save (button or Enter, light haptic): unchanged → dialog `noChanges` without text; valid → stored, dialog `urlSaved` / `serverSuccessNotice`; invalid → error at the field, nothing stored. | lib/pages/settings/settings_page.dart:59-71 | settings_page_test:81 “rejects an invalid wttr.in server”<br>settings_page_test:92 “saves a valid wttr.in server”<br>app_shell_test:765 “a server changed in Settings is asked …” |  | [ ] | [ ] |
| SETT-14 | Reset (medium haptic, `KEYBOARD_TAP`): field and stored server become `https://wttr.in`, error cleared, dialog `urlRestored` / `apiUpdateNotice`, also if nothing changed. | lib/pages/settings/settings_page.dart:73-82, lib/pages/settings/wttr_server_tile.dart:43-49 | none |  | [ ] | [ ] |
| SETT-15 | Info dialogs have a title, optional text and one elevated button `OK` (not translated). | lib/pages/settings/settings_widgets.dart:85-101 | settings_page_test:92 “saves a valid wttr.in server” |  | [ ] | [ ] |
| SETT-16 | **[standalone]** back and check button with the same unsaved server guard. | lib/pages/settings/settings_page.dart:92-95,465-483 | settings_page_test:104 “warns about an unsaved server before …” |  | [ ] | [ ] |
| SETT-17 | A plain `http://` server must keep working. The Flutter app's HTTP client ignores Android's cleartext policy; `HttpURLConnection` needs `usesCleartextTraffic` (or a network security config) with targetSdk 28+. | lib/pages/settings/wttr_server_tile.dart:25, lib/services/weather_service.dart:81-83 | none |  | [ ] | [ ] |

## Settings: backup

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| BKUI-01 | Card 5: `backupExport` (`upload_file_outlined`, subtitle `backupExportSubtitle`) and `backupImport` (`download_outlined`, `backupImportSubtitle`); light haptic. | lib/pages/settings/settings_page.dart:436-453 | settings_page_test:117 “exports a backup and shows confirmation” |  | [ ] | [ ] |
| BKUI-02 | Export opens the system save dialog (`ACTION_CREATE_DOCUMENT`, `CATEGORY_OPENABLE`, type `application/json`) with `world-clock-backup-YYYY-MM-DD.json` (local date) and writes the file (truncating); then snack bar `backupExported`. | lib/pages/settings/settings_page.dart:109-125, lib/services/backup_service.dart:67-85,162-177 | settings_page_test:117 “exports a backup and shows confirmation”<br>backup_test:232 “generates a cross-platform date-based …”<br>backup_service_test:30 “exports and restores favorites, custom …” |  | [ ] | [ ] |
| BKUI-03 | Export canceled: nothing happens. Export failed: dialog `backupExport` / `backupExportFailed`. | lib/pages/settings/settings_page.dart:122-129 | backup_service_test:371 “is not reported after a finished, …” |  | [ ] | [ ] |
| BKUI-04 | While a file dialog is open further taps on export or import do nothing. | lib/pages/settings/settings_page.dart:97-107 | settings_page_test:142 “a second tap while the save dialog is …” |  | [ ] | [ ] |
| BKUI-05 | Import opens the system picker (`ACTION_OPEN_DOCUMENT`, JSON only, single file). Canceled: nothing. | lib/pages/settings/settings_page.dart:132-153, lib/services/backup_service.dart:97-117,179-199 | backup_service_test:121 “returns null when user cancels file …” |  | [ ] | [ ] |
| BKUI-06 | Import errors, each as dialog titled `backupImport`: newer schema `backupUnsupportedVersion(99)`; not a backup, broken JSON, not UTF-8 or over 5 MiB `backupInvalidFile`; not readable `backupImportFailed`. | lib/pages/settings/settings_page.dart:138-151 | settings_page_test:265 “shows an error dialog for an …” |  | [ ] | [ ] |
| BKUI-07 | Before anything is replaced: dialog `backupImportConfirmTitle` with the number of favorites and custom cities and, only if it differs from the current one, a second paragraph `backupImportServer`; buttons `cancel` and `backupRestoreAction`. | lib/pages/settings/settings_page.dart:155-181 | settings_page_test:173 “imports a backup after confirmation and …”<br>settings_page_test:229 “tells when a backup could not be …” |  | [ ] | [ ] |
| BKUI-08 | After restoring: all settings apply at once, the server field shows the restored server, Clocks and Cities start anew, snack bar `backupRestored`. | lib/pages/settings/settings_page.dart:183-203 | settings_page_test:173 “imports a backup after confirmation and …”<br>app_shell_test:533 “is the one of a restored backup” |  | [ ] | [ ] |
| BKUI-09 | Restoring failed: dialog `backupImport` / `backupRestoreFailed`, no success message, no reload. | lib/pages/settings/settings_page.dart:189-194 | settings_page_test:229 “tells when a backup could not be …” |  | [ ] | [ ] |

## Widget settings

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| WSET-01 | App bar `widgetSettings`, centered, default font and colors, with back button. | lib/pages/widget_settings.dart:38-42 | none |  | [ ] | [ ] |
| WSET-02 | Preview area: full width, padding 40 x 20, diagonal gradient (dark: blueGrey 900 `#263238` to 700 `#455A64`; light: `primary` 20 % to 10 %), label `widgetPreview` 14 (dark: white 70 %, light: `onSurfaceVariant`). | lib/pages/widget_settings.dart:48-90 | widget_settings_page_test:21 “the preview label is readable in light …” |  | [ ] | [ ] |
| WSET-03 | The preview shows the first favorite (name in the app language or label) with its time and the date `EEE, d. MMM` in the app language, ticking; 24-hour setting respected; the weather is always the sample `☀️ 18°`. | lib/pages/widget_settings.dart:25-31,80-87,168-178,205 | widget_settings_page_test:32 “the preview shows the date in the app …”<br>widget_settings_page_test:46 “the preview shows the selected city in …”<br>widget_settings_page_test:63 “the preview follows the 12-hour setting” |  | [ ] | [ ] |
| WSET-04 | Detailed preview: max width 300, padding 16, radius 24, `primaryContainer` with the chosen opacity; name Pacifico 28 `primary`, weather 16 bold; time 48 bold, date 14 at 80 %. Names and times shrink. | lib/pages/widget_settings.dart:180-250 | widget_settings_page_test:63 “the preview follows the 12-hour setting” |  | [ ] | [ ] |
| WSET-05 | Compact preview: name Pacifico 20 left, time 24 bold right; fits a 12-hour time. | lib/pages/widget_settings.dart:251-273 | widget_settings_page_test:72 “the compact preview fits a 12-hour time” |  | [ ] | [ ] |
| WSET-06 | Slider `widgetTransparency` from 0.1 to 1.0, continuous, default 0.8: preview and stored value follow while dragging; the home screen widgets are updated once, on release. | lib/pages/widget_settings.dart:97-113 | widget_settings_page_test:83 “the home screen widget is updated once …” |  | [ ] | [ ] |
| WSET-07 | Segmented button `widgetLayout`: `layoutDetailed` (`view_quilt`) and `layoutCompact` (`view_stream`); stored and sent to the widgets at once. | lib/pages/widget_settings.dart:116-144 | none |  | [ ] | [ ] |

## Widget city picker

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| PICK-01 | Root page with app bar `widgetCity` (Pacifico 24, `primaryContainer`), no back button; search field as in Cities with the number of matches. | lib/pages/widget_city_picker.dart:134-166 | widget_city_picker_test:25 “lists the favorites first and marks the …” |  | [ ] | [ ] |
| PICK-02 | List: heading `favorites`, favorites, heading `allCities`, all cities sorted by name in the app language, custom ones first. While searching only the matches without headings. | lib/pages/widget_city_picker.dart:53-63,167-178 | widget_city_picker_test:25 “lists the favorites first and marks the …”<br>widget_city_picker_test:40 “shows and finds the countries in the …” |  | [ ] | [ ] |
| PICK-03 | Row: flag, name 18 bold, details line. The current city of the widget (its own, else the first favorite) is marked in both lists: selected colors and `check_circle` `primary`. | lib/pages/widget_city_picker.dart:61,102-125 | widget_city_picker_test:25 “lists the favorites first and marks the …”<br>widget_city_picker_test:96 “reconfiguring marks the current city of …” |  | [ ] | [ ] |
| PICK-04 | A tap saves the city for this widget ID, light haptic, shows a progress bar below the app bar (4 dp) and ignores further taps. | lib/pages/widget_city_picker.dart:65-73,147-152 | widget_city_picker_test:54 “choosing a city saves it and ends the …”<br>widget_city_picker_test:69 “a slow download delays the …” |  | [ ] | [ ] |
| PICK-05 | Then the widget is synced from the cache at once (new city, `🛰️` while there is no report), then with fresh weather for at most 5 s; then the configuration ends with `RESULT_OK`. | lib/pages/widget_city_picker.dart:22-23,74-86 | widget_city_picker_test:54 “choosing a city saves it and ends the …”<br>widget_city_picker_test:69 “a slow download delays the …” |  | [ ] | [ ] |
| PICK-06 | Leaving without a choice returns `RESULT_CANCELED` (set as soon as the request is read). The widget is placed anyway because it is `configuration_optional`. Unsure for launchers that ignore this. | lib/services/home_widget_service.dart:124-141, android/app/src/main/res/xml/world_clock_widget_info.xml | none |  | [ ] | [ ] |

## About

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| ABOU-01 | App bar `aboutThisApp` (24 bold), back button with light haptic; all on `secondaryContainer`. | lib/pages/about.dart:49-69 | none |  | [ ] | [ ] |
| ABOU-02 | Sections with Pacifico headings (24), text 18, dividers `secondary` 2 thick, 60 high: app name with `currentVersion` (20), description, license, data sources, contact. | lib/pages/about.dart:70-122 | about_page_test:48 “credits the data sources with their …” |  | [ ] | [ ] |
| ABOU-03 | The version is the version name without build number, e.g. `Current version: v1.14.1`. The Dart app parses pubspec.yaml; natively it is the versionName. | lib/pages/about.dart:7-28,77-86 | about_page_test:12 “strips the build number”<br>about_page_test:16 “accepts a version without build number”<br>about_page_test:20 “accepts quoted versions and trailing …”<br>about_page_test:25 “accepts Windows line endings and extra …”<br>about_page_test:29 “ignores nested version keys”<br>about_page_test:34 “throws when there is no version entry”<br>about_page_test:38 “reads the version of the real …” |  | [ ] | [ ] |
| ABOU-04 | Six sources with bold name, credit and `open_in_new`: GeoNames, Unicode CLDR, IANA Time Zone Database, flagpedia.net, wttr.in, Google Fonts. A tap opens the site in the external browser. | lib/pages/about.dart:98-115,128-170 | about_page_test:48 “credits the data sources with their …” |  | [ ] | [ ] |
| ABOU-05 | `aboutDescription` says "World Clock is a Flutter app" in every language. The texts are to stay the same, so this sentence needs a decision for the native app. | lib/l10n/app_en.arb (`aboutDescription`) | none |  | [ ] | [ ] |

## Data: stored preferences

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| DATA-01 \* | File `FlutterSharedPreferences` (`MODE_PRIVATE`); every key has the prefix `flutter.` (legacy API of shared_preferences_android 2.4.28, not DataStore). Keys below are named without it. Writes use `commit()` and report failure. | lib/services/settings_provider.dart:6-30, plugin LegacySharedPreferencesPlugin.kt | settings_provider_test:30 “loads values stored by previous app …” |  | [ ] | [ ] |
| DATA-02 \* | Types on disk: bool as Boolean, String as String, int as **Long**, double as **String** `VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu` + Kotlin `Double.toString()`. Strings that start with `VGhpcyBpcyB0aGUgcHJlZml4IGZvciBCaWdJbnRlZ2Vy`, the double prefix or the list prefix are refused by the plugin. | plugin SharedPreferencesPlugin.kt:33-38, LegacySharedPreferencesPlugin.kt:53-76,182 | none |  | [ ] | [ ] |
| DATA-03 \* | `themeMode` String, `System`/`Dark`/`Light`; missing or unknown → System. | lib/services/settings_provider.dart:37-41,91-97 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:63 “falls back to defaults for invalid …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-04 \* | `use24hr` bool true. | lib/services/settings_provider.dart:98 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-05 \* | `showSeconds` bool true (world clock), `showSecondsLocal` bool false (local time). | lib/services/settings_provider.dart:99-100 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-06 \* | `spMoreInfo` bool true ("more info"; the key differs from the property name). | lib/services/settings_provider.dart:13,101 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-07 \* | `showSunTimes`, `showMoonPhase`, `showTimeDiff`, `showCalendarWeek` bool true; `showUtcOffset`, `showIanaZone`, `showDayOfYear`, `showCoordinates` bool false. | lib/services/settings_provider.dart:102-109 | backup_service_test:209 “the restored settings survive a restart” |  | [ ] | [ ] |
| DATA-08 \* | `useFahrenheit` bool false. | lib/services/settings_provider.dart:110 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-09 \* | `useCustomColor` bool false; `colorIndex` int 4, outside 0..18 → 4; `customColor` int, ARGB as positive Long (indigo = 4282339765, `0xFF3F51B5`), written together with the index. The seed is read from `customColor`, the picker selection from `colorIndex`. | lib/services/settings_provider.dart:111-117,174-182 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:63 “falls back to defaults for invalid …”<br>settings_provider_test:76 “setters notify listeners and persist …”<br>settings_provider_test:110 “stored values survive a reload” |  | [ ] | [ ] |
| DATA-10 \* | `wttrServer` String `https://wttr.in`; the stored value is used as it is, without validation. | lib/services/settings_provider.dart:118 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-11 \* | `widgetOpacity` double 0.8; `widgetLayout` String `detailed` (or `compact`). | lib/services/settings_provider.dart:119-120 | settings_provider_test:11 “has sensible defaults without stored …”<br>settings_provider_test:30 “loads values stored by previous app …”<br>settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-12 \* | `homeOverview` bool false. | lib/services/settings_provider.dart:121 | settings_provider_test:11 “has sensible defaults without stored …”<br>home_page_test:691 “opens the overview when it was shown …” |  | [ ] | [ ] |
| DATA-13 \* | Setters apply and notify first, then store. | lib/services/settings_provider.dart:125-206,260-265 | settings_provider_test:76 “setters notify listeners and persist …” |  | [ ] | [ ] |
| DATA-14 \* | `favoriteCities` String, JSON list of cities in display order, never empty. Duplicates are dropped on reading. | lib/services/city_repository.dart:125-155 | city_repository_test:218 “are stored in order and keep the first …”<br>city_repository_test:225 “ignore duplicates and fall back on …” |  | [ ] | [ ] |
| DATA-15 \* | `selectedOption` String, one city as JSON: the only city of versions before 1.11. Read if `favoriteCities` is missing, empty or broken; always written with the first favorite, so a downgrade finds a city. | lib/services/city_repository.dart:13-15,143,154,240-257 | city_repository_test:189 “stores and restores the selected city”<br>city_repository_test:212 “take over the single city of older …”<br>city_repository_test:218 “are stored in order and keep the first …”<br>city_repository_test:225 “ignore duplicates and fall back on …”<br>location_page_test:44 “shows the stored city as favorite”<br>home_page_test:41 “shows the stored city”<br>home_page_test:629 “migrates the single city of older …” |  | [ ] | [ ] |
| DATA-16 \* | Nothing stored or all broken → `[Berlin]` (the bundled one). | lib/services/city_repository.dart:143 | city_repository_test:208 “start with Berlin on a fresh install”<br>city_repository_test:197 “ignores broken stored data” |  | [ ] | [ ] |
| DATA-17 \* | `customCities` String, JSON list; broken data counts as empty. They follow the bundled cities in the list of all. | lib/services/city_repository.dart:23-24,103-123 | city_repository_test:180 “appends saved custom cities to the …”<br>city_repository_test:197 “ignores broken stored data” |  | [ ] | [ ] |
| DATA-18 \* | `currentCityIndex` int 0. | lib/services/city_repository.dart:157-167 | city_repository_test:242 “remember the city shown last” |  | [ ] | [ ] |
| DATA-19 \* | `widgetCities` String, JSON object from widget ID (as string) to city. Read fresh from disk every time (the configuration runs in a second activity). Broken data counts as empty. | lib/services/city_repository.dart:169-188 | city_repository_test:250 “are stored per widget and can be removed”<br>city_repository_test:306 “ignore broken data”<br>city_repository_test:314 “include those saved by another instance …” |  | [ ] | [ ] |
| DATA-20 \* | Changes of `widgetCities` run one after another and never lose each other; replacing a city changes all widgets with it, replacing by nothing removes them. | lib/services/city_repository.dart:190-238 | city_repository_test:250 “are stored per widget and can be removed”<br>city_repository_test:265 “follow an edited or deleted custom city”<br>city_repository_test:290 “do not lose concurrent changes” |  | [ ] | [ ] |
| DATA-21 \* | `weatherCache` String, see DATA-31. `backupExportPending` bool, only present while a save dialog is open. | lib/services/weather_service.dart:46, lib/services/backup_service.dart:24-25,73-95 | backup_service_test:359 “is reported once”<br>backup_service_test:371 “is not reported after a finished, …” |  | [ ] | [ ] |
| DATA-22 \* | City JSON, key order as written: `name`, `country`, `timeZone`, `flag`, `utc`, `weatherZone`, `latitude`, `longitude` (both may be null), `population` (if known), `capital: true` (only if true), `isCustom`, `label` (if set). Bundled entries also have `id`, which is not kept. | lib/models/city.dart:47-79 | city_test:6 “is created from JSON”<br>city_test:28 “reads population and capital of a …”<br>city_test:56 “is converted to JSON”<br>city_test:67 “survives a JSON round trip including …” |  | [ ] | [ ] |
| DATA-23 \* | Reading is strict for the six strings (a missing one breaks the whole list), numbers may be int or double, `capital`/`isCustom` count only as `true`. | lib/models/city.dart:64-79 | city_test:6 “is created from JSON”<br>city_repository_test:197 “ignores broken stored data” |  | [ ] | [ ] |
| DATA-24 \* | Identity of a city: name, country, time zone and `isCustom`. Label, flag, offset, coordinates do not count. | lib/models/city.dart:109-120 | city_test:88 “keeps the name the user gave it, which …”<br>city_test:100 “compares by identity fields, not by …” |  | [ ] | [ ] |
| DATA-25 \* | Legacy flags: a name ending in `.png` becomes `.webp` on reading (favorites, selected, custom and widget cities, backups) and is stored that way next time. | lib/models/city.dart:97-107 | city_test:46 “maps flags of older versions to the …”<br>city_repository_test:82 “maps PNG flags stored by older versions …” |  | [ ] | [ ] |
| DATA-26 \* | Stored bundled cities (favorites, selected city, widget cities) are replaced by the current entry of cities.json; the label stays. Custom cities and cities no longer bundled stay as stored. If the asset cannot be read, all stay as stored. | lib/services/city_repository.dart:54-86 | city_repository_test:112 “loads stored bundled cities with the …”<br>city_repository_test:141 “a city keeps the name the user gave it …”<br>city_repository_test:164 “keeps stored cities that are no longer …” |  | [ ] | [ ] |
| DATA-27 \* | Bundled data: cities.json with 852 cities (239 marked capital, 241 flags), country_zones.json with 240 countries and 387 zones, 241 flag images; each loaded once. | lib/services/city_repository.dart:26-101, assets/data | city_repository_test:30 “loads the bundled cities”<br>city_repository_test:38 “loads the time zones of the countries …”<br>city_repository_test:54 “every bundled city has a bundled flag …”<br>city_repository_test:67 “every bundled flag image belongs to a …”<br>cities_test:20 “are hundreds of cities in nearly every …” |  | [ ] | [ ] |
| DATA-28 \* | cities.json is consistent: unique GeoNames IDs and identities, coordinates = `weatherZone` with two decimals, population, capitals (none for il, ps), English names, one country name per flag, sorted by country and name, all cities of older versions still there. | assets/data/cities.json, tool/generate_cities.dart | cities_test:26 “have a GeoNames id each, no two the same”<br>cities_test:38 “are told apart by name, country and …”<br>cities_test:51 “have coordinates, which the weather is …”<br>cities_test:65 “have a population”<br>cities_test:77 “include the capital of every country”<br>cities_test:92 “have names in English, not in a …”<br>cities_test:104 “name their country like the other …”<br>cities_test:117 “are sorted by country, then by name”<br>cities_test:131 “keep the cities of earlier versions” |  | [ ] | [ ] |
| DATA-29 \* | country_zones.json: ISO code → list of `[zone, latitude, longitude, comment?, {folded zone: comment}?]`; code = flag name before the first dot in lower case. Kosovo (`xk`) is missing. | lib/models/country_zone.dart:31-54 | time_zones_test:50 “are all in the shipped database”<br>time_zones_test:60 “exist for every country of the bundled …”<br>time_zones_test:76 “include the zones of the bundled cities …”<br>time_zones_test:93 “offer all zones of large countries”<br>time_zones_test:123 “fold zones that have had the same time …”<br>time_zones_test:143 “keep the folded zones in the shipped …”<br>time_zones_test:176 “have the coordinates of their principal …” |  | [ ] | [ ] |
| DATA-30 \* | Zone rules come from the bundled `timezones.tzf` (tzdata 2026f, 401 zones, transitions 2000 to 2037, big-endian format of package:timezone), not from the device, whose rules may be older. Unknown zones (`Europe/Kyiv`) show UTC and never crash. Exception: the TextClocks of the widgets use the rules of the device. | lib/utils/time_utils.dart:6-30, tool/generate_time_zones.dart | time_zones_test:18 “every bundled city has a time zone in …”<br>time_zones_test:192 “alias zones keep their daylight saving …”<br>time_zones_test:207 “a custom city saved with …”<br>time_zones_test:227 “the shipped database has the 2026 rules …”<br>time_zones_test:241 “the shipped database keeps Cuba on …”<br>time_zones_test:251 “unknown zones fall back to UTC instead …” |  | [ ] | [ ] |
| DATA-31 \* | Weather cache: JSON object, key `<server>\|<zone>\|<lang or en>`, value the report; at most 50, the most recently fetched stay; full cache below 256 KiB. | lib/services/weather_service.dart:46-50,182-189,222-254 | weather_service_test:122 “keeps only the most recently fetched …”<br>weather_service_test:152 “has room for many favorites and widget …”<br>weather_service_test:292 “keeps reports of other languages and …” |  | [ ] | [ ] |
| DATA-32 \* | Reports that finish at the same time do not drop each other; a broken cache counts as empty; a failing write does not hide the fresh report. | lib/services/weather_service.dart:173-178,222-248 | weather_service_test:174 “keeps reports that finish downloading …”<br>weather_service_test:192 “ignores a corrupted cache” |  | [ ] | [ ] |
| DATA-33 \* | Old cache keys of version 1.10 (zone alone) are still found. After any failed request (no connection or server error) without a cached report of its own, the newest report of the zone from any server or language is used. | lib/services/weather_service.dart:165-166,206-220 | weather_service_test:331 “offline, a report in another language …”<br>weather_service_test:342 “offline, a report cached by version …” |  | [ ] | [ ] |
| DATA-34 \* | Report JSON: `current` {`code`, `description`, `tempC`, `tempF`, `feelsLikeC`, `feelsLikeF`, `humidity`, `windKmph`, `windMph`, `uvIndex`, `latitude`, `longitude`}, `days` [{`date`, `minC`, `maxC`, `minF`, `maxF`, `sunrise`, `sunset`, `hours` [{`hour`, `code`, `description`, `tempC`, `tempF`, `chanceOfRain`, `chanceOfSnow`}], `uvIndex`, `moonPhase` (enum name such as `lastQuarter`), `moonIllumination`}], `fetchedAt`. | lib/models/weather.dart:85-101,162-194,272-343,431-450 | weather_test:222 “survives a JSON round trip for the cache”<br>weather_test:172 “survive the cache”<br>weather_test:275 “survives the cache”<br>weather_test:488 “survives the cache” |  | [ ] | [ ] |
| DATA-35 \* | `fetchedAt` and `date` are ISO local times without offset, with 3 or 6 fraction digits (`2026-10-03T17:20:00.000`, `...20.123456`); a value with `Z` must be read as well. | lib/models/weather.dart:93,100,276,332 | weather_test:222 “survives a JSON round trip for the cache” |  | [ ] | [ ] |
| DATA-36 \* | Older caches still load: without UV index, moon, chance of snow (→ 0) or location; an unknown moon phase is dropped; midnight for sunrise and sunset means neither. | lib/models/weather.dart:173-178,272-294,438-439 | weather_test:182 “older caches without them still load”<br>weather_test:201 “an unknown cached phase is dropped”<br>weather_test:282 “is none in the cache of older versions, …”<br>weather_test:432 “midnight for both in an older cache …”<br>weather_test:498 “older caches without a location still …” |  | [ ] | [ ] |

## Data: backup file

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| BKUP-01 \* | UTF-8 JSON, indented by two spaces, line break at the end: `format` `de.ericz.worldclockv2.backup`, `schemaVersion` 1, `appVersion`, `exportedAt` (ISO UTC with `Z`), `data` {`favorites`, `currentCityIndex`, `customCities`, `settings`}. Files of the Flutter and the native app must be interchangeable. | lib/models/backup.dart:198-253 | backup_test:66 “round-trips through JSON without losing …”<br>backup_service_test:30 “exports and restores favorites, custom …” |  | [ ] | [ ] |
| BKUP-02 \* | `settings`: `themeMode` as `system`/`light`/`dark` (not the stored `System`), `useCustomColor`, `colorIndex`, `use24hr`, `showSeconds`, `showSecondsLocal`, `showMoreInfo` (not `spMoreInfo`), the eight info switches, `useFahrenheit`, `homeOverview`, `wttrServer`, `widget` {`opacity`, `layout`}. `customColor`, widget cities and the weather cache are not part of it. | lib/models/backup.dart:160-183 | backup_test:66 “round-trips through JSON without losing …”<br>backup_service_test:209 “the restored settings survive a restart” |  | [ ] | [ ] |
| BKUP-03 \* | File name `world-clock-backup-YYYY-MM-DD.json` from the local date of the export. | lib/models/backup.dart:230-237 | backup_test:232 “generates a cross-platform date-based …” |  | [ ] | [ ] |
| BKUP-04 \* | Unknown keys are ignored on every level. | lib/models/backup.dart:198-207 | backup_test:100 “ignores unknown keys for forward …” |  | [ ] | [ ] |
| BKUP-05 \* | Missing optional parts get the defaults: index 0, no custom cities, default settings, `appVersion` empty, `exportedAt` 1970 if missing or unreadable. | lib/models/backup.dart:319-343 | backup_test:112 “fills missing optional fields with …” |  | [ ] | [ ] |
| BKUP-06 \* | Settings are read leniently: a wrong type or value gives the default. Booleans must be JSON booleans; `colorIndex` must be an integer 0..18 (`4.0` and `"4"` do not count); `themeMode` ignores case; server by SETT-12; opacity any number, clamped to 0..1; layout only `compact`/`detailed`. | lib/models/backup.dart:86-137,185-195 | backup_test:140 “sanitizes out-of-range values and …” |  | [ ] | [ ] |
| BKUP-07 \* | invalidJson: not UTF-8, not JSON, or the root is no object. | lib/models/backup.dart:255-269, lib/services/backup_service.dart:110-115 | backup_test:173 “rejects invalid JSON and non-object …”<br>backup_service_test:128 “throws invalidJson on non-UTF-8 file …” |  | [ ] | [ ] |
| BKUP-08 \* | invalidFormat: other `format`; `schemaVersion` missing, no integer or below 1; no `data` object; `favorites` missing, no list or empty; a list entry that is no object; `settings` present but no object; over 5 MiB (5,242,880 bytes). | lib/models/backup.dart:271-333,372-401, lib/services/backup_service.dart:22,103-108 | backup_test:190 “rejects wrong format or empty favorites”<br>backup_service_test:180 “rejects oversized backup payloads” |  | [ ] | [ ] |
| BKUP-09 \* | unsupportedVersion with the number for a `schemaVersion` above 1 (checked before the content). | lib/models/backup.dart:286-291 | backup_test:211 “rejects newer unsupported schema …” |  | [ ] | [ ] |
| BKUP-10 \* | City: `name`, `timeZone`, `utc`, `weatherZone` non-empty strings, `country` and `flag` strings that may be empty; else invalidFormat. | lib/models/backup.dart:404-423 | backup_test:259 “reads its own export of a custom city …”<br>backup_test:283 “rejects a city without a name, time …” |  | [ ] | [ ] |
| BKUP-11 \* | City: flag without `/`, `\` and `..`; latitude -90..90, longitude -180..180, finite; else invalidFormat. | lib/models/backup.dart:424-448 | backup_test:304 “rejects flag paths with path traversal …”<br>backup_test:325 “rejects out-of-range or non-finite …” |  | [ ] | [ ] |
| BKUP-12 \* | A city in an unknown time zone is accepted. | lib/models/backup.dart:404-450 | backup_test:242 “keeps a city in an unknown time zone” |  | [ ] | [ ] |
| BKUP-13 \* | Duplicate cities are dropped; custom favorites missing in `customCities` are added there; the index is clamped to the list. | lib/models/backup.dart:302-322,396-400 | backup_test:140 “sanitizes out-of-range values and …”<br>backup_test:352 “adds favorite custom cities missing …” |  | [ ] | [ ] |
| BKUP-14 \* | Restore: bundled cities get their current data, labels stay, two that become the same city are merged and the shown city keeps being shown. | lib/services/backup_service.dart:121-132 | backup_service_test:103 “restores the names the user gave cities”<br>backup_service_test:141 “resolves outdated bundled city metadata …”<br>backup_service_test:260 “opens the city that was shown when …” |  | [ ] | [ ] |
| BKUP-15 \* | If the cities cannot be stored, the previous favorites and custom cities are written back and restoring fails. | lib/services/backup_service.dart:134-143 | backup_service_test:297 “on a full disk fails and leaves the …” |  | [ ] | [ ] |
| BKUP-16 \* | If the index or any setting cannot be stored, restoring fails as well (the cities are already replaced then). | lib/services/backup_service.dart:150-153, lib/services/settings_provider.dart:208-258 | backup_service_test:326 “fails when a setting could not be stored” |  | [ ] | [ ] |
| BKUP-17 \* | Widgets with a custom city that the backup lacks return to the first favorite; other widget cities stay. | lib/services/backup_service.dart:144-149 | backup_service_test:246 “a widget lets go of a custom city the …” |  | [ ] | [ ] |
| BKUP-18 \* | Restored settings survive a restart; clock format, opacity and layout go to the widgets at once. | lib/services/backup_service.dart:155-159 | backup_service_test:209 “the restored settings survive a restart”<br>backup_service_test:30 “exports and restores favorites, custom …” |  | [ ] | [ ] |
| BKUP-19 \* | The pending mark is set before the save dialog opens and removed after success, cancel or failure; if the app died meanwhile it is reported once (START-05). | lib/services/backup_service.dart:73-95 | backup_service_test:359 “is reported once”<br>backup_service_test:371 “is not reported after a finished, …” |  | [ ] | [ ] |

## Logic: time

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| TIME-01 \* | Clock formats: `HH:mm:ss`, `HH:mm`, `hh:mm:ss a`, `hh:mm a`: always two digits, `AM`/`PM` in English in every language, normal space (`08:34 AM`). | lib/utils/time_utils.dart:32-50 | time_utils_test:20 “formats 24h time with and without …”<br>time_utils_test:33 “formats 12h time”<br>time_utils_test:46 “respects daylight saving time” |  | [ ] | [ ] |
| TIME-02 \* | Difference to local = offset of the city minus offset of the device at that instant. The device offset comes from the device's own zone. | lib/utils/time_utils.dart:57-61, lib/utils/device_city.dart:6-8 | time_utils_test:56 “is the zone offset minus the local …” |  | [ ] | [ ] |
| TIME-03 \* | Offsets as `+02:00`, `-05:30`, `+00:00`, `+13:45`; live offset `UTC+05:30`. | lib/utils/time_utils.dart:63-71,202-204 | time_utils_test:70 “formats positive, negative and zero …”<br>time_utils_test:298 “formats live UTC offset including DST …” |  | [ ] | [ ] |
| TIME-04 \* | Listed offset of a zone: that of 1 July of the current year (stored in `utc`, never shown). | lib/utils/time_utils.dart:73-80 | time_utils_test:79 “is the offset of 1 July, like the …”<br>time_utils_test:88 “keeps western Canada on fixed offsets …”<br>time_zones_test:28 “every bundled city lists the offset of …” |  | [ ] | [ ] |
| TIME-05 \* | Wall clock of a zone as a zone-less date-time, so the device's own clock change never shifts it. | lib/utils/time_utils.dart:97-105 | time_utils_test:133 “returns the local wall-clock time of …” |  | [ ] | [ ] |
| TIME-06 \* | Calendar days between two dates ignore the time of day and clock changes. | lib/utils/time_utils.dart:107-114 | time_utils_test:142 “counts calendar days regardless of the …”<br>time_utils_test:151 “is not affected by daylight saving …” |  | [ ] | [ ] |
| TIME-07 \* | Next change of a zone's offset within 14 days: instant and difference; transitions that do not change the offset are skipped. | lib/utils/time_utils.dart:116-139 | time_utils_test:222 “finds the end of daylight saving time …”<br>time_utils_test:230 “finds the start of daylight saving time …”<br>time_utils_test:238 “ignores changes beyond the window”<br>time_utils_test:248 “returns null for zones without daylight …”<br>time_utils_test:256 “announces no fall back in western …” |  | [ ] | [ ] |
| TIME-08 \* | Next change of the difference to the device within 14 days, exact to a minute (day steps, then bisection), only with the device's offset function; changes of less than half a day are ignored. | lib/utils/time_utils.dart:141-185 | time_utils_test:167 “finds the weeks New York is only five …”<br>time_utils_test:183 “finds a change of the clocks of the …”<br>time_utils_test:192 “is null while both change at once or …”<br>time_utils_test:206 “ignores the hour between two zones …” |  | [ ] | [ ] |
| TIME-09 \* | ISO week number and day of the year. | lib/utils/time_utils.dart:187-200 | time_utils_test:277 “handles regular dates and Jan 1 / Dec …”<br>time_utils_test:288 “counts 1-based days in normal and leap …” |  | [ ] | [ ] |
| TIME-10 \* | Coordinates with two decimals and N/S, E/W; values that round to zero are N and E. | lib/utils/time_utils.dart:206-214 | time_utils_test:308 “formats N/S and E/W with two decimal …” |  | [ ] | [ ] |
| TIME-11 \* | Clocks tick at the start of each device second. | lib/widgets/second_ticker.dart:31-39 | second_ticker_test:6 “rebuilds once per second until disposed” |  | [ ] | [ ] |

## Logic: sun and moon

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| SUNM-01 \* | Subsolar point (declination by cosine, equation of time) as used for day and night on map, overview and symbols. Port note: Dart's `%` never gives a negative result, Kotlin's does (use `mod`); this also applies to SUNM-03. | lib/utils/sun.dart:5-51 | map_geometry_test:178 “is over the tropic of cancer at the …”<br>map_geometry_test:184 “is over the equator at the March equinox”<br>map_geometry_test:190 “moves 15 degrees west per hour”<br>map_geometry_test:196 “tells day, twilight and night apart” |  | [ ] | [ ] |
| SUNM-02 \* | Day: sun above the horizon; twilight: down to 6° below; night: lower. | lib/utils/sun.dart:30-47 | map_geometry_test:196 “tells day, twilight and night apart” |  | [ ] | [ ] |
| SUNM-03 \* | Sunrise and sunset by the NOAA method (horizon -0.833°, three passes), within a minute of published times for Berlin, New York, Nairobi, Auckland, Ürümqi, Reykjavik, Longyearbyen; the sunset may be after midnight. | lib/utils/sun.dart:52-142 | sun_test:69 “the sun of $name matches the published …”<br>sun_test:105 “the sunset follows the sunrise on every …” |  | [ ] | [ ] |
| SUNM-04 \* | Polar day and polar night: no times, and which of the two it is; one of the times can be missing on the days they begin or end. | lib/utils/sun.dart:47-50,76-100 | sun_test:90 “near the poles the sun can stay up or …” |  | [ ] | [ ] |
| SUNM-05 \* | Sun times are those of the city's current date. A bundled city uses its own coordinates, a custom city only those of its weather report; unknown → null. | lib/utils/city_sun.dart:6-23 | sun_test:128 “is that of the day in the city”<br>sun_test:146 “of a custom city is that of the place …”<br>sun_test:167 “is unknown for a city without …” |  | [ ] | [ ] |
| SUNM-06 \* | Eight moon phases by the English name of wttr.in (case and spaces ignored) with emoji 🌑🌒🌓🌔🌕🌖🌗🌘; else unknown. | lib/models/weather.dart:346-370 | weather_test:134 “know all eight phases wttr.in sends”<br>weather_test:112 “accept numbers, padded strings and any …”<br>weather_test:122 “stay unknown for garbage”<br>weather_labels_test:28 “the moon phase is translated” |  | [ ] | [ ] |
| SUNM-07 \* | UV risk: ≤2 low, ≤5 moderate, ≤7 high, ≤10 very high, above extreme. | lib/models/weather.dart:372-387, lib/utils/weather_labels.dart:4-14 | weather_test:154 “UV risk follows the WHO scale”<br>weather_labels_test:11 “the UV index names its risk level” |  | [ ] | [ ] |

## Logic: weather

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| WTHR-01 \* | Request `GET <server>/<encoded zone>?format=j1[&lang=xx]`; the zone is percent-encoded including comma and slash, a space is `%20`. | lib/services/weather_service.dart:67-71 | weather_service_test:18 “encodes the location and adds the …”<br>weather_service_test:32 “passes the coordinates of a bundled city” |  | [ ] | [ ] |
| WTHR-02 \* | 15 s for the whole answer. Timeout or no connection = network failure; a status other than 200, broken JSON or missing `current_condition` = server failure. The body is read as UTF-8. | lib/services/weather_service.dart:57,73-101 | weather_service_test:79 “reports a network failure without cache”<br>weather_service_test:88 “reports a server failure for error …”<br>weather_service_test:100 “reports a server failure for unreadable …” |  | [ ] | [ ] |
| WTHR-03 \* | Current weather: code, description in the requested language (`lang_de`), else trimmed English; numbers come as strings, missing → 0; UV index missing, negative or no integer → unknown; location from `nearest_area`. | lib/models/weather.dart:63-83,146-160,453-469 | weather_test:17 “parses the current conditions”<br>weather_test:32 “falls back to the trimmed English …”<br>weather_test:58 “tolerates missing optional fields”<br>weather_test:98 “are parsed for now and each day”<br>weather_test:112 “accept numbers, padded strings and any …”<br>weather_test:122 “stay unknown for garbage” |  | [ ] | [ ] |
| WTHR-04 \* | Days: date, min/max in °C and °F, sunrise/sunset, UV, moon, hours (`time` 0, 300, ... 2100). Optional parts may be missing. | lib/models/weather.dart:249-270,419-429 | weather_test:37 “parses three days with astronomy and …”<br>weather_test:58 “tolerates missing optional fields” |  | [ ] | [ ] |
| WTHR-05 \* | A day is represented by its 12:00 slot, else the first; its chance of rain and snow is the highest of its hours. | lib/models/weather.dart:236-247 | weather_test:37 “parses three days with astronomy and …”<br>weather_test:267 “is the highest of the day” |  | [ ] | [ ] |
| WTHR-06 \* | Upcoming days start with today in the city; today is null once the forecast is used up. | lib/models/weather.dart:29-40 | weather_test:234 “is not the first one after midnight or …”<br>weather_test:243 “is unknown once the forecast is used up” |  | [ ] | [ ] |
| WTHR-07 \* | Upcoming hours: 8 slots, the first may have begun less than 90 minutes ago. | lib/models/weather.dart:42-56 | weather_test:293 “starts with the running slot and …”<br>weather_test:303 “includes a slot that started less than …”<br>weather_test:309 “is empty when the forecast is outdated” |  | [ ] | [ ] |
| WTHR-08 \* | Temperatures with sign and unit: `+18°C`, `0°C`, `-3°F`. | lib/models/weather.dart:5-12 | weather_test:210 “matches the wttr.in one-line format”<br>weather_test:215 “formats temperatures with sign” |  | [ ] | [ ] |
| WTHR-09 \* | Symbol by WorldWeatherOnline code (60 codes); 125 to 161 is fog; unknown code ✨. | lib/utils/weather_symbols.dart | weather_test:315 “uses the wttr.in emoji”<br>weather_test:323 “haze, dust and smoke are fog, also …” |  | [ ] | [ ] |
| WTHR-10 \* | At night ☀️ becomes 🌙, ⛅️ becomes ☁️, 🌦 becomes 🌧. | lib/utils/weather_symbols.dart:4-9 | weather_test:335 “a clear sky shows the moon at night” |  | [ ] | [ ] |
| WTHR-11 \* | The current symbol follows the sun at the location of the report at the moment it is shown; without a location it is day. | lib/models/weather.dart:135-142 | weather_test:345 “the current symbol follows the sun at …”<br>weather_test:355 “without a location the sun is assumed” |  | [ ] | [ ] |
| WTHR-12 \* | An hour is night before sunrise or from sunset on, by the wall-clock times of the report (`07:11 AM`). Special cases: sunset after midnight, only one of the two, both the same (= neither). | lib/models/weather.dart:292-329,471-477 | weather_test:365 “hours before sunrise and after sunset …”<br>weather_test:418 “midnight for both means neither”<br>weather_test:468 “a sunrise without a sunset is night …”<br>weather_test:474 “a sunset without a sunrise is night …”<br>weather_test:479 “a short night after midnight is only …” |  | [ ] | [ ] |
| WTHR-13 \* | Without sunrise and sunset: night if the sun is over the other half of the world, independent of how far the clocks are from the sun; without a location day. | lib/models/weather.dart:317-325 | weather_test:408 “polar night has night all day”<br>weather_test:443 “polar day has day all day”<br>weather_test:447 “without a location the sun is assumed”<br>weather_test:452 “do not depend on how far the clocks are …” |  | [ ] | [ ] |
| WTHR-14 \* | `refresh` always downloads, caches and falls back to the cache on failure; parallel calls for the same request share one download. | lib/services/weather_service.dart:103-117,153-180 | weather_service_test:43 “returns a fresh report and caches it”<br>weather_service_test:67 “falls back to the cache when offline”<br>weather_service_test:110 “does not mix up cached locations”<br>weather_service_test:205 “concurrent refreshes of the same place …” |  | [ ] | [ ] |
| WTHR-15 \* | `current` uses a report younger than 15 min, else the server failure of the last 2 min (with the last report), else refreshes. | lib/services/weather_service.dart:119-151 | weather_service_test:218 “current() uses a recent cache and …”<br>weather_service_test:235 “current() waits before it asks again”<br>weather_service_test:268 “current() still has the last report …”<br>weather_service_test:282 “a failed connection is retried without …”<br>weather_service_test:320 “current() downloads again after a …” |  | [ ] | [ ] |
| WTHR-16 \* | Server failures are remembered per request for 2 min; a success or a changed server clears them; connection failures are never held back. | lib/services/weather_service.dart:63-65,119-134 | weather_service_test:235 “current() waits before it asks again”<br>weather_service_test:254 “refresh() asks at once, and its success …”<br>weather_service_test:282 “a failed connection is retried without …” |  | [ ] | [ ] |

## Logic: search, sorting, names, device city

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| SRCH-01 \* | Folding: lower case, diacritics removed (Latin-1, Latin Extended-A, Vietnamese, pinyin), combining marks dropped, `ß` ss, `æ` ae, `œ` oe, `þ` th, `_` as space; `'`, `’`, `ʻ` and soft hyphen dropped; everything else stays. | lib/utils/search.dart:5-59 | search_test:6 “drops case and diacritics”<br>search_test:17 “spells out ligatures and ß”<br>search_test:22 “drops combining marks of decomposed …”<br>search_test:26 “ignores apostrophes and soft hyphens, …”<br>search_test:34 “keeps offsets as they are” |  | [ ] | [ ] |
| SRCH-02 \* | German spelling as an extra: ä ae, ö oe, ü ue, so `Muenchen`, `Munchen` and `münchen` all find München. | lib/utils/search.dart:42-69 | search_test:38 “spells out umlauts the German way if …”<br>search_test:54 “finds umlauts typed without dots or …” |  | [ ] | [ ] |
| SRCH-03 \* | Every word of the query must be contained, in any order; a blank query matches all. | lib/utils/search.dart:71-76 | search_test:46 “ignores case and diacritics of the text …”<br>search_test:62 “needs every word, in any order”<br>search_test:69 “an empty query matches everything”<br>city_sorting_test:80 “returns everything for an empty query” |  | [ ] | [ ] |
| SRCH-04 \* | A city is found by its English name, exonyms of the app language, English and local country, IANA zone and current offset; custom cities only by their own name, country, zone and offset. | lib/utils/place_names.dart:61-76, lib/utils/city_sorting.dart:39-51 | utils/place_names_test:100 “finds a city by its names and countries”<br>utils/place_names_test:115 “uses the names of the language and …”<br>utils/place_names_test:122 “of a custom city has no other names”<br>city_sorting_test:73 “matches name, country, time zone and …”<br>city_sorting_test:102 “cities are found by their German and …”<br>city_sorting_test:113 “diacritics do not matter”<br>city_sorting_test:119 “English finds no German names” |  | [ ] | [ ] |
| SORT-01 \* | Names are compared folded (code units), ties by the original text: Ägypten, Deutschland, Österreich, Polen. | lib/utils/search.dart:78-83 | search_test:74 “compareNames sorts letters with …” |  | [ ] | [ ] |
| SORT-02 \* | Custom cities always come first. By city: shown name; by country: local country, then name; by UTC: offset right now, west to east; by continent: IANA ID. The input list is not changed. Port note: Dart's sort is not stable, so the order among equals (by UTC) is not specified. | lib/utils/city_sorting.dart:8-37 | city_sorting_test:32 “sorts by name with custom cities first”<br>city_sorting_test:37 “sorts by country”<br>city_sorting_test:42 “sorts by UTC offset from west to east”<br>city_sorting_test:47 “sorts by the UTC offset of the season”<br>city_sorting_test:60 “sorts by time zone region”<br>city_sorting_test:65 “does not modify the input list”<br>city_sorting_test:124 “sorting by country uses the German names” |  | [ ] | [ ] |
| NAME-01 \* | Country in the app language by the ISO code of the flag, but only if the city names the English country of that flag; otherwise as entered. Other languages: English. | lib/utils/place_names.dart:24-34 | utils/place_names_test:32 “is translated by the flag”<br>utils/place_names_test:38 “stays as it is in English”<br>utils/place_names_test:43 “falls back to English for other …”<br>utils/place_names_test:47 “of a custom city with a bundled country …”<br>utils/place_names_test:52 “of an older custom city is shown as …” |  | [ ] | [ ] |
| NAME-02 \* | City name in the app language (`München`, `Munique`), custom cities as entered; the label comes first. | lib/utils/place_names.dart:36-50 | utils/place_names_test:65 “is the one of the language”<br>utils/place_names_test:72 “of a custom city is shown as entered”<br>utils/place_names_test:78 “the name the user gave a city comes …” |  | [ ] | [ ] |
| NAME-03 \* | Details: `[city name if labeled, ]country, UTC±hh:mm` with the current offset; empty parts are left out. | lib/utils/place_names.dart:52-59 | utils/place_names_test:78 “the name the user gave a city comes …”<br>utils/place_names_test:88 “details show the country and the offset …” |  | [ ] | [ ] |
| NAME-04 \* | The name tables are complete and equal to those of the Flutter app: countries in 5 languages, shown names and exonyms in de, es, fr, pt (keys `Name\|iso`). They need the notices of CLDR and GeoNames. | lib/data/place_names.g.dart, tool/generate_place_names.dart | data/place_names_test:22 “exist for every language of the app”<br>data/place_names_test:28 “name every country of the bundled …”<br>data/place_names_test:40 “keep the English names of cities.json”<br>data/place_names_test:47 “translate the countries”<br>data/place_names_test:59 “are the same in the macOS widget”<br>data/place_names_test:76 “give other names only for bundled cities”<br>data/place_names_test:96 “show the cities in the other languages”<br>data/place_names_test:133 “name the cities of GeoNames in the …”<br>data/place_names_test:143 “never show an alternative name where …”<br>data/place_names_test:157 “translate cities whose zone CLDR lists …”<br>data/place_names_test:165 “correct outdated and foreign names of …” |  | [ ] | [ ] |
| DEVC-01 \* | Device city: bundled cities of the locale's country whose zone has the device's offset now, on 1 January and on 1 July (UTC) of this year; capital first, then the largest. None without a country code or a match. | lib/utils/device_city.dart:10-59 | device_city_test:65 “prefers the capital of the locale's …”<br>device_city_test:72 “prefers the largest city if the country …”<br>device_city_test:81 “tells zones with and without daylight …”<br>device_city_test:89 “does not guess a city of another country”<br>device_city_test:99 “is null if no city matches” |  | [ ] | [ ] |

## Home screen widgets: data from the app

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| WDAT-01 \* | File `HomeWidgetPreferences`. For widgets without a city of their own: `city`, `weather`, `timeZone`; for widget 42 with its own city: `city_42`, `weather_42`, `timeZone_42`. All Strings. | lib/services/home_widget_service.dart:68-82,107-122 | home_widget_sync_test:43 “widgets without their own city show the …”<br>home_widget_sync_test:78 “a widget with its own city gets …” |  | [ ] | [ ] |
| WDAT-02 \* | Common keys: `favorites` (String, JSON `[{"name","timeZone"}]`, first five), `bgColor` = `primaryContainer`, `primaryColor` = `onPrimaryContainer`, `secondaryColor` = `primary` (Strings `#aarrggbb`), `widgetOpacity` (String `0.8`), `widgetLayout` (String), `use24hr` (Boolean). | lib/services/home_widget_service.dart:83-99,223-224 | home_widget_sync_test:56 “the list shows the first five favorites”<br>home_page_test:302 “only receives the stored city, never …” |  | [ ] | [ ] |
| WDAT-03 \* | home_widget 0.10 also writes a Boolean `home_widget.double.<key>` (false) beside every key. Nothing reads it here; the native app may ignore it, but must not trip over it. | plugin HomeWidgetPlugin.kt `saveWidgetData` | none |  | [ ] | [ ] |
| WDAT-04 \* | `weather` is a JSON list `[{"from": epoch millis, "icon", "temperature": "20°" without sign and unit, "text": "☁️ Cloudy +20°C"}]`: the report from its download on, then every forecast hour from 90 min before it. | lib/services/home_widget_sync.dart:135-162, lib/services/home_widget_service.dart:110-118 | home_widget_sync_test:104 “gets the forecast for while the app is …” |  | [ ] | [ ] |
| WDAT-05 \* | Without a report one part from now on: icon `🛜` (after a request) or `🛰️` (not asked yet), no temperature, text as in the app. | lib/services/home_widget_sync.dart:122-131 | home_widget_sync_test:154 “shows the status when a widget city has …”<br>widget_city_picker_test:69 “a slow download delays the …”<br>home_page_test:318 “does not keep the weather of the …” |  | [ ] | [ ] |
| WDAT-06 \* | Names in the app language or the label; weather in the app language and the chosen unit; forecast symbols by day and night. | lib/services/home_widget_sync.dart:29-46,99-133 | home_widget_sync_test:56 “the list shows the first five favorites”<br>home_widget_sync_test:104 “gets the forecast for while the app is …”<br>app_shell_test:749 “leaving Settings costs none and updates …” |  | [ ] | [ ] |
| WDAT-07 \* | Widgets without a city show the first favorite, not the city on screen. | lib/services/home_widget_sync.dart:14-16,77-83 | home_widget_sync_test:43 “widgets without their own city show the …”<br>home_page_test:721 “the widget shows the first city, not …” |  | [ ] | [ ] |
| WDAT-08 \* | A sync drops stored cities of widgets that no longer exist; if the installed widgets are unknown all are kept. Widgets that lost their city lose their three keys. | lib/services/home_widget_sync.dart:57-75 | home_widget_sync_test:93 “a widget that lost its own city shows …”<br>home_widget_sync_test:131 “removed widgets are forgotten”<br>home_widget_sync_test:143 “keeps all widget cities when the …” |  | [ ] | [ ] |
| WDAT-09 \* | Syncs and updates run one after another; weather for several cities is fetched in parallel, reports younger than 15 min are not fetched again. | lib/services/home_widget_sync.dart:23-46,78-83, lib/services/home_widget_service.dart:44-45,207-215 | home_page_test:374 “resuming downloads weather only when it …”<br>home_page_test:411 “repeated resumes during a download …” |  | [ ] | [ ] |
| WDAT-10 \* | A widget city chosen in the background gets its weather when the app is resumed; outdated weather is fetched again. | lib/pages/home/home_page.dart:62-65 | home_page_test:356 “a city chosen in the background gets …”<br>home_page_test:392 “resuming downloads outdated weather …”<br>app_shell_test:709 “returning to the app keeps the widgets …” |  | [ ] | [ ] |
| WDAT-11 \* | After writing, both providers are redrawn. Changing clock format, opacity or layout writes only those keys and redraws. | lib/services/home_widget_service.dart:36-39,101-103,188-221 | home_widget_sync_test:56 “the list shows the first five favorites”<br>widget_settings_page_test:83 “the home screen widget is updated once …” |  | [ ] | [ ] |
| WDAT-12 \* | Failures while updating widgets are only logged and never reach the user. | lib/services/home_widget_service.dart:207-215, lib/services/home_widget_sync.dart:94-96 | none |  | [ ] | [ ] |

## Home screen widgets: Android side

The Dart tests do not cover these two Kotlin classes; new Robolectric tests are needed.

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| WAND-01 | Class names stay `de.ericz.worldclockv2.WorldClockWidgetProvider`, `...WorldClockListWidgetProvider`, `...MainActivity`; both receivers exported, actions `APPWIDGET_UPDATE` and `es.antonborri.home_widget.action.UPDATE`; the list widget has the label `widget_list_name`. | android/app/src/main/AndroidManifest.xml:8-51 | none |  | [ ] | [ ] |
| WAND-02 | City widget info: min 180 x 40 dp, target 2 x 1 cells, resizable both ways, daily update (86,400,000 ms), preview layout, description `widget_description`, `configure` = MainActivity, `reconfigurable\|configuration_optional`. | android/app/src/main/res/xml/world_clock_widget_info.xml | none |  | [ ] | [ ] |
| WAND-03 | List widget info: min 180 x 110 dp, min resize height 70, target 3 x 2 cells, resizable, daily update, preview, no configuration. | android/app/src/main/res/xml/world_clock_list_widget_info.xml | none |  | [ ] | [ ] |
| WAND-04 | City widget, detailed: city name (Pacifico bitmap) top left, weather `☀️ 18°` (16 bold) top right, time bottom left (32 bold), date `EEE, d. MMM` (12, alpha 0.9) bottom right; padding 18 x 8. | android/app/src/main/res/layout/world_clock_widget.xml:18-111 | none |  | [ ] | [ ] |
| WAND-05 | City widget, compact: name left (46 dp high), time right (25, 12-hour 19). Any `widgetLayout` other than `compact` is detailed. | android/app/src/main/res/layout/world_clock_widget.xml:113-149, WorldClockWidgetProvider.kt:74-81,130-136 | none |  | [ ] | [ ] |
| WAND-06 | The time runs as TextClock in the zone of the city; 12- and 24-hour format are both set to `HH:mm` or `hh:mm a`, so the app's setting counts. AM/PM and the date follow the device language. | WorldClockWidgetProvider.kt:106-119 | none |  | [ ] | [ ] |
| WAND-07 | Android 8+: the detailed time shrinks from 32 to 14 sp to fit; Android 7: fixed 32 (24-hour) or 22 (12-hour). | WorldClockWidgetProvider.kt:120-129, android/app/src/main/res/layout/world_clock_widget.xml:69-92 | none |  | [ ] | [ ] |
| WAND-08 | Background: rounded shape (16 dp; Android 12+ `system_app_widget_background_radius`) tinted with `bgColor`, alpha = opacity * 255. Opacity is read from String, Float, Double, Long or Int, default 0.8, limited to 0.1..1. | WorldClockWidgetProvider.kt:83-104, WidgetSettings.kt:7-17, android/app/src/main/res/values-v31/dimens.xml | none |  | [ ] | [ ] |
| WAND-09 | Colors: city name `secondaryColor`, the rest `primaryColor`; defaults `#042c4d`, `#FFFFFF`, `#0aaea6`; unreadable colors fall back to them with alpha 204. | WorldClockWidgetProvider.kt:58-61,83-104 | none |  | [ ] | [ ] |
| WAND-10 | Name bitmap: 96 px text, cropped to the height of `ÅHlgjy`, 6 px padding, at most 1200 px wide (long names shrink); blank → Berlin; one bitmap for both layouts. | WorldClockWidgetProvider.kt:292-344 | none |  | [ ] | [ ] |
| WAND-11 | Before the first start of the app: Berlin, Europe/Berlin, no weather. After an update from 1.14 or older the old weather text is ignored until the next sync. | WorldClockWidgetProvider.kt:41-51,156-169 | none |  | [ ] | [ ] |
| WAND-12 | Weather now: the last part that has begun; the first one also before its time; none (hidden) three hours after the last one began. | WorldClockWidgetProvider.kt:153-177,339-340 | none |  | [ ] | [ ] |
| WAND-13 | At every update an alarm (`setWindow`, RTC, no wake-up, 10 min window) is set for the next weather change of any widget; it updates all city widgets while the app is closed. No exact alarm permission. | WorldClockWidgetProvider.kt:179-207,341-342 | none |  | [ ] | [ ] |
| WAND-14 | Deleting a widget removes its keys `city_`, `weather_`, `timeZone_`. | WorldClockWidgetProvider.kt:209-216 | none |  | [ ] | [ ] |
| WAND-15 | Restore on a new device (`onRestored`): keys in `HomeWidgetPreferences` and the entries of `flutter.widgetCities` move from old to new IDs, also when the two sets overlap. | WorldClockWidgetProvider.kt:218-290 | none |  | [ ] | [ ] |
| WAND-16 | List widget: one row per favorite: name (16 bold, `secondaryColor`, ellipsis), weekday `EEE` (12), time (20 bold), sharing the height; padding 18 x 6. No weather. Before the first start one row with Berlin. | WorldClockListWidgetProvider.kt:18-52,81-118, android/app/src/main/res/layout/world_clock_list_widget_row.xml | none |  | [ ] | [ ] |
| WAND-17 | Number of rows: height / 34 dp, between 2 and 5 (all five if the height is unknown), never more than favorites; portrait uses the max height option, landscape the min height. Resizing recomputes it at once. | WorldClockListWidgetProvider.kt:54-79,112-116 | none |  | [ ] | [ ] |
| WAND-18 | Tap on the city widget: activity intent with action `es.antonborri.home_widget.action.LAUNCH` and `worldclock://widget/<id>`; on a list row `worldclock://favorite/<index>`. From Android 14 with the background start options of the plugin. | WorldClockWidgetProvider.kt:138-146, WorldClockListWidgetProvider.kt:101-108, plugin HomeWidgetIntent.kt | none |  | [ ] | [ ] |
| WAND-19 | The URI leads to: the widget's own city, else the first favorite; the favorite at the index, else the first (the list may be older than the favorites). | lib/services/home_widget_service.dart:143-174 | widget_tap_test:161 “finds the city of the widget” |  | [ ] | [ ] |
| WAND-20 | Tap while the app is not running (cold start), running in front, running in the background: always the right city. | lib/main.dart:21,36, lib/pages/app_shell.dart:64-101 | widget_tap_test:78 “which starts the app”<br>widget_tap_test:87 “while the app shows another city” |  | [ ] | [ ] |
| WAND-21 | After process death, a tap recreates the activity with the old intent and delivers the new one: the new city counts. | MainActivity.kt:23-32 | none |  | [ ] | [ ] |
| WAND-22 | A recreated activity (rotation, process death) or a start from the recent apps does not repeat the tap: the city shown last is shown. | MainActivity.kt:9-21 | none |  | [ ] | [ ] |
| WAND-23 | `launchMode="singleTop"` and an empty `taskAffinity`: a widget tap does not stack activities, and the configuration runs as an activity of its own in the task of the launcher. | android/app/src/main/AndroidManifest.xml:8-12 | none |  | [ ] | [ ] |
| WAND-24 | Configuring a new widget and reconfiguring one (long press on Android 12+) open the picker for this widget ID; the other widgets do not change. | android/app/src/main/AndroidManifest.xml:26-29, lib/pages/widget_city_picker.dart | widget_city_picker_test:54 “choosing a city saves it and ends the …”<br>widget_city_picker_test:96 “reconfiguring marks the current city of …” |  | [ ] | [ ] |
| WAND-25 | Widgets placed with the Flutter app keep working after the update without opening the app, and show city, weather, colors and layout as before. | WorldClockWidgetProvider.kt, WorldClockListWidgetProvider.kt | none |  | [ ] | [ ] |
| WAND-26 | Widget picker previews (Android 12+) with sample content: city widget Berlin `☀️ 18°`; list New York, Berlin, Tokyo; always 24-hour. | android/app/src/main/res/layout/world_clock_widget_preview.xml, android/app/src/main/res/layout/world_clock_list_widget_preview.xml | none |  | [ ] | [ ] |

## Localization

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| L10N-01 | Languages en, de, es, fr, pt with the same 158 messages each; `loading` is never used. Text values are taken over unchanged from the ARB files, including emoji and line breaks. | lib/l10n/app_*.arb | arb_test:16 “an ARB file exists for every supported …”<br>arb_test:27 “$language translates every message of …” |  | [ ] | [ ] |
| L10N-02 | The app follows the languages of the device: region variants use the base language (de-AT → de, pt-PT and pt-BR → pt); without a supported one English. Android's per-app language setting works through `localeConfig`. | lib/app.dart:49-50, l10n.yaml, android/app/src/main/res/xml/locale_config.xml | app_test:36 “is English for an unsupported device …”<br>app_test:44 “is English for a device language of …”<br>app_test:50 “follows a supported device language”<br>app_test:55 “uses Portuguese for any Portuguese …”<br>app_test:60 “uses Portuguese for Brazil” |  | [ ] | [ ] |
| L10N-03 | A language change while the app is open relabels everything, asks for translated weather and syncs the widgets (`locale` is in `configChanges`; the activity is not recreated today). | android/app/src/main/AndroidManifest.xml:11, lib/pages/home/home_page.dart:82-87, lib/pages/home/city_page.dart:80-88 | home_page_test:454 “a language change while loading …”<br>custom_city_dialog_test:310 “a new app language relabels the picked …” |  | [ ] | [ ] |
| L10N-04 | The only plural is `forecast` (`=1` and `other`). The count is always 1 or more, so Android's `one`/`other` give the same result. `offsetChangeInDays`, `differenceChangeInDays` and `searchHint` have no plural (`1 found` stays). | lib/l10n/app_en.arb (`forecast`) | forecast_sheet_test:53 “leaves out the days that are over in …”<br>home_page_test:219 “tapping the weather opens the forecast” |  | [ ] | [ ] |
| L10N-05 | Weekdays (`EEEE`), the short date of older updates (`MMMd`) and the date in the widget preview (`EEE, d. MMM`) use the names of the app language from the table below. `java.time`/ICU data of older Android versions can differ (dots, `sept.`), so compare. | lib/pages/home/favorites_overview.dart:49, lib/utils/time_utils.dart:94, lib/pages/widget_settings.dart:176 | time_utils_test:118 “adds the date for older updates”<br>favorites_overview_test:100 “names the weekday of a city two days …”<br>favorites_overview_test:148 “shows names and days in the app language”<br>widget_settings_page_test:32 “the preview shows the date in the app …” |  | [ ] | [ ] |
| L10N-06 | 12-hour times keep the leading zero and English `AM`/`PM` in every language (also in Spanish, whose own form is `a. m.`); the hourly forecast shows `3 PM` without zero. 24-hour times have two digits in every language. | lib/utils/time_utils.dart:32-37, lib/pages/home/forecast_sheet.dart:206-207 | time_utils_test:33 “formats 12h time”<br>sun_times_chip_test:41 “follows the clock format”<br>home_page_test:121 “uses Fahrenheit and 12h times when …” |  | [ ] | [ ] |
| L10N-07 | Only the French app title is translated in the app (`Horloge Mondiale v2`); the launcher label is `World Clock v2` everywhere. | lib/l10n/app_fr.arb (`appTitle`), android/app/src/main/AndroidManifest.xml:4 | none |  | [ ] | [ ] |
| L10N-08 | Every language has a name of its own for each moon phase and UV risk. | lib/utils/weather_labels.dart | weather_labels_test:11 “the UV index names its risk level”<br>weather_labels_test:28 “the moon phase is translated”<br>weather_labels_test:43 “every language names every phase and …” |  | [ ] | [ ] |
| L10N-09 | Widget picker texts `widget_description`, `widget_list_name`, `widget_list_description` in five languages. | android/app/src/main/res/values*/strings.xml | none |  | [ ] | [ ] |

### Reference: date symbols

Taken from flutter_localizations 3.47.6, which the Dart app formats dates with. They are not in this repository.

| Language | `MMMd` | Short months (`MMM`) | Short weekdays (`EEE`), from Sunday | Weekdays (`EEEE`), from Sunday |
|---|---|---|---|---|
| en | `MMM d` | Jan, Feb, Mar, Apr, May, Jun, Jul, Aug, Sep, Oct, Nov, Dec | Sun, Mon, Tue, Wed, Thu, Fri, Sat | Sunday, Monday, Tuesday, Wednesday, Thursday, Friday, Saturday |
| de | `d. MMM` | Jan., Feb., März, Apr., Mai, Juni, Juli, Aug., Sept., Okt., Nov., Dez. | So., Mo., Di., Mi., Do., Fr., Sa. | Sonntag, Montag, Dienstag, Mittwoch, Donnerstag, Freitag, Samstag |
| es | `d MMM` | ene, feb, mar, abr, may, jun, jul, ago, sept, oct, nov, dic | dom, lun, mar, mié, jue, vie, sáb | domingo, lunes, martes, miércoles, jueves, viernes, sábado |
| fr | `d MMM` | janv., févr., mars, avr., mai, juin, juil., août, sept., oct., nov., déc. | dim., lun., mar., mer., jeu., ven., sam. | dimanche, lundi, mardi, mercredi, jeudi, vendredi, samedi |
| pt | `d 'de' MMM` | jan., fev., mar., abr., mai., jun., jul., ago., set., out., nov., dez. | dom., seg., ter., qua., qui., sex., sáb. | domingo, segunda-feira, terça-feira, quarta-feira, quinta-feira, sexta-feira, sábado |

### Reference: reorder actions of the favorites

| Language | up | down | to the start | to the end |
|---|---|---|---|---|
| en | Move up | Move down | Move to the start | Move to the end |
| de | Nach oben verschieben | Nach unten verschieben | An den Anfang verschieben | An das Ende verschieben |
| es | Mover hacia arriba | Mover hacia abajo | Mover al principio | Mover al final |
| fr | Déplacer vers le haut | Déplacer vers le bas | Déplacer vers le début | Déplacer vers la fin |
| pt | Mover para cima | Mover para baixo | Mover para o início | Mover para o final |

### Reference: names in the color picker

Worked out from the algorithm and the list of package colornames 0.2.0 with a small script, not by running the app; compare them with the Flutter app once.

red Red Orange, pink Razzmatazz, purple Dark Orchid, deepPurple Purple Heart, indigo Violet Blue, blue Dodger Blue, lightBlue Cyan Process, cyan Dark Turquoise, teal Gossamer, green Fruit Salad, lightGreen Voracious Green, lime Pear, yellow Maximum Yellow, amber Mikado Yellow, orange Yellow Orange, deepOrange Flamingo, brown Roman Coffee, grey Spanish Gray, blueGrey Smalt Blue.

## Accessibility and haptics

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| A11Y-01 | Floating bar item: one node, button, selected state, label of the tab; icon and text inside are hidden. The rail reads label and selected state likewise. | lib/widgets/floating_tab_bar.dart:99-117 | none |  | [ ] | [ ] |
| A11Y-02 | Page dots or their text: one node `City 2 of 3` (`cityPosition`). | lib/pages/home/home_page.dart:415-417 | home_page_test:641 “swiping shows the next city and loads …”<br>home_page_test:749 “shows the position as text when the …” |  | [ ] | [ ] |
| A11Y-03 | Weather line: button only with a report, tap hint `showForecast`; the arrow is labeled `showForecast`. | lib/pages/home/weather_section.dart:57-83 | none |  | [ ] | [ ] |
| A11Y-04 | Chips carry their tooltip (what the value is) for screen readers. | lib/widgets/info_chip.dart:59-64 | local_time_section_test:53 “announces that the difference to the …”<br>sun_times_chip_test:34 “shows both times as one span” |  | [ ] | [ ] |
| A11Y-05 | Chance of rain or snow is read as `Chance of snow 58%`, the UV index of a day as `UV 2 · low`. | lib/pages/home/forecast_sheet.dart:305-307,335-337 | forecast_sheet_test:71 “shows the chance of snow where it is …” |  | [ ] | [ ] |
| A11Y-06 | Overview row: one node with name, day, difference and time; in the split view with selected state. The day/night icon has no label. | lib/pages/home/favorites_overview.dart:93-95,199 | none |  | [ ] | [ ] |
| A11Y-07 | Fact row: label and value as one node. | lib/widgets/fact_list.dart:24 | none |  | [ ] | [ ] |
| A11Y-08 | Switch rows in Settings: one node that reads the title once, with the state. | lib/pages/settings/settings_widgets.dart:70-81 | settings_page_test:47 “screen readers hear each setting once” |  | [ ] | [ ] |
| A11Y-09 | Icon labels in Settings: `defaultTheme`, `showSeconds`, `setWttrServer`; save button `urlSaved`. The two "show seconds" switches and the reset button have no label of their own. | lib/pages/settings/settings_page.dart:258,316,322-334, lib/pages/settings/wttr_server_tile.dart:38,43-49,67 | none |  | [ ] | [ ] |
| A11Y-10 | Tooltips and labels in Cities: `sortList`, `searchCity`, `addCustomCity`, `showMap`/`showList`, `add` (suggestion), `edit` (pencil), `removeFromFavorites`, `reorderCity` (handle). | lib/pages/location/sort_menu.dart:21,42, lib/pages/location/location_page.dart:352-355,466,482,495, lib/pages/location/city_tile.dart:87,134,143,151 | location_page_test:122 “the last city cannot be removed”<br>location_page_test:706 “is suggested and added on request”<br>app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |
| A11Y-11 | Favorites can be reordered without dragging: actions "Move up", "Move down", "Move to the start", "Move to the end", as far as they apply. Flutter adds them itself (texts in the reference table). | Flutter SliverReorderableList, lib/pages/location/location_page.dart:372-382 | none |  | [ ] | [ ] |
| A11Y-12 | Tooltips in the app bar of Home: `showOverview`, `showSingleCity`; menu icons repeat their text; menus have the platform tooltip. | lib/pages/home/home_page.dart:217-226, lib/pages/home/home_menu.dart:53-60 | home_page_test:660 “the overview lists all cities and opens …”<br>home_page_test:691 “opens the overview when it was shown …” |  | [ ] | [ ] |
| A11Y-13 | About: back `ok`, link icons `openWebsite`. | lib/pages/about.dart:63,109-113 | none |  | [ ] | [ ] |
| A11Y-14 | The map has no semantics: markers and labels cannot be reached by a screen reader (the list can do everything the map can). | lib/widgets/world_map/world_map.dart:155-200 | none |  | [ ] | [ ] |
| A11Y-15 | Android widgets: content description of the name image = city, of the weather = full text (`☁️ Cloudy +20°C`); background image not important; time and date read by TextClock. | WorldClockWidgetProvider.kt:68-72, android/app/src/main/res/layout/world_clock_widget.xml:10-16,34-38 | none |  | [ ] | [ ] |
| A11Y-16 | Haptics. Light (`VIRTUAL_KEY`): all switches and check boxes, theme dropdown, home menu, sort menu, overview button, a city in the overview or split view, the weather line, adding or removing a favorite, the add button of Cities, rows widget settings, export and import, saving the server, choosing a widget city, back button of About. Selection (`CLOCK_TICK`): tabs. Medium (`KEYBOARD_TAP`): server reset. None: map toggle, tapping a map marker, tapping a favorite row, reordering, swiping, edit/delete menu of a custom city, color dropdown, all dialog buttons, layout choice, slider, source links of About. | lib/**/*.dart (`HapticFeedback`) | none |  | [ ] | [ ] |
| A11Y-17 | Usable with text scale 2.0: chips wrap, facts stack, clocks and names shrink, nothing overflows. | lib/widgets/info_chip.dart:47-54, lib/widgets/fact_list.dart:27-35 | info_chip_test:6 “a long label wraps instead of …”<br>fact_list_test:43 “long values with large fonts wrap …”<br>app_shell_test:972 “text x$scale, system bar of $inset dp” |  | [ ] | [ ] |

## Identity and build

| ID | Behaviour | Dart source | Dart test | Kotlin test | T | E |
|---|---|---|---|---|---|---|
| IDEN-01 \* | `applicationId` and namespace `de.ericz.worldclockv2`. | android/app/build.gradle:32,49 | none |  | [ ] | [ ] |
| IDEN-02 \* | minSdk 24; targetSdk and compileSdk 36 today (Flutter defaults). | android/app/build.gradle:33,52-53, Flutter FlutterExtension.kt | none |  | [ ] | [ ] |
| IDEN-03 \* | Version 1.14.1, versionCode 41. The released arm64 APK is built with `--target-platform` and not with `--split-per-abi`, so APK and App Bundle both carry 41 without an ABI offset; the native build needs more than 41. | pubspec.yaml (`version`), .github/workflows/release-apk.yaml | none |  | [ ] | [ ] |
| IDEN-04 \* | Signing from `android/key.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`; path relative to the app module); without `storeFile` the release build is signed with the debug key. The file is git-ignored. | android/app/build.gradle:24-28,65-91 | none |  | [ ] | [ ] |
| IDEN-05 \* | `assets/adi-registration.properties` (26 bytes) is in the APK, unchanged. | android/app/src/main/assets/adi-registration.properties | none |  | [ ] | [ ] |
| IDEN-06 \* | `localeConfig` with de, en, es, fr, pt; library resources limited to these languages. | android/app/src/main/res/xml/locale_config.xml, android/app/build.gradle:94-101 | none |  | [ ] | [ ] |
| IDEN-07 | Launcher icon: adaptive (foreground, background, monochrome for themed icons) and legacy PNGs in all densities. | android/app/src/main/res/mipmap-*/ | none |  | [ ] | [ ] |
| IDEN-08 | Splash, Android 12+: background `#0061A4`, dark `#141218`, icon `android12splash`, branding `android12branding`. | android/app/src/main/res/values-v31/styles.xml, android/app/src/main/res/values-night-v31/styles.xml | none |  | [ ] | [ ] |
| IDEN-09 | Splash below Android 12: `launch_background` (background, centered `splash`, `branding` at the bottom); the same in dark mode. | android/app/src/main/res/drawable/launch_background.xml, android/app/src/main/res/values/styles.xml | none |  | [ ] | [ ] |
| IDEN-10 \* | Fonts: Red Hat Display variable (94,800 bytes) and the Latin subset of Pacifico (118,652 bytes); app and widget use identical files, so one copy each is enough. Other scripts fall back to the system font. OFL texts belong to them. | android/app/src/main/res/font, fonts/, tool/subset_fonts.sh | none |  | [ ] | [ ] |
| IDEN-11 \* | Permissions: only INTERNET and VIBRATE. No exact alarm, no notification, no storage permission. (The `queries` entry for PROCESS_TEXT serves Flutter only.) | android/app/src/main/AndroidManifest.xml:2-3,58-63 | none |  | [ ] | [ ] |
| IDEN-12 \* | `allowBackup` is not set, so Android's backup is on by default; restoring widgets on a new device (WAND-15) relies on it. Keep it on. | android/app/src/main/AndroidManifest.xml:4-7 | none |  | [ ] | [ ] |
| IDEN-13 | `enableOnBackInvokedCallback="true"`: predictive back works, including the way from Cities and Settings to Clocks. | android/app/src/main/AndroidManifest.xml:5 | app_shell_test:316 “PopScope disables pop on …” |  | [ ] | [ ] |
| IDEN-14 | Rotation, resizing, dark mode, font size and language do not lose any state (open dialog, typed text, tab, shown city); today the activity handles them itself (`configChanges`). | android/app/src/main/AndroidManifest.xml:11 | app_shell_test:489 “stays when the layout changes”<br>app_shell_test:847 “the search keeps its text when the …” |  | [ ] | [ ] |
| IDEN-15 \* | Release build with R8 and resource shrinking, without dependency metadata; the arm64 APK stays below 10,485,760 bytes. | android/app/build.gradle:84-111, .github/workflows/ci.yml:74-83 | none |  | [ ] | [ ] |
| IDEN-16 | Update over the installed Flutter app (`adb install -r`, same key): favorites, own names, custom cities, settings and both kinds of widgets are still there; a widget tap opens the right city. | all of the above | none |  | [ ] | [ ] |

## Dart test catalogue

501 tests in 39 files, counted as `test(` and `testWidgets(` calls; `grep -rE "^\s*(test|testWidgets)\(" test` finds the same 501. Some calls stand in a loop or run in variants (noted), so `flutter test` reports more: 516 by reading, not by running. Each line: line number, group › name → rows it covers.

### test/app_test.dart (5)

- [ ] 36: app language › is English for an unsupported device language → L10N-02
- [ ] 44: app language › is English for a device language of another script → L10N-02
- [ ] 50: app language › follows a supported device language → L10N-02
- [ ] 55: app language › uses Portuguese for any Portuguese region → L10N-02
- [ ] 60: app language › uses Portuguese for Brazil → L10N-02

### test/data/cities_test.dart (10)

- [ ] 20: are hundreds of cities in nearly every country → DATA-27 (asset check)
- [ ] 26: have a GeoNames id each, no two the same → DATA-28
- [ ] 38: are told apart by name, country and time zone → DATA-28
- [ ] 51: have coordinates, which the weather is looked up by → DATA-28
- [ ] 65: have a population → DATA-28
- [ ] 77: include the capital of every country → DATA-28
- [ ] 92: have names in English, not in a transliteration → DATA-28
- [ ] 104: name their country like the other cities of the country → DATA-28
- [ ] 117: are sorted by country, then by name → DATA-28
- [ ] 131: keep the cities of earlier versions → DATA-28

### test/data/place_names_test.dart (11)

- [ ] 22: exist for every language of the app → NAME-04
- [ ] 28: name every country of the bundled cities in every language → NAME-04
- [ ] 40: keep the English names of cities.json → NAME-04
- [ ] 47: translate the countries → NAME-04
- [ ] 59: are the same in the macOS widget → NAME-04 (checks the Swift file of the macOS widget; stays with the Flutter app)
- [ ] 76: give other names only for bundled cities → NAME-04
- [ ] 96: show the cities in the other languages → NAME-04
- [ ] 133: name the cities of GeoNames in the other languages → NAME-04
- [ ] 143: never show an alternative name where the English one is preferred → NAME-04
- [ ] 157: translate cities whose zone CLDR lists under an older id → NAME-04
- [ ] 165: correct outdated and foreign names of the sources → NAME-04

### test/data/time_zones_test.dart (14)

- [ ] 18: every bundled city has a time zone in the shipped database → DATA-30
- [ ] 28: every bundled city lists the offset of 1 July as its utc → TIME-04
- [ ] 50: the time zones of the countries › are all in the shipped database → DATA-29
- [ ] 60: the time zones of the countries › exist for every country of the bundled cities → DATA-29
- [ ] 76: the time zones of the countries › include the zones of the bundled cities of the country → DATA-29
- [ ] 93: the time zones of the countries › offer all zones of large countries → DATA-29
- [ ] 123: the time zones of the countries › fold zones that have had the same time since 1981 → DATA-29
- [ ] 143: the time zones of the countries › keep the folded zones in the shipped database → DATA-29
- [ ] 176: the time zones of the countries › have the coordinates of their principal location → DATA-29
- [ ] 192: alias zones keep their daylight saving rules → DATA-30
- [ ] 207: a custom city saved with Europe/Busingen keeps its time → DATA-30
- [ ] 227: the shipped database has the 2026 rules of western Canada → DATA-30
- [ ] 241: the shipped database keeps Cuba on summer time until November 2027 → DATA-30
- [ ] 251: unknown zones fall back to UTC instead of throwing → DATA-30

### test/l10n/arb_test.dart (2)

- [ ] 16: an ARB file exists for every supported language and vice versa → L10N-01 (port as a check of the generated string resources)
- [ ] 27: $language translates every message of app_en.arb → L10N-01 (loop, 4 runs: de, es, fr, pt)

### test/models/backup_test.dart (14)

- [ ] 66: round-trips through JSON without losing data → BKUP-01, BKUP-02
- [ ] 100: ignores unknown keys for forward compatibility → BKUP-04
- [ ] 112: fills missing optional fields with defaults → BKUP-05
- [ ] 140: sanitizes out-of-range values and deduplicates favorites → BKUP-06, BKUP-13
- [ ] 173: rejects invalid JSON and non-object roots → BKUP-07
- [ ] 190: rejects wrong format or empty favorites → BKUP-08
- [ ] 211: rejects newer unsupported schema versions with version number → BKUP-09
- [ ] 232: generates a cross-platform date-based file name → BKUI-02, BKUP-03
- [ ] 242: keeps a city in an unknown time zone → BKUP-12
- [ ] 259: reads its own export of a custom city without a country or flag → BKUP-10
- [ ] 283: rejects a city without a name, time zone or weather place → BKUP-10
- [ ] 304: rejects flag paths with path traversal or separators → BKUP-11
- [ ] 325: rejects out-of-range or non-finite coordinates → BKUP-11
- [ ] 352: adds favorite custom cities missing from customCities without duplicates → BKUP-13

### test/models/city_test.dart (7)

- [ ] 6: City › is created from JSON → DATA-22, DATA-23
- [ ] 28: City › reads population and capital of a bundled city → DATA-22
- [ ] 46: City › maps flags of older versions to the bundled WebP files → DATA-25
- [ ] 56: City › is converted to JSON → DATA-22
- [ ] 67: City › survives a JSON round trip including custom fields → DATA-22
- [ ] 88: City › keeps the name the user gave it, which does not identify it → DATA-24
- [ ] 100: City › compares by identity fields, not by reference → DATA-24

### test/models/weather_test.dart (40)

- [ ] 17: WeatherReport.fromWttr › parses the current conditions → WTHR-03
- [ ] 32: WeatherReport.fromWttr › falls back to the trimmed English description → WTHR-03
- [ ] 37: WeatherReport.fromWttr › parses three days with astronomy and hourly forecasts → WTHR-04, WTHR-05
- [ ] 58: WeatherReport.fromWttr › tolerates missing optional fields → WTHR-03, WTHR-04
- [ ] 98: UV index and moon phase › are parsed for now and each day → WTHR-03
- [ ] 112: UV index and moon phase › accept numbers, padded strings and any case → SUNM-06, WTHR-03
- [ ] 122: UV index and moon phase › stay unknown for garbage → SUNM-06, WTHR-03
- [ ] 134: UV index and moon phase › know all eight phases wttr.in sends → SUNM-06
- [ ] 154: UV index and moon phase › UV risk follows the WHO scale → SUNM-07
- [ ] 172: UV index and moon phase › survive the cache → DATA-34
- [ ] 182: UV index and moon phase › older caches without them still load → DATA-36
- [ ] 201: UV index and moon phase › an unknown cached phase is dropped → DATA-36
- [ ] 210: summary › matches the wttr.in one-line format → WXUI-01, WTHR-08
- [ ] 215: summary › formats temperatures with sign → WTHR-08
- [ ] 222: survives a JSON round trip for the cache → DATA-34, DATA-35
- [ ] 234: the day in the city › is not the first one after midnight or while offline → WTHR-06
- [ ] 243: the day in the city › is unknown once the forecast is used up → WTHR-06
- [ ] 267: the chance of snow › is the highest of the day → WTHR-05
- [ ] 275: the chance of snow › survives the cache → DATA-34
- [ ] 282: the chance of snow › is none in the cache of older versions, which still loads → DATA-36
- [ ] 293: upcomingHours › starts with the running slot and continues into the next day → FCST-04, WTHR-07
- [ ] 303: upcomingHours › includes a slot that started less than 90 minutes ago → WTHR-07
- [ ] 309: upcomingHours › is empty when the forecast is outdated → WTHR-07
- [ ] 315: weatherSymbol › uses the wttr.in emoji → WTHR-09
- [ ] 323: weatherSymbol › haze, dust and smoke are fog, also where wttr.in has no emoji → WTHR-09
- [ ] 335: night › a clear sky shows the moon at night → WTHR-10
- [ ] 345: night › the current symbol follows the sun at the weather location → WTHR-11
- [ ] 355: night › without a location the sun is assumed → WTHR-11
- [ ] 365: night › hours before sunrise and after sunset are night → WTHR-12
- [ ] 408: night › without sunrise or sunset › polar night has night all day → WTHR-13
- [ ] 418: night › without sunrise or sunset › midnight for both means neither → WTHR-12
- [ ] 432: night › without sunrise or sunset › midnight for both in an older cache means neither as well → DATA-36
- [ ] 443: night › without sunrise or sunset › polar day has day all day → WTHR-13
- [ ] 447: night › without sunrise or sunset › without a location the sun is assumed → WTHR-13
- [ ] 452: night › without sunrise or sunset › do not depend on how far the clocks are from the sun → WTHR-13
- [ ] 468: night › without sunrise or sunset › a sunrise without a sunset is night only before it → WTHR-12
- [ ] 474: night › without sunrise or sunset › a sunset without a sunrise is night only after it → WTHR-12
- [ ] 479: night › without sunrise or sunset › a short night after midnight is only night until sunrise → WTHR-12
- [ ] 488: night › survives the cache → DATA-34
- [ ] 498: night › older caches without a location still load → DATA-36

### test/pages/about_page_test.dart (8)

- [ ] 12: parseAppVersion › strips the build number → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 16: parseAppVersion › accepts a version without build number → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 20: parseAppVersion › accepts quoted versions and trailing comments → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 25: parseAppVersion › accepts Windows line endings and extra spaces → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 29: parseAppVersion › ignores nested version keys → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 34: parseAppVersion › throws when there is no version entry → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 38: parseAppVersion › reads the version of the real pubspec.yaml → ABOU-03 (parses pubspec.yaml; natively only the versionName is left to check)
- [ ] 48: credits the data sources with their licenses → ABOU-02, ABOU-04

### test/pages/app_shell_test.dart (32)

- [ ] 82: compact layout (< 600 dp) › shows FloatingTabBar without NavigationRail and switches tabs → SHELL-01, SHELL-02, CITY-01
- [ ] 143: compact layout (< 600 dp) › shows FloatingTabBar at 400x840 and switches to Cities → SHELL-02, SHELL-22
- [ ] 164: compact layout (< 600 dp) › fits cleanly on a narrow 360 dp phone without overflow → SHELL-05, SHELL-22
- [ ] 175: compact layout (< 600 dp) › adding a favorite on Cities tab updates Clocks tab → SHELL-17
- [ ] 207: compact layout (< 600 dp) › pauses TickerMode for hidden tabs and re-enables on tab return → SHELL-08, SHELL-09 (TickerMode is Flutter; port as "hidden tab does not tick")
- [ ] 269: compact layout (< 600 dp) › hides FloatingTabBar and drops FAB bottom gap when keyboard is open → SHELL-12
- [ ] 316: compact layout (< 600 dp) › PopScope disables pop on Cities/Settings and system back returns to Clocks → SHELL-10, IDEN-13
- [ ] 375: tablet split-view layout (1024x768) › shows NavigationRail, HomePage master-detail split-view, and LocationPage list + map split-view → SHELL-02, SHELL-06, HOME-23, HOME-24, CITY-21, CITY-23
- [ ] 489: the shown city › stays when the layout changes → HOME-12, IDEN-14
- [ ] 517: the shown city › stays when a city before it is removed → HOME-08
- [ ] 533: the shown city › is the one of a restored backup → SHELL-19, CITY-05, BKUI-08
- [ ] 561: leaving the app from the Cities tab updates the widgets → SHELL-17
- [ ] 579: a city deleted beside the map does not come back → CITY-26, CUST-21
- [ ] 606: a custom city dialog that loads slowly stays in its tab → CUST-20
- [ ] 625: weather requests › editing the favorites costs none → SHELL-17, RFSH-12
- [ ] 642: weather requests › resizing the window or the keyboard costs none → HOME-32, RFSH-12
- [ ] 680: weather requests › $name: due weather waits until Clocks is shown again → RFSH-02, RFSH-06 (loop, 2 runs: phone, tablet)
- [ ] 694: weather requests › due weather waits as well if the hidden page is built anew → RFSH-06
- [ ] 709: weather requests › returning to the app keeps the widgets current in any tab → RFSH-06, WDAT-10
- [ ] 732: weather requests › a report the widgets got meanwhile is not downloaded again → RFSH-06
- [ ] 749: weather requests › leaving Settings costs none and updates the widgets → SHELL-18, RFSH-12, WDAT-06
- [ ] 765: weather requests › a server changed in Settings is asked once → RFSH-07, SETT-13
- [ ] 785: weather requests › a lost connection is retried when Clocks is shown again → RFSH-06
- [ ] 797: weather requests › another layout does not ask a server that just failed → RFSH-03, RFSH-11
- [ ] 819: an unsaved server keeps the Settings tab open → SHELL-11
- [ ] 847: the search keeps its text when the layout changes → CITY-05, IDEN-14
- [ ] 859: tells once that the last export was interrupted → START-05
- [ ] 919: scrolling › $name: a tap on the status bar scrolls the shown tab only → SHELL-21 (loop, 3 runs: phone, rail, split view; iOS only, nothing to port)
- [ ] 954: scrolling › beside the rail a checked city keeps its place → CITY-18
- [ ] 972: nothing covers anything › text x$scale, system bar of $inset dp → SHELL-05, SHELL-13, SHELL-14, HOME-11, CITY-21, CITY-24, A11Y-10, A11Y-17 (loop, 3 runs: text x1.0 bar 0, x1.0 bar 48, x2.0 bar 24)
- [ ] 1014: nothing covers anything › the rail fits above the keyboard of a landscape phone → SHELL-06, SHELL-15
- [ ] 1023: nothing covers anything › a cutout moves the pages beside the rail only once → SHELL-16

### test/pages/custom_city_dialog_test.dart (37)

- [ ] 169: the country menu stays below its field with the keyboard up → CUST-17
- [ ] 191: countries can be found by name or capital → CUST-03, CUST-04, CUST-05
- [ ] 223: the bundled countries can be told apart → CUST-04
- [ ] 259: in German › the countries are labeled and found in German → CUST-03, CUST-04, CUST-05
- [ ] 281: in German › the cities keep the English country → CUST-11
- [ ] 297: in German › a city entered in German finds its country → CUST-12
- [ ] 310: in German › a new app language relabels the picked country → CUST-16, L10N-03
- [ ] 367: in German › French labels China and Hong Kong apart → CUST-04
- [ ] 382: the time zone needs a country first → CUST-02, CUST-06
- [ ] 391: a country offers only its own time zones → CUST-07, CUST-08
- [ ] 420: a country with one time zone picks it → CUST-09
- [ ] 429: changing the country clears a time zone that does not fit → CUST-09
- [ ] 446: saving needs a name, a country and a time zone of it → CUST-02, CUST-06
- [ ] 480: saves the picked country with its flag and its own city data → CUST-11
- [ ] 506: editing a city of an older version › keeps a matching country and time zone → CUST-12
- [ ] 522: editing a city of an older version › without country takes the only country of its zone → CUST-12
- [ ] 536: editing a city of an older version › with a flag of no country takes the only country of its zone → CUST-12
- [ ] 551: editing a city of an older version › saves a typed country name as the one of its flag → CUST-12
- [ ] 572: editing a city of an older version › prefers the flag or name whose country has the zone → CUST-12
- [ ] 593: editing a city of an older version › shows a time zone of another country until it is fixed → CUST-14
- [ ] 627: editing a city of an older version › shows an unknown country until one of the list is picked → CUST-13
- [ ] 679: with the time zones of the tz database › a country offers all its zones, not only its cities' → CUST-07
- [ ] 703: with the time zones of the tz database › zones are sorted and can be found by where they apply → CUST-07, CUST-08
- [ ] 727: with the time zones of the tz database › a country with a single zone still picks it → CUST-09, CUST-10
- [ ] 740: with the time zones of the tz database › the zone of the bundled cities is preselected → CUST-07, CUST-09
- [ ] 770: with the time zones of the tz database › Germany offers only Europe/Berlin → CUST-10
- [ ] 783: with the time zones of the tz database › a zone with the time of another is found as that one → CUST-08
- [ ] 798: with the time zones of the tz database › a city saved with Europe/Busingen gets Europe/Berlin → CUST-15
- [ ] 828: with the time zones of the tz database › a zone with the time of another finds its country → CUST-09, CUST-15
- [ ] 844: with the time zones of the tz database › the time zone menu stays below its field with the keyboard up → CUST-17
- [ ] 868: with the time zones of the tz database › long lists of zones fit on a small phone → CUST-18
- [ ] 888: with the time zones of the tz database › an alias zone of a city is offered once → CUST-08, CUST-10
- [ ] 898: with the time zones of the tz database › a zone without a bundled city saves its own location → CUST-11
- [ ] 920: with the time zones of the tz database › a zone without a bundled city saves its offset → CUST-11
- [ ] 934: with the time zones of the tz database › a zone with a bundled city keeps saving its data → CUST-11
- [ ] 953: with the time zones of the tz database › a city of an older version gets the zone of its country → CUST-14
- [ ] 987: with the time zones of the tz database › a city of an older version keeps a zone that now fits → CUST-12

### test/pages/favorites_overview_test.dart (9)

- [ ] 49: lists the cities with time and difference to local time → HOME-16
- [ ] 72: uses the clock format of the settings → HOME-19
- [ ] 81: says when it is another day in the city → HOME-17
- [ ] 100: names the weekday of a city two days ahead → HOME-17, L10N-05
- [ ] 118: shows day and night → HOME-18
- [ ] 129: shows no sun for a city of unknown position → HOME-18
- [ ] 148: shows names and days in the app language → HOME-21, L10N-05
- [ ] 156: long names and long times fit on a small phone → HOME-20
- [ ] 181: tapping a city selects it → HOME-15

### test/pages/forecast_sheet_test.dart (3)

- [ ] 53: leaves out the days that are over in the city → FCST-05, FCST-06, L10N-04
- [ ] 64: shows no days of a forecast that is used up → FCST-05
- [ ] 71: shows the chance of snow where it is higher than that of rain → FCST-07, A11Y-05

### test/pages/home_page_test.dart (46)

Pumps `HomePage` without the shell, which is the standalone variant. Apart from the noted tests the behaviour is the same in the shell.

- [ ] 27: shows Berlin and its weather when nothing is selected → HOME-05, HOME-27, WXUI-01
- [ ] 41: shows the stored city → HOME-26, HOME-27, DATA-15
- [ ] 55: shows the country in the app language → HOME-27
- [ ] 64: shows sunrise and sunset with the extra info → WXUI-07, WXUI-10
- [ ] 73: shows sunrise and sunset without a connection → WXUI-08
- [ ] 92: shows the moon phase in the app language → WXUI-10
- [ ] 99: hides the moon phase when wttr.in does not send it → WXUI-10
- [ ] 110: hides extra info when disabled → HOME-27, WXUI-07
- [ ] 121: uses Fahrenheit and 12h times when configured → WXUI-01, L10N-06
- [ ] 133: requests translated weather for the app language → RFSH-08
- [ ] 146: shows a loading text until weather arrives → WXUI-02
- [ ] 158: shows recent cached weather without downloading → RFSH-01
- [ ] 170: shows outdated cached weather while offline → WXUI-05, RFSH-01
- [ ] 185: shows a connection error without cached weather → WXUI-03
- [ ] 194: shows an API error when wttr.in rejects the city → WXUI-04
- [ ] 203: recovers when the connection comes back → WXUI-13, RFSH-04
- [ ] 219: tapping the weather opens the forecast → WXUI-12, FCST-01, FCST-02, FCST-03, FCST-05, L10N-04
- [ ] 234: the forecast shows the UV index and the moon phase → FCST-03, FCST-06
- [ ] 254: the forecast hides the UV index and moon phase without data → FCST-03
- [ ] 271: weather is not tappable before it loaded → WXUI-03
- [ ] 282: reloads the weather after returning from settings → HOME-31 (standalone only)
- [ ] 302: home screen widget › only receives the stored city, never the default → HOME-04, RFSH-13, WDAT-02
- [ ] 318: home screen widget › does not keep the weather of the previous city → WDAT-05 (goes through the standalone "Manage cities" button; behaviour applies to the shell)
- [ ] 356: home screen widget › a city chosen in the background gets its weather on resume → HOME-32, WDAT-10
- [ ] 374: home screen widget › resuming downloads weather only when it is outdated → WDAT-09
- [ ] 392: home screen widget › resuming downloads outdated weather again → WDAT-10
- [ ] 411: home screen widget › repeated resumes during a download fetch each city once → WDAT-09
- [ ] 433: weather requests › a changed server is not answered by a running request → RFSH-07 (goes through the standalone Settings button; behaviour applies to the shell)
- [ ] 454: weather requests › a language change while loading requests translations → RFSH-08, L10N-03
- [ ] 473: weather requests › an older answer does not overwrite a newer one → RFSH-09
- [ ] 494: weather requests › an older answer does not overwrite a recent cached report → RFSH-09
- [ ] 519: weather requests › pulling down asks a server again that just failed → WXUI-13, RFSH-04
- [ ] 535: weather requests › changing to a server that just failed asks it at once → RFSH-07 (goes through the standalone Settings button; behaviour applies to the shell)
- [ ] 563: weather requests › returning to the app during a retry does not start another → RFSH-02, RFSH-05
- [ ] 582: weather requests › returning to the app retries at once, but not a failing server → RFSH-03, RFSH-05
- [ ] 629: multiple cities › migrates the single city of older versions → HOME-09, DATA-15
- [ ] 641: multiple cities › swiping shows the next city and loads its weather → HOME-06, HOME-09, RFSH-10, A11Y-02
- [ ] 660: multiple cities › the overview lists all cities and opens the tapped one → HOME-01, HOME-13, HOME-14, HOME-15, A11Y-12
- [ ] 691: multiple cities › opens the overview when it was shown last → HOME-01, HOME-13, DATA-12, A11Y-12
- [ ] 712: multiple cities › opens the city shown last → HOME-07
- [ ] 721: multiple cities › the widget shows the first city, not the one on screen → WDAT-07
- [ ] 733: multiple cities › keeps showing the same city after the list changed → HOME-08 (goes through the standalone "Manage cities" button; behaviour applies to the shell)
- [ ] 749: multiple cities › shows the position as text when the dots do not fit → HOME-10, A11Y-02
- [ ] 781: multiple cities › remembers the shown city after it moved further back → HOME-08 (goes through the standalone "Manage cities" button; behaviour applies to the shell)
- [ ] 819: cached weather › other cities load from a new server once they are shown → RFSH-10 (goes through the standalone Settings button; behaviour applies to the shell)
- [ ] 848: cached weather › a recent report in another language is not reused → RFSH-08

### test/pages/local_time_section_test.dart (10)

- [ ] 38: announces a daylight saving time change → LOCT-03
- [ ] 44: says tomorrow and today → LOCT-03
- [ ] 53: announces that the difference to the device changes → LOCT-02, A11Y-04
- [ ] 73: announces only one of both changes → LOCT-04
- [ ] 82: shows nothing without a change → LOCT-04
- [ ] 91: is hidden without the extra info → LOCT-04, LOCT-06
- [ ] 99: lists the info chosen in the settings in a fixed order → LOCT-05
- [ ] 121: shows the time difference and the week by default → LOCT-05
- [ ] 131: leaves out the list when nothing is chosen for it → LOCT-06
- [ ] 141: shows no coordinates for a custom city → LOCT-07

### test/pages/location_page_test.dart (32)

Pumps `LocationPage` without the shell (standalone, with a check button).

- [ ] 44: shows the stored city as favorite → CITY-11, DATA-15
- [ ] 57: checking cities adds and removes favorites → CITY-13, CITY-16
- [ ] 77: a city tapped on the map is added on request only → CITY-22, CITY-24, CITY-25
- [ ] 104: the check button adds the city tapped on the map → CITY-27 (standalone only)
- [ ] 122: the last city cannot be removed → CITY-14, A11Y-10
- [ ] 135: favorites can be removed and reordered → CITY-13, CITY-15
- [ ] 195: the tapped city keeps its place › when it becomes a favorite → CITY-18 (2 runs: Android and iOS scroll physics; port the Android one)
- [ ] 223: the tapped city keeps its place › when it is no favorite anymore → CITY-18
- [ ] 244: the tapped city keeps its place › but not at the top of the list → CITY-19
- [ ] 259: the tapped city keeps its place › and a tap on the status bar still scrolls to the top → CITY-20 (iOS only, nothing to port)
- [ ] 279: search filters the list → CITY-02, CITY-03
- [ ] 324: in German › the countries are shown in German → CITY-16
- [ ] 336: in German › the cities are shown with their German names → CITY-17
- [ ] 348: in German › search finds German names → CITY-04
- [ ] 378: adds a custom city to the favorites → CUST-01, CUST-19
- [ ] 406: a custom city can get a zone of its country without a city → CUST-11
- [ ] 471: a name of the user's own › is shown for the favorite and its widget → CITY-12, CITY-17, RENM-02, RENM-05
- [ ] 493: a name of the user's own › is gone when it is empty or the one of the city → RENM-03
- [ ] 510: a name of the user's own › stays when the dialog is canceled → RENM-01, RENM-04
- [ ] 531: a name of the user's own › of a custom city is edited with the rest of it → CITY-12
- [ ] 551: editing a favorite custom city keeps its place → CUST-19
- [ ] 587: a favorite custom city whose country is renamed stays in place → CUST-19
- [ ] 624: editing a custom city does not make it a favorite → CUST-19
- [ ] 652: deleting the selected custom city falls back to Berlin → CUST-21
- [ ] 706: the city of the device's time zone › is suggested and added on request → CITY-07, CITY-08, A11Y-10
- [ ] 731: the city of the device's time zone › is the one of the device, not of the app → CITY-09
- [ ] 736: the city of the device's time zone › changes when the app is opened again after a journey → CITY-10
- [ ] 748: the city of the device's time zone › is not guessed in another country than the device's → CITY-09
- [ ] 754: the city of the device's time zone › is not suggested if it is a favorite → CITY-09
- [ ] 759: the city of the device's time zone › is not suggested once it is checked in the list → CITY-10
- [ ] 772: the city of the device's time zone › is not suggested if no city matches → CITY-09
- [ ] 777: the city of the device's time zone › is not suggested while searching or on the map → CITY-03, CITY-22

### test/pages/settings_page_test.dart (15)

Pumps `SettingsPage` without the shell (standalone), except the last test.

- [ ] 23: toggles update the settings immediately → SETT-07, SETT-08
- [ ] 37: tapping the text of a setting toggles it → SETT-08, SETT-10
- [ ] 47: screen readers hear each setting once → A11Y-08
- [ ] 56: theme mode can be changed without restart → THEME-04, SETT-02
- [ ] 68: shows the color picker only for custom colors → SETT-03
- [ ] 81: rejects an invalid wttr.in server → SETT-12, SETT-13
- [ ] 92: saves a valid wttr.in server → SETT-11, SETT-13, SETT-15
- [ ] 104: warns about an unsaved server before leaving → SETT-16 (standalone only; for the tab see app_shell_test:819)
- [ ] 117: exports a backup and shows confirmation → BKUI-01, BKUI-02
- [ ] 142: a second tap while the save dialog is open does nothing → BKUI-04
- [ ] 173: imports a backup after confirmation and updates settings → BKUI-07, BKUI-08
- [ ] 229: tells when a backup could not be restored → BKUI-07, BKUI-09
- [ ] 265: shows an error dialog for an unsupported backup schema version → BKUI-06
- [ ] 293: toggles the extra info and hides the choice when master off → SETT-09
- [ ] 314: embedded mode hides back button and floating action button → SETT-01

### test/pages/widget_city_picker_test.dart (5)

- [ ] 25: lists the favorites first and marks the widget city → PICK-01, PICK-02, PICK-03
- [ ] 40: shows and finds the countries in the app language → PICK-02
- [ ] 54: choosing a city saves it and ends the configuration → PICK-04, PICK-05, WAND-24
- [ ] 69: a slow download delays the configuration only briefly → PICK-04, PICK-05, WDAT-05
- [ ] 96: reconfiguring marks the current city of the widget → PICK-03, WAND-24

### test/pages/widget_settings_page_test.dart (6)

- [ ] 21: the preview label is readable in light mode → WSET-02
- [ ] 32: the preview shows the date in the app language → WSET-03, L10N-05
- [ ] 46: the preview shows the selected city in its time zone → WSET-03
- [ ] 63: the preview follows the 12-hour setting → WSET-03, WSET-04
- [ ] 72: the compact preview fits a 12-hour time → WSET-05
- [ ] 83: the home screen widget is updated once the slider is released → WSET-06, WDAT-11

### test/pages/widget_tap_test.dart (6)

- [ ] 78: which starts the app → START-03, WAND-20
- [ ] 87: while the app shows another city → SHELL-20, HOME-30, WAND-20
- [ ] 100: from the overview, another tab and an open forecast → SHELL-20, HOME-30
- [ ] 121: on a page of its own if it is no favorite → HOME-29
- [ ] 136: but does not throw away what is being entered → SHELL-11, SHELL-20
- [ ] 161: finds the city of the widget → WAND-19

### test/services/backup_service_test.dart (13)

- [ ] 30: exports and restores favorites, custom cities and settings → BKUI-02, BKUP-01, BKUP-18
- [ ] 103: restores the names the user gave cities → BKUP-14
- [ ] 121: returns null when user cancels file picker → BKUI-05
- [ ] 128: throws invalidJson on non-UTF-8 file bytes → BKUP-07
- [ ] 141: resolves outdated bundled city metadata on restore → BKUP-14
- [ ] 180: rejects oversized backup payloads → BKUP-08
- [ ] 209: restore › the restored settings survive a restart → DATA-07, BKUP-02, BKUP-18
- [ ] 246: restore › a widget lets go of a custom city the backup does not have → BKUP-17
- [ ] 260: restore › opens the city that was shown when cities before it become one → BKUP-14
- [ ] 297: restore › on a full disk fails and leaves the cities as they were → BKUP-15
- [ ] 326: restore › fails when a setting could not be stored → BKUP-16
- [ ] 359: an export that never finished › is reported once → DATA-21, BKUP-19
- [ ] 371: an export that never finished › is not reported after a finished, canceled or failed one → BKUI-03, DATA-21, BKUP-19

### test/services/city_repository_test.dart (21)

- [ ] 30: loads the bundled cities → DATA-27
- [ ] 38: loads the time zones of the countries once → DATA-27
- [ ] 54: every bundled city has a bundled flag image → CITY-28, DATA-27
- [ ] 67: every bundled flag image belongs to a bundled city → DATA-27
- [ ] 82: maps PNG flags stored by older versions to the bundled WebP → DATA-25
- [ ] 112: loads stored bundled cities with the current bundled data → DATA-26
- [ ] 141: a city keeps the name the user gave it with the current data → DATA-26
- [ ] 164: keeps stored cities that are no longer bundled → DATA-26
- [ ] 180: appends saved custom cities to the bundled ones → DATA-17
- [ ] 189: stores and restores the selected city → DATA-15
- [ ] 197: ignores broken stored data → DATA-16, DATA-17, DATA-23
- [ ] 208: favorites › start with Berlin on a fresh install → DATA-16
- [ ] 212: favorites › take over the single city of older versions → DATA-15
- [ ] 218: favorites › are stored in order and keep the first as selection → DATA-14, DATA-15
- [ ] 225: favorites › ignore duplicates and fall back on broken data → DATA-14, DATA-15
- [ ] 242: favorites › remember the city shown last → DATA-18
- [ ] 250: widget cities › are stored per widget and can be removed → DATA-19, DATA-20
- [ ] 265: widget cities › follow an edited or deleted custom city → DATA-20
- [ ] 290: widget cities › do not lose concurrent changes → DATA-20
- [ ] 306: widget cities › ignore broken data → DATA-19
- [ ] 314: widget cities › include those saved by another instance of the app → DATA-19

### test/services/home_widget_sync_test.dart (8)

- [ ] 43: widgets without their own city show the first favorite → WDAT-01, WDAT-07
- [ ] 56: the list shows the first five favorites → WDAT-02, WDAT-06, WDAT-11
- [ ] 78: a widget with its own city gets suffixed keys → WDAT-01
- [ ] 93: a widget that lost its own city shows the first favorite → WDAT-08
- [ ] 104: gets the forecast for while the app is closed → WDAT-04, WDAT-06
- [ ] 131: removed widgets are forgotten → WDAT-08
- [ ] 143: keeps all widget cities when the installed widgets are unknown → WDAT-08
- [ ] 154: shows the status when a widget city has no weather → WDAT-05

### test/services/settings_provider_test.dart (5)

- [ ] 11: SettingsProvider › has sensible defaults without stored values → DATA-03, DATA-04, DATA-05, DATA-06, DATA-08, DATA-09, DATA-10, DATA-11, DATA-12
- [ ] 30: SettingsProvider › loads values stored by previous app versions → DATA-01, DATA-03, DATA-04, DATA-05, DATA-06, DATA-08, DATA-09, DATA-10, DATA-11
- [ ] 63: SettingsProvider › falls back to defaults for invalid stored values → DATA-03, DATA-09
- [ ] 76: SettingsProvider › setters notify listeners and persist values → SETT-04, DATA-03, DATA-04, DATA-05, DATA-06, DATA-08, DATA-09, DATA-10, DATA-11, DATA-13
- [ ] 110: SettingsProvider › stored values survive a reload → THEME-06, DATA-09

### test/services/weather_service_test.dart (22)

- [ ] 18: buildUri › encodes the location and adds the language → WTHR-01
- [ ] 32: buildUri › passes the coordinates of a bundled city → WTHR-01
- [ ] 43: refresh › returns a fresh report and caches it → WTHR-14
- [ ] 67: refresh › falls back to the cache when offline → WTHR-14
- [ ] 79: refresh › reports a network failure without cache → WTHR-02
- [ ] 88: refresh › reports a server failure for error responses → WTHR-02
- [ ] 100: refresh › reports a server failure for unreadable data → WTHR-02
- [ ] 110: refresh › does not mix up cached locations → WTHR-14
- [ ] 122: cache › keeps only the most recently fetched locations → DATA-31
- [ ] 152: cache › has room for many favorites and widget cities → DATA-31
- [ ] 174: cache › keeps reports that finish downloading together → DATA-32
- [ ] 192: cache › ignores a corrupted cache → DATA-32
- [ ] 205: sharing › concurrent refreshes of the same place share one download → WTHR-14
- [ ] 218: sharing › current() uses a recent cache and refreshes an old one → WTHR-15
- [ ] 235: after an error of the server › current() waits before it asks again → WTHR-15, WTHR-16
- [ ] 254: after an error of the server › refresh() asks at once, and its success ends the wait → WTHR-16
- [ ] 268: after an error of the server › current() still has the last report meanwhile → WTHR-15
- [ ] 282: after an error of the server › a failed connection is retried without waiting → WTHR-15, WTHR-16
- [ ] 292: cache per request › keeps reports of other languages and servers apart → DATA-31
- [ ] 320: cache per request › current() downloads again after a language change → WTHR-15
- [ ] 331: cache per request › offline, a report in another language is better than none → DATA-33
- [ ] 342: cache per request › offline, a report cached by version 1.10 is used → DATA-33

### test/utils/city_sorting_test.dart (12)

- [ ] 32: sortCities › sorts by name with custom cities first → SORT-02
- [ ] 37: sortCities › sorts by country → SORT-02
- [ ] 42: sortCities › sorts by UTC offset from west to east → SORT-02
- [ ] 47: sortCities › sorts by the UTC offset of the season → SORT-02
- [ ] 60: sortCities › sorts by time zone region → SORT-02
- [ ] 65: sortCities › does not modify the input list → SORT-02
- [ ] 73: filterCities › matches name, country, time zone and UTC case-insensitively → SRCH-04
- [ ] 80: filterCities › returns everything for an empty query → SRCH-03
- [ ] 102: in German › cities are found by their German and English names → SRCH-04
- [ ] 113: in German › diacritics do not matter → SRCH-04
- [ ] 119: in German › English finds no German names → SRCH-04
- [ ] 124: in German › sorting by country uses the German names → SORT-02

### test/utils/device_city_test.dart (5)

- [ ] 65: prefers the capital of the locale's country → DEVC-01
- [ ] 72: prefers the largest city if the country has no capital in the zone → DEVC-01
- [ ] 81: tells zones with and without daylight saving time apart → DEVC-01
- [ ] 89: does not guess a city of another country → DEVC-01
- [ ] 99: is null if no city matches → DEVC-01

### test/utils/place_names_test.dart (12)

- [ ] 32: country › is translated by the flag → NAME-01
- [ ] 38: country › stays as it is in English → NAME-01
- [ ] 43: country › falls back to English for other languages → NAME-01
- [ ] 47: country › of a custom city with a bundled country is translated → NAME-01
- [ ] 52: country › of an older custom city is shown as entered → NAME-01
- [ ] 65: name › is the one of the language → NAME-02
- [ ] 72: name › of a custom city is shown as entered → NAME-02
- [ ] 78: the name the user gave a city comes first → RENM-05, NAME-02, NAME-03
- [ ] 88: details show the country and the offset of the day → NAME-03
- [ ] 100: searchText › finds a city by its names and countries → SRCH-04
- [ ] 115: searchText › uses the names of the language and English only → SRCH-04
- [ ] 122: searchText › of a custom city has no other names → SRCH-04

### test/utils/search_test.dart (11)

- [ ] 6: foldForSearch › drops case and diacritics → SRCH-01
- [ ] 17: foldForSearch › spells out ligatures and ß → SRCH-01
- [ ] 22: foldForSearch › drops combining marks of decomposed letters → SRCH-01
- [ ] 26: foldForSearch › ignores apostrophes and soft hyphens, reads _ as space → SRCH-01
- [ ] 34: foldForSearch › keeps offsets as they are → SRCH-01
- [ ] 38: foldForSearch › spells out umlauts the German way if asked → SRCH-02
- [ ] 46: matchesSearch › ignores case and diacritics of the text and the query → SRCH-03
- [ ] 54: matchesSearch › finds umlauts typed without dots or spelled out → SRCH-02
- [ ] 62: matchesSearch › needs every word, in any order → SRCH-03
- [ ] 69: matchesSearch › an empty query matches everything → SRCH-03
- [ ] 74: compareNames sorts letters with diacritics with their base → SORT-01

### test/utils/sun_test.dart (6)

- [ ] 69: the sun of $name matches the published times → SUNM-03 (loop, 7 runs: Berlin, New York, Nairobi, Auckland, Ürümqi, Reykjavik, Longyearbyen)
- [ ] 90: near the poles the sun can stay up or down all day → SUNM-04
- [ ] 105: the sunset follows the sunrise on every day of the year → SUNM-03
- [ ] 128: citySunTimes › is that of the day in the city → SUNM-05
- [ ] 146: citySunTimes › of a custom city is that of the place of its weather → WXUI-08, SUNM-05
- [ ] 167: citySunTimes › is unknown for a city without coordinates → SUNM-05

### test/utils/time_utils_test.dart (25)

- [ ] 20: formatTimeInZone › formats 24h time with and without seconds → TIME-01
- [ ] 33: formatTimeInZone › formats 12h time → TIME-01, L10N-06
- [ ] 46: formatTimeInZone › respects daylight saving time → TIME-01
- [ ] 56: differenceToLocal › is the zone offset minus the local offset → TIME-02
- [ ] 70: formatOffset › formats positive, negative and zero offsets → TIME-03
- [ ] 79: listedUtcOffset › is the offset of 1 July, like the bundled cities list it → TIME-04
- [ ] 88: listedUtcOffset › keeps western Canada on fixed offsets after July 2026 → TIME-04
- [ ] 105: formatUpdateTime › shows only the time for today → WXUI-06
- [ ] 118: formatUpdateTime › adds the date for older updates → WXUI-06, L10N-05
- [ ] 133: wallClockIn › returns the local wall-clock time of the zone → TIME-05
- [ ] 142: calendarDaysBetween › counts calendar days regardless of the time of day → TIME-06
- [ ] 151: calendarDaysBetween › is not affected by daylight saving changes of the device → TIME-06
- [ ] 167: nextDifferenceChange › finds the weeks New York is only five hours behind Berlin → TIME-08
- [ ] 183: nextDifferenceChange › finds a change of the clocks of the device alone → TIME-08
- [ ] 192: nextDifferenceChange › is null while both change at once or neither does → TIME-08
- [ ] 206: nextDifferenceChange › ignores the hour between two zones changing one after the other → TIME-08
- [ ] 222: nextOffsetChange › finds the end of daylight saving time in Berlin → TIME-07
- [ ] 230: nextOffsetChange › finds the start of daylight saving time in New York → TIME-07
- [ ] 238: nextOffsetChange › ignores changes beyond the window → TIME-07
- [ ] 248: nextOffsetChange › returns null for zones without daylight saving time → TIME-07
- [ ] 256: nextOffsetChange › announces no fall back in western Canada after July 2026 → TIME-07
- [ ] 277: isoWeekNumber › handles regular dates and Jan 1 / Dec 31 ISO edge cases → TIME-09
- [ ] 288: dayOfYear › counts 1-based days in normal and leap years → TIME-09
- [ ] 298: liveUtcOffset › formats live UTC offset including DST and half-hour zones → TIME-03
- [ ] 308: formatCoordinates › formats N/S and E/W with two decimal places → TIME-10

### test/utils/weather_labels_test.dart (3)

- [ ] 11: the UV index names its risk level → SUNM-07, L10N-08
- [ ] 28: the moon phase is translated → SUNM-06, L10N-08
- [ ] 43: every language names every phase and risk level → L10N-08

### test/widgets/fact_list_test.dart (2)

- [ ] 28: a short pair shares a line, a long one is stacked → LOCT-08
- [ ] 43: long values with large fonts wrap instead of overflowing → LOCT-08, A11Y-17

### test/widgets/info_chip_test.dart (1)

- [ ] 6: a long label wraps instead of overflowing → WXUI-11, A11Y-17

### test/widgets/map_geometry_test.dart (15)

- [ ] 13: MapProjection › maps the corners and the equator → WMAP-01
- [ ] 27: MapProjection › keeps the proportions of the map → WMAP-01
- [ ] 39: landCells › contains continents but not oceans → WMAP-04
- [ ] 47: landCells › covers about a third of the map → WMAP-04
- [ ] 56: dotDiameter › is 62% of a cell at the zoom level the grid is drawn from → WMAP-05
- [ ] 62: dotDiameter › shrinks on the map as the zoom grows, growing on screen → WMAP-05
- [ ] 78: LandGrid › is coarse for the whole map and fine when zoomed in → WMAP-04
- [ ] 90: LandGrid › decodes the cells with their sines and cosines, in bands → WMAP-07
- [ ] 118: LandGrid › knows the coarse cell of every cell of both grids → WMAP-10
- [ ] 138: LandGrid › the fine grid shows the same continents, in more detail → WMAP-04
- [ ] 160: cityPosition › uses coordinates of the city or of its time zone → WMAP-16
- [ ] 178: sun › is over the tropic of cancer at the June solstice noon → SUNM-01
- [ ] 184: sun › is over the equator at the March equinox → SUNM-01
- [ ] 190: sun › moves 15 degrees west per hour → SUNM-01
- [ ] 196: sun › tells day, twilight and night apart → WMAP-06, SUNM-01, SUNM-02

### test/widgets/second_ticker_test.dart (2)

- [ ] 6: rebuilds once per second until disposed → HOME-28, LOCT-09, TIME-11
- [ ] 26: pauses while tickers are off and shows the time afterwards → SHELL-09

### test/widgets/sun_times_chip_test.dart (4)

- [ ] 34: shows both times as one span → WXUI-09, A11Y-04
- [ ] 41: follows the clock format → WXUI-09, L10N-06
- [ ] 48: says which time it is when the other is missing → WXUI-09
- [ ] 61: says that it is polar day or night → WXUI-09

### test/widgets/world_map_labels_test.dart (7)

- [ ] 28: isMarkerVisible › draws big cities, capitals and custom cities at every zoom → WMAP-12
- [ ] 39: isMarkerVisible › draws smaller cities once zoomed in → WMAP-12
- [ ] 48: isLabelVisible › labels a selected city at every zoom level → WMAP-13
- [ ] 55: isLabelVisible › labels bigger cities sooner → WMAP-13
- [ ] 61: isLabelVisible › labels capitals like big cities → WMAP-13
- [ ] 65: isLabelVisible › labels custom cities like metropolises → WMAP-13
- [ ] 69: isLabelVisible › labels a city of an older version without population late → WMAP-13

### test/widgets/world_map_test.dart (15)

- [ ] 60: keeps proportions and covers the screen → WMAP-01
- [ ] 68: opens centered on the selected city → WMAP-02
- [ ] 77: does not scroll past the edge of the map → WMAP-02, WMAP-03
- [ ] 85: draws the fine land grid once zoomed in → WMAP-04
- [ ] 101: tapping a marker selects its city → WMAP-15
- [ ] 110: tapping next to all markers selects nothing → WMAP-15
- [ ] 126: the land with the time of the tapped city › belongs to the nearest city → WMAP-10
- [ ] 138: the land with the time of the tapped city › is the same as when every city is compared → WMAP-10
- [ ] 171: the land with the time of the tapped city › is found fast enough for a tap → WMAP-10
- [ ] 191: the land with the time of the tapped city › shares its offset right now, whatever the zone → WMAP-09
- [ ] 205: the land with the time of the tapped city › is found again once the list of cities changed → WMAP-10
- [ ] 234: the land with the time of the tapped city › is drawn in another color once a city is tapped → WMAP-09
- [ ] 255: the land with the time of the tapped city › is painted on both grids without errors → WMAP-09
- [ ] 269: the sun stands still while tickers are off → WMAP-08
- [ ] 298: wide screens never crash while centering → WMAP-02

## Suspected bugs in the original

Reported only; unless an entry says otherwise, the native app behaves the same. BUG-01 to BUG-21 were found by reading and not tried out, the others while porting. The last column says how sure the finding is.

| ID | Place | What looks wrong | Certainty |
|---|---|---|---|
| BUG-01 | lib/models/weather.dart:93,100 (with lib/services/weather_service.dart:97,144-147 and lib/pages/home/city_page.dart:138,163) | `fetchedAt` is stored as local time without an offset and read back in the zone the device has then. After travelling west (or when summer time ends) a cached report seems to come from the future, so it counts as current for up to the difference plus 15 minutes and neither the page nor the widgets ask for new weather. After travelling east it looks older than it is. "Last updated" shows a wrong time in both cases. | high |
| BUG-02 | lib/services/city_repository.dart:103-114 and 127-144 | One unreadable entry makes the whole list unreadable: all custom cities count as gone, or the favorites fall back to `selectedOption`. The next save then overwrites the stored data for good. The user is not told. | high (only with damaged data) |
| BUG-03 | lib/services/backup_service.dart:136-153 | If the index or a setting cannot be stored, restoring reports a failure although favorites and custom cities are already replaced, and settings partly. Only a failure while storing the cities is rolled back. | high (only on a storage error) |
| BUG-04 | lib/pages/location/location_page.dart:252-272 and 281-288 | Adding a custom city with the same name, country and zone as an existing one lists it twice (both are checked together). Deleting one of them removes the shared favorite and the widget city although the other one is still there. | high |
| BUG-05 | lib/models/backup.dart:302 and 319-322 | Duplicate favorites are dropped first and `currentCityIndex` is only clamped afterwards, so with a duplicate before it the index points to another city than in the file. The app itself never writes such a file. | high, small effect |
| BUG-06 | lib/models/backup.dart:104-107 and lib/pages/widget_settings.dart:102-105 | A backup may set the opacity to 0.0, but the slider starts at 0.1. Flutter's Slider asserts that the value is in range, so the widget settings fail in a debug build; the effect in a release build was not tried. The Android widget limits it to 0.1. | medium |
| BUG-07 | lib/pages/home/city_page.dart:130-139 | After a server error a page that stays open asks again only after 15 minutes, although `WeatherService.retryInterval` (2 minutes) is described as the wait "after a failure before asking again unprompted" and a page built anew or a return to the app does ask after 2 minutes. May be intended. | unsure |
| BUG-08 | lib/pages/location/custom_city_dialog.dart:513 | The confirm button says "Add" also when an existing city is edited. | high (wording) |
| BUG-09 | lib/pages/settings/settings_widgets.dart:94 | The button text `OK` is hard-coded, while the app has a translation (`ok`, Spanish "Aceptar") and uses it elsewhere. | high (wording) |
| BUG-10 | lib/l10n/app_en.arb (`serverSuccessNotice`, `apiUpdateNotice`) | "server setted" is wrong English. Both texts promise an update "in a maximum of 30 seconds"; the code has no such interval, the new server is asked as soon as Clocks is shown. | high (wording) |
| BUG-11 | lib/pages/settings/wttr_server_tile.dart:43-49 and 67 | For screen readers the save button is called "URL saved" before anything was saved, and the reset button has no name. | high (accessibility) |
| BUG-12 | lib/pages/settings/settings_page.dart:314-337 | The two "Show seconds" switches have no name for screen readers; "World clock" and "Local" are separate texts. | high (accessibility) |
| BUG-13 | lib/pages/home/favorites_overview.dart:198-201 | The day/night icon has no description, so the information is missing for screen readers. | high (accessibility) |
| BUG-14 | lib/pages/settings/wttr_server_tile.dart:24-28 | Servers with a port, a path or without a dot (`http://192.168.1.5:8002`, `http://localhost`) are refused, which rules out many self-hosted wttr.in servers. A backup with such a server silently gets the default one. May be intended. | unsure |
| BUG-15 | lib/utils/city_sorting.dart:28-29 | Sorting by UTC and by continent has no second criterion and Dart's sort is not stable, so cities with the same offset or zone appear in an arbitrary order. | medium, small effect |
| BUG-16 | lib/widgets/world_map/world_map_painter.dart:310-319 with lib/pages/location/location_page.dart:258,284 | The list of cities is changed in place, so `oldDelegate.cities != cities` never notices it. Editing a custom city that is no favorite beside the open map (from 840 dp) may leave its old marker or name until something else repaints the map. Found by reading, not tried. | unsure |
| BUG-17 | lib/services/weather_service.dart:206-213 | The place is cut out of the cache key at `\|`. For a custom city with `\|` in its name the older report from another language or server is not found after a failed request. | high, very rare |
| BUG-18 | lib/pages/location/location_page.dart:107-113 | The suggestion needs the region of the first device locale. If a language without a region is set for the app (Android 13 per-app languages list only `de`, `en`, ...), the region may be missing and nothing is suggested. Depends on the Android version, not tried. | unsure |
| BUG-19 | android/app/src/main/kotlin/de/ericz/worldclockv2/WorldClockListWidgetProvider.kt:26,33-37,89-90 | Unlike the city widget, the list widget does not catch broken JSON or colors; the receiver would crash. The app never writes such values. | medium, very rare |
| BUG-20 | android/app/src/main/kotlin/de/ericz/worldclockv2/WorldClockListWidgetProvider.kt:69-79 | The number of rows depends on the orientation at the time of the update. If the launcher rotates and sends no new options, it stays that of the other orientation until the next update. Not tried. | unsure |
| BUG-21 | lib/pages/location/location_page.dart:50,93-102 with lib/widgets/world_map/world_map.dart:142-152 | From 840 dp the map is laid out in the first frame, when the favorites are still the placeholder `[Berlin]`, and it is centered only then and after a size change. On a tablet it therefore opens on Berlin, whatever the first favorite is. Found by reading, not tried. | medium to high |
| BUG-22 | lib/services/home_widget_sync.dart:145 | The symbol of the current weather on a widget goes by the time of the download, its text by that of the sync, so they can disagree after sunset. | high, small effect |
| BUG-23 | lib/models/weather.dart:465 | An empty translation of wttr.in gives no description instead of the English one. | high, rare |
| BUG-24 | android/app/src/main/kotlin/de/ericz/worldclockv2/WorldClockWidgetProvider.kt | The clock of a widget follows the time zone rules of the phone, not those of the app: on Android 14 Havana is an hour later in the app than on its widget. Pull request 85 hands the widgets fixed offsets. | seen on the emulator |
| BUG-25 | lib/pages/app_shell.dart:249-256 with the scaffold of the page | Beside the rail the room of the keyboard is taken twice, so on a phone in landscape nothing is left of the city list while searching. Not copied. | seen on the emulator |
| BUG-26 | lib/pages/location/custom_city_dialog.dart:413,452 | After picking a country whose name is part of another one listed before it, "done" on the keyboard picks the other one: Sudan becomes South Sudan, Guinea Equatorial Guinea, Rusia Bielorrusia. The menu highlights the first label that contains the text. | seen in a test |
| BUG-27 | lib/pages/location/rename_city_dialog.dart:42 | The dialog for a name has no room in landscape with the keyboard open: the field shrinks to a line with the text across it, and the buttons stick out of the dialog, as its content does not scroll. | seen in a test |
| BUG-28 | lib/pages/location/custom_city_dialog.dart | The arrows that open the country and time zone menus have no name for screen readers. | high (accessibility) |
| BUG-29 | the same | A tap on a country or time zone field that has to scroll into view closes its menu at once, so it takes a second tap or a letter (320 dp, font size 2.0, landscape, or a tablet with the keyboard open). | seen in a test |
| BUG-30 | the same | After a country or zone was picked, the first arrow key takes the highlight away and the next one starts at the first entry again. The arrow keys also do not scroll the list, so the highlighted entry can be out of sight. | seen in a test |
| BUG-31 | the same | The scroll bar of an open menu starts lower than the list, by the height of the status bar. | seen on the emulator, small effect |
| BUG-32 | lib/pages/home/home_page.dart:299-319 | After a very hard swipe the pager swings into the page after next, which then asks for its weather. | seen in a test, small effect |
| BUG-33 | lib/pages/home/home_page.dart:213-237, lib/pages/location/location_page.dart:416 | The app bar stays tinted when the overview, or the list of cities, is left while it is scrolled. | seen in a test, small effect |
| BUG-34 | lib/pages/home/forecast_sheet.dart:64-65, lib/pages/about.dart:70-73, lib/pages/widget_settings.dart:43 | The end of the forecast, of the About page and, in landscape, of the widget settings lies under the navigation bar. | seen on the emulator |
| BUG-35 | lib/pages/home/forecast_sheet.dart:141-143 | The tiles of the hours are always 112 dp high: from text scale 1.3 on the chance of rain is cut off, at 2.0 the temperature as well. | seen on the emulator |
| BUG-36 | lib/pages/home/forecast_sheet.dart | On a narrow screen or with big fonts the names of the days break inside a word ("Tomorro-w"). | seen on the emulator |
| BUG-37 | lib/pages/home/home_menu.dart:58 | The icons of the menu repeat their text for screen readers. | high (accessibility) |
| BUG-38 | lib/pages/settings/settings_page.dart:318 | At a width of 320 dp the second switch for the seconds reaches beyond the content of its card. | seen on the emulator |
| BUG-39 | lib/pages/settings/settings_page.dart:284 | The row for the color is always 70 dp high, so its title is cut off at 320 dp and with large letters. | seen on the emulator |
| BUG-40 | lib/pages/home/weather_section.dart:93 | The line "Last updated" cannot shrink; with a wide font it overflows on a narrow phone. | seen in a test |
| BUG-41 | lib/models/weather.dart:269,388 | Only the current temperature is required. A missing one in the forecast is shown as 0 degrees. | high, only with incomplete answers |
| BUG-42 | lib/models/backup.dart:408,425 | The limit of 300 characters also counts for `weatherZone`, which is "name, country", and the name field has no limit: a custom city with a name of about 290 characters makes the app refuse its own backup. | high, very rare |
| BUG-43 | lib/pages/home/favorites_overview.dart:155-217 | With seconds switched on, the width of the digits decides whether the line below the name fits, so rows change their height from one second to the next: "Yesterday · -11:00" in the list beside the city on a tablet, "Today · +00:00" on a phone 320 dp wide. | seen on the emulator in both apps |
| BUG-44 | lib/pages/about.dart:63 | For screen readers the back button of the About page is called "OK". | high (accessibility) |
| BUG-45 | android/app/src/main/res/layout/world_clock_widget.xml:71-111 | Where a launcher makes the city widget narrower than the 180 dp it asks for, the date leaves the time almost no room and only its last digits can be seen (two of five columns on a small phone with Android 9, 137 dp). | seen on the emulator with the native app, which has the same layout |
