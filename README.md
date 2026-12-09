# Tus

A simple, offline CBT thought diary for Android.

## What it does

Each entry records:

- **Situation**: what happened.
- **Automatic thoughts**: what went through your mind, with a belief slider (0 to 100%).
- **Feelings**: how you felt, with an intensity slider (0 to 100%).
- **Response**: a more balanced way to look at it.

You can add, edit and delete entries, and export them as CSV or share them as text from the menu.

**Daily check-in.** The first time you open the app each day it asks which emotion you feel most, on an emotion wheel
(or with the radio buttons under it). You can skip it. The top of the entry list shows the last 7 days, one cell per
day, with a short summary of how often you checked in, your most common emotion and the average strength.

## Privacy

- Entries and check-ins stay on your phone.
- The app asks for no permissions and has no network code.
- Backups are switched off, so use Export as CSV to keep your own copy of the entries.

## Install

1. Open the [Releases](../../releases) page, or the latest run in the Actions tab, and download `Tus.apk`.
2. Open it on your phone and allow installs from your browser or file manager.

Needs Android 8.0 or newer, on a 64-bit ARM phone.

## Technical notes

The interface is Kotlin with Jetpack Compose and Material 3, targeting Android 15 (API 35) with a minimum of Android 8.0 (API 26). Everything else lives in a C# core: `Tus.Core` holds the entry model, the daily check-ins and weekly report, JSON storage and CSV and text export, `Tus.Native` exposes it through JNI, and `Tus.SelfTest` runs the tests. The core is published with .NET 11 NativeAOT as `libtuscore.so` for arm64-v8a, using the Android NDK. Kotlin and C# exchange data as JSON strings through a thin wrapper, `NativeCore.kt`. Entries and check-ins are each saved to a single JSON file with atomic writes, and a corrupt file is set aside rather than overwritten. Code style is checked with ktlint and detekt before each build.

## Licence

GPL-3.0. See [LICENSE](LICENSE).
