# 7. Roadmap

[← Overview](README.md)

Sizes are relative (S/M/L) and serve to order the work, not as a schedule
commitment. The last column shows the state: ✅ done, 🚧 partly done (the
row says what is still open); empty means planned.

## Phase 0 – Foundations

| Package | Contents | Size | Status |
|---------|----------|------|:------:|
| Project setup | Gradle modules as in the [architecture](03-architecture.md#33-module-structure), version catalog, convention plugins, Detekt/ktlint, CI. Skeleton created ([project README](../README.md)), Gradle wrapper generated, first build with unit tests successful; CI with GitHub Actions and Renovate set up ([architecture 3.14](03-architecture.md#314-build-and-ci)); open: Detekt/ktlint | M | 🚧 |
| Test data | Save `jsonlist2` responses, event recordings and log data as fixtures. For `jsonlist2` and events: recorded read-only from a real installation and anonymised (`core/testing`, see its fixture README); open: log data and `.gplot` files for the charts | S | 🚧 |
| `core:fhem` parsers | `JsonList2Parser`, `EventLineParser`, `WidgetSpecParser`, `CommandBuilder` with unit tests, tested against the recorded fixtures | M | ✅ |
| `FakeFhemServer` | MockWebServer-based FHEM simulator (HTTP, CSRF, WebSocket) for tests (`core/testing`): Basic Auth, redirect, CSRF in header or page, `jsonlist2` from the fixture, WebSocket and long poll | M | ✅ |
| Demo mode | INS-09: try the app without an own FHEM, without a server: `DemoFhem` (`core:demo`) answers the host `demo.invalid` inside the app's OkHttp client, from a simulated house with moving shutters, a heating thermostat, sensors and two charts ([architecture 3.12](03-architecture.md#312-test-strategy)) | M | ✅ |
| Connection layer | `FhemEndpoint`, `FhemHttpClient`, `FhemEventStream` in `core:fhem` with protocol tests (OkHttp 5.5.1) | M | ✅ |
| Design system basics | Theme, colours, typography, `FhemSlider`, tile skeleton, screenshot tests. Theme with system colours or the app's teal scheme in light and dark, `FhemSlider`, device rows with tile colours; open: screenshot tests (Roborazzi, a new library) | M | 🚧 |

**Result:** a working skeleton; the core logic is tested against real FHEM
data.

## Phase 1 – MVP

| Package | Requirements | Size | Status |
|---------|--------------|------|:------:|
| Instance management + wizard | INS-01…05. A single editor screen with connection test instead of a multi-step wizard; cache per instance in `cache.db` | M | ✅ |
| Secure credentials, TLS with pinning | SEC-01…04, including certificate authorities the user installed: trusted per instance (switch in the editor, offered in the certificate dialog) | M | ✅ |
| Session, endpoint, CSRF, event stream, synchronisation (connection layer from phase 0 already done) | EVT-01…04, EVT-06, including the connection modes live, live on Wi-Fi only and manual ([architecture 3.6](03-architecture.md#manual-mode-evt-06)) | L | ✅ |
| Rooms, groups, devices, tile types, FHEMWEB presentation (`webCmd`, `devStateIcon` …) | DEV-01…04, DEV-12, DEV-14. Rooms, groups, devices and the FHEMWEB presentation, including room icons (`roomIcons`, `ico<room>`), room colours chosen in the app (DEV-14), `cmdIcon`, `uzsuToggle`, `iconSwitch`, the shutter widgets and the setting *App-style controls* ([UI 5.6](05-ui-ux.md#56-mapping-fhem-widgets)). The tile type is detected, but in 0.1.0 it only chooses the fallback icon and marks the shutter keys; the controls per tile type follow in phase 2 | L | ✅ |
| Controls including sliders, optimistic display | DEV-05, DEV-07. Sliders send when released, the choice of continuous sending per device comes with the overrides (DEV-09). Known: a switch can flip back for a moment if another reading of the device changes before the confirmation. The finer slider behaviour follows in phase 2 | L | ✅ |
| Device detail | DEV-06 | M | ✅ |
| Charts: gplot parser, data retrieval, renderer, time ranges, crosshair/zoom | CHT-01…04. The time range calculation is checked against 900 values computed by FHEM's own `SVG_calcOffsets` | L | ✅ |
| Moving to the application ID `io.github.kail3.fhemgo`, with an encrypted export and import of the configuration so that beta testers keep their setup | INS-08 ([security 4.5](04-security.md#export-file-ins-08)). `de.kail3.fhem.go` stands for a domain that does not exist, and F-Droid advises an ID from a domain of the developer; `io.github.kail3` belongs to the GitHub account. Done: export and import in the settings, beta 4 under the old ID, the move with 0.1.0 ([next steps](#next-steps)) | M | ✅ |
| Publication on F-Droid: store texts under `fastlane/metadata/android/`, reproducible release build, signing key, request in `fdroiddata` | Prepared: store texts (English, German), app and store icon, release build with R8 and optional signing from `keystore.properties`, no dependency metadata in the APK, GitHub releases from version tags with betas as pre-releases ([maintenance 9.4](09-maintenance.md#94-releases)), public repository with rulesets and the protected environment `release`, phone screenshots from the demo mode in English and German; open: the request in `fdroiddata` ([next steps](#next-steps)) | M | 🚧 |

**Result:** the first published version – first as a beta via GitHub
releases, then on F-Droid. **Status:** version 0.1.0 covers this phase except
the open points above. The first beta, 0.1.0-beta.1, was published on
2026-12-18 as a GitHub pre-release; F-Droid follows after the move to the
new application ID ([next steps](#next-steps)).

## Phase 2 – Convenience

| Package | Requirements | Size | Status |
|---------|--------------|------|:------:|
| Favourite dashboards with edit mode | DSH-01…04. Done: tables `dashboard` and `dashboard_tile` in `app.db` (version 3) with a migration test, `DashboardRepository` ([architecture 3.8](03-architecture.md#persistence-room)); the *Home* tab with chips, device tiles in 1×1 and 2×1, the start page per instance and a dashboard for the demo ([UI 5.3.3](05-ui-ux.md#533-home--dashboard)); adding devices by long press in the room view and from the device detail; managing dashboards (create, rename, order, start page, delete); the edit mode with moving, resizing and removing tiles; open: tiles for readings, charts and commands | L | 🚧 |
| Event monitor | EVT-05 | S |  |
| Global search | DEV-08 | S |  |
| Overrides per device, including the precedence FHEM presentation or app automatic mapping | DEV-09 | S |  |
| Controls by tile type where FHEM sets none ([UI 5.4](05-ui-ux.md#54-tile-types)): tap to switch, drag across the row to dim, fill level, vertical slider for shutters, thermostat with − / + and a circular slider in the detail | DEV-04 | M |  |
| Slider details ([UI 5.5](05-ui-ux.md#55-sliders)): value bubble, pulsing pending state with a mark for the last confirmed value, haptics, − / + in the detail, value lists such as `desired-temp` as a slider plus chips, gradient tracks for colour sliders | DEV-05 | M |  |
| Room summary: temperature, active lights and open windows on the room cards and as chips in the room view ([UI 5.3.4](05-ui-ux.md#534-rooms-and-room-view)) | DEV-01 | S |  |
| More FHEMWEB presentation: `showtime`, `devStateStyle`, `devStateIcon` in Perl form, the widgets `iconRadio`, `iconButtons` and `iconLabel` | DEV-13, DEV-04 | M |  |
| Colour picker, time, multiple choice | DEV-10 | M |  |
| Charts: device detail, live updates, SVG fallback | CHT-05…07 | M |  |
| App lock | SEC-05 | S |  |
| Tablet and foldable layouts | NFR-07 | M |  |

## Phase 3 – System integration

| Package | Requirements | Size | Status |
|---------|--------------|------|:------:|
| Several endpoints per instance, automatic selection | INS-06. The session already selects among several endpoints by reachability ([architecture 3.5](03-architecture.md#endpoint-selection-several-addresses-per-instance)); open: the editor offers one address so far | M | 🚧 |
| Launcher shortcuts per instance | INS-07 | S |  |
| Home screen widgets (Glance) and Quick Settings tiles | MSC-02 | L |  |
| Command console | MSC-01 | S |  |
| Client certificates and additional headers | SEC-06 | M |  |
| Ad-hoc charts for readings | CHT-08 | M |  |

## Phase 4 – Optional

- Background notifications (foreground service with a permanent connection
  **or** push via UnifiedPush/ntfy, triggered by FHEM) – MSC-03.
- Own presentation for `uzsu`, `weekprofile`, `sortable`, `bitfield` –
  DEV-11.
- WebView tile for FTUI pages or `weblink`.
- Wear OS (switches and scenes on the wrist).
- Editing attributes in the device detail.

## Risks

| Risk | Impact | Countermeasure |
|------|--------|----------------|
| Variety of FHEM modules and widgets | Devices are presented unsuitably | Generic fallback, override per device, "Report device" function (exports the `jsonlist2` entry without credentials for bug reports) |
| Complex `.gplot` files | Charts wrong or empty | Conservative parser, SVG fallback, test corpus from the 134 `.gplot` files shipped in `www/gplot` |
| Large installations | Slow start, high memory use | Streaming parser, discarding `PossibleAttrs`, tests with 2000 synthetic devices |
| Radio duty cycle (e.g. HomeMatic) | Overload caused by sliders | "Send on release" as default, throttling in live mode |
| Reverse proxies without WebSocket | No live events | Long polling fallback; help page with proxy examples (nginx, Caddy, Traefik) |
| Self-signed certificates | Users do not understand the dialog | Clear wizard, instructions for comparing the fingerprint |
| Quirks of FHEMWEB | Lost events, blocked WebSocket | Avoided by design (ADR-1, rebuilding the stream), report to FHEM |
| Keystore behaviour of individual manufacturers | Password cannot be decrypted | StrongBox → TEE fallback, catch exceptions, ask for the password again |
| Trademark rights to the name "FHEM" | Renaming after publication | Settled: the FHEM community suggested the name "FHEM Go"; other FHEM clients carry "FHEM" in their names as well (see decided questions) |

## Open questions

1. **Background notifications:** for the later extension – rather a permanent
   connection (simple, costs battery) or push via UnifiedPush/ntfy (frugal,
   needs configuration in FHEM)?

## Decided questions

- **Name:** **FHEM Go** (repository `fhem-go`). The name was suggested in
  the talks with the FHEM community; other FHEM clients carry "FHEM" in
  their names as well.
- **Licence:** GPL-3.0-or-later, FOSS dependencies only
  ([overview](README.md#key-decisions)).
- **Minimum FHEM version:** current FHEM with `featurelevel` ≥ 5.8 (NFR-10).
  Older installations are not tested explicitly; `csrfToken none` stays
  covered by the tests.
- **Languages and privacy:** English and German; no telemetry and no
  third-party analytics services ([overview](README.md#key-decisions)).
- **Distribution:** F-Droid as the main channel; GitHub releases built by the
  release workflow ([maintenance 9.4](09-maintenance.md#94-releases)); Google Play optional.
- **Repository:** own Git repository `fhem-go`, public on GitHub under the
  account *KaiL3* since 2026-12-18; package and application ID
  `io.github.kail3.fhemgo` from 0.1.0 on, the betas had `de.kail3.fhem.go`
  ([next steps](#next-steps)).
- **Report to FHEM:** the fixed device list of the event stream was
  reproduced on a local test instance (trunk r31937) and reported in the FHEM
  forum on 2026-12-16 ([FHEM interface 2.6.2](02-fhem-interface.md#262-message-format)).
- **Crash reports:** only local; the user reads them in the app and shares
  them with Android's share sheet. Sending by e-mail would need a mail server
  and is not planned for now ([security 4.7](04-security.md#47-logging-and-privacy)).

## Next steps

Four betas were published as GitHub pre-releases, the first, 0.1.0-beta.1,
on 2026-12-18 ([maintenance 9.4](09-maintenance.md#94-releases)). Then:

1. **New application ID.** `de.kail3.fhem.go` stands for the domain
   `kail3.de`, which does not exist, and F-Droid's inclusion policy advises
   an ID from a domain the developer owns. With 0.1.0, the ID, the
   namespaces and the Kotlin packages move to `io.github.kail3.fhemgo`,
   derived from the GitHub account. For Android that is a different app, so
   beta testers carry their setup over with the export (INS-08):
   1. Export and import of the configuration
      ([security 4.5](04-security.md#export-file-ins-08)), also offered on
      the welcome screen. Done.
   2. Beta 4 under the old ID, so that testers can export. Published on
      2026-12-23.
   3. The move to the new ID with 0.1.0. Both apps can be installed side by
      side: export in the old one, import in the new one, then uninstall the
      old one. Obtainium users add the app again. Done: a release build with
      R8 under the new ID imported an export of beta 4, password included,
      next to the installed beta.
2. **Version 0.1.0** after the feedback on the betas, released on `main`
   under the new ID ([maintenance 9.4](09-maintenance.md#94-releases)).
3. **F-Droid.** The metadata for `fdroiddata` are written once 0.1.0 is
   tagged, with reproducible builds: F-Droid builds the app itself, compares
   it with the signed APK of the GitHub release and publishes that one, so
   users can switch between both channels. A rebuild of beta 3 on Windows
   matched the APK from GitHub's Linux runner in every file except the Git
   revision that AGP records, which F-Droid's checkout has as well. The
   inclusion policy asks for six months of public development (public since
   2026-12-18) unless the app has proven users; the request follows when the
   betas have users to point to, at the latest in June 2027. andFHEM, the
   only other FHEM client on F-Droid, was archived in May 2026. F-Droid
   shows the images of the release tag, so they are renewed when a version
   changes what they show. The images in `docs/images/` are mockups of the
   planned app and are not meant for the store.
4. **Dashboards:** tiles for readings, charts and commands (DSH-02,
   phase 2).
5. The rest of phase 2 and of phase 0 (Detekt/ktlint, screenshot tests, log
   data and `.gplot` fixtures).
