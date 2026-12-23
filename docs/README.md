# FHEM Go – Concept

> App name: **FHEM Go** (repository `fhem-go`) · As of: 2026-12-16 · Status: draft v0.1

Native Android app for operating one or more FHEM installations: switch and
control devices (including sliders), live status over WebSocket, charts from
FileLog/DbLog and secure login – in a modern Material 3 design.

The app talks to **FHEMWEB** only (HTTP + WebSocket). Nothing has to be
installed on the FHEM side; the only recommendation is a dedicated FHEMWEB
instance for the app, secured with `allowed`
(see [FHEM interface](02-fhem-interface.md#29-recommended-fhem-configuration)).

## What it could look like

<p>
  <img src="images/dashboard-light.png" width="240" alt="Dashboard">
  <img src="images/room.png" width="240" alt="Room view">
  <img src="images/chart.png" width="240" alt="Chart">
</p>

These are mockups, not screenshots of a real app. More views (dark mode,
instance switcher, device detail, thermostat, event monitor, setup, tablet,
sliders) are in [UI/UX design](05-ui-ux.md#53-screens); the source is in
[mockups/](mockups/README.md). Screenshots of the app itself, taken in the
demo mode, are with the store texts in
[fastlane/metadata/android/](../fastlane/metadata/android/en-US/images/phoneScreenshots/).

## Documents

| No. | Document | Contents |
|-----|----------|----------|
| 1 | [Requirements](01-requirements.md) | Goals, user groups, functional and non-functional requirements, MVP scope |
| 2 | [FHEM interface](02-fhem-interface.md) | How the app talks to FHEMWEB: auth, CSRF, `jsonlist2`, commands, live events, icons, chart data |
| 3 | [Architecture](03-architecture.md) | Technology, modules, data model, instance management, synchronisation, tests |
| 4 | [Security](04-security.md) | Password storage, TLS/certificates, threat model, hardening FHEM |
| 5 | [UI/UX design](05-ui-ux.md) | Design language, navigation, screens, tiles, sliders, widget mapping |
| 6 | [Charts](06-charts.md) | gplot parser, data retrieval, renderer, interaction |
| 7 | [Roadmap](07-roadmap.md) | Phases, risks, open questions |
| 8 | [Development setup](08-development-setup.md) | What has to be installed on the computer: Android Studio, SDK, emulator, FHEM test instance |
| 9 | [Maintenance and releases](09-maintenance.md) | Branches, continuous integration, release build and signing, releases on GitHub |

The app skeleton lives one level up; its structure and first steps are in the
[project README](../README.md).

## Key decisions

| Topic | Decision | Reason |
|-------|----------|--------|
| Platform | Native Android: Kotlin, Jetpack Compose, Material 3 (Expressive) | Modern look and feel, Material You, best system integration (Keystore, widgets, Quick Settings) |
| Server side | FHEMWEB only (HTTP + WebSocket), no additional modules in FHEM | Works with every current FHEM installation |
| Multiple instances | Any number of instances, exactly **one** active session, switch at any time | Clear separation, low resource use, cache per instance for instant display |
| Live events | Only while the app is in the foreground; it resynchronises afterwards. Optionally manual updates instead, also only on mobile data | Battery, simplicity; background notifications are a later extension |
| Device structure | Taken automatically from FHEM (`room`, `group`, `webCmd`, `widgetOverride` …) **plus** the app's own favourite dashboards per instance | No duplicate maintenance, but still a personal start page |
| Commands / events | Commands via HTTP POST, WebSocket only as the event channel | Responses can be matched unambiguously; quirk of the FHEMWEB WebSocket implementation (see [02](02-fhem-interface.md#263-websocket-quirks)) |
| Charts | Native rendering from raw data (FileLog/DbLog) based on the `.gplot` definition; FHEM SVG as fallback | Zoom, touch interaction, dark mode, Material colours |
| Passwords | Encrypted with a non-exportable Android Keystore key (AES-GCM), not in backups | State of the art without outdated libraries |
| Licence | GPL-3.0-or-later; only dependencies with a FOSS licence, no FHEM code in the app | Copyleft as usual around FHEM, compatible with Android's Apache-2.0 libraries |
| Distribution | F-Droid as the main channel, source code public on GitHub (account *KaiL3*); Google Play remains possible | No Google Play Services or Firebase; the build rejects non-free libraries |
| Android version | Android 13 and newer (minSdk 33), see [below](#minimum-version-android-13-minsdk-33) | Less legacy; app language and protection of the app preview come from the system |
| FHEM version | Current FHEM with FHEMWEB and `featurelevel` ≥ 5.8 (NFR-10); older installations are not tested explicitly | The CSRF token exists from 5.8; `csrfToken none` still works and is covered by the tests |
| Name | **FHEM Go**, repository `fhem-go`, package `io.github.kail3.fhemgo` (the betas up to 0.1.0-beta.4: `de.kail3.fhem.go`) | Suggested in the talks with the FHEM community; other FHEM clients carry "FHEM" in their names as well. The package comes from the GitHub account, as F-Droid advises an ID from a domain of the developer |
| Languages | English as the default, German as a translation | The FHEM community is largely German-speaking; English opens the app to everyone else |
| Privacy | No telemetry, no third-party analytics or crash services; crash reports stay on the device until the user shares them | Nothing about the house leaves the phone except to the user's own FHEM |

## Conventions

- Identifiers (classes, functions, variables, resource IDs, file names) are **English**.
- Comments in the source code are **English**.
- All documentation (`README.md`, `docs/`, mockups) is **English**. Terms from
  FHEM and Android keep their original form (`room`, `Reading`, `ViewModel` …).
- UI texts live in `strings.xml` (English as default, German as translation),
  never in code.

## Minimum version Android 13 (minSdk 33)

Android 8.0 was assumed at first. Android 13 brings concrete advantages for
this app:

- **App language** in Android's system settings, independent of the system
  language.
- **Hide the preview in the recents screen** while the app lock is active
  (`setRecentsScreenshotEnabled(false)`), without the `FLAG_SECURE` workaround.
- **Offer a tile directly:** the app can suggest adding a Quick Settings tile
  through a system dialog (phase 3).
- **Dynamic Color, KeyMint, the StrongBox query, biometrics with device PIN**
  are always available – no fallback paths for older versions in the code and
  fewer versions to test.

Android 14 as the minimum would add nothing essential for the app.

The price: according to Google's distribution numbers (October 2026), a good
two thirds of active devices run Android 13 or newer. Left out are mainly
**older tablets used as wall panels**, among them many Amazon Fire tablets
(Fire OS is based on older Android versions). If the app should run there as
well, minSdk 30 (Android 11) would be the compromise. The minimum is set in
one place (`AndroidSdk.MIN` in `build-logic`).

## Glossary

| Term | Meaning |
|------|---------|
| Instance | One FHEM installation, reachable via a FHEMWEB URL, with its own credentials |
| Endpoint | One concrete address of an instance (e.g. LAN URL or external URL via reverse proxy) |
| Session | The app's active connection to exactly one instance (HTTP client, CSRF token, event stream) |
| Device | A FHEM definition (`define`), e.g. an actuator, sensor, dummy or SVG plot |
| Reading | A measured value or state of a device, with a timestamp |
| Tile | How a device, reading, chart or command is shown in the app |
| Dashboard | A page of tiles put together by the user in the app (stored only in the app) |
