# Tus

A simple, offline CBT thought diary for Android.

## What it does

Each entry records:

- **Situation**: what happened.
- **Automatic thoughts**: what went through your mind, with a belief slider (0 to 100%).
- **Feelings**: how you felt, with an intensity slider (0 to 100%).
- **Response**: a more balanced way to look at it.

Under those four, an optional **More about this moment** section adds:

- **Brain activity**: an interactive 3D brain, drawn in the app, to pinpoint where in your head you felt the most physical activity. Drag to turn it and pinch to zoom; tap a lobe to choose it (the brain turns to face you and the rest fade back), tap it again to remove it. It is split into the frontal, parietal, temporal and occipital lobes and the cerebellum of each half, plus the brainstem, with a button for deep inside. Left and right are your own. The same choices are available as a plain list for keyboard and screen-reader use.
- **Physical reactions**: tick what you noticed in your body (racing heart, tight chest, sweating and so on), and add anything else in your own words.
- **Before the trigger**: what happened in the half hour before, covering how you were feeling, what you were doing and what went on.

Entries saved before these sections existed open as before; their new CSV and Word columns are simply empty. Brain areas chosen with the earlier broad list (front, top, back, left, right, base) are still shown and exported, and can be removed.

You can add, edit and delete entries from the list. The menu can export them as CSV or as a Word document (one table, now ten columns), back up everything as JSON, share them as text, and import a CSV or JSON backup. Import adds what is missing and never changes or removes anything already in the diary.

**Daily check-in.** The first time you open the app each day it asks which emotion you feel most, on an emotion wheel
(or with the radio buttons under it). You can skip it. The top of the entry list shows the last 7 days, one cell per
day, with a short summary of how often you checked in, your most common emotion and the average strength.

## Privacy

- Entries and check-ins stay on your phone.
- The app asks for no permissions and has no network code.
- Android's own backups are switched off, so use Back up as JSON (it includes the check-ins) or Export as CSV to keep your own copy.

## Install

1. Open the [Releases](../../releases) page, or the latest run in the Actions tab, and download `Tus.apk`.
2. Open it on your phone and allow installs from your browser or file manager.

Needs Android 8.0 or newer, on a 64-bit ARM phone.

## Technical notes

The interface is Kotlin with Jetpack Compose and Material 3, targeting Android 15 (API 35) with a minimum of Android 8.0 (API 26). Everything else lives in a C# core: `Tus.Core` holds the entry model, the daily check-ins and weekly report, JSON storage, CSV, Word and text export, JSON backup and import, `Tus.Native` exposes it through JNI, and `Tus.SelfTest` runs the tests. The core is published with .NET 11 NativeAOT as `libtuscore.so` for arm64-v8a, using the Android NDK. Kotlin and C# exchange data as JSON strings through a thin wrapper, `NativeCore.kt`. Entries and check-ins are each saved to a single JSON file with atomic writes, and a corrupt file is set aside rather than overwritten. Code style is checked with ktlint and detekt before each build.

## Licence

GPL-3.0. See [LICENSE](LICENSE).
