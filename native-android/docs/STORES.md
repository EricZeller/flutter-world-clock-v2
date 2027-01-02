# Store rules for the native update

World Clock v2 (`de.ericz.worldclockv2`) goes from Flutter to Kotlin and Compose as an update of the same app, on Google Play (App Bundle) and IzzyOnDroid (APK from the GitHub release). Researched on 2026-12-28 from the linked primary sources. **[unverified]** marks what no source or test confirmed.

Compare every release candidate with the last published APK:

```bash
native-android/tools/compare_apks.sh OLD.apk NEW.apk
```

Exit code 0 means nothing to complain about, 1 at least one FAIL, 2 no comparison possible. For a build that is not released, such as that of a pull request, `--unreleased` only warns about another certificate and a version code that was not raised.

## Decisions

Made by the owner on 2026-12-28:

- **Permissions.** `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED` and `FOREGROUND_SERVICE` only came with WorkManager, which came with the Flutter widget plugin. The native app uses none of them, so they are removed. No source names an objection of a store to a removal. The job that loads the weather of the widgets does without `ACCESS_NETWORK_STATE` too: it sets no condition for the network, which would need it since target 34, and simply fails without a connection. Its service is not exported.
- **Weather servers need `https://`.** The Flutter app also accepts and uses `http://` servers ([Flutter does not block them](https://docs.flutter.dev/release/breaking-changes/network-policy-ios-android)). Android's own HTTP stack [blocks cleartext since target 28](https://developer.android.com/privacy-and-security/security-config#CleartextTrafficPermitted), and IzzyOnDroid flags `usesCleartextTraffic`, so the native app does not allow it. Whoever has stored an `http://` server sees no new weather until they change it: this belongs in the release notes.
- **IzzyOnDroid's AI policy.** IzzyOnDroid [opposes apps created fully or in part with generative AI](https://izzyondroid.org/docs/general/AppInclusionPolicy/#ai-policy): the code should be free of it, a lack of transparency can get an app rejected, and listed apps that stop meeting the criteria [can be removed](https://izzyondroid.org/docs/general/AppInclusionPolicy/#app-removal). No build setting changes this. The owner talks to the maintainers before the release.

Made for the build:

- **No obfuscation**, as IzzyOnDroid [recommends](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/#optimize-but-do-not-obfuscate) for reproducible builds. The APK gets larger, for which there is room.
- **Signing without a keystore** falls back to the debug key, as in `android/app/build.gradle`. IzzyOnDroid would prefer an unsigned APK then; their recipe has to handle the debug signature as it does today.

Still open:

1. **ABIs of the APK.** The published APK has arm64 only. Compose adds one library of about 10 KB per ABI, so an APK for all ABIs costs nothing and reaches more devices, but it is a visible change and its file name must still match IzzyOnDroid's filter (below).
2. **Second signing key in the developer verification.** Check in Play Console, page "Android developer verification", that the key of the GitHub APK is registered next to the Play key.

## Google Play

| Topic | Rule | For this app |
|---|---|---|
| Target API | Updates must [target 36](https://developer.android.com/google/play/requirements/target-sdk) since 2026-08-31; the extension ended 2026-11-01. No 2027 date is published. Target 37 by August 2027 would fit the yearly pattern **[unverified]**. | Stay on 36 for this update. [Target 37](https://developer.android.com/about/versions/17/behavior-changes-17) needs the runtime permission `ACCESS_LOCAL_NETWORK` for a weather server in the LAN (with a [Play declaration from 2027-08-25](https://support.google.com/googleplay/android-developer/answer/12253906)), limits widget bitmaps and ends the large screen opt-out. |
| 16 KB pages | From [2027-02-01](https://developer.android.com/guide/practices/page-sizes) updates without 16 KB support on 64-bit devices cannot be released. | `libandroidx.graphics.path.so` 1.1.0 is aligned, also its RELRO segment. Keep the libraries uncompressed, AGP 8.5.1 or newer aligns them. |
| Edge-to-edge | [No opt-out at target 36](https://developer.android.com/about/versions/16/behavior-changes-16#edge-to-edge) on Android 16. | Handle the insets on every screen, no `windowOptOutEdgeToEdgeEnforcement`. |
| Predictive back | [On by default at target 36](https://developer.android.com/about/versions/16/behavior-changes-16#predictive-back); `onBackPressed` is not called. | Use `BackHandler` or the navigation library. |
| Large screens | From 600 dp, [orientation, aspect ratio and resizability limits are ignored](https://developer.android.com/about/versions/16/behavior-changes-16#ignore-orientation). | No orientation lock, test on tablet and foldable. |
| Version code | [Higher than the last one, never reused, at most 2100000000](https://developer.android.com/studio/publish/versioning). | 43 or higher (1.15.0 took 42), the same in bundle and APK, no offset per ABI. |
| Signing | The bundle is signed with the upload key, [Google signs the delivered APKs](https://support.google.com/googleplay/android-developer/answer/9842756). | Same keystore and secrets. Play and GitHub APKs have different keys and cannot update each other, as today. |
| Permissions | [High-risk permissions](https://support.google.com/googleplay/android-developer/answer/9214102) need a declaration and block API uploads until approved. [Foreground service types](https://support.google.com/googleplay/android-developer/answer/13392821) need a declaration with a video. | None today. Do not add a `foregroundServiceType` or a `FOREGROUND_SERVICE_*` permission. Removing permissions needs no declaration. |
| Data safety | The [form](https://support.google.com/googleplay/android-developer/answer/10787469) must match what the app and its libraries send. | No change if the app still only sends the chosen place to the weather server. It does so without being opened as well, for the city widgets on the home screen, about every three hours. The current form was not visible **[unverified]**. |
| Devices | [Manifest and ABIs decide](https://support.google.com/googleplay/android-developer/answer/7353455) which devices get the app. Some permissions, such as `CAMERA`, [imply required features](https://developer.android.com/guide/topics/manifest/uses-feature-element#permissions). | Keep minSdk 24 and at least `armeabi-v7a`, `arm64-v8a` and `x86_64` in the bundle. None of today's permissions implies a feature. |
| Languages | Play installs only the [languages of the device settings](https://developer.android.com/guide/app-bundle/app-bundle-format#user_language_changes) and downloads others later. Bundles are split by language by default. | Flutter has its texts in `libapp.so`, so today every install has all five. Native texts are Android resources: [`bundle.language.enableSplit = false`](https://developer.android.com/guide/app-bundle/configure-base#disable_config_apks) keeps it that way, also for the app language setting of Android 13. `compare_apks.sh` cannot see this. |
| Pre-launch report | [Crashes, ANRs and restricted APIs](https://support.google.com/googleplay/android-developer/answer/9844487) are errors, slow start is a warning, missing labels, contrast and small touch targets are minor issues. [Only errors of the release itself block it](https://support.google.com/googleplay/android-developer/answer/9859751). | Labels on icon buttons, 48 dp targets, no crash when offline. |
| Mapping, symbols | Play [takes the mapping from the bundle](https://support.google.com/googleplay/android-developer/answer/9848633) (AGP 4.1 or newer). | Nothing to upload. The only native library arrives without symbols, a warning about it does not block. |

### Developer verification and `adi-registration.properties`

Google ties package names and signing keys to [verified developers](https://developer.android.com/developer-verification). Apps with Play App Signing are [registered automatically](https://developer.android.com/developer-verification/guides/faq), but the FAQ does not say that this covers the key of the GitHub APK **[unverified]**. A further key is added in Play Console and [proven with an APK](https://support.google.com/googleplay/android-developer/answer/16761055) that is signed with it and contains the snippet in `assets/adi-registration.properties`. That is what the file is for: the key of the GitHub APK.

- Checks run since 2026-09-30 in Brazil, Indonesia, Singapore and Thailand for installs from [Google Play and six vendor stores](https://developer.android.com/developer-verification/guides#locations). IzzyOnDroid is not on that list. In 2027 they become global for all apps, then an unregistered GitHub key would block normal installs from IzzyOnDroid.
- Keep the file unchanged and committed. [It is no secret, and a missing file breaks the reproducible build](https://izzyondroid.org/docs/reproducibleBuilds/DebugFailedRBs/#assetsadi-registrationproperties). Whether it must stay after the proof is not documented **[unverified]**.

## IzzyOnDroid

**Entry today** ([app page](https://apt.izzysoft.de/fdroid/index/apk/de.ericz.worldclockv2), [metadata](https://codeberg.org/IzzyOnDroid/repodata/src/branch/main/metadata/de.ericz.worldclockv2.yml), [build recipe](https://codeberg.org/IzzyOnDroid/rbtlog/src/branch/izzy/recipes/de.ericz.worldclockv2.yml)): versions 39 to 41, no anti-features. 1.13.2 and 1.14.0 are verified as **reproducible**; 1.14.1 has no result yet.

**How the updater finds the APK.** Daily, by new tags (`UpdateCheckMode: Tags`, tag `v<versionName>`), in the assets of the GitHub release, without pre-releases. The file name must match `/arm64/i` and not `/x86/i`; the build recipe expects `world.?clockv2.*arm64\.apk`. Keep `worldclockv2_v<version>_android_arm64.apk`, or ask for a new filter first.

**What it checks** ([APK scans](https://izzyondroid.org/about/security/ApkScans/), [policy](https://izzyondroid.org/docs/general/AppInclusionPolicy/)):

- Certificate: only `9ae87f0ce86c9ee8318b56d5636d9d29110100e2e7387da5f2e57d6857090bcc` is allowed. [Debug keys are rejected](https://izzyondroid.org/about/security/SigningKeys/).
- Manifest: `debuggable`, `testOnly`, `usesCleartextTraffic`, sensitive permissions, services for accessibility, VPN and input methods. New ones put the update into quarantine.
- Libraries: trackers, ads and other libraries with anti-features. The AndroidX libraries of the current version (WorkManager included) are listed without any; Compose **[unverified]** until the first scan.
- Signing block: the encrypted dependency info, and blocks added by Play and others.
- VirusTotal.
- Size: about 30 MB per app as a rule of thumb, for up to three versions. That is the reason for the 10 MiB limit in our CI **[unverified]**; IzzyOnDroid itself has no 10 MiB rule.
- A minimum targetSdk is not mentioned.

**Fastlane.** [Read from the tagged commit](https://izzyondroid.org/docs/general/Fastlane/), at `fastlane/metadata/android` in the root of the repository. Keep the path. `changelogs/43.txt` (at most 500 bytes) must exist in all five languages before the tag. Descriptions and screenshots follow automatically.

### Reproducible builds after the change

The recipe is written for Flutter: it clones Flutter, patches `android/app/build.gradle` and runs `flutter build apk`. **It fails for the first native release.** Tell the maintainers the new project path, task (`:app:assembleRelease -Parm64Only`), output path (`native-android/app/build/outputs/apk/release/app-arm64-v8a-release.apk`), JDK and the new library packaging. Until then the version has no green shield; the update itself does not depend on it **[unverified]**.

| Risk | Setting | Source |
|---|---|---|
| Dirty tree, wrong commit | Build in CI from the tagged commit, `./gradlew clean :app:assembleRelease -Parm64Only --no-build-cache --no-configuration-cache --no-daemon` | [hints](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/) |
| JDK | OpenJDK or Temurin 17, 21 or 25. Not from Android Studio (JetBrains JDK), no Foojay resolver | [hints](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/#jdk-versions) |
| Signing enforced | Without a keystore the release build should stay unsigned; ours falls back to the debug key, see above | [hints](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/#signing-config) |
| `META-INF/version-control-info.textproto` | IzzyOnDroid recommends to **keep** it. It names no commit here (`NO_SUPPORTED_VCS_FOUND`), because `.git` is not in the folder of the Gradle project, so it is the same in every build | [hints](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/#first-basic-rule) |
| Native libraries stripped by whatever NDK is installed | `keepDebugSymbols` for all libraries, they come stripped | [F-Droid](https://f-droid.org/docs/Reproducible_Builds/) |
| `assets/dexopt/baseline.prof` differs between runs | Build twice and compare. Last resort: disable the `ArtProfile` tasks, which costs start-up speed | [debugging](https://izzyondroid.org/docs/reproducibleBuilds/DebugFailedRBs/#baselineprof) |
| PNG crunching | `isCrunchPngs = false`, compress the PNGs before committing. PNGs from vector drawables only exist below minSdk 21 | [hints](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/#compressing-images) |
| R8 | Same AGP, `-dontobfuscate`. F-Droid saw random output for the service lists of coroutines and suggests keep rules for `CoroutineExceptionHandler` and `MainDispatcherFactory` | [F-Droid](https://f-droid.org/docs/Reproducible_Builds/) |
| Packaging of the libraries | Uncompressed and aligned to 16 KB now, compressed before. The recipe may need `zipalign.py --page-size 16 --pad-like-apksigner`; F-Droid also reports trouble with `apksigner` of build-tools 35 and newer | [debugging](https://izzyondroid.org/docs/reproducibleBuilds/DebugFailedRBs/#no-diff-but-the-certificates), [F-Droid](https://f-droid.org/docs/Reproducible_Builds/) |
| Resource shrinking | F-Droid saw platform differences with older versions. Since AGP 9 it is [part of R8](https://developer.android.com/build/releases/agp-9-0-0-release-notes); no known problem **[unverified]** | [F-Droid](https://f-droid.org/docs/Reproducible_Builds/) |
| Timestamps, dynamic versions | None in `BuildConfig` or assets, fixed dependency versions | [hints](https://izzyondroid.org/docs/reproducibleBuilds/RBDevHints/) |
| Build path | Only matters for native code built in the project; there is none | [debugging](https://izzyondroid.org/docs/reproducibleBuilds/DebugFailedRBs/) |

## Checklist for the native build

Property names checked against `gradle-api-9.5.3.jar`. [AGP 9.5](https://developer.android.com/build/releases/agp-9-5-0-release-notes) needs Gradle 9.6 and JDK 17 or newer.

```kotlin
android {
    namespace = "de.ericz.worldclockv2"
    defaultConfig {
        applicationId = "de.ericz.worldclockv2"
        minSdk = 24
        targetSdk = 36
        versionCode = 43
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = false
        }
    }
    androidResources {
        localeFilters += listOf("en", "de", "es", "fr", "pt")
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    bundle {
        language.enableSplit = false
    }
    packaging {
        jniLibs.keepDebugSymbols += "**/*.so"
    }
}
```

- `optimization { enable = true }` (AGP 9.3) replaces the first two lines of `release`; the old names still work.
- Leave `packaging.jniLibs.useLegacyPackaging` unset. The Flutter app set it to `true`.
- arm64 only: `ndk.abiFilters += "arm64-v8a"` would also remove the other ABIs from the bundle, so the project uses `splits.abi` instead: `-Parm64Only` switches it on and gives `app-arm64-v8a-release.apk`, and [bundles ignore it](https://developer.android.com/guide/app-bundle/configure-base#disable_config_apks).

Before the release:

- [ ] `compare_apks.sh` against the **published** APK of 1.15.0, with the APK signed in CI: no FAIL, no certificate warning
- [ ] The merged manifest of the bundle has the same permissions and no new exported component; `ui-test-manifest` and `ui-tooling` only as `debugImplementation`
- [ ] `MainActivity` and both widget providers keep their class names, otherwise shortcuts and placed widgets break
- [ ] `adi-registration.properties` is identical to the one of the Flutter app
- [ ] Update from the Play version and from the GitHub version tested, each with its own key
- [ ] Two clean builds of the same commit give the same APK
- [ ] `changelogs/43.txt` and `distribution/whatsnew` in five languages, before the tag
- [ ] Release workflow: new version source, build commands and paths; asset name, tag format and upload stay
- [ ] IzzyOnDroid informed about the build recipe, and the AI policy settled with them
- [ ] Internal testing track first, to see the pre-launch report and the device numbers

## Facts of the Flutter release APK

From a **local** build of commit `2de90ab` (`flutter-release.apk`, arm64, 10398232 bytes, SHA-256 `1c423ed9…99070ab`), signed with the debug key. The published APK was not downloaded. Its permissions, minSdk, targetSdk and ABI on the IzzyOnDroid page are the same. Version 1.15.0 (code 42) has one exported component more in its source, the activity `de.ericz.worldclockv2.WidgetConfigureActivity` (`APPWIDGET_CONFIGURE`, which `MainActivity` no longer has there). The native app keeps that in `MainActivity`, so `compare_apks.sh` will list the activity as removed.

| | |
|---|---|
| Package, version | `de.ericz.worldclockv2`, 41, 1.14.1 |
| SDK | min 24, target 36, compile 36 |
| Certificates | GitHub, IzzyOnDroid and Play upload: `9ae87f0c…57090bcc`. Play delivery: `f4124bcf…7cdc`  |
| Signature | v2 only, no dependency info block |
| Permissions | `INTERNET`, `VIBRATE`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`, `de.ericz.worldclockv2.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (also declared, signature), all without `maxSdkVersion` |
| Features | only the implied `android.hardware.faketouch` |
| Libraries | `androidx.window.extensions`, `androidx.window.sidecar`, both optional |
| Queries | intents `PROCESS_TEXT` (`text/plain`), `GET_CONTENT`, `OPEN_DOCUMENT`, `CREATE_DOCUMENT` (`*/*`), `OPEN_DOCUMENT_TREE` |
| Locales | default (English), de, es, fr, pt |
| Screens | small, normal, large, xlarge, any density |
| Application | label `World Clock v2`, `localeConfig`, `enableOnBackInvokedCallback=true`, `extractNativeLibs=true`, not debuggable, no `usesCleartextTraffic`, no network security config, no backup attributes |
| Native libraries | arm64-v8a: `libapp.so`, `libflutter.so`, `libdartjni.so`, `libdatastore_shared_counter.so`, compressed, all 16 KB aligned |
| VCS info | present, but without a commit (`NO_SUPPORTED_VCS_FOUND`) |

| Exported component | Guard |
|---|---|
| activity `de.ericz.worldclockv2.MainActivity` (`MAIN`/`LAUNCHER`, `APPWIDGET_CONFIGURE`; `singleTop`, empty `taskAffinity`) | |
| receiver `de.ericz.worldclockv2.WorldClockWidgetProvider` (`APPWIDGET_UPDATE`, `es.antonborri.home_widget.action.UPDATE`) | |
| receiver `de.ericz.worldclockv2.WorldClockListWidgetProvider` (same actions, own label) | |
| service `androidx.glance.appwidget.GlanceRemoteViewsService` | `BIND_REMOTEVIEWS` |
| service `androidx.work.impl.background.systemjob.SystemJobService` | `BIND_JOB_SERVICE` |
| receiver `androidx.work.impl.diagnostics.DiagnosticsReceiver` | `DUMP` |
| receiver `androidx.profileinstaller.ProfileInstallReceiver` | `DUMP` |

Not exported: activities `io.flutter.plugins.urllauncher.WebViewActivity`, Glance `ActionTrampolineActivity` and `InvisibleActionTrampolineActivity`; receivers Glance `ActionCallbackBroadcastReceiver`, `UnmanagedSessionReceiver`, `MyPackageReplacedReceiver`, WorkManager `ForceStopRunnable$BroadcastReceiver`, `RescheduleReceiver` (`BOOT_COMPLETED`, disabled); services WorkManager `SystemForegroundService` (no type), `RemoteViewsCompatService` (`BIND_REMOTEVIEWS`), Room `MultiInstanceInvalidationService`; provider `androidx.startup.InitializationProvider` (`de.ericz.worldclockv2.androidx-startup`).

Application metadata: `flutterEmbedding=2`; on the activity `io.flutter.embedding.android.NormalTheme` and `flutter_deeplinking_enabled=false`; on both widget providers `android.appwidget.provider`. The Flutter ones have no meaning in the native app.
