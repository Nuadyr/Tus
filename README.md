# Tus

A small, fully offline Android app (Kotlin + Jetpack Compose) version of a CBT thought diary worksheet.
Each entry has the four worksheet columns:

| Column | In the app |
| --- | --- |
| Situation / trigger | free text |
| Automatic thought(s) | free text + belief slider (0-100%) |
| Feelings | free text + intensity slider (0-100%) |
| Response | free text |

Entries are stored only on the device (private app storage). The app requests **no permissions**
and has no network code. Export is via the "⋮" menu: CSV (opens in any spreadsheet) or share as text.
Cloud/device backup is switched off (`android:allowBackup="false"`) so the diary never leaves the phone -
use Export as CSV for your own copies.

## Architecture

- **Kotlin = UI only** (`app/`): Jetpack Compose screens, theme, the Android share/save intents, and a thin JNI wrapper (`NativeCore.kt`).
- **C# = everything else** (`core/`): the entry model, JSON storage (atomic writes, corrupt-file quarantine), CSV/plain-text export.
  - `Tus.Core` - plain class library, no dependencies.
  - `Tus.Native` - JNI exports; published with NativeAOT as `libtuscore.so` (arm64-v8a).
  - `Tus.SelfTest` - console test runner (also drives the JNI exports through a fake JNIEnv).
- Data crosses the boundary as JSON strings. The on-disk file `cbt_diary.json` keeps the original format, so existing diaries load.

```bash
export ANDROID_NDK_ROOT=/path/to/ndk   # r26 or newer
core/build-native.sh                   # self-test, NativeAOT build, copy .so into app/src/main/jniLibs
./gradlew assembleRelease
```

Gradle fails fast with a clear message if `libtuscore.so` has not been built.
Exports stamp times as `yyyy-MM-dd HH:mm` in the writer's local time, rather than the device locale format.

## Design system

The UI follows the PLACEHOLDER style guide v1.2 with the name changed to **Tus**. Screens only use roles, never hex values.

| File | Guide section |
| --- | --- |
| `Theme.kt` | 3 primitives, 4 roles (light and dark), 9 `TusTheme` / `TusColors` / `LocalTusColors`; dynamic colour is off |
| `Type.kt` | 6 typography: platform serif 600 for titles, Material sans for the rest |
| `Buttons.kt` | 12 focus ring, 13 buttons, icon buttons and the add button, 14 long-press tooltip |
| `Dialogs.kt` | 15-16 iris badge and dialogs (scrim, motion, tones, button layout) |
| `Fields.kt` | 4 and 8 inputs on `surfaceVariant`, sliders with `outline` tracks |
| `Chrome.kt` | `brand` / `onBrand` top bar, 14 menu, 8 snackbar |
| `res/drawable/tus_ic_*.xml` | 7 and 11 stroke-only icons: 24 grid, 1.8 stroke, round caps and joins |
| `res/drawable/ic_launcher_*.xml` | 2 and 7 launcher foreground and monochrome layers |

Notes on choices the guide leaves open:

- The launcher mark is a **stand-in**: a ring around a rounded hexagon (the same anatomy as the iris badge) in the guide's mark colours. Replace it with the real mark.
- The top bar is the `brand` role in both themes. Because it is dark in light mode too, the status bar always uses light icons (`MainActivity`) and bar actions use `onBrand` (primary and error would not reach 3:1 there).
- Dialog titles are serif 20 sp as in the iris anatomy (section 15); Title Large elsewhere is 22 sp as in the type scale (section 6).
- The Success tone is not implemented: the guide names `successContainer` / `onSuccessContainer` but gives no values.
- Success and error messages use snackbars rather than system toasts. Delete and discard keep their confirm dialogs.
- The optional Fraunces / Atkinson Hyperlegible fonts are not bundled.
- The guide's library note says minSdk 35; the app keeps its own minSdk 26.

## Get the APK from GitHub

1. Create a new GitHub repository and push this folder to `main`.
2. Open the **Actions** tab, wait for **Build APK** to finish, then download the `Tus-apk` artifact
   from the run summary - **or** publish a release (recommended, gives a permanent download link):

   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

   The workflow attaches `Tus.apk` to a GitHub Release for that tag.
3. On your phone open the APK and allow "install unknown apps" for your browser/file manager.

## Signing (so updates install over older versions)

Without secrets the workflow signs with a throwaway debug key, and every CI run gets a *different* one,
so Android refuses to update an installed copy. To fix that, create a keystore once and add four repository secrets
(Settings -> Secrets and variables -> Actions). If you already have a keystore from CBT Diary, keep using it:
the app id is unchanged, so Tus installs over it.

```bash
keytool -genkeypair -v -keystore release.jks -alias tus -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks   # macOS: base64 -i release.jks
```

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | output of the base64 command |
| `KEYSTORE_PASSWORD` | keystore password |
| `KEY_ALIAS` | `tus` (or what you chose) |
| `KEY_PASSWORD` | key password |

Keep `release.jks` somewhere safe - losing it means you can't update the installed app again.

## Local build

```bash
./gradlew assembleRelease     # APK in app/build/outputs/apk/release/
```

Needs JDK 17, the Android SDK, .NET SDK 11 and Android NDK r26+ (run `core/build-native.sh` first).

## Lint

```bash
./gradlew ktlintCheck detekt     # CI runs this before building
./gradlew ktlintFormat           # auto-fix formatting
```

ktlint 1.3.1 (rules from `.editorconfig`) and detekt 1.23.8 (`config/detekt/detekt.yml`, layered on defaults).
`@Composable` functions are exempt from detekt's FunctionNaming, LongMethod, CyclomaticComplexMethod and LongParameterList.

## Customising

- App id: `applicationId` in `app/build.gradle.kts` is still `app.cbtdiary` so Tus replaces an installed CBT Diary and keeps its entries.
  The code namespace and source folder are `app.tus`. Change `applicationId` to `app.tus` if you want a separate app
  (it installs alongside the old one and starts empty; use Export as CSV from the old app first).
- Name: `res/values/strings.xml` (`app_name`). The name is never hard-coded in screens.
- Colours: replace the Brand scale and mark colours in `Theme.kt`, then re-check the contrast audit (guide section 5).
