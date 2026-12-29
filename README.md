<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="FHEM Go icon">
</p>

<h1 align="center">FHEM Go</h1>

<p align="center">
  A native Android app for the home automation server <a href="https://fhem.de">FHEM</a>:
  your rooms, devices, dashboards and charts, live on the phone.
</p>

<p align="center">
  <a href="https://github.com/KaiL3/fhem-go/releases"><img src="https://img.shields.io/github/v/release/KaiL3/fhem-go?include_prereleases&amp;label=release" alt="Latest release"></a>
  <a href="https://github.com/KaiL3/fhem-go/actions/workflows/ci.yml?query=branch%3Adevelop"><img src="https://github.com/KaiL3/fhem-go/actions/workflows/ci.yml/badge.svg?branch=develop" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-GPL--3.0--or--later-blue" alt="Licence: GPL-3.0-or-later"></a>
  <img src="https://img.shields.io/badge/Android-13%2B-3ddc84" alt="Android 13 or newer">
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="180" alt="Home tab with favourite devices">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="180" alt="A room with its devices">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="180" alt="Chart of temperature and humidity">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="180" alt="A room in the dark theme">
</p>

FHEM Go talks to FHEMWEB, the web interface every FHEM installation already
has. Nothing has to be installed in FHEM: rooms, groups, icons and controls
come from your configuration, so the app looks like your FHEM from the first
start.

## Features

- **Your FHEM, as you set it up:** rooms and groups as in FHEMWEB, with
  FHEM's icons and room colours of your choice. Tiles follow your
  presentation (`stateFormat`, `devStateIcon`, `webCmd`, `widgetOverride` …).
- **Live:** changes arrive at once over WebSocket or long polling while the
  app is open. To save battery and data, update by hand instead, if you like
  only on mobile data.
- **Control and details:** switches, sliders and the other controls react
  immediately; the device detail shows readings, `set` and `get` commands,
  attributes and internals.
- **Charts:** your SVG plots drawn natively from the FileLog or DbLog data,
  with FHEM's time ranges, zoom, crosshair, legend and statistics.
- **Dashboards:** your favourite devices, single readings, charts and commands
  such as scenes on the *Home* tab, arranged as you like.
- **Several installations:** at home, at the holiday home, at the office;
  switching shows the last known state at once.
- **Secure connection:** login through FHEM's `allowed` device, passwords
  encrypted with a key of the Android Keystore, HTTPS including FHEM's
  self-signed certificates and your own certificate authority.
- **Export and import:** take your instances, dashboards and settings to a
  new phone in a file encrypted with a password of your choice.
- **Demo house:** try everything without a FHEM of your own.
- English and German, light and dark theme.

## Installation

The app needs **Android 13 or newer**. Version 0.1.0 is the first release.
The betas before it have a different application ID and install as a
separate app: export the settings in the beta (*Settings*), import them in
0.1.0, then uninstall the beta; Obtainium users add the app again.

- **GitHub:** download `fhem-go-<version>.apk` from the
  [releases](https://github.com/KaiL3/fhem-go/releases). Each APK comes with
  its SHA-256 checksum.
- **Obtainium:** add `https://github.com/KaiL3/fhem-go` in
  [Obtainium](https://github.com/ImranR98/Obtainium) to be told about
  updates; switch on *Include prereleases* to get the betas.
- **F-Droid:** planned after version 0.1.0.

All releases are signed with the same key. Its SHA-256 certificate
fingerprint, for example for
[AppVerifier](https://github.com/soupslurpr/AppVerifier):

```
io.github.kail3.fhemgo
0D:35:66:26:D0:B5:C0:34:4C:B7:93:36:03:5E:6A:03:72:1C:A8:AC:F4:A6:1C:2B:37:33:A3:65:E2:48:81:B4
```

## Connecting to your FHEM

You need FHEM with FHEMWEB (`featurelevel` 5.8 or newer) that the phone can
reach: in the home network, through a VPN or behind a reverse proxy.

1. **Address:** enter it as you open FHEMWEB in the browser, for example
   `192.168.1.10:8083/fhem` for a default installation or
   `https://fhem.example.org` behind a proxy. The app only adds a missing
   `http://` or `https://`; port and path stay as you typed them.
2. **Login:** if an `allowed` device protects FHEMWEB with `basicAuth`,
   enter its user name and password. The CSRF token is handled by the app.
3. **HTTPS:** with `attr WEB HTTPS 1` FHEM uses a self-signed certificate.
   The app shows its fingerprint and trusts it once you confirm it. A
   certificate from a certificate authority installed on the phone can be
   trusted per installation.
4. **Plain HTTP** is fine in the home network, with a notice. For an
   address outside of it the app warns and asks you to confirm; use HTTPS
   or a VPN there.

On Android 17 the app asks for access to *nearby devices*: Android needs it
for every connection into the local network. The
[recommended FHEM configuration](docs/02-fhem-interface.md#29-recommended-fhem-configuration)
describes a FHEMWEB instance of its own for the app, with HTTPS and a login.

## Privacy

- No ads, no tracking, no analytics, no Google services. The app connects
  only to the FHEM addresses you enter.
- Passwords are encrypted with a key that cannot leave the phone. They are
  not part of backups or device transfers; after a restore you enter them
  once more.
- Crash reports stay on the phone (*Settings*) until you share them
  yourself; known secrets such as passwords are removed beforehand.

## Feedback and help

Report bugs and ideas as
[issues](https://github.com/KaiL3/fhem-go/issues). Please remove names of
your devices, addresses and passwords from what you post; how to write a
helpful report is in [CONTRIBUTING.md](CONTRIBUTING.md#reporting-a-bug).

## Contributing

Bug reports, translations and pull requests are welcome; see
[CONTRIBUTING.md](CONTRIBUTING.md). The concept of the app, its architecture
and the roadmap are in [docs/](docs/README.md).

## Licence

Copyright (C) 2026 The FHEM Go authors

This program is free software: you can redistribute it and/or modify it under
the terms of the GNU General Public License as published by the Free Software
Foundation, either version 3 of the License, or (at your option) any later
version (**GPL-3.0-or-later**). The full text is in [LICENSE](LICENSE).

FHEM Go contains no code from FHEM; FHEM itself is a separate project
([fhem.de](https://fhem.de)).

Included third-party parts:

| Part | Where | Licence |
|------|-------|---------|
| Material Icons / Material Symbols (Google) – path data of individual icons | `core/designsystem/src/main/res/drawable/`, `docs/mockups/mockup.js` | Apache-2.0 |
