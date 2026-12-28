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
| The Dart code itself | `flutter test native-android/tools/reference` | `app/src/test/resources/reference/`, the values the Kotlin tests compare with; also after a change of `assets/data` |

## Changing over from Flutter

1. Add `fastlane/metadata/android/<language>/changelogs/42.txt` and update `distribution/whatsnew` in all five languages. Drafts are in [release-notes/](release-notes/); they cover the changes since 1.14.1, so also those of the pull requests 82 to 84, and mention that weather servers need `https://` now. Google Play allows 500 characters.
2. Copy the drafts to `.github/workflows/`. Remove the Android steps of `ci.yml` and the whole `release-apk.yaml`; `release-desktop.yaml` stays, since Linux, macOS and Windows are still built with Flutter.
3. Decide where the version lives. The native app has its own in `app/build.gradle.kts` (`versionCode`, `versionName`), the desktop apps theirs in `pubspec.yaml`. One release tag for both only works if both name the same version.
4. Compare the signed APK with the published one: `tools/compare_apks.sh`.
5. Release to the internal testing track of Google Play first, and update a real installation from Play there. Play and GitHub sign with different keys, so test both ways of updating.
6. Tell IzzyOnDroid about the new build steps before the tag is pushed.

A user cannot go back to the Flutter version without uninstalling, because its version code is lower. The data stays readable for it.
