# FHEM Go

[![CI](https://github.com/KaiL3/fhem-go/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/KaiL3/fhem-go/actions/workflows/ci.yml?query=branch%3Adevelop)

Native Android app for FHEM (Kotlin, Jetpack Compose, Material 3).
The concept is in [docs/](docs/README.md).

**Status:** version 0.1.0, the MVP of [phase 1](docs/07-roadmap.md#phase-1--mvp),
published as betas on
[GitHub releases](https://github.com/KaiL3/fhem-go/releases):

- Several FHEM instances with connection test, colour and symbol; switching
  shows the cached state of the target instance right away.
- Login via the `allowed` module, passwords encrypted with the Android
  Keystore; HTTPS including FHEM's self-signed certificates (fingerprint
  dialog and pinning) and certificates from your own certificate authority
  (trusted per instance); warning for HTTP outside the home network.
- Live connection over WebSocket or long poll with CSRF token, endpoint
  selection, reconnection and resynchronisation; to save battery and data,
  manual updates instead (pull down or refresh button), if wanted only on
  mobile data.
- Rooms and groups as in FHEMWEB with FHEM's room icons and room colours of
  your choice, device tiles with FHEM's presentation
  (`stateFormat`, `devStateIcon`, `webCmd`, `widgetOverride` …), controls with
  optimistic display, device detail with readings, set/get commands,
  attributes and internals.
- Native charts for the SVG plots of an instance: `.gplot` parser, FileLog and
  DbLog data, FHEM's time ranges, zoom, crosshair, legend, statistics.
- Favourite dashboards on the *Home* tab, the start page of the app: devices
  added by a long press in a room or from the device detail, tiles in 1×1
  and 2×1 arranged in an edit mode.
- Demo mode with a simulated house, answered inside the app, to try it
  without an own FHEM.

Where the implementation deviates from the concept for now is listed in
[architecture 3.15](docs/03-architecture.md#315-state-of-the-implementation-version-010).

## Getting started

What has to be installed on the computer is described in
[docs/08-development-setup.md](docs/08-development-setup.md).

1. Open the project folder (the clone of `fhem-go`) in Android Studio
   (*File → Open*). Studio creates `local.properties` with the SDK path. The
   Gradle wrapper downloads Gradle 9.9.4 and checks the SHA-256 checksum from
   `gradle/wrapper/gradle-wrapper.properties`.
2. Start the run configuration `app` (emulator or device).

Command line (Windows, `JAVA_HOME` pointing to a JDK 17 or newer, e.g.
Android Studio's JBR):

```
gradlew.bat assembleDebug      # debug APK: app/build/outputs/apk/debug/
gradlew.bat test               # all unit tests
gradlew.bat :core:fhem:test    # only the FHEM protocol tests
```

## Release build

```
gradlew.bat assembleRelease    # app/build/outputs/apk/release/
```

The release build is shrunk with R8. It is signed if `keystore.properties`
exists in the project root (ignored by git):

```
storeFile=<absolute path to the key store>
storePassword=…
keyAlias=…
keyPassword=…
```

Without the file the APK stays unsigned, which is what F-Droid builds. Keep
the key store and its password outside the repository and back them up: an
installed release can only be updated with an APK signed by the same key.

## Branches

| Branch | Purpose |
|--------|---------|
| `develop` | All development: features, fixes, documentation and Renovate's updates. Default branch on GitHub; pull requests go here. |
| `main` | The released state only. It receives `develop` through a pull request when a release is made; the release is tagged on `main` (`v0.1.0` …). |

Nobody commits to `main` directly. A CI check rejects pull requests into
`main` that do not come from `develop` of this repository. Merge them with a
**merge commit**, never squash or rebase: otherwise `main` and `develop`
drift apart and the next release pull request shows old commits again.

## Continuous integration

GitHub Actions build every push to `develop` and `main` and every pull
request: unit tests, lint, debug and release build, plus a check of the links
in the documentation. Renovate opens weekly pull requests against `develop`
for new versions of libraries, plugins, the Gradle wrapper, actions and runner
images. Details in
[architecture 3.14](docs/03-architecture.md#314-build-and-ci).

Setting up the repository on GitHub:

1. Push `main` and `develop`, then make `develop` the default branch
   (*Settings → General → Default branch*): pull requests target it, and
   Renovate reads its configuration there.
2. Install the GitHub app [Mend Renovate](https://github.com/apps/renovate)
   for the repository; it reads `.github/renovate.json5` and only works on
   `develop`.
3. In the repository's security settings (*Settings*, section *Security*),
   switch on the dependency graph and Dependabot alerts (public repositories
   have the graph already). Dependabot version updates stay off, Renovate
   does them.
4. Protect the branches with rulesets (*Settings → Rules → Rulesets*):
   - `main`: pull request required, merge method *merge commit* only,
     required status checks `Branch policy`, `Build, test, lint` and
     `Documentation links`, no force push, no deletion.
   - `develop`: no force push, no deletion.

## Releases

The workflow `release.yml` builds, signs and publishes a GitHub release when a
version tag is pushed. F-Droid will later build the final tags itself from
the source code; betas are only published on GitHub.

| Tag | Lies on | GitHub release |
|-----|---------|----------------|
| `vX.Y.Z-beta.N`, e.g. `v0.2.0-beta.1` | `develop` | pre-release |
| `vX.Y.Z`, e.g. `v0.2.0` | `main` | release, marked as the latest |

**Beta:**

1. On `develop`: set `versionName` in `app/build.gradle.kts` to the beta
   version (`0.2.0-beta.1`), raise `versionCode` by 1, add
   `changelogs/<versionCode>.txt` in `fastlane/metadata/android/en-US/` and
   `de-DE/`. Commit and push.
2. Tag and push the tag:
   `git tag -a v0.2.0-beta.1 -m "FHEM Go 0.2.0-beta.1"`,
   `git push origin v0.2.0-beta.1`.
3. Approve the run in *Actions* (environment `release`).

**Final release:**

1. On `develop`: `versionName` `0.2.0`, `versionCode` + 1, changelogs as
   above. Commit and push.
2. Pull request `develop` → `main`, merged with a merge commit.
3. Tag the merge commit on `main`: `git switch main`, `git pull`,
   `git tag -a v0.2.0 -m "FHEM Go 0.2.0"`, `git push origin v0.2.0`.
4. Approve the run in *Actions*.

Before anything is built, `.github/scripts/check-release.sh` checks the tag:
its format, the branch it lies on, `versionName` equal to the tag,
`versionCode` higher than in every earlier release (otherwise Android refuses
the update) and the changelogs in both languages. It can be run locally
before pushing a tag: `bash .github/scripts/check-release.sh v0.2.0`. The
workflow then runs the unit tests and the signed release build without any
Gradle cache, compares the signing certificate with the expected one and
publishes the APK with its SHA-256 checksum; the changelogs become the
release notes. Beta testers can install and update the app from the GitHub
releases with [Obtainium](https://github.com/ImranR98/Obtainium) (with
pre-releases switched on).

Setting up once on GitHub:

1. *Settings → Environments → New environment* `release`:
   - *Required reviewers:* the maintainer, so that every release needs an
     approval.
   - *Deployment branches and tags:* selected tags only, pattern `v*`.
   - Secrets `RELEASE_KEYSTORE_BASE64` (the key store, Base64-encoded),
     `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
   - Variable `RELEASE_CERT_SHA256`: the SHA-256 fingerprint of the signing
     certificate (`keytool -list -v -keystore …` or
     `apksigner verify --print-certs …`); colons are allowed.

   With the GitHub CLI in Git Bash, the key store does not pass through the
   clipboard and the passwords are asked for interactively:

   ```bash
   base64 -w0 /path/to/release.jks | gh secret set RELEASE_KEYSTORE_BASE64 --env release
   gh secret set RELEASE_STORE_PASSWORD --env release
   gh secret set RELEASE_KEY_ALIAS --env release
   gh secret set RELEASE_KEY_PASSWORD --env release
   gh variable set RELEASE_CERT_SHA256 --env release --body "<fingerprint>"
   ```
2. *Settings → Rules → Rulesets → New tag ruleset* for `v*`: restrict
   creation, update and deletion, with only the maintainer allowed to
   bypass.

## Modules

Package and `applicationId`: `de.kail3.fhem.go` (debug build:
`de.kail3.fhem.go.debug`, so that both can be installed side by side). The
`applicationId` cannot change once the app is published.

| Module | Kind | Contents |
|--------|------|----------|
| `app` | Android app | `MainActivity`, app shell (`FhemApp`: navigation bar/rail, instance chip, connection banner, snackbar), own back stack (`navigation/Screen.kt`), manifest, backup rules, network security config |
| `build-logic` | Gradle | Convention plugins `fhem.android.application`, `…library`, `…library.compose`, `…feature`, `fhem.hilt`, `fhem.jvm.library`; guard against non-free libraries |
| `core:model` | Kotlin/JVM | Domain model: instances, devices, presentation, widget specs, charts, certificates |
| `core:fhem` | Kotlin/JVM | FHEMWEB protocol: HTTP client, event stream, session with endpoint selection and sync engine, TLS trust per endpoint, parsers for `jsonlist2`, events, widgets, SVG icons, `.gplot` files and log data, presentation resolver, plot time ranges |
| `core:demo` | Kotlin/JVM | Demo mode: `DemoFhem`, an OkHttp interceptor that answers the host `demo.invalid` like FHEMWEB from a simulated house (`demo/house.json`, curves, `.gplot` files) |
| `core:testing` | Kotlin/JVM | Recorded, anonymised FHEM data (`Fixtures`); `FakeFhemServer`, a MockWebServer that answers like FHEMWEB (also over HTTPS) |
| `core:security` | Android library | `CredentialVault`, `KeystoreCredentialVault` (AES-256-GCM, StrongBox if available) |
| `core:data` | Android library | Room databases `app.db`, `cache.db`, `secrets.db`; `SessionManager`, repositories for instances, devices, dashboards, icons and charts, connection test, local crash log |
| `core:designsystem` | Android library | `FhemTheme`, symbols, device tiles and controls (`FhemSlider` …), shared components |
| `core:charts` | Android library | Chart renderer for Compose: second y axis on the right or one panel per axis, M4 reduction, gestures, legend with line samples, statistics |
| `feature:instances` | Feature | Instance list, editor with connection test, switcher, certificate dialog |
| `feature:rooms` | Feature | Room overview and room with groups |
| `feature:device` | Feature | Device detail |
| `feature:charts` | Feature | Plot overview and chart screen |
| `feature:settings` | Feature | Settings entry and about |
| `feature:dashboard` | Feature | *Home* tab: the favourite dashboards of the instance with device tiles in 1×1 and 2×1, managing dashboards, the edit mode; the sheet *Add to dashboard* |
| `feature:events`, `search` | Feature | Placeholders for phase 2, not part of the app yet |

Dependency rules as in [architecture 3.3](docs/03-architecture.md#33-module-structure):
feature modules do not know each other, `core:model` and `core:fhem` have no
Android dependency.

## Versions

All versions are kept in one place in
[gradle/libs.versions.toml](gradle/libs.versions.toml); Renovate proposes
updates. When a merged update changes a version in this table, update the
table as well. As of December 2026, matched to each other:

| Component | Version |
|-----------|---------|
| Gradle | 9.9.4 |
| Android Gradle Plugin | 9.5.3 (with built-in Kotlin, no `kotlin-android` plugin any more) |
| Kotlin / KSP | 2.5.0 / 2.3.16 |
| Compose BOM | 2026.12.00 (Compose 1.13, Material 3 1.5) |
| Hilt / Room | 2.61 / 2.8.5 |
| OkHttp (with Okio 3.18.1) | 5.5.1 |
| kotlinx.coroutines / kotlinx.serialization | 1.11.0 / 1.13.0 |
| Tests: JUnit Jupiter / Turbine / MockWebServer | 6.1.3 / 1.2.1 / 5.5.1 |
| Tests: Robolectric (database tests in `core:data`, with room-testing at the Room version) | 4.18.1 |
| SDK | compileSdk 37.2, targetSdk 37 (Android 17), **minSdk 33 (Android 13)** |

compileSdk 37.2 is needed because Compose 1.13 requires at least platform
37.1. The minor version is set in `AndroidSdk.COMPILE_MINOR` in `build-logic`.

Best updated as a whole with Android Studio's *AGP Upgrade Assistant*. Kotlin
and the Compose compiler plugin must always have the same version.

## Conventions

Rules for coding agents and contributors, including which document to update
for which change, are in [AGENTS.md](AGENTS.md).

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
  Apache-2.0; only in tests: JUnit, EPL, and Robolectric, MIT). Google Play
  Services, Firebase, Play Core, ML Kit, Crashlytics and similar are
  excluded. The build fails as soon as one of them shows up – even
  indirectly (`build-logic/…/FreeDependencyGuard.kt`).
- **No dependency metadata in the APK** (`dependenciesInfo` off). F-Droid
  cannot verify this Google-signed block.
- **No FHEM code in the app.** FHEM is licensed under GPL v2 without "or
  later" and therefore cannot be combined with GPL-3.0. The app implements the
  FHEMWEB protocol anew based on behaviour and documentation; no Perl code
  from `fhem-mirror` is carried over.

## Licence

Copyright (C) 2026 The FHEM Go authors

This program is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version (**GPL-3.0-or-later**). The full text is in [LICENSE](LICENSE).

Included third-party parts:

| Part | Where | Licence |
|------|-------|---------|
| Material Icons / Material Symbols (Google) – path data of individual icons | `core/designsystem/src/main/res/drawable/`, `docs/mockups/mockup.js` | Apache-2.0 |
