# fhem-android

Native Android app for FHEM (Kotlin, Jetpack Compose, Material 3).
The concept is in [docs/](docs/README.md).

**Status:** skeleton (phase 0). The app starts with a navigation bar and
placeholder screens. Already done: the FHEM connection layer (HTTP commands
with CSRF handling, event stream via WebSocket or long poll) with the
`jsonlist2`, event and widget parsers, LTTB and `KeystoreCredentialVault`; the
instance list is connected to Room. The connection layer is not yet wired to
the UI.

## Getting started

What has to be installed on the computer is described in
[docs/08-development-setup.md](docs/08-development-setup.md).

1. Open the folder `fhem-android` in Android Studio (*File → Open*). Studio
   creates `local.properties` with the SDK path. The Gradle wrapper downloads
   Gradle 9.6.1 and checks the SHA-256 checksum from
   `gradle/wrapper/gradle-wrapper.properties`.
2. Start the run configuration `app` (emulator or device).

Command line (Windows, `JAVA_HOME` pointing to a JDK 17 or newer, e.g.
Android Studio's JBR):

```
gradlew.bat assembleDebug      # debug APK: app/build/outputs/apk/debug/
gradlew.bat test               # all unit tests
gradlew.bat :core:fhem:test    # only the FHEM protocol tests
```

## Modules

Package and `applicationId`: `de.kail3.fhem.app` (debug build:
`de.kail3.fhem.app.debug`, so that both can be installed side by side).

| Module | Kind | Contents in the skeleton |
|--------|------|--------------------------|
| `app` | Android app | `MainActivity`, `FhemApp` (navigation bar/rail, top app bar), manifest, backup rules, network security config |
| `build-logic` | Gradle | Convention plugins `fhem.android.application`, `…library`, `…library.compose`, `…feature`, `fhem.hilt`, `fhem.jvm.library`; guard against non-free libraries |
| `core:model` | Kotlin/JVM | `Instance`, `Endpoint`, `Device`, `Reading`, `SetCommand`, `WidgetSpec`, `ConnectionState` |
| `core:fhem` | Kotlin/JVM | `FhemEndpoint`, `FhemHttpClient`, `FhemEventStream` (OkHttp), `JsonList2Parser`, `WidgetSpecParser`, `EventLineParser`, `CommandBuilder` – with JUnit tests |
| `core:testing` | Kotlin/JVM | Recorded, anonymised FHEM data (`Fixtures`, `EventFixtures`); `FakeFhemServer`, a MockWebServer that answers like FHEMWEB |
| `core:security` | Android library | `CredentialVault`, `KeystoreCredentialVault` (AES-256-GCM, StrongBox if available) |
| `core:data` | Android library | Room database `app.db`, `InstanceRepository` |
| `core:designsystem` | Android library | `FhemTheme` (colours from the mockups, Dynamic Color), icons, `PlaceholderScreen` |
| `core:charts` | Android library | Downsampling (`downsampleLttb`) with a test; the renderer follows |
| `feature:instances` | Feature | Instance list with `ViewModel` and Room – example of the complete path UI → ViewModel → repository → Room |
| `feature:dashboard`, `rooms`, `device`, `charts`, `events`, `search`, `settings` | Feature | Placeholder screens |

Dependency rules as in [architecture 3.3](docs/03-architecture.md#33-module-structure):
feature modules do not know each other, `core:model` and `core:fhem` have no
Android dependency.

## Versions

All versions are kept in one place in
[gradle/libs.versions.toml](gradle/libs.versions.toml). As of December 2026,
matched to each other:

| Component | Version |
|-----------|---------|
| Gradle | 9.6.1 |
| Android Gradle Plugin | 9.5.3 (with built-in Kotlin, no `kotlin-android` plugin any more) |
| Kotlin / KSP | 2.4.21 / 2.3.15 |
| Compose BOM | 2026.12.00 (Compose 1.13, Material 3 1.5) |
| Hilt / Room | 2.61 / 2.8.5 |
| OkHttp (with Okio 3.18.1) | 5.5.1 |
| kotlinx.coroutines / kotlinx.serialization | 1.11.0 / 1.13.0 |
| Tests: JUnit Jupiter / Turbine / MockWebServer | 6.1.3 / 1.2.1 / 5.5.1 |
| SDK | compileSdk 37.2, targetSdk 37 (Android 17), **minSdk 33 (Android 13)** |

compileSdk 37.2 is needed because Compose 1.13 requires at least platform
37.1. The minor version is set in `AndroidSdk.COMPILE_MINOR` in `build-logic`.

Best updated as a whole with Android Studio's *AGP Upgrade Assistant*. Kotlin
and the Compose compiler plugin must always have the same version.

## Conventions

- Code identifiers, code comments and all documentation (this README,
  `docs/`, mockups) are in English.
- UI texts only in `strings.xml` – `values/` (English, default) and
  `values-de/` (German). Resources of a feature module start with
  `feature_<module>_`. The build generates the language list for Android's
  per-app language setting from the `values-*` folders.
- New feature module: `plugins { alias(libs.plugins.fhem.android.feature) }`
  plus `namespace` – Compose, Hilt, `core:model`, `core:data` and
  `core:designsystem` come via the convention plugin.
- Formatting according to `.editorconfig` (official Kotlin style, 4 spaces,
  max. 120 characters).

## Free software and F-Droid

The app is meant to be published on F-Droid. Therefore:

- **Free dependencies only.** All libraries are under FOSS licences (mostly
  Apache-2.0; JUnit only in tests, EPL). Google Play Services, Firebase, Play
  Core, ML Kit, Crashlytics and similar are excluded. The build fails as soon
  as one of them shows up – even indirectly
  (`build-logic/…/FreeDependencyGuard.kt`).
- **No dependency metadata in the APK** (`dependenciesInfo` off). F-Droid
  cannot verify this Google-signed block.
- **No FHEM code in the app.** FHEM is licensed under GPL v2 without "or
  later" and therefore cannot be combined with GPL-3.0. The app implements the
  FHEMWEB protocol anew based on behaviour and documentation; no Perl code
  from `fhem-mirror` is carried over.

## Licence

Copyright (C) 2026 The fhem-android authors

This program is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version (**GPL-3.0-or-later**). The full text is in [LICENSE](LICENSE).

Included third-party parts:

| Part | Where | Licence |
|------|-------|---------|
| Material Icons / Material Symbols (Google) – path data of individual icons | `core/designsystem/src/main/res/drawable/`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `docs/mockups/mockup.js` | Apache-2.0 |

## Deliberate deviations from the concept (for now)

- **Navigation:** the skeleton switches screens via a simple state
  (`AppDestination`). Navigation 3 (stable by now, 1.2) comes with the first
  detail screens in phase 1.
- **Not yet included:** DataStore, Coil, Detekt/ktlint, CI, screenshot
  tests. The libraries come with the code that needs them.
