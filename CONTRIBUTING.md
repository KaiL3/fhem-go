# Contributing to FHEM Go

Thank you for helping. FHEM Go is a small project run in spare time, so a
clear bug report is worth as much as a pull request.

## Ways to help

- **Report a bug or suggest an idea** as an
  [issue](https://github.com/KaiL3/fhem-go/issues). Please look first
  whether it was reported already.
- **Test the betas** from the
  [releases](https://github.com/KaiL3/fhem-go/releases) with your FHEM and
  tell what works and what does not.
- **Translate.** The app speaks English and German. For another language,
  open an issue first, so that the work is not done twice. A language needs
  a `values-<language>/strings.xml` in every module that has strings and the
  store texts in `fastlane/metadata/android/<locale>/`; the build adds it to
  Android's per-app language setting by itself.
- **Change code or documentation** through a pull request, see below. For
  anything bigger than a fix, open an issue first and describe what you
  plan; the [roadmap](docs/07-roadmap.md) shows what is planned anyway.

## Reporting a bug

Use the [issue forms](https://github.com/KaiL3/fhem-go/issues/new/choose);
they ask for what a helpful report contains:

- the app version (*Settings → About*), the Android version and the device;
- the FHEM version or at least its `featurelevel`;
- how the app connects: HTTP or HTTPS, in the home network, through a VPN or
  a reverse proxy, with or without an `allowed` device;
- what you did, what you expected and what happened instead;
- for a crash, the report from *Settings → Crash reports*, shared from the
  app.

**Keep private data out of issues:** names of your devices and rooms, host
names, IP and MAC addresses, serial numbers, passwords and tokens. The crash
report removes the known secrets, but read it before you post it. If the
bug needs real FHEM data, shorten and rename it, for example to
`fhem.example` and `192.0.2.10`.

**Security vulnerabilities** do not belong in a public issue. Report them
privately as described in [SECURITY.md](SECURITY.md).

## Building the app

What has to be installed on the computer is described in the
[development setup](docs/08-development-setup.md).

1. Open the project folder (the clone of `fhem-go`) in Android Studio
   (*File → Open*). Studio creates `local.properties` with the SDK path. The
   Gradle wrapper downloads its Gradle version and checks the SHA-256
   checksum from `gradle/wrapper/gradle-wrapper.properties`.
2. Start the run configuration `app` (emulator or device).

On the command line, with `JAVA_HOME` pointing to a JDK 17 or newer, for
example Android Studio's JBR (on Windows use `gradlew.bat` or run `./gradlew`
from Git Bash):

```bash
./gradlew assembleDebug                    # debug APK: app/build/outputs/apk/debug/
./gradlew test                             # all unit tests
./gradlew :core:fhem:test                  # only the FHEM protocol tests
./gradlew test lintDebug assembleDebug     # what has to pass before a pull request
```

The debug build has the application ID `io.github.kail3.fhemgo.debug` and can be
installed next to a release. The *demo house* in the app needs no FHEM; for
tests against a real FHEMWEB, the
[development setup](docs/08-development-setup.md#84-fhem-test-instance)
describes a local test instance.

## Rules for changes

The binding rules for every change, for people and coding agents alike, are
in [AGENTS.md](AGENTS.md). In short:

- **English** in code, comments, commit messages and documentation. Texts
  that users see live in `strings.xml`, in English (`values/`) and German
  (`values-de/`).
- **Documentation belongs to the change.** AGENTS.md has a table of which
  document covers what; update it in the same commit as the code.
- **Free software only.** The app is meant for F-Droid: no Google Play
  Services, Firebase, Crashlytics or other non-free libraries; the build
  fails if one shows up. Ask before adding any new library.
- **No code from FHEM.** FHEM is licensed under GPL-2.0-only, which cannot
  be combined with this GPL-3.0-or-later app. Reading FHEM's sources to
  understand how FHEMWEB behaves is fine; copying or translating its Perl
  code is not.
- **Real FHEM installations are read-only** in tests: no `set`, `attr`,
  `define` or other changing command. Use the `FakeFhemServer` of
  `core:testing`, the demo or a test instance.
- **No private data and no secrets** in code, tests, fixtures or
  documentation; key stores, `keystore.properties` and `local.properties`
  never go into the repository.
- New behaviour comes with tests, a bug fix with a test that fails without
  it. Lint must not report new findings.
- Formatting follows `.editorconfig`: official Kotlin style, 4 spaces, at
  most 120 characters per line.

## Pull requests

1. Fork the repository and branch off `develop`. Pull requests go to
   `develop`; `main` only receives releases
   ([maintenance 9.1](docs/09-maintenance.md#91-branches)).
2. Keep one logical change per commit. Commit messages have a short subject
   in the imperative, the requirement ID in parentheses where one applies,
   and a body that says what changed and why, for example
   `Trust self-signed FHEM certificates by pinning (SEC-03)`.
3. Say in the pull request how you tested it. For a change in the UI, say
   whether you tried it on a device or an emulator; screenshots help.
4. The CI runs the unit tests, lint, the debug and release builds and a
   check of all links in the documentation; it has to pass.

The maintainer reviews and merges; releases are made as described in
[maintenance 9.4](docs/09-maintenance.md#94-releases).

## Licence of contributions

FHEM Go is licensed under
[GPL-3.0-or-later](LICENSE). By opening a pull request you agree that your
contribution is published under the same licence. There is no contributor
licence agreement; you keep the copyright of your work, and the Git history
records who wrote what. Third-party material needs a licence compatible with
GPL-3.0-or-later and is listed in the [README](README.md#licence).
