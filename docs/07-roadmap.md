# 7. Roadmap

[← Overview](README.md)

Sizes are relative (S/M/L) and serve to order the work, not as a schedule
commitment.

## Phase 0 – Foundations

| Package | Contents | Size |
|---------|----------|------|
| Project setup | Gradle modules as in the [architecture](03-architecture.md#33-module-structure), version catalog, convention plugins, Detekt/ktlint, CI. **Skeleton created** ([project README](../README.md)), Gradle wrapper generated, first build with unit tests successful; CI with GitHub Actions and Renovate set up ([architecture 3.14](03-architecture.md#314-build-and-ci)); open: Detekt/ktlint | M |
| Test data | Save `jsonlist2` responses, event recordings and log data as fixtures. **Done for `jsonlist2` and events:** recorded read-only from a real installation and anonymised (`core/testing`, see its fixture README); open: log data and `.gplot` files for the charts | S |
| `core:fhem` parsers | `JsonList2Parser`, `EventLineParser`, `WidgetSpecParser`, `CommandBuilder` with unit tests. **Done**, tested against the recorded fixtures | M |
| `FakeFhemServer` | MockWebServer-based FHEM simulator (HTTP, CSRF, WebSocket) for tests and demo mode. **Done for the tests** (`core/testing`: Basic Auth, redirect, CSRF in header or page, `jsonlist2` from the fixture, WebSocket and long poll); open: demo mode | M |
| Connection layer | `FhemEndpoint`, `FhemHttpClient`, `FhemEventStream` in `core:fhem` with protocol tests. **Done** (OkHttp 5.5.1) | M |
| Design system basics | Theme, colours, typography, `FhemSlider`, tile skeleton, screenshot tests | M |

**Result:** a working skeleton; the core logic is tested against real FHEM
data.

## Phase 1 – MVP

| Package | Requirements | Size |
|---------|--------------|------|
| Instance management + wizard | INS-01…05. **Done** as a single editor screen with connection test instead of a multi-step wizard; cache per instance in `cache.db` | M |
| Secure credentials, TLS with pinning | SEC-01…04. **Done**; open: the setting for user-installed CAs (they are never trusted for now) | M |
| Session, endpoint, CSRF, event stream, synchronisation (connection layer from phase 0 already done) | EVT-01…04. **Done** | L |
| Rooms, groups, devices, tile types, FHEMWEB presentation (`webCmd`, `devStateIcon` …) | DEV-01…04, DEV-12. **Done** | L |
| Controls including sliders, optimistic display | DEV-05, DEV-07. **Done**; sliders send when released, the choice of continuous sending per device comes with the overrides (DEV-09) | L |
| Device detail | DEV-06. **Done** | M |
| Charts: gplot parser, data retrieval, renderer, time ranges, crosshair/zoom | CHT-01…04. **Done**; the time range calculation is checked against 900 values computed by FHEM's own `SVG_calcOffsets` | L |
| Publication on F-Droid: store texts under `fastlane/metadata/android/`, reproducible release build, signing key, request in `fdroiddata` | **Prepared:** store texts (English, German), release build with R8 and optional signing from `keystore.properties`, no dependency metadata in the APK, GitHub releases from version tags with betas as pre-releases ([README](../README.md#releases)); open: screenshots, public repository, request in `fdroiddata` after talking to the F-Droid team | M |

**Result:** the first published version – first as a beta via GitHub
releases, then on F-Droid. **Status:** version 0.1.0 is feature complete for
this phase; it has not been published yet.

## Phase 2 – Convenience

| Package | Requirements | Size |
|---------|--------------|------|
| Favourite dashboards with edit mode | DSH-01…04 | L |
| Event monitor | EVT-05 | S |
| Global search | DEV-08 | S |
| Overrides per device, including the precedence FHEM presentation or app automatic mapping | DEV-09 | S |
| More FHEMWEB presentation: `showtime`, `devStateStyle`, `roomIcons`, `devStateIcon` in Perl form | DEV-13 | M |
| Colour picker, time, multiple choice | DEV-10 | M |
| Charts: device detail, live updates, SVG fallback | CHT-05…07 | M |
| App lock | SEC-05 | S |
| Tablet and foldable layouts | NFR-07 | M |

## Phase 3 – System integration

| Package | Requirements | Size |
|---------|--------------|------|
| Several endpoints per instance, automatic selection | INS-06 | M |
| Launcher shortcuts per instance | INS-07 | S |
| Home screen widgets (Glance) and Quick Settings tiles | MSC-02 | L |
| Command console | MSC-01 | S |
| Export/import of the configuration | INS-08 | S |
| Client certificates and additional headers | SEC-06 | M |
| Ad-hoc charts for readings | CHT-08 | M |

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
| Trademark rights to the name "FHEM" | Renaming after publication | Being clarified with the FHEM community, who suggested the name "FHEM Go"; settle before the first release (see open questions) |

## Open questions

1. **Name and icon:** the app is called **FHEM Go** (repository
   `fhem-go`). The use of "FHEM" in the name is being clarified with the FHEM
   community; the name "FHEM Go" was suggested in these talks. The outcome
   has to be settled before the first release.
2. **Crash reports:** only local as planned, or additionally optional by
   e-mail (e.g. ACRA, without a server)?
3. **Minimum FHEM version:** is "current FHEM with `featurelevel` ≥ 5.8"
   enough, or should older installations without a CSRF token be tested
   explicitly?
4. **Background notifications:** for the later extension – rather a permanent
   connection (simple, costs battery) or push via UnifiedPush/ntfy (frugal,
   needs configuration in FHEM)?

## Decided questions

- **Licence:** GPL-3.0-or-later, FOSS dependencies only
  ([overview](README.md#key-decisions)).
- **Distribution:** F-Droid as the main channel; GitHub releases built by the
  release workflow ([README](../README.md#releases)); Google Play optional.
- **Repository:** own Git repository `fhem-go`, later public on GitHub under
  the account *KaiL3*; application ID `de.kail3.fhem.go` (code packages
  `de.kail3.fhem.app…`).
- **Report to FHEM:** both FHEMWEB findings were reproduced on a local test
  instance (trunk r31937) and reported in the FHEM forum on 2026-12-16
  ([FHEM interface 2.6.2 and 2.6.3](02-fhem-interface.md#262-message-format)).

## Next steps

1. Clarify the assumptions in the
   [overview](README.md#assumptions-please-confirm-or-correct) and the open
   questions.
2. Continue phase 0: the development environment according to
   [08](08-development-setup.md) is set up and the skeleton builds; next, test
   `core:fhem` against a demo FHEM from `fhem-mirror`.
3. In parallel, build a clickable design prototype of the tiles and sliders
   to agree on the look and feel early.
