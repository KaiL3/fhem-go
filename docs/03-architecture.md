# 3. Architecture

[← Overview](README.md)

## 3.1 Technology

| Area | Choice | Reason |
|------|--------|--------|
| Language | Kotlin (K2), coroutines, Flow | Standard for Android, structured concurrency |
| UI | Jetpack Compose, Material 3 including Expressive components, Material 3 Adaptive | Modern design, Dynamic Color, adaptive layouts (phone/tablet/foldable) |
| Navigation | Navigation 3 (Compose) with type-safe routes | State of the back stack entries in our own hands, good for list-detail |
| DI | Hilt | Established, well integrated with ViewModel/Navigation |
| HTTP + WebSocket | OkHttp | One client for HTTP, WebSocket, gzip, certificate checks, client certificates, interceptors |
| JSON | kotlinx.serialization (JSON tree; streaming decoder if large installations need it) | Fast, without reflection, `jsonlist2` with dynamic keys as `JsonObject` |
| Database | Room | Cache per instance, dashboards, overrides |
| Settings | DataStore (Proto or Preferences) | App settings, last active instance |
| Images/icons | Coil 3 with SVG decoder | FHEM icons are SVG; uses the same OkHttp client (auth, TLS) |
| Charts | Own Compose Canvas component (`:core:charts`) | See [decision](#313-architecture-decisions) |
| Security | Android Keystore, androidx.biometric | See [Security](04-security.md) |
| Later | Glance (home screen widgets), WorkManager, TileService | Phase 3 |
| Tests | JUnit Jupiter (JVM modules), Turbine, MockWebServer, Robolectric, Compose UI Test, Roborazzi | Fast JVM tests, screenshot tests without an emulator |
| Quality | Detekt, ktlint (Spotless), Android Lint, Baseline Profiles, Macrobenchmark | Consistent style, smooth rendering |

Only libraries with a FOSS licence, no dependency on Google Play Services,
Firebase or similar non-free libraries: the app is published on F-Droid. A
convention plugin in `build-logic` fails the build as soon as such a library
ends up on the runtime classpath – even indirectly.

## 3.2 Principles

1. **Offline first:** the UI always reads from the local state (memory + Room
   cache). The network updates this state, the UI follows.
2. **One active session:** at any time exactly one instance is connected.
   Other instances exist only as a cache.
3. **Unidirectional data flow:** the `ViewModel` provides a
   `StateFlow<UiState>`, the UI reports intents (`onIntent`) back.
4. **FHEM logic without Android:** parsers, command building and event
   evaluation live in pure Kotlin/JVM modules and can be tested without an
   emulator.
5. **Redraw only the affected tile:** live events update single device flows,
   not the whole list.

## 3.3 Module structure

```
fhem-go/
├── app/                    Application, navigation, DI wiring, theme selection
├── build-logic/            Gradle convention plugins
├── core/
│   ├── model/              Domain model (pure Kotlin)
│   ├── fhem/               FHEMWEB protocol: client, auth, CSRF, jsonlist2 parser,
│   │                       event parser, widget parser, CommandBuilder,
│   │                       gplot and log data parsers; session package with
│   │                       FhemSession, EndpointSelector, SyncEngine, DeviceStore
│   │                       (pure Kotlin + OkHttp)
│   ├── security/           CredentialVault, TrustStore (pins), biometrics
│   ├── data/               Room, repositories, SessionManager, CredentialStore
│   ├── demo/               Demo FHEM: OkHttp interceptor with a simulated house
│   │                       (pure Kotlin + OkHttp)
│   ├── designsystem/       Theme, colours, typography, basic components (FhemSlider …)
│   ├── charts/             Chart renderer (Compose Canvas)
│   └── testing/            Fakes, FakeFhemServer, test data
└── feature/
    ├── instances/          Create/edit instances, wizard, switcher
    ├── rooms/              Room overview, room view
    ├── device/             Device detail
    ├── dashboard/          Favourite dashboards, edit mode
    ├── charts/             Plot list, chart view
    ├── events/             Event monitor
    ├── search/             Global search
    └── settings/           Settings, app lock, about
```

```mermaid
flowchart TD
  app --> feature
  feature["feature:*"] --> designsystem["core:designsystem"]
  feature --> charts["core:charts"]
  feature --> data["core:data"]
  data --> fhem["core:fhem"]
  data --> security["core:security"]
  data --> demo["core:demo"]
  data --> model["core:model"]
  fhem --> model
  charts --> model
  designsystem --> model
```

Rules: `feature` modules do not know each other; navigation connects them in
`app`. `core:fhem`, `core:demo` and `core:model` have no Android dependency. `core:data`
uses `core:fhem` only internally (`implementation`): feature modules see
repositories and `core:model` types, never `FhemSession` or OkHttp.

The session logic lives in `core:fhem` and not in `core:data` because it is
pure Kotlin: there it is tested on the JVM with JUnit 5 and the
`FakeFhemServer`, without an Android runtime.

### Module contents

Package and `applicationId`: `io.github.kail3.fhemgo` (debug build:
`io.github.kail3.fhemgo.debug`, so that both can be installed side by
side). From 0.1.0 on the `applicationId` stays fixed: a new one would be a
different app for Android. The betas up to 0.1.0-beta.4 had
`de.kail3.fhem.go`, for a domain that does not exist
([roadmap](07-roadmap.md#next-steps)).

| Module | Kind | Contents |
|--------|------|----------|
| `app` | Android app | `MainActivity`, app shell (`FhemApp`: navigation bar/rail, instance chip, connection banner, snackbar), own back stack (`navigation/Screen.kt`), manifest, backup rules, network security config |
| `build-logic` | Gradle | Convention plugins `fhem.android.application`, `…library`, `…library.compose`, `…feature`, `fhem.hilt`, `fhem.jvm.library`; guard against non-free libraries |
| `core:model` | Kotlin/JVM | Domain model: instances, devices, presentation, widget specs, charts, certificates |
| `core:fhem` | Kotlin/JVM | FHEMWEB protocol: HTTP client, event stream, session with endpoint selection and sync engine, TLS trust per endpoint, parsers for `jsonlist2`, events, widgets, SVG icons, `.gplot` files and log data, presentation resolver, plot time ranges |
| `core:demo` | Kotlin/JVM | Demo mode: `DemoFhem`, an OkHttp interceptor that answers the host `demo.invalid` like FHEMWEB from a simulated house (`demo/house.json`, curves, `.gplot` files) |
| `core:testing` | Kotlin/JVM | Recorded, anonymised FHEM data (`Fixtures`); `FakeFhemServer`, a MockWebServer that answers like FHEMWEB (also over HTTPS) |
| `core:security` | Android library | `CredentialVault`, `KeystoreCredentialVault` (AES-256-GCM, StrongBox if available) |
| `core:data` | Android library | Room databases `app.db`, `cache.db`, `secrets.db`; `SessionManager`, repositories for instances, devices, dashboards, icons and charts, connection test, local crash log, encrypted export and import of the configuration |
| `core:designsystem` | Android library | `FhemTheme`, symbols, device tiles and controls (`FhemSlider` …), shared components |
| `core:charts` | Android library | Chart renderer for Compose: second y axis on the right or one panel per axis, M4 reduction, gestures, legend with line samples, statistics |
| `feature:instances` | Feature | Instance list, editor with connection test, switcher, certificate dialog |
| `feature:rooms` | Feature | Room overview and room with groups |
| `feature:device` | Feature | Device detail |
| `feature:charts` | Feature | Plot overview and chart screen |
| `feature:settings` | Feature | Settings entry, export and import, about |
| `feature:dashboard` | Feature | *Home* tab: the favourite dashboards of the instance with tiles for devices, readings, charts and commands, the picker that adds them, managing dashboards, the edit mode; the sheet *Add to dashboard* |
| `feature:events`, `search` | Feature | Placeholders for phase 2, not part of the app yet |

## 3.4 Central components

| Component | Module | Task |
|-----------|--------|------|
| `FhemEndpoint` | core:fhem | Base URL including the webname plus optional login; parses user input |
| `FhemHttpClient` | core:fhem | Derives an OkHttp client per endpoint from the app-wide client (TLS configuration, gzip), adding preemptive Basic Auth and no redirect following; sends `jsonlist2`, `set`, `get` as form `POST`; manages the CSRF token (header or page) including the single retry on `400`; reports `401`, a wrong webname and other errors as `FhemException` |
| `FhemEventStream` | core:fhem | WebSocket with `inform` parameters and 30 s ping, fallback to long polling with overlapping rollover; provides `Flow<FhemEvent>` that fails on disconnection, so that the `SyncEngine` decides on reconnecting and resynchronising ([2.6](02-fhem-interface.md#26-live-events)) |
| `EventLineParser` | core:fhem | Splits `["key","value","html"]` into `StateChanged`, `ReadingChanged`, `ReadingTimestamp`, `AttributeChanged`, `GlobalEvent`, `AsyncOutput` |
| `JsonList2Parser` | core:fhem | Parses `jsonlist2` (JSON tree) → `List<Device>`; discards `PossibleAttrs`, skips faulty entries |
| `WidgetSpecParser` | core:fhem | `PossibleSets` → `List<SetCommand>`; a widget string (from `PossibleSets` or `widgetOverride`) → `WidgetSpec`. `webCmd` is combined with it in the `DevicePresentationResolver` |
| `DevicePresentationResolver` | core:fhem | Computes the presentation per device (name, icon, colour, state text, tap action, controls with labels and rows) following the precedence app override › attribute › module default › automatic. Pure function; tested with `jsonlist2` fixtures whose expected result comes from the HTML that FHEMWEB produces for the same configuration |
| `StatusHtmlParser` | core:fhem | Reads icon, colour and command from the state HTML of the events (for `devStateIcon` in Perl form) |
| `CommandBuilder` | core:fhem | Builds safe command strings (name check, `;` escaping, no line breaks), including nameless `set <device> <value>` |
| `GplotParser`, `LogDataParser` | core:fhem | Plot definition and log data, see [Charts](06-charts.md) |
| `CredentialVault` | core:security | Encrypts/decrypts passwords with a Keystore key |
| `TrustStore` | core:security | Certificate pins per endpoint, checked in the `X509TrustManager` |
| `InstanceRepository` | core:data | CRUD for instances and their order; deleting an instance also deletes its credentials, cache, room colours and dashboards (INS-03) |
| `ActiveInstanceStore` | core:data | Remembers the last active instance (plain preferences, part of the backup) |
| `CredentialStore` | core:data | Encrypted passwords in `secrets.db` via the `CredentialVault`; hands them out as `CharArray` |
| `SessionManager` | core:data | Holds the active `FhemSession`, creates a new one when the instance, its endpoints, user name or password change, runs it while the app is in the foreground and reconnects on network changes |
| `ConnectionTester` | core:data | Connection test of the instance wizard: connect (reachability, TLS, login, CSRF), `jsonlist2`, event stream |
| `DeviceRepository` | core:data | Devices and commands of the active instance for the feature modules; follows instance switches |
| `DashboardRepository` | core:data | Favourite dashboards of the active instance with their tiles: create, rename, delete, order, start page, add, change, move, resize and remove tiles (DSH-01…04); follows instance switches |
| `CrashLog` | core:data | Writes uncaught exceptions to local text files without known secrets and keeps the newest five ([security 4.7](04-security.md#47-logging-and-privacy)) |
| `FhemSession` | core:fhem | Runtime object of a connected instance: endpoint selection, connection state, backoff, `DeviceStore`, `SyncEngine` |
| `EndpointSelector` | core:fhem | "Happy Eyeballs" over the endpoints of an instance |
| `DeviceStore` | core:fhem | In-memory state of all devices; one `StateFlow` per device plus a structure flow (`DeviceOutline`) for lists |
| `SyncEngine` | core:fhem | Merges snapshot and events, reloads structural changes, rebuilds the stream for new devices |
| `CommandDispatcher` | core:data | Sends commands, manages optimistic states |

## 3.5 Instance management and switching

```mermaid
sequenceDiagram
  participant UI as Instance switcher
  participant SM as SessionManager
  participant Old as FhemSession (old)
  participant DB as Room cache
  participant New as FhemSession (new)

  UI->>SM: switchTo(instanceB)
  SM->>Old: close() – close stream, clear command queue
  SM->>DB: load devices of instanceB
  DB-->>UI: cached state (badge "stale")
  SM->>New: start()
  New->>New: pick endpoint, get token, open stream, snapshot
  New-->>UI: connection state "Live", current values
```

- `SessionManager` observes `activeInstanceId` (DataStore) and starts a
  session for each instance in its own `CoroutineScope`. On a switch the old
  scope is cancelled; this safely ends the stream, running requests and
  timers.
- Repositories deliver data via `activeSession.flatMapLatest { … }`; the UI
  does not need to know about the switch.
- Pending commands of the old instance are no longer sent; commands already
  sent run to completion, their results are discarded.
- Instance colour and name are permanently shown in the title bar, so that
  mix-ups are ruled out.
- The app shell closes the screens of the old instance (room, device,
  chart) and opens the start page of the new one: its start dashboard on
  the *Home* tab, otherwise the room overview (DSH-03). The app starts the
  same way; after the system ends the process, the screens are restored.

### Connection states of a session

```mermaid
stateDiagram-v2
  [*] --> SelectingEndpoint
  SelectingEndpoint --> Authenticating: endpoint reachable
  SelectingEndpoint --> Offline: no network / nothing reachable
  Authenticating --> ConnectingStream: 200 + CSRF token
  Authenticating --> AuthFailed: 401
  Authenticating --> CertificateUntrusted: unknown/changed certificate
  ConnectingStream --> Syncing: stream open
  Syncing --> Live: snapshot applied
  Syncing --> Manual: snapshot applied (manual mode)
  Live --> Reconnecting: stream dropped / pong missing
  Manual --> SelectingEndpoint: refresh / network change
  Reconnecting --> SelectingEndpoint: backoff elapsed / network change
  Offline --> SelectingEndpoint: network available
  AuthFailed --> Authenticating: user enters credentials
  CertificateUntrusted --> Authenticating: user confirms certificate
  Live --> Paused: app in background (after 30 s)
  Manual --> Paused: app in background (after 30 s)
  Paused --> SelectingEndpoint: app in foreground
```

### Endpoint selection (several addresses per instance)

- Order: the last successful endpoint first, then the others by priority.
- "Happy Eyeballs": the first endpoint is checked (`GET /<webname>?XHR=1`,
  timeout 3 s); if it does not answer within 300 ms, the next one starts in
  parallel. The first success wins.
- A `ConnectivityManager.NetworkCallback` triggers a new selection on network
  changes (Wi-Fi ↔ mobile).

## 3.6 Synchronisation

Goal: after every (re)connection the state is complete, without losing
changes between snapshot and stream.

```mermaid
sequenceDiagram
  participant S as SyncEngine
  participant ES as FhemEventStream
  participant H as FhemHttpClient
  participant St as DeviceStore

  S->>ES: open (since = now)
  ES-->>S: events → buffer
  S->>H: jsonlist2
  H-->>S: snapshot
  S->>St: apply snapshot
  S->>St: apply buffered events (only if newer than the snapshot timestamp)
  S->>S: release buffer, events go directly from now on
  ES-->>St: ongoing events
```

1. **Open the stream first**, buffer incoming events.
2. Fetch the **snapshot** with `jsonlist2` and apply it.
3. **Replay the buffer:** a reading event is only taken over if its timestamp
   (`…-ts`) is not older than the one in the snapshot. `STATE` lines without
   a timestamp are always taken over (they are at most equally old). The
   rule applies only to the replay: FHEM's timestamps are local time, which
   runs backwards by an hour at the end of daylight saving time, so live
   events are always applied.
4. **Ongoing operation:** events go directly into the `DeviceStore`.
5. **Structural changes** (`global-*`, `…-a-<attr>`): reload the affected
   devices with `jsonlist2 <name>`; for new or renamed devices also rebuild
   the stream with an overlap (see
   [FHEM interface](02-fhem-interface.md#262-message-format)).
6. **Write the cache:** store changed devices in Room in batches every 2 s
   and when pausing. `cache_state` records when the cached devices were last
   known to match FHEM; that is the time of the "As of" note. The session
   takes that time itself before it changes its state
   (`FhemSession.confirmedAt`), so the write right after a stop has it.

### Lifecycle (foreground only)

- `ProcessLifecycleOwner`: `ON_START` → start or resume the session.
- `ON_STOP` → close the stream after a 30 s grace period (short app switches,
  e.g. to the camera, do not cause a rebuild). There is no foreground service.
- When returning: the complete sequence as above. Until then the UI shows the
  cache with the note "As of 10:32".

### Reconnecting

- Exponential backoff with jitter: 1 s, 2 s, 4 s … at most 60 s.
- Immediate attempt on network changes, when the app comes to the
  foreground, and when Android lets the app into the local network again
  (`LocalNetworkAccess`, [security 4.3](04-security.md#local-network-android-17)).
- Keep-alive: WebSocket ping every 30 s; a missing pong → reconnect.
- After a FHEM restart (`global-SHUTDOWN`, then disconnect), the CSRF token is
  fetched again.

### Manual mode (EVT-06)

The live connection costs battery and data volume while the app is visible:
the WebSocket ping every 30 s keeps waking the mobile radio, and every FHEM
event is transferred. The setting *Connection* (`AppSettings.connectionMode`)
offers three modes:

| Mode | Behaviour |
|------|-----------|
| **Live** (default) | As described above |
| **Live on Wi-Fi only** | Live while the default network has no data limit (`NET_CAPABILITY_NOT_METERED` or `…_TEMPORARILY_NOT_METERED`), manual otherwise, e.g. on mobile data or a phone's hotspot; a change switches at once |
| **Manual** | Loads on request |

- **Loading:** the session (`FhemSession.run(SyncMode.Manual)`) selects the
  endpoint and logs in as usual, loads `jsonlist2` and keeps the connection
  (CSRF token) for commands; it opens no event stream. State `Manual`, shown
  as "Manual · as of 10:32"; the tiles are not muted, also while the next
  load is on its way.
- **When:** when the app comes to the foreground after the grace period, after
  a network change, and on request: pull down on a screen of the instance,
  or the refresh button in the title bar (for devices without pull gestures
  and for TalkBack). After a failure the state is `Offline` with "Try again";
  there is no automatic retry with backoff.
- **Commands** are sent as in live mode. No event confirms them, so the
  device is read again with `jsonlist2 <device>` after 1, 3 and 6 s, until
  it changed ([3.7](#37-commands-and-optimistic-display)).
- **Structural changes** (EVT-04) and new chart values arrive with the next
  load; an open plot is loaded again with every load.
- The network is only watched while the connection is wanted (foreground and
  grace period); the mode can change while the app is open.

## 3.7 Commands and optimistic display

Every control goes through these states:

```mermaid
stateDiagram-v2
  [*] --> Idle
  Idle --> Interacting: user drags/taps
  Interacting --> Pending: value sent
  Interacting --> Interacting: throttled intermediate sends (live mode)
  Pending --> Idle: matching event confirms the value
  Pending --> Failed: HTTP error or error text from FHEM
  Pending --> Idle: timeout (10 s) → show the actual value
  Failed --> Idle: notice shown, value reset
```

- **During the interaction** the control ignores incoming events for the same
  value, so that the slider does not jump under the finger.
- **Confirmation:** event on the reading of the same name (set `pct` →
  reading `pct`) or on `state`/`STATE`. Values are compared normalised
  (numbers numerically, units cut off). If the reported value differs (e.g.
  the device rounds), the reported value wins. In manual mode, without
  events, the device is read again instead ([3.6](#manual-mode-evt-06)).
- **Coalescing:** per device and command at most one value is queued; a new
  value replaces one that has not been sent yet.
- **Order:** commands to the same device are sent one after the other,
  different devices in parallel (at most 4 at a time).
- **Throttling:** in a slider's live mode at most one command per 300 ms
  (configurable). The default is "send on release", because radio protocols
  (e.g. HomeMatic with its duty cycle) would otherwise be overloaded.

## 3.8 Data model

### Domain model (`core:model`, excerpt)

```kotlin
data class Instance(
    val id: InstanceId,
    val name: String,
    val color: Long,
    val icon: String,
    val endpoints: List<Endpoint>,
    val username: String?,          // password lives in CredentialVault
    val fhemWebName: String?,       // detected or chosen FHEMWEB device
    val options: InstanceOptions,
)

data class Endpoint(
    val url: String,                // e.g. https://fhem.local:8084/fhem
    val priority: Int,
    val certificatePins: List<String>,   // SHA-256 of SubjectPublicKeyInfo
    val trustUserAuthorities: Boolean,   // CAs the user installed (SEC-03)
    val clientCertAlias: String?,
    val extraHeaderKeys: List<String>,   // values stored encrypted
)

data class Device(
    val name: String,
    val type: String,
    val alias: String?,
    val rooms: List<String>,
    val groups: List<String>,
    val sortBy: String?,
    val icon: String?,
    val state: String,
    val readings: Map<String, Reading>,
    val attributes: Map<String, String>,
    val internals: Map<String, String>,
    val setCommands: List<SetCommand>,
    val webCommands: List<WebCommand>,
)

data class Reading(val name: String, val value: String, val time: LocalDateTime)

data class SetCommand(val name: String, val widget: WidgetSpec)

sealed interface WidgetSpec {
    data object NoArg : WidgetSpec
    data object FreeText : WidgetSpec
    data class Slider(val min: Double, val step: Double, val max: Double, val isFloat: Boolean) : WidgetSpec
    data class Knob(val min: Double, val max: Double, val step: Double) : WidgetSpec
    data class SelectNumbers(val min: Double, val step: Double, val max: Double,
                             val decimals: Int, val logarithmic: Boolean) : WidgetSpec
    data class Select(val options: List<String>) : WidgetSpec
    data class Multiple(val options: List<String>, val strict: Boolean) : WidgetSpec
    data class ColorPicker(val mode: ColorMode, val ranges: List<ValueRange>) : WidgetSpec
    data object Time : WidgetSpec
    data class TextField(val multiline: Boolean, val placeholder: String?) : WidgetSpec
    data class IconChoice(val style: IconChoiceStyle, val options: List<IconOption>) : WidgetSpec
    data class Unsupported(val raw: String) : WidgetSpec
}
```

### Persistence (Room)

Three separate database files, so that the backup rules apply cleanly
(see [Security](04-security.md#45-backups-and-export)):

| File | Table | Contents |
|------|-------|----------|
| `app.db` | `instance` | Instance without secrets; endpoints as a JSON column |
| `app.db` | `room_color` | `instanceId`, `room`, colour (ARGB) the user chose in the app (DEV-14) |
| `app.db` | `dashboard` | `id`, `instanceId`, `name`, `position`, `isStart` (start page of the instance, DSH-03) |
| `app.db` | `dashboard_tile` | `id`, `dashboardId` (deleted with the dashboard), `kind` (`device`, `reading`, `chart`, `command`), `reference` (device, plot or command), `options` (JSON, e.g. the reading or the label of a command), `position`, `width` and `height` in grid units |
| `app.db` | `device_override` | `instanceId`, `device`, tile type, label, hidden, send behaviour, confirmation required |
| `cache.db` | `device_cache` | `instanceId`, `name`, serialised `Device` (JSON), `updatedAt` |
| `cache.db` | `cache_state` | `instanceId`, `confirmedAt` (last time the cache matched FHEM) |
| `cache.db` | `plot_definition_cache` | `instanceId`, `gplotFile`, contents, `fetchedAt` |
| `secrets.db` | `credential` | Encrypted secrets (ciphertext, IV, key alias) per instance/endpoint – see [Security](04-security.md#42-storing-the-credentials) |

`app.db` is at version 3: version 2 added `room_color`, version 3
`dashboard` and `dashboard_tile`, each by Room's automatic migration from the
exported schemas (`core/data/schemas/`). `AppDatabaseMigrationTest` migrates
every older version to the current one and validates the result against
these schemas; every new version needs such a test, because the beta is
installed. A tile kind that this version does not know (from a newer version,
via the backup) is skipped, an unknown size becomes 1×1.

**Export and import** (INS-08) live in `core:data` (package `transfer`):
`ConfigTransfer` reads instances, room colours, dashboards and tiles through
the DAOs, the passwords through the `CredentialStore` and the settings
through `AppSettings`, and writes them as JSON (`TransferContent`, a format
of its own, independent of the database schema). `TransferFile` encrypts and
decrypts it ([security 4.5](04-security.md#export-file-ins-08)). The import
writes all rows of one instance in a single transaction with new IDs and
skips an instance whose address already exists. `feature:settings` holds
the flow (`TransferViewModel`, `ConfigTransferState` with Android's file
dialogs) and its dialogs (`TransferDialogs`). The app shows the dialogs once
at its root, because an import from the welcome screen ends that screen;
the settings, the welcome screen and the instance list only start the flow.

The event monitor keeps events in memory only (ring buffer, 2000 entries).

## 3.9 Deriving the room and group structure

Like FHEMWEB, so that users find their familiar structure:

1. Rooms = union of all `room` values (comma-separated). Devices without a
   room → "Unsorted". Rooms from `hiddenroom` of the FHEMWEB instance are
   hidden.
   A device in the room `hidden` counts as hidden and is left out
   everywhere, also in its other rooms (FHEM's default configuration puts
   the FHEMWEB devices there). The setting "Show hidden devices" shows
   such devices in all their rooms and `hidden` as a room of its own.
2. Order of the rooms according to `sortRooms` of the FHEMWEB instance,
   otherwise alphabetical.
3. Within a room, groups by `group` (respect `hiddengroup`), devices by
   `sortby`, otherwise `alias`, otherwise name.
4. SVG devices do not appear as tiles in the device list but in the room's
   "Charts" section.
5. Technical types without a control value (`FHEMWEB`, `allowed`, `telnet`,
   `FileLog`, `DbLog`, `notify`, `at` …) are moved into a collapsed "System"
   section by default (can be switched off in the settings).

## 3.10 Error handling

| Kind of error | Detection | Display / reaction |
|---------------|-----------|--------------------|
| No network / timeout | IOException, `NetworkCallback` | Banner "Offline – as of 10:32", automatic reconnection |
| Unknown certificate | Own TrustManager | Dialog with fingerprint, confirmation required; if a CA the user installed vouches for it, the dialog offers to trust that CA for the instance |
| Changed certificate | Pin does not match | Warning dialog (possible attack), no automatic continuation |
| Login rejected | `401` | The instance's login dialog |
| CSRF | `400` | Fetch the token again, repeat once, then show the error |
| Command not permitted | Error text from `allowed` | Notice with an explanation of `allowedCommands` |
| Module error | Non-empty response to `set` | Snackbar with the text, reset the slider. Of a long `Unknown argument …, choose one of …` only the first part; the button *Commands* opens the list. FHEM finds the list by the same wording (`getAllSets` in `fhem.pl`) |
| Parser error | Exception in the parser | Skip the entry, log it, show the rest |

## 3.11 Performance

- `jsonlist2` is parsed as a stream (`Dispatchers.Default`), without holding
  the whole text as a string.
- Events come in batches: the `SyncEngine` collects them until the next frame
  (about 16 ms) and applies them together.
- `DeviceStore` holds a separate `MutableStateFlow` per device; an event
  updates exactly one flow. Lists depend only on the structure flow.
- Compose: stable, immutable UI models (`@Immutable`,
  `kotlinx.collections.immutable`), `key`s in lazy lists, value animations
  with `animateFloatAsState`.
- Chart data is reduced to the first, lowest, highest and last point per
  pixel column before drawing (M4), see [Charts](06-charts.md#65-rendering).
- Baseline profile for start-up and scrolling; macrobenchmarks in CI.

## 3.12 Test strategy

| Level | Contents | Tools |
|-------|----------|-------|
| Unit (JVM) | Parsers (`jsonlist2`, events, widgets, gplot, log data), CommandBuilder, structure derivation, sync logic | JUnit Jupiter, Turbine, test data from a real FHEM |
| Protocol | `FhemHttpClient`/`FhemEventStream` against `FakeFhemServer` (core:testing), which answers like FHEMWEB: CSRF changes, 401, wrong webname, WebSocket and long poll, dropped streams | MockWebServer, Turbine |
| Database | DAOs, repositories on an in-memory database, migrations of `app.db` against the exported schemas | Robolectric, Room `MigrationTestHelper` (room-testing) |
| Integration | Real FHEM instance from `fhem-mirror` with `fhem.cfg.demo` (`perl fhem.pl fhem.cfg.demo`) on the CI runner | Gradle task starts/stops FHEM |
| UI | Components and screens, accessibility (semantics) | Compose UI Test, Robolectric |
| Screenshot | Tiles, sliders, charts in light/dark, font sizes | Roborazzi |
| Performance | Start-up, scrolling, event flood (100 events/s) | Macrobenchmark |

In addition there is a **demo mode** (INS-09) to try the app without an own
FHEM; the store screenshots come from it as well. `DemoFhem` (`core:demo`) is
an OkHttp interceptor in the app-wide client. It answers every request to
the host `demo.invalid` like FHEMWEB, from a simulated house, and passes all
other requests on unchanged; the demo instance has the address
`http://demo.invalid`, without a webname (the demo ignores one, so `/fhem`
works as well). So the demo runs through the same code as a real
installation: connection test, CSRF token, `jsonlist2`, commands, events,
charts. There is no server socket and no MockWebServer in the app.

- **House:** `demo/house.json` in the resources: rooms, groups and devices
  with their attributes (`setList`, `webCmd`, `cmdIcon`, `devStateIcon`,
  `widgetOverride` …). Room names, aliases and chart texts exist in English
  and German; the demo follows the language of the phone.
- **Behaviour:** devices store what they are set to, like FHEM's `dummy`.
  Dimmers switch with their level, shutters move ten percent per second, the
  thermostat heats towards `desired-temp`, the coffee maker draws power, and
  scenes (`Residents`, a DOIF for all shutters) set other devices.
- **Measurements and charts:** sensors follow made-up curves of the time
  (`DemoCurves`); the log data of the charts come from the same curves, so
  the last point of a chart matches the reading. The `.gplot` files are the
  demo's own.
- **Events:** the demo has no WebSocket. Like a FHEMWEB without
  `Digest::SHA` it answers the upgrade with HTTP, and the app continues with
  long polling. The simulation only advances while a stream is open, from
  the thread that waits for the next lines.
- **Icons:** the demo serves no FHEM icons; the app shows its own symbols in
  the colours of `devStateIcon`.

## 3.13 Architecture decisions

**ADR-1: Commands via HTTP, events via WebSocket.**
FHEMWEB executes WebSocket messages as commands, but does not match answers
to requests ([details](02-fhem-interface.md#263-websocket-quirks)). HTTP
POST gives unambiguous answers and status codes.

**ADR-2: Own chart renderer instead of a library.**
Needed are gnuplot-like presentations (`steps`, `fsteps`, `histeps`, areas,
two y axes in one chart or as stacked panels with a synchronised crosshair), large amounts of
data with reduction, scrubbing and zoom with FHEM time ranges. Libraries such
as Vico cover this only partly and would have to be adapted. A Canvas renderer
stays manageable and fits the design system exactly. Vico remains a fallback
option in case the effort is underestimated.

**ADR-3: No deprecated security-crypto library.**
`androidx.security:security-crypto` (EncryptedSharedPreferences) is
deprecated. The app uses the Android Keystore directly with AES-GCM
([details](04-security.md#42-storing-the-credentials)).

**ADR-4: No background service in version 1.**
Live events only in the foreground (decision of the product owner). The
architecture separates `FhemSession` from the UI lifecycle, so that a later
foreground service can use the same session.

**ADR-5: Structure from FHEM, dashboards in the app.**
Rooms and widgets are not maintained in the app but derived from FHEM
attributes. Only favourite dashboards and presentation overrides are stored
locally by the app, per instance.

## 3.14 Build and CI

- Gradle Kotlin DSL, version catalog (`gradle/libs.versions.toml`),
  convention plugins in `build-logic`.
- **Branches:** all development happens on `develop`, the default branch;
  `main` holds the released state and only receives `develop` through a pull
  request with a merge commit, tagged per release
  ([maintenance 9.1](09-maintenance.md#91-branches)).
- **GitHub Actions** (`.github/workflows/`), on the runner image
  `ubuntu-26.04`, which already contains the Android platform and build
  tools:
  - `ci.yml` – for every push to `develop` and `main` and every pull request:
    unit tests, Android Lint, debug and release build (R8, unsigned), the
    same Gradle command as locally. Test and lint reports and the APKs are
    kept as artifacts for 14 days. A second job checks all links between the
    Markdown files and their anchors (lychee, offline). For pull requests
    into `main`, a third job fails unless they come from `develop` of the
    repository.
  - `dependency-graph.yml` – after every push to `develop` and `main`:
    submits the resolved Gradle dependencies to GitHub's dependency graph;
    GitHub raises security alerts for the default branch. It only reads the
    Gradle cache: it shares the cache key with `ci.yml`, and only the build
    there downloads everything, including the test libraries.
  - CodeQL code scanning in GitHub's default setup, without a file in the
    repository: checks the workflows for every push and pull request and
    once a week ([maintenance 9.2](09-maintenance.md#92-continuous-integration)).
  - `release.yml` – for a pushed version tag (`vX.Y.Z` on `main`,
    `vX.Y.Z-beta.N` on `develop`): checks tag, branch, version, `versionCode`
    and changelogs (`.github/scripts/check-release.sh`, `changelog.sh`), builds and signs the
    release APK without Gradle cache in the protected environment `release`
    (approval by the maintainer, signing key as its secrets), checks the
    signing certificate and creates the GitHub release, for betas as a
    pre-release. Signing and publishing are separate jobs: the one with the
    key cannot write to the repository, the one that writes never sees the
    key ([maintenance 9.4](09-maintenance.md#94-releases)).
  - Actions are pinned to commit SHAs with the version as a comment, the
    workflows only get the permissions they need (`contents: read`, `write`
    only for the dependency submission), and `setup-gradle` validates the
    wrapper and uses its open-source (MIT) cache provider.
- **Renovate** (`.github/renovate.json5`): works on `develop` only
  (`baseBranchPatterns`); weekly pull requests (Monday morning) for libraries, Gradle plugins, the Gradle wrapper, GitHub Actions
  and runner images; security fixes at any time. Kotlin with KSP, AndroidX and
  the minor updates of GitHub Actions come as one pull request each. Nothing
  is merged automatically. Renovate runs as the GitHub app *Mend Renovate*,
  which has to be installed for the repository.
- **Hilt and new Kotlin versions:** Hilt's processor reads Kotlin metadata
  with the `kotlin-metadata-jvm` it brings along. That can lag behind a new
  Kotlin version and then fails the build ("maximum supported version").
  `HiltConventionPlugin` constrains it to the catalog's Kotlin version
  ([google/dagger#5415](https://github.com/google/dagger/issues/5415)), so a
  Kotlin update does not have to wait for a Dagger release.
- **Security fixes in the build tools:** AGP, Android Lint, KSP and Hilt
  bring libraries along (Bouncy Castle, Guava, jose4j, jdom2, commons-lang3,
  httpclient) in versions with known vulnerabilities. They only run while
  building, but GitHub raises security alerts for them. The catalog bundle
  `buildtool-fixes` names fixed versions; the root `build.gradle.kts` raises
  them on the build's own classpath and `BuildToolFixes.kt` on the
  configurations of every module (lint, KSP and Hilt processors). A
  constraint only raises a version that is used anyway; none of these
  libraries is part of the app, and the APK stays the same byte for byte.
  Renovate updates the bundle like any other library; an
  entry goes once the tools bring a fixed version themselves.
- Planned: screenshot tests, Detekt/ktlint, integration test against FHEM from
  `fhem-mirror` (Linux runner with Perl).
- R8 in release builds, reproducible builds (a prerequisite for F-Droid).
- F-Droid: no dependency metadata in the APK (`dependenciesInfo`), checksum of
  the Gradle distribution in the wrapper, store texts under
  `fastlane/metadata/android/` (English and German).

## 3.15 State of the implementation (version 0.1.0)

The MVP (phase 1) deviates from the concept above where a simpler solution
was enough for now; each point can be replaced later without touching the
layers around it.

| Concept | Version 0.1.0 | Why |
|---------|---------------|-----|
| Navigation 3 with type-safe routes | A small back stack of its own (`app/navigation/Screen.kt`): a saveable list of screens, `rememberSaveableStateHolder` per screen, back via `BackHandler` | Nine screens without deep links did not need a library; ViewModels are activity-scoped |
| `ProcessLifecycleOwner` | `MainActivity.onStart`/`onStop` call `SessionManager.resume`/`pause` | The app has one activity; same effect without another dependency |
| DataStore for settings and the last active instance | `SharedPreferences` (`session.xml`, `settings.xml`) | A handful of values |
| Coil 3 with SVG decoder for FHEM icons | Own parser for FHEM's SVG icons (`SvgIconParser`), drawn as `ImageVector`, loaded through the session's OkHttp client | FHEM icons use a small SVG subset; no image library needed |
| `CommandDispatcher` | Part of `SessionDeviceRepository` (send, pending state, feedback) | One place is enough for the MVP |
| `plot_definition_cache` in Room | In-memory cache for 10 minutes per instance | Room table with the live updates of charts (CHT-06) |
| Dashboard edit mode: tiles wiggle; "＋" opens a picker for devices, readings, charts and commands ([UI 5.3.3](05-ui-ux.md#533-home--dashboard)) | Framed tiles with buttons for size and removal, still; the picker is also in the menu, devices come through *Add to dashboard* as well | No motion that bothers people who are sensitive to it |
| LTTB for chart data | M4 per pixel column (see [Charts 6.5](06-charts.md#65-rendering)) | Exact peaks and steps, cheap enough for every frame |

Still open from phase 0: Detekt/ktlint and screenshot tests.
