# Releasing the native app

Nothing here is active. The workflows of the repository still build the Flutter app; [workflows/ci-native.yml](workflows/ci-native.yml) and [workflows/release-native.yaml](workflows/release-native.yaml) are drafts to copy to `.github/workflows/`. The rules of the stores behind them are in [STORES.md](STORES.md).

## Local builds

```bash
./gradlew :app:assembleDebug                      # signed with the debug key
./gradlew :app:testDebugUnitTest :app:lintRelease
./gradlew :app:assembleRelease -Parm64Only        # as published: app-arm64-v8a-release.apk
./gradlew :app:bundleRelease                      # for Google Play
```

JDK 17 or newer and the Android SDK are enough; Flutter is not needed. The city list, time zones and flags come from `../assets`, so both apps always show the same data.

A release build is signed with the key in `native-android/key.properties` (`storeFile` relative to `app/`), in the format of `android/key.properties`. Without that file it is signed with the debug key and cannot be published.

## Generated files

They are committed. After a change of the source, run from the root of the repository (needs `flutter pub get`):

| Source | Command | Result |
|---|---|---|
| `lib/l10n/*.arb` | `dart run native-android/tools/generate_strings.dart` | `res/values*/strings.xml` |
| `lib/data/place_names.g.dart` | `dart run native-android/tools/generate_place_names.dart` | `assets/place_names/` |
| Dart package `intl` | `dart run native-android/tools/generate_date_names.dart` | `util/DateNamesData.kt` |
| `lib/widgets/world_map/land_mask.dart` | `dart run native-android/tools/generate_land_mask.dart` | `assets/data/land_mask.bin` |
| Icons used in `lib/` | `python3 native-android/tools/generate_icons.py` (needs fonttools) | `res/drawable/ic_*.xml` |
| `seedColors` in `data/Settings.kt` and `reference/colors.json` | `python3 native-android/tools/generate_splash.py` | `res/values*/splash*.xml`, the splash screens in the colors of the app |
| The Dart code itself | `TZ=Europe/Berlin flutter test native-android/tools/reference` | `app/src/test/resources/reference/`, the values the Kotlin tests compare with; also after a change of `assets/data` |

## Changing over from Flutter

1. Add `fastlane/metadata/android/<language>/changelogs/43.txt` with at most 500 bytes and the same texts in `distribution/whatsnew`, in all five languages. Drafts are in [release-notes/](release-notes/); they cover what is new since 1.15.0, which already had pull requests 82 to 86: the native app, the widgets that load their weather by themselves, the narrow widgets, the splash screen in the colors of the app, and that weather servers need `https://` now. If an earlier state is released first, leave out what it does not have. `full_description.txt` in the same folders already says that widgets load weather in the background every few hours, which is only true from the native app on. The texts in the Play Console have to say the same; they are in `docs/google-play-listing-translations.md`. `tools/check_release.sh origin/main` tells what is missing; the draft of the CI runs it for every pull request that changes `app/build.gradle.kts`, against the branch it goes into.
2. Copy the drafts to `.github/workflows/`. Remove the Android steps of `ci.yml` and the whole `release-apk.yaml`; `release-desktop.yaml` stays, since Linux, macOS and Windows are still built with Flutter.
3. Decide where the version lives. The native app has its own in `app/build.gradle.kts` (`versionCode`, `versionName`), the desktop apps theirs in `pubspec.yaml`. One release tag for both only works if both name the same version. `tool/check_release.sh` in `ci.yml` asks for release notes for the version code in `pubspec.yaml` as well, so with another version for the desktop apps that step has to go. The last Flutter version, 1.15.0, took the version code 42, so the native app has 43. If another Flutter version is released before the native one, it takes 43 and the native app needs a higher one; raise it in `AppManifestTest` as well.
4. Compare the signed APK with the published one: `tools/compare_apks.sh`.
5. Release to the internal testing track of Google Play first, and update a real installation from Play there. Play and GitHub sign with different keys, so test both ways of updating.
6. Tell IzzyOnDroid about the new build steps before the tag is pushed.

## Pre-releases

They stay on GitHub: `release-native.yaml` uploads only other releases to Google Play, as its last step, since a version code cannot be used twice. A pre-release that is turned into a release later does not reach Google Play either, because GitHub starts the workflow only when it is published for the first time. Publish a new release for that.

## Going back

A user cannot go back to the Flutter version without uninstalling, because its version code is lower. The data stays readable for it, also the weather that was loaded last; only 1.14.1 and older drop that and load it again.
