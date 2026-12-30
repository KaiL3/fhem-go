# 2. FHEM interface

[← Overview](README.md)

This document describes how the app communicates with FHEM. Everything was
checked against the current FHEM source code (`fhem-mirror`). References name
the file and the Perl function, because line numbers change quickly.

## 2.1 Overview

The app uses **FHEMWEB** only (`FHEM/01_FHEMWEB.pm`). FHEMWEB is web server,
command endpoint and event source at the same time.

```mermaid
flowchart LR
  subgraph App
    HC[HTTP client]
    WS[Event stream]
  end
  subgraph FHEM
    FW[FHEMWEB instance<br/>e.g. WEBapp:8084]
    AL[allowed<br/>Basic Auth]
    CORE[fhem.pl<br/>devices, readings]
    LOG[FileLog / DbLog]
  end
  HC -- "POST cmd=jsonlist2 / set / get" --> FW
  HC -- "GET gplot, icons" --> FW
  WS -- "WebSocket ?inform=type=status..." --> FW
  FW --> AL
  FW --> CORE
  CORE --> LOG
```

| Purpose | Way | Section |
|---------|-----|---------|
| Login | HTTP Basic Auth on every request | [2.3](#23-authentication) |
| Protection against CSRF | Token from the header `X-FHEM-csrfToken`, sent back as `fwcsrf` | [2.4](#24-csrf-token) |
| Read the complete state | Command `jsonlist2` | [2.5](#25-reading-the-state-jsonlist2) |
| Live changes | WebSocket with `inform` parameters, fallback to HTTP long polling | [2.6](#26-live-events) |
| Commands | HTTP POST with `cmd=…&XHR=1` | [2.7](#27-sending-commands) |
| Controls | Widget syntax in `PossibleSets`, `webCmd`, `widgetOverride` | [2.8](#28-widget-specification) |
| Icons | `GET /<webname>/icons/<name>` | [2.10](#210-icons) |
| Chart data | `get <FileLog/DbLog> … - <from> <to> <spec>` and the `.gplot` file | [2.11](#211-chart-data) |

## 2.2 Addressing

- Base URL: `<scheme>://<host>:<port>/<webname>`; `webname` is an attribute of
  the FHEMWEB instance, default `fhem`.
- The app stores the full base URL (including the path), so that reverse
  proxies with their own path work as well (`https://example.org/home/fhem`).
  It only adds a missing scheme, never a port or a path: a proxy may also
  serve FHEMWEB without them (`https://fhem.example.org`).
- The WebSocket uses the same URL with `ws://` or `wss://`.
- By default FHEMWEB accepts only `GET` and `POST` (`allowedHttpMethods`).
  `OPTIONS` is answered with 200.
- FHEMWEB answers unknown paths with a redirect to `/<webname>`. This is how
  the connection test detects a wrong `webname`.

## 2.3 Authentication

The module `allowed` is responsible (`FHEM/96_allowed.pm`, function
`allowed_Authenticate`).

- **Method:** HTTP Basic Auth. The app sends the header
  `Authorization: Basic <base64(user:pass)>` **with every request from the
  start** (preemptively). This saves the 401 round trip and is needed for the
  WebSocket handshake.
- **Rejection:** `HTTP/1.1 401 Authorization Required` with
  `WWW-Authenticate: Basic realm="<basicAuthMsg>"`. The app then shows the
  instance's login dialog.
- **Cookie:** with `basicAuthExpiry`, FHEM sets a cookie `AuthToken`. It only
  contains the Base64 credentials and is not needed by the app. The app keeps
  no cookie store.
- **Without a password:** if there is no `allowed` device for the FHEMWEB
  instance, no login is needed. FHEM warns about this at start-up
  (`SecurityCheck`); the app additionally shows a security notice.
- **Permissions:** `allowedCommands` restricts the permitted commands,
  `allowedDevices`/`allowedDevicesRegexp` the visible devices. Both apply on
  the server side to `jsonlist2` (via `devspec2array` with the client hash) and
  to the event stream (`FW_Notify` checks `Authorized(…, "devicename", …)`). So
  the app does not have to filter anything; it only has to cope with missing
  devices and rejected commands.

## 2.4 CSRF token

From `featurelevel` 5.8, FHEMWEB creates a random token at start-up
(`FW_Define`, internal `CSRFTOKEN`). Every call with `cmd` must contain it as
the parameter `fwcsrf`, otherwise FHEMWEB answers with `400 Bad Request`
(`FW_answerCall`).

| Step | Procedure |
|------|-----------|
| Get the token | Any request, e.g. `GET /<webname>?XHR=1`. FHEMWEB returns the token in the response header `X-FHEM-csrfToken` (attribute `csrfTokenHTTPHeader`, on by default). |
| Fallback | If the header is switched off: load `GET /<webname>` and read the token from `<body … fwcsrf='…'>`. |
| Change | The token changes with every FHEM restart (unless it is fixed with the attribute `csrfToken`). On `400` the app fetches the token again and repeats the command **exactly once**. |
| Exceptions | The event stream (`inform`) contains no command and needs no token. |

## 2.5 Reading the state: `jsonlist2`

`FHEM/98_JsonList2.pm`, command `jsonlist2 [<devspec>] [<name1> <name2> …]`.

### Call

```
POST /<webname>?XHR=1
Content-Type: application/x-www-form-urlencoded
Accept-Encoding: gzip

cmd=jsonlist2&fwcsrf=<token>
```

- Without an argument the command returns **all** devices the user may
  access.
- `jsonlist2 <devspec>` returns a selection, e.g. `jsonlist2 Light_LR` or
  `jsonlist2 TYPE=SVG`.
- If names are given in addition, only these internals, readings or
  attributes are returned – but then **without** `PossibleSets`/`PossibleAttrs`.
- The response has the content type `application/json`. FHEMWEB compresses
  with gzip if `Compress::Zlib` is available.

### Response format (shortened)

```json
{
  "Arg":"Light_LR",
  "Results": [
  {
    "Name":"Light_LR",
    "PossibleSets":"on off toggle pct:slider,0,1,100 on-for-timer",
    "PossibleAttrs":"alias comment:textField-long room group …",
    "Internals": {
      "NAME": "Light_LR",
      "STATE": "on",
      "TYPE": "dummy"
    },
    "Readings": {
      "pct":   { "Value":"80", "Time":"2026-12-14 15:30:12" },
      "state": { "Value":"on", "Time":"2026-12-14 15:30:12" }
    },
    "Attributes": {
      "alias": "Living room ceiling",
      "group": "Lights",
      "icon": "light_ceiling",
      "room": "Living room",
      "setList": "on off pct:slider,0,1,100",
      "webCmd": "pct:on:off"
    }
  }  ],
  "totalResultsReturned":1
}
```

### Fields relevant for the app

| Source | Field | Use |
|--------|-------|-----|
| Internals | `NAME`, `TYPE`, `STATE` | Identity, tile type heuristics, state display (`STATE` already includes `stateFormat` and `eventMap`) |
| Internals | `webCmd`, `webCmdLabel`, `cmdIcon`, `devStateIcon`, `devStateStyle` | Module defaults, if the attribute of the same name is missing |
| Internals (SVG) | `LOGDEVICE`, `GPLOTFILE`, `LOGFILE` | Chart definition |
| Internals (FHEMWEB) | `PORT`, `CSRFTOKEN` | Detecting the app's own FHEMWEB instance |
| Readings | `Value`, `Time` | Values and timestamps (format `YYYY-MM-DD HH:MM:SS`, local time of the FHEM server) |
| Attributes | `room`, `group`, `alias`, `alias_<room>`, `sortby`, `icon` | Structure and display; `room` and `group` are comma-separated, see [2.8.6](#286-display-name-sorting-and-room-icons) |
| Attributes | `webCmd`, `webCmdLabel`, `cmdIcon`, `widgetOverride` | Controls, see [2.8.3](#283-webcmd-webcmdlabel-cmdicon) |
| Attributes | `devStateIcon`, `devStateStyle`, `showtime` | State display, see [2.8.5](#285-state-display-devstateicon-showtime-devstatestyle) |
| Attributes (SVG) | `title`, `label`, `fixedrange`, `fixedoffset`, `plotReplace`, `endPlotNow`, `endPlotToday`, `nrAxis` | Chart presentation |
| Attributes (FHEMWEB) | `hiddenroom`, `hiddengroup`, `sortRooms`, `roomIcons`, `widgetOverride`, `webname` | Presentation rules for the whole instance |
| PossibleSets | Space-separated list `name[:spec]` | Available commands with widget specification (including `eventMap` commands) |

### Detecting the app's own FHEMWEB instance

Some presentation attributes (`hiddenroom`, `sortRooms`, instance-wide
`widgetOverride`) belong to the FHEMWEB instance through which the app is
connected. The app determines it like this:

1. Fetch `jsonlist2 TYPE=FHEMWEB`.
2. Pick the instance whose internal `CSRFTOKEN` matches the header token
   (unambiguous).
3. Otherwise the instance with the matching `PORT`.
4. Otherwise the app asks once (selection in the instance settings, e.g.
   behind a reverse proxy without CSRF).

### Size and efficiency

- `PossibleAttrs` contains the complete attribute list for each device and
  makes up most of the response in large installations. gzip compresses these
  repetitions very well. The parser discards the field as long as no attribute
  editing is needed. The first implementation reads the JSON tree (a real
  installation with 169 devices: 713 KB uncompressed); a streaming parser
  follows if the tests with 2000 synthetic devices (see
  [risks](07-roadmap.md#risks)) require it.
- After the first complete fetch, the app reloads only single devices on
  structural changes (`jsonlist2 <name>`).
- `jsonlist2` escapes control characters and quotes, but can return
  `<BINARY>` for values it cannot decode. The parser is tolerant and skips
  single faulty entries instead of discarding the whole fetch.

## 2.6 Live events

### 2.6.1 Opening the connection

The app opens the same channel as the browser (`www/pgm2/fhemweb.js`,
`FW_longpoll`):

```
GET wss://host:8084/fhem?XHR=1
      &inform=type%3Dstatus%3Bfilter%3D.*%3Bsince%3D<epoch>%3Bfmt%3DJSON
      &fw_id=<client-id>
      &timestamp=<ms>
Authorization: Basic …
Connection: Upgrade
Upgrade: websocket
```

`inform` is a `;`-separated list (URL-encoded):

| Key | Value | Meaning |
|-----|-------|---------|
| `type` | `status` | State lines plus readings (instead of `raw` = event monitor text) |
| `filter` | `.*` | devspec of the watched devices; `.*` = all permitted devices including `global` |
| `since` | Unix time (s) | At start, FHEM sends the `STATE` lines of all devices changed since this point in time |
| `fmt` | `JSON` | Every message is a JSON array with three strings |

The upgrade path does **not** depend on the attribute `longpoll`: FHEMWEB
always accepts WebSocket if Perl `Digest::SHA` is available (`FW_Read`).

Details from `FW_Read` and `FW_initInform` that the app relies on:

- `allowed` checks the login **before** the upgrade, so a wrong password
  answers the handshake with `401`. The path, however, is not checked for
  an upgrade: a wrong webname only shows up as `302` in the long-poll
  fallback.
- Without `since`, FHEMWEB uses "now − 5 s".
- `fw_id` is only needed to receive `asyncOutput`; the app leaves it out
  until it supports asynchronous command output.
- `filter` must not contain `;`, which separates the `inform` keys.

### 2.6.2 Message format

Every text message contains one or more lines (separated by `\n`); every line
is an array `[key, value, html]` (`FW_longpollInfo`, `FW_Notify`):

```
["Light_LR","on","<div …>…</div>"]
["Light_LR-state","on","on"]
["Light_LR-state-ts","2026-12-14 15:30:12","2026-12-14 15:30:12"]
["Thermo_LR-measured-temp","21.4","21.4"]
["Thermo_LR-measured-temp-ts","2026-12-14 15:30:15","2026-12-14 15:30:15"]
["Light_LR-a-room","LivingRoom,Lights","LivingRoom,Lights"]
["global-DEFINED","Sensor_new","Sensor_new"]
["#FHEMWEB:WEBapp","$('#saveCheck').css('visibility','visible')",""]
```

How the app evaluates them:

| Key pattern | Meaning | Reaction |
|-------------|---------|----------|
| `<dev>` (without `-`) | New `STATE` of the device; the third element is FHEMWEB's finished state HTML | Take over `STATE`; evaluate the HTML only for devices whose state display the app cannot compute itself ([2.8.5](#285-state-display-devstateicon-showtime-devstatestyle)) |
| `<dev>-<reading>` | New reading value | Update the reading |
| `<dev>-<reading>-ts` | Timestamp of the previous reading | Set the timestamp |
| `<dev>-a-<attr>` | Attribute changed (from the `global` event `ATTR`) | Update the attribute, recompute the structure if needed |
| `global-<EVENT>` | `DEFINED`, `DELETED`, `RENAMED`, `MODIFIED`, `DELETEATTR`, `INITIALIZED`, `REREADCFG`, `SHUTDOWN`, `SAVE` … | Reload the affected devices with `jsonlist2 <dev>` or resynchronise completely; on `DEFINED`/`RENAMED`/`REREADCFG` also rebuild the event stream (see below) |
| `#FHEMWEB:<name>` | JavaScript for the browser | Ignore (but it reveals the name of the FHEMWEB instance) |

Splitting rules:

- Device names never contain `-` (`goodDeviceName`: `[a-z0-9._]`). So the
  device name ends at the **first** `-`.
- Reading names may contain `-`. The suffix `-ts` is only treated as a
  timestamp if the value matches the pattern `YYYY-MM-DD HH:MM:SS`.
- Values may contain line breaks (seen in the `STATE` of a wallbox module),
  but FHEMWEB encodes them as `\u000a`, like other control characters and
  `"`. A raw line break therefore always separates two event lines.
- Unknown patterns are logged and ignored.

**One notification, one message:** `FW_Notify` writes all lines of one FHEM
notification with a single `FW_addToWritebuffer` call, i.e. in one WebSocket
message (or one write of the long poll). `FhemEventStream` therefore delivers
the lines as a batch (`StreamUpdate.Events`) and reports with
`StreamUpdate.Opened` the moment FHEMWEB has registered the stream; the
`SyncEngine` fetches the snapshot only after that.

**Attribute changes borrow `global`'s state:** for the `global` events `ATTR`
and `MODIFIED`, `FW_Notify` redirects the lines to the affected device, but
sends the state line with the `STATE` of `global`, which is the text
`no definition`:

```
["Light_LR","no definition","<html of global>"]
["Light_LR-a-room","LivingRoom","LivingRoom"]
["Light_LR-a-room-ts","2026-12-14 15:30:12","2026-12-14 15:30:12"]
```

`MODIFIED` arrives as `["Light_LR-MODIFIED","Light_LR","Light_LR"]`, where the
value repeats the device name. The app handles this as follows:

- `<dev>-a-<attr>-ts` is dropped: it is the time of the attribute change, not
  of a reading.
- `<dev>-MODIFIED` with the device name as value becomes a `GlobalEvent`
  `MODIFIED` (a reading called `MODIFIED` with another value stays a reading).
- Within one batch, the state line of a device that also has an attribute
  line or a `MODIFIED` is ignored; the device is reloaded with
  `jsonlist2 <dev>` instead.

**Important – the device list is fixed:** FHEMWEB determines the watched
devices only once when the connection is opened (`FW_initInform` stores the
result of `devspec2array(filter)`; `FW_Notify` discards events of other
devices). **A newly created or renamed device only delivers events after the
stream has been rebuilt.** The app therefore rebuilds the stream on purpose
after `global-DEFINED`, `global-RENAMED` and `global-REREADCFG`. It opens the
new stream **before** closing the old one: events arriving twice during the
short overlap are harmless because they contain absolute values. (`since`
alone would not be enough, because FHEM then only resends `STATE` lines but
no readings.) The same holds for a device that only matches the filter after
an attribute change; with `filter=.*` this does not matter. Reproduced on a
local test instance (trunk r31937) and reported in the FHEM forum on
2026-12-16.

### 2.6.3 WebSocket quirks

These points follow from `FW_Read` and shape the design:

1. **Client messages are FHEM commands.** Every text frame from the client is
   executed directly with `FW_fC`; the answer comes back as `["…"]` in the
   same stream – without any link to the request. **The app therefore sends
   no commands over the WebSocket** and uses HTTP POST instead
   ([2.7](#27-sending-commands)).
2. **Keep-alive is needed.** Without events FHEM sends nothing; NAT routers and
   mobile networks drop idle connections. The app sends a WebSocket ping every
   30 s (OkHttp `pingInterval`); a missing pong leads to a reconnection.
3. **Large messages.** The first block after connecting can be large and is
   sent by FHEMWEB with a 16- or 64-bit length field; the client library has
   to support this (OkHttp does).

### 2.6.4 Fallback: HTTP long polling

If the WebSocket cannot be opened (missing `Digest::SHA`, proxy that does not
forward the upgrade), the app uses the same URL with a normal `GET`
(`http(s)://…`). FHEMWEB answers with `200 OK`,
`Content-Type: application/octet-stream` and **without** `Content-Length`; the
connection stays open and keeps delivering the same lines. The app reads the
body line by line as a stream.

How `FhemEventStream` decides and keeps the stream alive:

- **Fallback:** any HTTP answer to the upgrade request (instead of
  `101 Switching Protocols`) leads to a long-poll attempt with the same
  parameters. It reports `401` and a wrong webname precisely.
- **Staying with long polling:** only if the upgrade was answered with `2xx`
  (FHEMWEB without `Digest::SHA` answers it with the long poll itself, and so
  does a proxy that drops the upgrade headers). Other codes, such as a `502`
  from a proxy during a FHEM restart, affect only that attempt.
- **Rollover after 1 MB:** like `fhemweb.js`, the request is replaced after
  1 MB of received data. The new request is opened (with `since` = now − 5 s)
  **before** the old one is closed, so no event falls into the gap; events
  from the overlap arrive twice, which is harmless.
- **Dead connections:** without ping frames, a connection silent for
  10 minutes counts as dead and is replaced; `since` then covers the silent
  period.

### 2.6.5 Synchronisation

Events contain only changes. The sequence "open stream → snapshot via
`jsonlist2` → apply buffered events" is described in the
[architecture](03-architecture.md#36-synchronisation).

## 2.7 Sending commands

### Request

```
POST /<webname>?XHR=1
Content-Type: application/x-www-form-urlencoded; charset=UTF-8
Authorization: Basic …

cmd=set%20Light_LR%20pct%2080&fwcsrf=<token>
```

- `POST` instead of `GET`, so that commands do not end up as URLs in proxy
  logs or browser histories. FHEMWEB appends the POST body to the parameters
  (`FW_Read`).
- `XHR=1` makes FHEMWEB return only the command result as `text/plain`
  instead of an HTML page.
- `fw_id` is sent along if the result can arrive asynchronously
  (`asyncOutput`, e.g. for some `get` commands). FHEM then sends it over the
  event stream with the same `fw_id` as the line
  `["#FHEMWEB:<name>","FW_okDialog('…')",""]`; the app extracts the text from
  it (relevant only for device detail gets and the console).

### Response

| Response | Meaning |
|----------|---------|
| `200`, empty body | Command executed (usual for `set`) |
| `200`, text | Result (`get`, `jsonlist2`) **or** an error message of the module (e.g. `Unknown argument …, choose one of …`). For `set`, any non-empty text counts as an error or notice and is shown. |
| `400` | Wrong CSRF token → fetch the token again, repeat once; a second `400` is reported as an error |
| `401` | Login failed |

### Building and escaping commands

FHEMWEB executes `cmd` with `AnalyzeCommandChain`. In it, `;` separates
several commands. Values from input fields could therefore inject further
commands.

Rules for the app's `CommandBuilder`:

- Device names and set names are checked against FHEM's rules
  (`goodDeviceName`, the reading name rule) and are only taken from the known
  model.
- In freely entered values, every `;` is doubled to `;;`.
- The line of a dashboard's command tile may hold several commands separated
  by `;` (`;;` within a value). Only `set <devspec> <value>` is accepted, so
  a line can address several devices but do nothing else.
- Line breaks in values are not sent (except for `textField-long`, where
  FHEMWEB's convention applies).
- The app never assembles Perl expressions (`{…}`). The only exception is the
  command console, whose input the user explicitly writes themselves.
- Values still pass through FHEM's **set magic** (`ReplaceSetMagic` in
  `fhem.pl`, from `featurelevel` 5.7): `[device:reading]` is replaced and
  `{(…)}` is evaluated as Perl. FHEMWEB behaves the same for typed-in values,
  and the logged-in user may run Perl anyway, so the app does not alter
  values. It only sends values the user entered or chose, never text taken
  from readings.
- A set command without a name (`setList :slider,0,1,100`, see
  [2.8.1](#281-possiblesets)) is sent as `set <device> <value>`.

## 2.8 Widget specification

FHEMWEB derives controls from texts that the app evaluates in the same way.
The mapping to native controls is in [UI/UX](05-ui-ux.md#56-mapping-fhem-widgets).

### 2.8.1 `PossibleSets`

Space-separated list of entries `name[:spec]`:

| `spec` | Meaning | Example |
|--------|---------|---------|
| missing | Command with an optional free-text argument | `on-for-timer` |
| `noArg` | Command without argument | `toggle:noArg` |
| `slider,<min>,<step>,<max>[,1]` | Slider, `,1` = floating point | `pct:slider,0,1,100` |
| `knob,min:…,max:…,step:…,…` | Rotary knob | `volume:knob,min:0,max:100` |
| `selectnumbers,<min>,<step>,<max>,<dp>,lin\|log10` | Number selection, linear or logarithmic | `level:selectnumbers,0,0.5,30,1,lin` |
| `colorpicker,RGB\|HSV\|HSVp` | Colour picker (`HSVp` as a popup); without a mode `RGB` | `rgb:colorpicker,RGB` |
| `colorpicker,CT\|BRI\|HUE,<min>,<step>,<max>` | Colour temperature/brightness/hue; for `CT` a `max` below 1000 means mired, otherwise kelvin | `ct:colorpicker,CT,2000,10,6500` |
| `time` | Time of day | `alarm:time` |
| `textField[,placeholder,size]`, `textField-long` | Text field, multi-line | `msg:textField` |
| `multiple[-strict],<v1>,<v2>,…` | Multiple choice | `days:multiple,Mon,Tue,Wed` |
| `select,<v1>,<v2>,…` or `<v1>,<v2>,…` | Single choice | `mode:auto,manual,boost` |
| `iconRadio`, `iconButtons`, `iconSwitch`, `iconLabel` | Icon buttons | `mode:iconRadio,…` |
| `uzsu…`, `weekprofile`, `sortable…`, `bitfield`, `widgetList` | Special widgets | – |

The complete list is in `www/pgm2/fhemweb*.js` (`FW_widgets`).

Parsing rules, checked against `fhemweb.js` and a real installation
(implemented in `WidgetSpecParser`):

- Entries are separated by any amount of whitespace; some modules emit a
  leading space or double spaces (`ROLLO`, `IT`).
- The name ends at the **first** `:`; the spec may contain further colons
  (`knob,min:0,max:100`).
- The name can be **empty**: a `dummy` with `setList :slider,0,1,100` offers
  `:slider,0,1,100`. `dummy` accepts any value and stores it as `state`, so the
  value is sent as `set <device> <value>`.
- **Fallback:** an unknown widget, or a known one whose parameters do not fit
  (wrong count, not a number, `min` = `max`), becomes a select box over **all**
  comma-separated parts (`FW_replaceWidget`). Example: `pct:0,10,…,100`.
- `noArg` inside a list (`sign:off,noArg,on`, common in `CUL_HM`) has no special
  meaning: it is an ordinary option.
- In `select` and `multiple` options, `#` stands for a space; FHEMWEB shows
  and sends the space.
- `multiple` ends optionally with `#<width>`, which only sets the input width.
- `colorpicker,HSV,<hue>,<min>,<step>,<max>,<sat>,…,<bri>,…` (14 parts) drives
  three commands at once; the app does not rebuild it in version 1.
- If a name occurs twice, the first entry applies.

### 2.8.2 `widgetOverride`

Overrides the `spec` of single commands (`FW_widgetOverride`):

- Order: first the attribute of the **FHEMWEB instance**, then that of the
  **device**.
- Entries `name:spec` or `name@set:spec` / `name@get:spec` / `name@attr:spec`.
- Replacement uses word boundaries in the list
  (`s/\b(name)\b(:[^ ]*)?/name:spec/g`).
- The special value `hideState` hides the state display.

### 2.8.3 `webCmd`, `webCmdLabel`, `cmdIcon`

This is how FHEMWEB builds the controls of a device line
(`FW_makeDeviceLine`, `FW_devState`); the app follows the same rules:

- **`webCmd`:** `:`-separated entries; every entry is a command with an
  optional argument (`on:off:on-for-timer 300`). For **every** entry, the
  first word is looked up in `PossibleSets` (after `widgetOverride`):
  - with a `spec` → the matching widget appears directly in the line
    (`pct` → slider, `desired-temp` → value list/slider, `mode` → selection);
  - without a `spec` or unknown → a button that sends `set <device> <entry>`;
  - if the command is `state`, the chosen value itself is sent as the command;
  - before the lookup, FHEMWEB adds the first words of the entries to the
    set commands and only then applies `widgetOverride`. An override for a
    command that is neither a set command nor in `webCmd` changes nothing:
    `widgetOverride state:uzsuToggle,off,on` needs `webCmd state`;
  - an entry consisting of a single space creates an empty cell (app: a gap).
- **If the attribute is missing**, the internal `webCmd` (module default)
  applies. If that is missing too, FHEMWEB sets defaults: if the device has
  `on` **and** `off`, `on:off` applies (translated via `eventMap`); if it has
  `desired-temp` or `desiredTemperature` and neither `stateFormat` nor
  `devStateIcon`, that command applies.
- **`webCmdLabel`:** `:`-separated labels placed **before** each entry; a
  button keeps the command as its text. If their number does not match
  `webCmd` **exactly**, FHEMWEB ignores them. A label with a line break ends
  its row – this is how multi-row control blocks are made. FHEMWEB writes a
  label as HTML; the app shows it as text before its control (tags removed,
  `&nbsp;` as a space) and builds the same rows. Controls that move into the
  title line show no label.
- **`cmdIcon`:** pairs `command:icon`, separated by spaces; the icon replaces
  the button text. Because FHEMWEB splits at `:` **and** at spaces, this only
  works for one-word commands. If the attribute is missing, the internal
  `cmdIcon` applies; like FHEMWEB, the app uses it only for entries without
  a widget. It shows the FHEM icon of the instance, as for state icons, and
  keeps the command text as the description for TalkBack.

The app deviates in the appearance
([UI/UX 5.4](05-ui-ux.md#54-tile-types)): the up, stop and down commands of a
shutter are keys with icons, the target temperature of a thermostat has − and
+, and dimmers and shutters get a slider if `webCmd` has none. With the setting
"App-style controls" (off by default,
[UI/UX 5.6](05-ui-ux.md#56-mapping-fhem-widgets)), `on` and `off` in the same
row, together with `toggle` if listed, appear as one switch.
The commands sent stay the same `set <device> <entry>`; the switch sends
`on` or `off` and never `toggle`. With the setting off, the app shows these
buttons as FHEMWEB does. The look FHEM sets itself (`cmdIcon`, widgets such
as `uzsuToggle`) applies either way.

### 2.8.4 `eventMap`

`eventMap` translates values (e.g. `on` → `An` for a German label). `STATE`
and the `eventMap` commands in `PossibleSets` are already translated;
**readings are not**. The app therefore shows `STATE` for the state and sends
the commands from `PossibleSets` back unchanged – FHEM translates them itself
on `set`. This also applies to the Perl form
(`{ dev=>{…}, usr=>{…}, fw=>{…} }`): the `fw` names are already in
`PossibleSets`.

### 2.8.5 State display: `devStateIcon`, `showtime`, `devStateStyle`

**`STATE`** comes fully computed from FHEM (including `stateFormat` and
`eventMap`). Two special cases: `STATE` can be multi-line (FHEMWEB then shows
one icon per line), and it can contain HTML – the app strips the tags and
shows the text with white space as HTML shows it: runs collapse to one
space, spaces at the start and end of a line vanish, `&nbsp;` stays. Like
FHEMWEB, the app shows every line.

**`devStateIcon`, first form:** space-separated rules
`regex:icon[@fillcolour[@strokecolour]]:command` (`FW_dev2image`):

| Part | Meaning |
|------|---------|
| `regex` | Anchored (`^…$`) and checked against every line of `STATE`; the first matching rule applies |
| `icon` | State icon. Empty → `STATE` text, but with the rule's command. Unknown name (usually `noIcon`) → `STATE` text |
| `@colour` | Colours the SVG (name or hex without `#`) |
| `command` | Missing → default behaviour (see below). `noFhemwebLink` → not tappable. If the first word has a `spec` in `PossibleSets` → **dialog with this widget**; several commands separated by `:` → dialog with several widgets. Otherwise → `set <device> <command>` |

- `devStateIcon none` hides the state icon.
- **Default without a command:** if the device has `on` and `off`, a tap on
  the state toggles (`STATE` = translated `on` → send `off`, otherwise `on`).
- **Default without `devStateIcon`:** FHEMWEB looks for icon files following
  the pattern `<name>.<state>`, `<name>`, `<model>.<state>`, `<TYPE>.<state>`,
  `<state>` (e.g. `on`, `off`, `open`). The app replaces this lookup with its
  Material Symbols mapping for common states; otherwise it shows the text.
- `widgetOverride hideState` hides the state display completely.

**`devStateIcon`, second form (`{…}`):** Perl that FHEM executes for every
display and that returns HTML or rules of the first form. The app does not
evaluate Perl. Instead it uses the **third element of the state events**: it
contains the state HTML already computed by FHEMWEB. From it the app reads:

- the icon from `<svg class="<css class> <icon> <colour>" data-txt="<state>">`:
  `FW_makeImage` prefixes an optional CSS class (empty in the room view, so
  the value starts with a space), turns `.` in the icon name into `_` and the
  `@` before the colour into a space (`fts_shutter_up@red` →
  `class=" fts_shutter_up red"`); it also writes the colour into the SVG's
  `fill`. PNG icons come as `<img class='…' src='…/images/<file>'>`,
  unknown icon names as plain text,
- the command from the link `…?cmd.<device>=set <device> <command>…`,
- a widget dialog (`FW_okDialog`): instead of rebuilding it, the app shows the
  device's set commands.

If none of this can be recognised (freely designed HTML), the app shows
`STATE` as text. So that the HTML is available right after connecting, the
app opens a short-lived second stream for these devices once, with
`filter=<devices>;since=1`: FHEMWEB immediately sends their current state
lines when the stream is opened (`FW_roomStatesForInform`); afterwards it is
closed.

**`showtime`:** if the attribute is set, FHEMWEB shows the time of the last
change (reading `state`, typical for motion sensors) instead of the state.
The app shows it relatively ("3 min ago") and absolutely.

**`devStateStyle`:** HTML `style` for the state column. The app takes over
only `color` and `font-weight`; it ignores everything else (alignment,
spacing).

### 2.8.6 Display name, sorting and room icons

- **Name:** `alias_<room>` (alias only in this room, created as a `userattr`)
  › `alias` › device name. The FHEMWEB attribute `nameDisplay` is Perl and is
  not evaluated. The app uses this name wherever it names a device or plot:
  rows, chart lists and the title bar of the device detail and of a chart
  (there without a room, so `alias` › device name).
- **Sorting:** `sortby` (the Perl form `{…}` is not evaluated; the display
  name applies instead), otherwise the display name.
- **Room icons:** as in FHEMWEB's room menu (`FW_roomOverview`): the icon
  `ico<roomname>`, unless a rule of `roomIcons` of the FHEMWEB instance
  matches. `roomIcons` holds space-separated `regex:icon` pairs; the regex is
  matched as `^regex$`, the last matching rule wins, `icon@colour` colours
  the icon and a rule without icon removes it. If the instance has no such
  icon (FHEMWEB then answers with an empty page, see [2.10](#210-icons)) or
  the name cannot be an icon name (e.g. with umlauts), the app shows its own
  room symbol. The app shows the icon on the room cards.
- Modules with their own summary presentation (`FW_summaryFn`, e.g.
  `readingsGroup`, `DOIF` with `uiTable`/`uiState`, `weekprofile`) produce
  HTML that the app does not rebuild in version 1: it shows `STATE` and offers
  "Open in FHEMWEB" (see [non-goals](01-requirements.md#16-non-goals-for-version-1)).

## 2.9 Recommended FHEM configuration

The app works with every FHEMWEB instance. Recommended is a dedicated, secured
instance just for the app:

```
define WEBapp FHEMWEB 8084 global
attr   WEBapp HTTPS 1
attr   WEBapp longpoll websocket
attr   WEBapp room hidden

define allowed_WEBapp allowed
attr   allowed_WEBapp validFor WEBapp
set    allowed_WEBapp basicAuth <user> <password>
attr   allowed_WEBapp allowedCommands set,get,jsonlist2
attr   allowed_WEBapp reportAuthAttempts 1
```

- `HTTPS 1` automatically creates a self-signed certificate on first start
  (`TcpServer_SetSSL`, `openssl req -new -x509 …`). The app pins it on the
  first connection (see [Security](04-security.md#43-transport-security)).
- `set … basicAuth <user> <password>` stores the password as a SHA256 hash
  instead of plain text in `fhem.cfg`.
- `allowedCommands set,get,jsonlist2` is enough for all functions except the
  command console. For family members, also set `allowedDevices`.
- The app shows this recommendation as copyable text in the setup wizard.

## 2.10 Icons

| Request | Result |
|---------|--------|
| `GET /<webname>/icons/<iconname>` | Icon file (usually SVG) from `iconPath` (`fhemSVG`, `openautomation`, `default` …) |
| `GET /<webname>/icons/<iconname>@<colour>` | SVG in the given colour |
| `GET /<webname>/icons/<devicename>` | Current state icon of the device according to `devStateIcon` (not cacheable, `FW_dev2image`) |
| `GET /<webname>/icons/<unknown>` | Neither icon nor device of that name: `200` with an empty body |

The app prefers **Material Symbols** via a mapping table for common FHEM icon
names (e.g. `light_*` → light bulb, `fts_shutter_*` → shutter) and otherwise
loads the FHEM SVG, which it tints in a single theme colour. The app evaluates
rules of the first `devStateIcon` form itself; for the Perl form it uses the
state HTML from the events
([2.8.5](#285-state-display-devstateicon-showtime-devstatestyle)) or loads
the current icon as in the third row of the table.

## 2.11 Chart data

In detail in [Charts](06-charts.md). In short:

- SVG devices (`TYPE=SVG`) provide `LOGDEVICE`, `GPLOTFILE`, `LOGFILE`.
- The plot definition is a file and is served statically:
  `GET /<webname>/gplot/<GPLOTFILE>.gplot`.
- Data comes via a command, exactly as FHEM fetches it itself (`SVG_getData`):
  `get <logdevice> <file> - <from> <to> <spec1> <spec2> …`
  with `<file>` = `LOGFILE` (for FileLog usually `CURRENT`, for DbLog
  `HISTORY`).
- Response: for each specification, lines `YYYY-MM-DD_HH:MM:SS <value>`,
  terminated by a line `#<spec>`.
- Fallback: the finished SVG via
  `GET /<webname>/SVG_showLog?dev=<svg>&logdev=<ld>&gplotfile=<gp>&logfile=<lf>&pos=zoom=day;off=0`.

## 2.12 Sources in the FHEM code

| Topic | File | Function |
|-------|------|----------|
| HTTP, WebSocket upgrade, frames | `FHEM/01_FHEMWEB.pm` | `FW_Read`, `FW_addToWritebuffer` |
| CSRF check, XHR execution | `FHEM/01_FHEMWEB.pm` | `FW_answerCall`, `FW_digestCgi` |
| Event stream | `FHEM/01_FHEMWEB.pm` | `FW_initInform`, `FW_Notify`, `FW_roomStatesForInform`, `FW_longpollInfo` |
| Widget override | `FHEM/01_FHEMWEB.pm` | `FW_widgetOverride`, `FW_devState` |
| Device line, `webCmd`, `cmdIcon`, `webCmdLabel`, display name | `FHEM/01_FHEMWEB.pm` | `FW_makeDeviceLine`, `FW_alias` |
| `eventMap` | `fhem.pl` | `ReplaceEventMap`, `ReplaceEventMap2` |
| State icons | `FHEM/01_FHEMWEB.pm` | `FW_dev2image` |
| Login, permissions | `FHEM/96_allowed.pm` | `allowed_Authenticate`, `allowed_Authorize` |
| JSON query | `FHEM/98_JsonList2.pm` | `CommandJsonList2` |
| Plot definition, data retrieval | `FHEM/98_SVG.pm` | `SVG_readgplotfile`, `SVG_getData`, `SVG_doShowLog` |
| Log data | `FHEM/92_FileLog.pm`, `FHEM/93_DbLog.pm` | `FileLog_Get`, `DbLog_Get` |
| Naming rules, set list | `fhem.pl` | `goodDeviceName`, `goodReadingName`, `getAllSets` |
| Browser client as reference | `www/pgm2/fhemweb.js` | `FW_longpoll`, `FW_doUpdate`, `FW_createSlider` |
