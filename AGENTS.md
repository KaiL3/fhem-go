# AGENTS.md

Guide for coding agents, and for human contributors, who continue the
development of **FHEM Go** (repository `fhem-go`). The app is a native Android app (Kotlin,
Jetpack Compose, Material 3) for the home automation server
[FHEM](https://fhem.de). It talks to FHEMWEB only.

Read this file completely before you change anything. It sets the rules and
points to the documents that hold the details; it does not repeat them.
Human contributors find the way in, from bug reports to pull requests, in
[CONTRIBUTING.md](CONTRIBUTING.md); the rules here apply to them as well.

## Mandatory rules

These rules apply to every change, however small.

1. **English in the repository.** Identifiers (classes, functions,
   variables, resource IDs, file names), code comments, KDoc, commit messages
   and all documentation (`README.md`, `AGENTS.md`, `docs/`, mockups) are in
   English. Terms from FHEM and Android keep their original form (`room`,
   `Reading`, `ViewModel` …). Only texts that users see are translated:
   - UI strings live in `strings.xml`, never in code: English in `values/`,
     German in `values-de/`. Every new string needs both.
   - Store texts live in `fastlane/metadata/android/en-US/` and `de-DE/`.
2. **Update the documentation with every change.** A change is finished only
   when the documents describe the new state. Make the doc changes in the same
   commit as the code. The table in
   [Keeping the documentation current](#keeping-the-documentation-current)
   says which document covers what. Where the code deviates from the concept
   on purpose, record it in
   [architecture 3.15](docs/03-architecture.md#315-state-of-the-implementation-version-010).
3. **Free software only.** The app is meant for F-Droid. Every dependency
   needs a FOSS licence; Google Play Services, Firebase, ML Kit, Crashlytics
   and similar are excluded, and `FreeDependencyGuard` in `build-logic`
   fails the build if one shows up. Do not add a library without the
   maintainer's approval. All versions live in
   [gradle/libs.versions.toml](gradle/libs.versions.toml).
4. **No FHEM code.** FHEM is GPL-2.0-only; this app is GPL-3.0-or-later. You
   may read the FHEM sources to understand how FHEMWEB behaves, but never
   copy or translate Perl code into the app.
5. **Real FHEM installations are read-only.** Never send a command that
   changes anything (`set`, `attr`, `deleteattr`, `define`, `delete`,
   `rename`, `save`, `shutdown` …) to a real installation, not even to try
   something out. Reading is fine: `jsonlist2`, `.gplot` files, log data.
   Test commands against `FakeFhemServer` from `core:testing` or against the
   FHEM demo ([setup 8.4](docs/08-development-setup.md#84-fhem-test-instance)).
6. **No private data.** No real device names, host names, IP or MAC
   addresses, serial numbers, passwords or e-mail addresses in code, tests,
   fixtures, docs or commit messages. Use `fhem.example` and `192.0.2.x`.
   Recorded data is anonymised as described in the
   [fixtures README](core/testing/src/main/resources/fixtures/README.md).
7. **No secrets.** Never commit, print or copy `keystore.properties`, key
   stores (`*.jks`, `*.keystore`) or `local.properties`. All are in
   `.gitignore`; keep it that way.
8. **Git.** Work on the branch `develop`; never commit to `main`. `main`
   only receives `develop` through a pull request when the maintainer makes
   a release ([branches](docs/09-maintenance.md#91-branches)). Ask the
   maintainer before every commit and commit only after an explicit yes.
   Never push, force-push, rewrite published history or change the author;
   the git settings of the machine stay in effect. One logical change per
   commit.
9. **Install nothing.** Do not install SDK packages, tools or runtimes
   without the maintainer's approval. Build with
   `-Pandroid.builder.sdkDownload=false`, so that the Android Gradle Plugin
   does not download SDK components on its own.

## Where to find what

| Document | Read it before you … |
|----------|----------------------|
| [README.md](README.md) | change what users see first: features, installation, connecting to FHEM, privacy |
| [CONTRIBUTING.md](CONTRIBUTING.md) | build the app the first time, or change how people report bugs and contribute |
| [docs/README.md](docs/README.md) | need the big picture: key decisions, minimum Android version, glossary |
| [01 Requirements](docs/01-requirements.md) | add or change a feature; requirement IDs such as `INS-05`, `SEC-03`, `CHT-04` come from here |
| [02 FHEM interface](docs/02-fhem-interface.md) | touch anything that talks to FHEMWEB: login, CSRF, `jsonlist2`, commands, live events, widget specs, icons, chart data |
| [03 Architecture](docs/03-architecture.md) | change modules, data model, storage, synchronisation, error handling or tests |
| [04 Security](docs/04-security.md) | touch credentials, TLS, certificates, network rules, backups, logging; 4.9 is the release checklist |
| [05 UI/UX design](docs/05-ui-ux.md) | change screens, tiles, controls, colours, settings (5.3.8) or the mapping of FHEM widgets |
| [06 Charts](docs/06-charts.md) | change the `.gplot` parser, data retrieval, the renderer or chart gestures |
| [07 Roadmap](docs/07-roadmap.md) | pick the next task: phases, status, risks, open questions |
| [08 Development setup](docs/08-development-setup.md) | set up the toolchain, the emulator or a FHEM test instance; versions of the build (8.8) |
| [09 Maintenance and releases](docs/09-maintenance.md) | touch branches, CI, Renovate, signing or releases |
| [Mockups](docs/mockups/README.md) | change a mockup or regenerate the images in `docs/images/` |
| [Fixtures](core/testing/src/main/resources/fixtures/README.md) | add recorded FHEM data for tests |

## Repository layout

The table with the contents of each module is in
[architecture 3.3](docs/03-architecture.md#module-contents). In short:

- `app`: activity, app shell, own back stack, manifest, backup rules,
  network security config.
- `core:model`, `core:fhem`, `core:demo`, `core:testing`: plain Kotlin/JVM, **no Android
  dependency**. The FHEMWEB protocol, all parsers and the presentation
  resolver belong in `core:fhem`, where they can be tested on the JVM.
- `core:data`, `core:security`, `core:designsystem`, `core:charts`: Android
  libraries.
- `feature:*`: one module per area. Feature modules never depend on each
  other; the app wires them together.
- `build-logic`: convention plugins. A new feature module only needs
  `plugins { alias(libs.plugins.fhem.android.feature) }` and a `namespace`.

## Build, test, lint

`JAVA_HOME` must point to a JDK 17 or newer, for example the JBR of Android
Studio. On Windows use `gradlew.bat` or run `./gradlew` from Git Bash.

```bash
./gradlew -Pandroid.builder.sdkDownload=false test lintDebug assembleDebug   # before every commit
./gradlew -Pandroid.builder.sdkDownload=false :core:fhem:test                # a single module
./gradlew -Pandroid.builder.sdkDownload=false assembleRelease                # R8, signed if keystore.properties exists
```

- **Tests:** JVM modules use JUnit 5 (Jupiter), Android modules JUnit 4.
  Turbine for flows, MockWebServer through `FakeFhemServer` for the
  protocol. Database tests in `core:data` run with Robolectric on an
  in-memory Room database; Compose UI tests (`createComposeRule`, so far in
  `core:designsystem`) run with Robolectric as well. Test doubles for
  `core:data` are in `core/data/src/test/.../TestDoubles.kt`. Recorded FHEM
  data is loaded with `Fixtures`. New behaviour comes with tests; a bug fix
  comes with a test that fails without it.
- **Lint:** the change must not add findings. Currently only the `app`
  module reports warnings, all known: newer library and AGP versions
  (`NewerVersionAvailable`, `AndroidGradlePluginVersion`) and
  `InsecureBaseConfiguration`. The last one is intended: FHEM addresses are
  only known at runtime, so the app enforces its own HTTP rule
  ([security 4.3](docs/04-security.md#43-transport-security)).
- **Room:** schemas are exported to `core/data/schemas/`; commit the new JSON
  file with a schema change. `app.db` and `secrets.db` hold user data and need
  a migration; `cache.db` is rebuilt from FHEM and may be dropped. A new
  `app.db` version also needs a test in `AppDatabaseMigrationTest`.
- **Devices:** the screens have no automated UI test and there are no
  screenshot tests yet. Say so when you hand over a UI change that was not
  tried on an emulator or device.
- **CI:** GitHub Actions run the same Gradle command for every push and pull
  request, plus an offline check of all links and anchors in the Markdown
  files ([architecture 3.14](docs/03-architecture.md#314-build-and-ci)).
  When you change a workflow, pin every action to a commit SHA with the
  version as a comment (`uses: owner/action@<sha> # v1.2.3`), use an explicit
  runner label such as `ubuntu-26.04` instead of `ubuntu-latest`, and grant
  only the permissions the job needs. Renovate updates these pins.
- **Renovate pull requests** change only the version files. Before one is
  merged, the CI must pass; if it changes a version listed in the
  [versions table](docs/08-development-setup.md#88-versions), update the
  table in the same pull request.

## Conventions

- Formatting follows `.editorconfig`: official Kotlin style, 4 spaces, at
  most 120 characters per line.
- KDoc refers to the concept where it implements it, for example
  `(docs/06-charts.md, 6.5)` or a requirement ID (`CHT-04`). Keep these
  references valid when you move or renumber sections.
- Commit messages: a short subject in the imperative, the requirement ID in
  parentheses where one applies, a body that says what changed and why, for
  example `Trust self-signed FHEM certificates by pinning (SEC-03)`.
- Resource names of a feature module start with `feature_<module>_`.
- App-wide display options live in `AppSettings` (`core:data`, stored in
  `settings.xml`, which is part of the backup). A new option touches
  `AppSettings` and `PreferencesAppSettings`, `FakeAppSettings`, the
  settings screen with strings in both languages, and
  [UI/UX 5.3.8](docs/05-ui-ux.md#538-settings).
- Charts use the fixed, checked palette in `ChartPalette`, never Dynamic
  Color; see [charts 6.5](docs/06-charts.md#65-rendering).

## Keeping the documentation current

Before you finish, go through this table and update every document that your
change touches. If nothing fits, the README and
[architecture 3.15](docs/03-architecture.md#315-state-of-the-implementation-version-010)
are the fallback.

| If you change … | update … |
|-----------------|----------|
| a feature or its scope | [01 Requirements](docs/01-requirements.md) (the requirement row) and the phase status in [07 Roadmap](docs/07-roadmap.md) |
| how the app talks to FHEMWEB, parses its data or sends commands | [02 FHEM interface](docs/02-fhem-interface.md) |
| modules, data model, storage, databases, synchronisation, tests | [03 Architecture](docs/03-architecture.md), for modules including the [module table](docs/03-architecture.md#module-contents) |
| a deliberate deviation from the concept, or its removal | [architecture 3.15](docs/03-architecture.md#315-state-of-the-implementation-version-010) |
| credentials, TLS, network rules, backup rules, logging | [04 Security](docs/04-security.md) |
| screens, tiles, controls, colours, settings | [05 UI/UX design](docs/05-ui-ux.md) |
| charts | [06 Charts](docs/06-charts.md) |
| toolchain, SDK levels, library versions | [08 Development setup](docs/08-development-setup.md), with the [versions table](docs/08-development-setup.md#88-versions) |
| CI and release workflows, Renovate, branches | [architecture 3.14](docs/03-architecture.md#314-build-and-ci) and [09 Maintenance and releases](docs/09-maintenance.md) |
| what users need to install and connect the app, or a feature worth showing | the [README](README.md) |
| how to report bugs or vulnerabilities, build the app or open a pull request | [CONTRIBUTING.md](CONTRIBUTING.md), [SECURITY.md](SECURITY.md) and the issue and pull request templates in `.github/` |
| something a user notices, in a release | `fastlane/metadata/android/{en-US,de-DE}/changelogs/<versionCode>.txt` |
| how a mockup screen should look | the mockup in `docs/mockups/` and its image; if you do not regenerate the image, say in the caption what differs |
| these rules or the workflow | this file |

## Definition of done

- [ ] `test lintDebug assembleDebug` pass, without new lint findings.
- [ ] New behaviour is covered by tests.
- [ ] Documentation updated as in the table above.
- [ ] Identifiers, comments and docs in English; new UI strings in
      `values/` and `values-de/`.
- [ ] No private data, no secrets, no new dependency without approval.
- [ ] The maintainer was asked before the commit.

## Release

- Releases are published by the workflow `release.yml` from a version tag:
  betas (`vX.Y.Z-beta.N`) from `develop` as pre-releases, final releases
  (`vX.Y.Z`) from `main` after `develop` was merged into it. The steps are in
  [maintenance 9.4](docs/09-maintenance.md#94-releases).
- Agents prepare a release on `develop`: `versionName` equal to the planned
  tag without `v`, `versionCode` raised by 1 (betas count too), changelogs
  `fastlane/metadata/android/{en-US,de-DE}/changelogs/<versionCode>.txt`
  in the sections Important, New, Improved, Fixed
  ([maintenance 9.4](docs/09-maintenance.md#changelogs)).
  `bash .github/scripts/check-release.sh <tag>` checks this once the tag
  exists locally. Agents never create or push tags; the maintainer does.
- Local release builds are signed when `keystore.properties` exists in the
  project root
  ([maintenance 9.3](docs/09-maintenance.md#93-release-build-and-signing)).
  The key store and its password stay outside the repository; on GitHub
  they are secrets of the protected environment `release`.
- Go through the [release checklist](docs/04-security.md#49-release-checklist)
  before a release.
