# 1. Requirements

[← Overview](README.md)

## 1.1 Vision

A fast, modern and secure Android app for operating **several FHEM
installations** on the go and at home: see states at a glance, control devices
with a tap or a slider, look at histories as charts. The app takes over the
structure already maintained in FHEM and additionally allows personal start
pages.

## 1.2 User groups

| Persona | Description | What matters |
|---------|-------------|--------------|
| **Admin Alex** | Runs FHEM themselves, often several installations (flat, holiday home, parents). Knows readings, attributes and logs. | Several instances, charts, event monitor, device details, command console |
| **Family member Sam** | Uses FHEM only to operate things. May have a restricted FHEM user (`allowedDevices`). | Simple start page, large tiles, lights/heating/shutters, no technical terms |

## 1.3 Typical scenarios

1. Alex opens the app: in under one second the last used dashboard is visible
   with cached values; shortly afterwards all values are live.
2. Alex switches to the instance "Cottage" via the title bar, checks last
   week's temperature curve and lowers the target temperature with a slider.
3. Sam dims the living room light with a slider on the start page; the light
   reacts and the tile shows the confirmed value.
4. Alex watches in the event monitor which events a new device produces.
5. On the go, FHEM is only reachable through a reverse proxy with HTTPS; the
   app picks the external address automatically.

## 1.4 Functional requirements

Priority: **M** = must (MVP), **S** = should (version 1.x), **C** = could (later).

### Instance management (INS)

| ID | Requirement | Prio |
|----|-------------|------|
| INS-01 | Create an instance with name, base URL (scheme, host, port, path = `webname`, usually `/fhem`, or none behind a reverse proxy), optional user name/password, colour and icon. | M |
| INS-02 | Connection test when creating and editing: reachability, TLS, login, CSRF token, WebSocket. Clear error messages for each step. | M |
| INS-03 | Edit, sort and delete instances. Deleting removes the instance's credentials, cache, room colours and dashboards. | M |
| INS-04 | Switch between instances from every main view with at most two taps. On start, the last active instance is opened. | M |
| INS-05 | A local cache per instance: after switching, the last known state is visible immediately (marked as "stale" until the live connection is up). | M |
| INS-06 | Several endpoints per instance (e.g. LAN and external) with automatic selection by reachability. | S |
| INS-07 | Launcher shortcuts (long press on the app icon) per instance. | C |
| INS-08 | Export and import of the configuration as a file encrypted with an export password: instances with addresses, certificate pins and user names, room colours, dashboards, app settings and, unless switched off, the passwords. The import adds the instances; one with an address that already exists is skipped ([security 4.5](04-security.md#export-file-ins-08)). The welcome screen offers it as well. | S |
| INS-09 | Demo mode: a simulated FHEM house built into the app, to try the app without an own installation. Commands change the simulated house; the store screenshots come from it. | S |

### Login and security (SEC)

| ID | Requirement | Prio |
|----|-------------|------|
| SEC-01 | HTTP Basic Auth as provided by the FHEM module `allowed` (user name + password). | M |
| SEC-02 | Passwords are stored encrypted with an Android Keystore key, never in plain text, not in backups, not in logs. | M |
| SEC-03 | HTTPS including self-signed certificates (FHEM creates them with `attr <web> HTTPS 1`): show the fingerprint, confirm, pin. Certificate authorities the user installed on the device are trusted per instance, only if the user allows it. | M |
| SEC-04 | Warning for unencrypted HTTP outside private networks. | M |
| SEC-05 | Optional app lock with biometrics or device PIN. | S |
| SEC-06 | Optional client certificate (mTLS) and additional HTTP headers per endpoint for reverse proxy setups. | C |

### Devices and control (DEV)

| ID | Requirement | Prio |
|----|-------------|------|
| DEV-01 | Room overview from the attribute `room` (several rooms per device possible), respecting `hiddenroom` and `sortRooms` of the FHEMWEB instance. | M |
| DEV-02 | Groups within a room from `group`, sorted by `sortby`, otherwise `alias`, otherwise name; respect `hiddengroup`. | M |
| DEV-03 | Show state (`STATE`, i.e. including `stateFormat` and `eventMap`, also multi-line), icon (`icon`, `devStateIcon` including colour) and display name (`alias_<room>`, `alias`). | M |
| DEV-04 | Controls from `webCmd`, `webCmdLabel`, `cmdIcon` and `widgetOverride` (attribute, otherwise module default) in their order; only if nothing is configured, automatically from `PossibleSets`. The FHEM configuration takes precedence over the app's automatic mapping ([UI/UX 5.6](05-ui-ux.md#56-mapping-fhem-widgets)). | M |
| DEV-05 | **Sliders** for `slider`, `knob`, `selectnumbers` and colour/brightness controls: integer and decimal, step size, min/max, configurable send behaviour (on release or continuously throttled). | M |
| DEV-06 | Device detail: all readings with timestamp (live), all set and get commands, attributes and internals (read-only). | M |
| DEV-07 | Optimistic display: the new value appears immediately as "pending" and is confirmed by the FHEM event or reset on error. | M |
| DEV-08 | Global search across device name, alias, room and group. | S |
| DEV-09 | Overridable per device in the app: tile type, label, hiding, slider send behaviour. Also the precedence: take over the FHEM presentation (`webCmd`, `devStateIcon` …) or use the app's automatic mapping (see [5.6](05-ui-ux.md#precedence-fhem-configuration-before-automatic-mapping)). | S |
| DEV-10 | Special widgets: colour picker (`colorpicker`), time (`time`), multiple choice (`multiple`). | S |
| DEV-12 | Tap on the status icon as in FHEMWEB: send the command of the `devStateIcon` rule, open the widget dialog as a bottom sheet, respect `noFhemwebLink`; without a rule, toggle on `on`/`off`. | M |
| DEV-13 | `showtime` (time instead of state), `hideState`, `devStateStyle` (colour, font weight), `roomIcons`; `devStateIcon` in Perl form via the state HTML of the events. | S |
| DEV-14 | Room colour per instance, chosen in the app (long press on the room card); FHEM has no attribute for it, so it stays in the app. | S |
| DEV-11 | Further widgets (`uzsu*`, `weekprofile`, `sortable`, `bitfield`) as text input at first, own presentation later. | C |

### Dashboards (DSH)

| ID | Requirement | Prio |
|----|-------------|------|
| DSH-01 | Any number of dashboards per instance with tiles for devices, single readings, charts and freely defined commands (scenes). | S |
| DSH-02 | Edit mode: arrange tiles by drag and drop, choose a size (1×1, 2×1, 2×2). | S |
| DSH-03 | One dashboard is the start page of the instance. Without a dashboard, the room overview is the start page. | S |
| DSH-04 | "Add to dashboard" for a device by long press. | S |

### Live events (EVT)

| ID | Requirement | Prio |
|----|-------------|------|
| EVT-01 | Real-time update of all displayed values while the app is in the foreground (in live mode, see EVT-06). | M |
| EVT-02 | Automatic reconnection (network change, FHEM restart) with a visible connection status. | M |
| EVT-03 | Resynchronisation when returning to the app and after every reconnection, without lost changes. | M |
| EVT-04 | Structural changes in FHEM (device created/deleted/renamed, attribute changed) are picked up automatically. | M |
| EVT-05 | Event monitor: running list of all events, filter by device and text/regex, pause, copy. | S |
| EVT-06 | Connection mode in the settings: live (default), live only on networks without a data limit (Wi-Fi), or manual. Manual loads the states when the app opens, after a network change and on request (pull down, refresh button), without an event stream; commands are confirmed by reading the device again. Saves battery and data volume. | S |

### Charts (CHT)

| ID | Requirement | Prio |
|----|-------------|------|
| CHT-01 | List all SVG plots of an instance (grouped by room) and render them natively. | M |
| CHT-02 | Time ranges as in FHEM: hour, 6 hours, day, week, month, year; page forwards and backwards. | M |
| CHT-03 | Pinch zoom, panning, crosshair with value display, legend to show/hide single lines. | M |
| CHT-04 | `.gplot` definitions with two y axes (`x1y1`/`x1y2`): second axis on the right as in FHEM, optionally as stacked panels with a shared time axis; drawn as line, steps, bars, points or area as given in the `.gplot`. | M |
| CHT-05 | Charts in the device detail (plots that contain the device) and as a dashboard tile. | S |
| CHT-06 | Automatic refresh on matching live events. | S |
| CHT-07 | Fallback: FHEM SVG rendered on the server if the definition cannot be rendered natively. | S |
| CHT-08 | Ad-hoc chart for any numeric reading, provided it is logged via DbLog or FileLog. | C |

### Miscellaneous (MSC)

| ID | Requirement | Prio |
|----|-------------|------|
| MSC-01 | Command console: enter FHEM commands, show the result, history. Can be disabled per instance. | C |
| MSC-02 | Home screen widgets and Quick Settings tiles for single devices (fetch the state over HTTP when needed, no permanent connection). | C |
| MSC-03 | Background notifications (e.g. window open, alarm). Deliberately not in version 1, see [roadmap](07-roadmap.md). | C |

## 1.5 Non-functional requirements

| ID | Requirement |
|----|-------------|
| NFR-01 | **Performance:** cold start to display of cached data under 1 s on a mid-range device; event to display under 250 ms; smooth scrolling and dragging of sliders (60/120 Hz). |
| NFR-02 | **Scaling:** installations with more than 1000 devices and a `jsonlist2` response of several MB without stutter (parsing in the background, streaming). |
| NFR-03 | **Battery and data volume:** no connection in the background; gzip compression; no unnecessary requests; manual mode without an event stream (EVT-06). |
| NFR-04 | **Robustness:** network changes (Wi-Fi ↔ mobile), FHEM restarts and a new CSRF token are handled without user action. |
| NFR-05 | **Security:** see [Security](04-security.md). |
| NFR-06 | **Accessibility:** fully usable with TalkBack, font size up to 200 %, contrast according to WCAG AA, touch targets at least 48 dp. |
| NFR-07 | **Adaptive layouts:** smartphone, foldable and tablet, portrait and landscape. |
| NFR-08 | **Privacy:** no telemetry, no trackers, no cloud; data leaves the device only towards the configured FHEM instance. |
| NFR-09 | **Internationalisation:** English and German; numbers and dates formatted according to the device language. |
| NFR-10 | **Compatibility:** current FHEM with FHEMWEB (CSRF token from `featurelevel` 5.8), Android 13 and newer. |
| NFR-11 | **Maintainability:** core logic (parsers, synchronisation, command building) testable without Android dependencies, test coverage there at least 80 %. |

## 1.6 Non-goals for version 1

- Configuring FHEM (`define`, `attr`, `save`) through a dedicated UI. Whoever
  needs that uses the command console (MSC-01) or FHEMWEB.
- Rebuilding FLOORPLAN, FTUI pages and HTML-based modules (e.g.
  `readingsGroup` HTML, `weblink`). They can be embedded later via a WebView
  tile.
- Background connection and notifications.
- iOS, Wear OS, Android Auto.
- Access via telnet or FHEM interfaces other than FHEMWEB.

## 1.7 MVP scope

The MVP is reached when all requirements marked **M** are implemented:

- Create, test and switch instances; passwords stored securely; HTTPS with a
  self-signed certificate.
- Rooms, groups, devices with state and automatically generated controls
  (switch, slider, selection, push button, text input).
- Device detail with live readings.
- Live events over WebSocket with reconnection and resynchronisation.
- Charts: render the instance's SVG plots natively, choose a time range, zoom,
  read values with the crosshair.
- Cache per instance.

Dashboards, event monitor and search follow directly afterwards (see
[roadmap](07-roadmap.md)).
