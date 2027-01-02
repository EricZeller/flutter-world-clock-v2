# Releasing the native app

The Android app is this one, the Flutter app is built for the web, Linux, macOS and Windows. Both have the same version. The rules of the stores are in [STORES.md](STORES.md).

| Event | Workflow | Result |
|---|---|---|
| Pull request | `ci-android.yml`, `ci.yml` | Tests and builds of both apps, no secrets |
| Push to `main` | `release-android.yaml` | Signed APK and bundle as files of the run |
| Pre-release, e.g. `v2.1.0-beta.1` | `release-android.yaml` | APK on GitHub, bundle in the open test of Google Play (track `beta`) |
| Release, e.g. `v2.1.0` | `release-android.yaml`, `release-web.yaml`, `release-desktop.yaml` | APK and desktop apps on GitHub, bundle for all users of Google Play, web app on GitHub Pages |

IzzyOnDroid takes the APK of each release by itself and leaves pre-releases out.

## A new version

1. Raise the version in `pubspec.yaml` and `app/build.gradle.kts` in the same way, e.g. `2.1.0-beta.1+210` and `versionName = "2.1.0-beta.1"`, `versionCode = 210`. Every beta and the final version need a higher version code, as Play takes each only once. After 2.0.0-beta.1, which has 100, they begin at 200: all others up to 199 are kept for the [Flutter app](#if-izzyondroid-stays-with-the-flutter-app).
2. Write what is new to `distribution/whatsnew`, in all five languages with at most 500 bytes each. A final version also needs the same texts as `fastlane/metadata/android/<language>/changelogs/<versionCode>.txt`, for IzzyOnDroid.
3. Merge the pull request. `tools/check_release.sh`, which the CI runs, tells what is missing.
4. Publish a release on GitHub with the tag `v<versionName>` on `main`. For a beta tick "Set as a pre-release"; the workflow refuses a beta without the tick, as it would go to all users.

Publish the final version as a release of its own. A pre-release that is turned into a release later does not start the workflows, because GitHub reports only the first time it is published.

A fix for the published version while `main` is already further: branch off its tag, fix it there and raise the version code above all that were used, betas included. Publish the release from a tag on this branch and bring the fix to `main`.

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
| `lib/widgets/world_map/land_mask.dart` | `dart run native-android/tools/generate_land_mask.dart` | `assets/data/land_mask.dat` |
| Icons used in `lib/` | `python3 native-android/tools/generate_icons.py` (needs fonttools) | `res/drawable/ic_*.xml` |
| `seedColors` in `data/Settings.kt` and `reference/colors.json` | `python3 native-android/tools/generate_splash.py` | `res/values*/splash*.xml`, the splash screens in the colors of the app |
| The Dart code itself | `TZ=Europe/Berlin flutter test native-android/tools/reference` | `app/src/test/resources/reference/`, the values the Kotlin tests compare with; also after a change of `assets/data` |

## Before the first native release

1. Set up the open test in the Play Console (countries, feedback address) and let the service account of the workflow release to test tracks.
2. Make `android`, the job of `ci-android.yml`, a required check of `main` beside `build`.
3. Update an installation from Google Play and one with the APK from GitHub: they have different keys.
4. Ask IzzyOnDroid whether they take the app written anew and tell them how it is built, before the first release that is not a pre-release: the APK is taken automatically.
5. The texts in the Play Console have to say that widgets load weather in the background, which is true from the native app on. They are in `docs/google-play-listing-translations.md`.
6. The Android part of the Flutter app in `android/` is not released any more. It can go once the native app has proven itself and IzzyOnDroid takes it; the tests and `tool/subset_fonts.sh` still use it.

## Texts and screenshots in the stores

- `tool/take_screenshots.py` takes the screenshots of both languages on an emulator, for the phone and with `--form` for the tablets.
- IzzyOnDroid reads texts and screenshots from `fastlane/metadata/android` by itself.
- For Google Play start the workflow "Store listing on Google Play" on `main`. It uploads the texts of fastlane and the screenshots of `docs/play-store-screenshots`. Without the tick it only checks them. The service account needs the permission to manage the store presence.

## If IzzyOnDroid stays with the Flutter app

The branch `flutter-1.x` has the Flutter app as it was before the native one, 1.15.0 with the libraries of January 2027. Its releases only build the APK for GitHub; nothing goes to Google Play, and the web and the desktop apps stay as they are.

1. Fix it on that branch, take over new cities or texts from `main`, and raise the version in `pubspec.yaml`, e.g. `1.15.1+43`. The version code stays below 200 and is not 100, which 2.0.0-beta.1 has. So whoever also has a source with the native app gets that one and never goes back.
2. Publish a release with the tag `v1.15.1` on `flutter-1.x`.
3. IzzyOnDroid takes the APK of every release with `arm64` in its name, also the native one. Agree with them first on how to tell the two apart, e.g. by another name for the native APK.

## Going back

A user cannot go back to the Flutter version without uninstalling, because its version code is lower. The data stays readable for it, also the weather that was loaded last; only 1.14.1 and older drop that and load it again.
