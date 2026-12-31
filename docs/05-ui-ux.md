# 5. UI/UX design

[← Overview](README.md)

## 5.1 Design language

The basis is **Material 3 Expressive**: bold shapes, springy motion, large
value typography and clear state colours. The app should feel like the
control centre of the home, not like a web page in a frame.

| Element | Definition |
|---------|------------|
| Colours | **Dynamic Color** (Material You, Android 12+): the system colours, derived from the wallpaper or the colour scheme chosen in the system settings. Alternatively, per instance, the **instance colour as seed** – then you know immediately which house you are in. If Dynamic Color is switched off, a fixed palette applies. |
| Light/dark | Follows the system; additionally "pure black" for OLED. |
| Shapes | Cards and tiles with large radii (24–28 dp). When pressed, the shape changes slightly (shape morphing); active tiles become rounder. |
| Typography | Roboto Flex, bundled with the app (no fonts from the network). Measured values large and weighted (`displaySmall`/`headlineMedium`), labels restrained. |
| App icon | A house with a switch that is on, white on the app's teal (`#006a60`). Adaptive icon with a monochrome layer, so that Android 13 can tint it as a themed icon. The store icon for F-Droid is rendered from [`icon.html`](mockups/icon.html) with the same paths. |
| Icons | **Material Symbols Rounded** as a variable font: the fill animates from 0 to 1 when switching on (the light bulb "lights up"). FHEM's own icons as fallback, tinted in the theme colour. |
| Motion | Spring animations of the M3 motion scheme "expressive"; shared element transition from the tile to the device detail; numbers visibly count up/down on changes. |
| Haptics | Light tick per slider step, stronger feedback at min/max and when switching. |
| Layout | Edge-to-edge, predictive back, adaptive layouts for smartphone, foldable and tablet. |

### State colours

| State | Presentation |
|-------|--------------|
| Off / idle | `surfaceContainer`, icon in `onSurfaceVariant` |
| On / active | `primaryContainer`, filled icon in `onPrimaryContainer`; buttons and sliders on the tile in `onPrimaryContainer` (the button of the current state inverted), because in some Dynamic Color schemes `primary` hardly differs from `primaryContainer`. A switch counts as on only in a state that says so (`on`, `on-for-timer …`, the `eventMap` text); other states stay neutral |
| Pending (command on its way) | Active colour with a gently pulsing border |
| Warning (window open, battery low) | `tertiaryContainer` or `errorContainer` |
| Stale (offline, cache) | Muted (reduced opacity), small clock icon with timestamp |

## 5.2 Navigation

```
Smartphone (compact)           Tablet / foldable (expanded)
┌──────────────────────┐       ┌────┬─────────────┬──────────────────┐
│ Title bar            │       │ ⌂  │ Rooms        │ Device detail    │
│ (instance switcher)  │       │ ▦  │  Living room │                  │
│                      │       │ ∿  │  Kitchen ◀── │  (list-detail)   │
│ Content              │       │ ⚡ │  Bathroom    │                  │
│                      │       │    │              │                  │
├──────────────────────┤       │    │              │                  │
│ ⌂    ▦    ∿    ⚡    │       └────┴─────────────┴──────────────────┘
└──────────────────────┘        Navigation rail + two panes
```

Four main destinations (`NavigationSuiteScaffold` picks bar, rail or drawer
automatically):

| Destination | Contents |
|-------------|----------|
| **Home** | Favourite dashboards of the instance. The app opens on the start dashboard; without one, on the room overview (DSH-03) |
| **Rooms** | Rooms → groups → devices, as in FHEM |
| **Charts** | All plots of the instance, grouped by room |
| **Events** | Event monitor |

Always reachable: **search** (title bar), **instance switcher** (title bar),
**settings** (title bar menu).

## 5.3 Screens

The images are **mockups** (HTML/CSS in Material 3 style, not a real app).
Source and regeneration: [mockups/](mockups/README.md).

### 5.3.1 Setup wizard (new instance)

Without an instance the app shows a welcome with "Add instance" and, below
it, "Try the demo" and "Import settings". The import opens an export file
(INS-08, [5.3.8](#538-settings)), from another phone or from the app before
its move to a new application ID. The demo creates the instance "Demo house" for the
simulated house (INS-09, [architecture 3.12](03-architecture.md#312-test-strategy))
with a dashboard of favourites as its start page and opens it; it can be
deleted like any instance. The editor keeps its
address `http://demo.invalid` as it is, without `/fhem` and port. As long as there is no
demo instance, the instance list offers "Try the demo" below the list as
well; as long as the demo is the only instance, it offers "Import settings"
there.

1. **Address:** URL field with the suggestion `https://`. Only a missing
   scheme is added: `http://` for a private address, `https://` otherwise.
   Port and path stay as typed, usually `:8083/fhem`; an address without
   them is valid, for example behind a reverse proxy. If FHEMWEB redirects,
   the check says that the webname is missing or wrong and shows where the
   server points to. An `http://` address in the home network shows a notice
   that the connection is not encrypted; outside it, the warning has to be
   confirmed ([Security](04-security.md#43-transport-security)). Option
   "Add another address" (LAN/external). For an `https://` address the
   switch "Trust own certificate authorities" appears (default: off).
2. **Check:** step-by-step display with check marks: reachable → TLS →
   FHEMWEB detected → login → CSRF token → live connection. On an error, the
   cause is shown right at the step, with a concrete hint for solving it.
   On Android 17 and later, the app first asks for access to the local
   network for a private address (*Nearby devices*); without it, the check
   names that as the cause and offers "Allow access"
   ([Security](04-security.md#local-network-android-17)).
3. **Certificate** (if no official authority vouches for it): confirm the
   fingerprint. If a certificate authority installed on the device vouches
   for it, the dialog offers "Trust this authority for this instance"
   (preselected) or "Trust only this certificate"
   ([Security](04-security.md#43-transport-security)).
4. **Login:** user name/password (autofill), only if FHEM returns `401`.
5. **Appearance:** name, colour, icon of the instance (suggested from the
   host name).
6. **Done:** optionally a pointer to the recommended FHEM configuration
   (copyable text), then straight into the room overview.

<p>
  <img src="images/setup-wizard.png" width="260" alt="Setup: checking the connection">
  <img src="images/certificate-dialog.png" width="260" alt="Dialog: unknown certificate">
</p>

*Left: the "Check" step with a check mark per sub-step and copyable FHEM
configuration. Right: certificate dialog for a self-signed certificate.*

### 5.3.2 Instance switcher

A tap on the instance chip in the title bar opens a bottom sheet:

<p>
  <img src="images/instance-switcher.png" width="260" alt="Bottom sheet for switching instances">
</p>

- Avatar in the instance colour, status dot (live / last connected … ago).
- Switch with one tap; the target instance's cache is visible immediately.
- Additionally: launcher shortcuts per instance (phase 3).

### 5.3.3 Home / dashboard

<p>
  <img src="images/dashboard-light.png" width="260" alt="Dashboard, light">
  <img src="images/dashboard-dark.png" width="260" alt="Dashboard, dark">
</p>

*Favourite dashboard in light and dark: light tile as a slider (fill level =
brightness), thermostat, shutter with fill level and ▲ ■ ▼, window with
warning colour, chart tile.*

- Dashboards as chips/tabs; grid of tiles in 1×1, 2×1, 2×2 (adaptively more
  columns on tablets).
- **Edit mode** via the menu: tiles wiggle slightly and can be dragged,
  resized and removed; "＋" opens a picker (device, reading, chart, command).
- Long press on a tile: quick actions (details, add to dashboard, hide).

**State:** the *Home* tab is always in the navigation; its title in German
is *Start*. It shows the dashboards of the active instance as filter chips
and the tiles of the chosen one, otherwise of the start dashboard, in a grid
of two columns on phones and more on tablets (`GridCells.Adaptive`, at least
148 dp per column). Every tile has two sizes. Device tiles:

- **1×1:** compact tile with the state icon, the display name, the first
  room FHEMWEB shows and the first line of the state. A tap runs FHEMWEB's
  icon command, as a tap on the icon of a room view row does; without one,
  or while not connected, it opens the device detail. A long press opens the
  detail.
- **2×1:** the row of the room view with all its controls.

The other kinds of tile:

- **Reading** (1×1, 2×1): the device's display name, the reading, its value
  shown large and its time, or its date if that is not today. A tap opens
  the device detail.
- **Chart** (2×1, 2×2): an SVG plot in its own time range with both axes and
  a key for more than one line. It takes no gestures of its own, so the page
  scrolls over it; a tap opens the chart with zoom and crosshair. The data
  loads while the tile is on screen, at once and then every five minutes, in
  manual mode with each new load of the devices. The last data stays when a
  reload fails.
- **Command** (1×1, 2×1): one or more `set` commands separated by `;`, e.g. a
  scene. The tile shows its name, or the commands if it has none. A tap sends them, after a question if *Ask before
  sending* is on; the tile shows that it is sending and then a check mark,
  FHEM's error text appears as a message. Without a connection it does not
  react. Commands other than `set` and Perl are refused
  ([security 4.6](04-security.md#46-command-security)).

A device, reading or plot FHEM no longer has, e.g. after a rename, shows "Not
found in FHEM" with *Remove*. Without a dashboard, or on a dashboard without
tiles, the tab explains what dashboards are for and how tiles get there, and
leads to the rooms; without a dashboard it also offers *Create dashboard*, on
an empty one *Add tile*.

**Adding tiles (DSH-01):** *Add tile…* in the menu next to the chips and "＋"
in the edit mode open a sheet with the four kinds. Devices, the readings of a
device and plots are chosen from lists with a search by display name, name
and room; devices in the room `hidden` appear only in a search. A command is
entered in a dialog. The new tile goes to the end, and the page scrolls to
it.

**Adding devices (DSH-04):** a long press on a row of the room view, or the
button *Add to dashboard* in the title bar of the device detail, opens a
sheet with the device's display name and one row with a check box per
dashboard of the instance. Checking a row adds the device at the end of that
dashboard, unchecking it takes the device off. *New dashboard…* asks for a
name, for the first dashboard with "Favourites" filled in, and creates the
dashboard with the device on it. The sheet stays open, so that a device can
go on several dashboards. A new tile is 1×1 if that tile can do all the row
can: the device has no controls, or only an on/off switch whose job
FHEMWEB's icon command does on a tap. Every other device, e.g. one with a
slider or shutter keys, gets 2×1.

**Managing dashboards:** the menu next to the chips has *Add tile…*,
*Edit tiles*, *New dashboard…*, *Rename…*, *Move left*, *Move right*, *Start page* and
*Delete…* for the dashboard on screen; the moves are missing at the ends.
*Start page* is checked on the dashboard the app opens on; unchecking it
makes the room overview the start page again (DSH-03). Only the first
dashboard of an instance becomes its start page by itself. *Delete…* asks
first; the tiles go with the dashboard, nothing changes in FHEM.

**Edit mode (DSH-02):** *Edit tiles* frames every tile and puts two buttons
on it: one switches to the other size, the other removes the tile; a command
tile has a third one to change its command. The
tiles' own controls do not react. A long press picks a tile up; it follows
the finger, the others make room, and the grid scrolls at its edges. A
removed tile can be put back with *Undo* in the message that follows,
also a tile "Not found in FHEM" removed outside the edit mode. *Done*, or
the back key, ends the edit mode. TalkBack reads each tile with its size and
offers *Move earlier*, *Move later*, the size and *Remove* as actions.
Nothing wiggles
([architecture 3.15](03-architecture.md#315-state-of-the-implementation-version-010)).

### 5.3.4 Rooms and room view

<p>
  <img src="images/room.png" width="260" alt="Room view: living room">
</p>

- Room overview as cards with a summary (temperature, number of active
  lights, open windows), as far as it can be derived from readings. So far
  the cards count the devices and charts; a room with nothing but system devices
  (such as *Unsorted* with `global` and the FHEMWEB instances) counts those,
  which the room view shows in its collapsed *System* section.
- Each card shows the room icon FHEMWEB shows in its menu (`roomIcons`,
  `ico<room>`, [2.8.6](02-fhem-interface.md#286-display-name-sorting-and-room-icons)),
  otherwise the app's room symbol.
- A long press on a card chooses its colour (DEV-14): eleven fixed colours or
  none. The card is tinted with it and the symbol takes it, a bit darker in
  the light and lighter in the dark theme, so the text stays readable. The
  colour belongs to the instance and stays in the app; a room renamed in FHEM
  loses it.
- Room view: at the top the room summary as chips; FHEM `group`s as sections,
  devices as rows (dense) or tiles (switchable). The room's charts at the end.
- A long press on a device row opens *Add to dashboard*
  ([5.3.3](#533-home--dashboard), DSH-04).

### 5.3.5 Device detail

<p>
  <img src="images/device-detail.png" width="260" alt="Device detail: light">
  <img src="images/thermostat.png" width="260" alt="Device detail: thermostat">
</p>

*Left, a dimmer: main slider with − / +, send behaviour, commands as a button
group, live readings (the row that just changed lights up). Right, a
thermostat with a circular slider: handle = target value, outer mark = actual
value. The mockup shows "More commands" collapsed; the app shows the command
picker described below.*

- Title bar and header show the display name (`alias_<room>` › `alias` ›
  device name, [2.8.6](02-fhem-interface.md#286-display-name-sorting-and-room-icons));
  header with icon and state; shared element transition from the tile.
- Main control (first `webCmd` or detected tile type) large at the top.
- **Commands (set)** as in FHEMWEB's device detail
  (`set <device> [command] [value]`): commands without a value (`noArg`) as a
  group of buttons. All other commands from `PossibleSets` share one
  **command picker**: a list to choose the command, alphabetically, that
  filters as you type when there are more than 12; below it the control for
  the chosen command's widget ([5.5](#55-sliders),
  [5.6](#56-mapping-fhem-widgets)). Single-line text is entered in
  place and sent with "Send"; the other widgets look as on the tiles. The
  control starts at the command's current value as FHEMWEB's device detail
  shows it (`ReadingsVal(<device>, <command>, "")`): the reading of the same
  name, otherwise nothing – never `STATE`, which with `stateFormat` holds
  other readings and HTML.
- "Queries (get)", collapsed: a button or the matching control per command;
  the answer appears in a dialog.
- Live readings; changed values light up briefly.
- Below, collapsible: charts (plots that contain the device), attributes,
  internals.
- Menu: customise in the app (tile type, label, send behaviour,
  confirmation), add to dashboard, open in FHEMWEB.

**State:** instead of the menu, the title bar has the button *Add to
dashboard* (DSH-04), which opens the sheet described in
[5.3.3](#533-home--dashboard). The other entries of the menu do not exist
yet.

### 5.3.6 Chart

<p>
  <img src="images/chart.png" width="260" alt="Chart, light">
  <img src="images/chart-dark.png" width="260" alt="Chart, dark">
</p>

- **Two y axes as in FHEM:** `y1` on the left, `y2` on the right of one
  chart. The option "Chart axes in separate panels" instead draws **one panel
  per y axis** (as in the mockup: temperature and humidity), all with the
  same time axis. Two scales in one chart invite wrong comparisons ("the
  curves cross") although the scales have nothing to do with each other;
  FHEM users know the shared chart, so it is the default.
- The **crosshair** moves in sync in all panels. The values at the crosshair
  are shown in the header above the chart, on the side of the axis they
  belong to, the time as a marker on the time axis. This way the finger hides
  nothing.
- Legend as chips (tappable); below, min, max, average and last value as a
  table. Legend and table show a short sample of each line (colour, dotted,
  width), so that `l0` and `l0dot` stay apart.

Details in [Charts](06-charts.md). In landscape, full screen with all tools.

### 5.3.7 Event monitor

- Running list, newest at the top; per row time, device (coloured chip),
  reading, value. A tap on a row opens the device.
- Filter bar: device(s), free text or regex, structural events only.
- Pause (FAB), clear list, copy/share selection.
- Ring buffer with 2000 entries, in memory only.

<p>
  <img src="images/event-monitor.png" width="260" alt="Event monitor">
</p>

### 5.3.8 Settings

- **Appearance:** colour source (system/instance colour), light/dark/system,
  pure black, tile or list view, show/hide the "System" section, show
  hidden devices (room `hidden`). Version 0.1.0 offers "Show hidden
  devices", "App-style controls" (off by default: FHEMWEB's buttons;
  see [5.6](#56-mapping-fhem-widgets)), "Use system colours" (Dynamic
  Color; off: the app's teal scheme, chart lines keep their fixed palette
  either way) and "Chart axes in separate panels" (off: second axis on the
  right).
- **Control:** default send behaviour for sliders (on release / live),
  haptics on/off.
- **Connection:** "Live" (default), "Live on Wi-Fi only" or "Manual", as
  radio buttons ([architecture 3.6](03-architecture.md#manual-mode-evt-06)).
- **Security:** app lock, lock timeout, prevent screenshots. Own certificate
  authorities are trusted per instance in the instance editor, not globally.
- **Instances:** manage, order, endpoints, certificates, console on/off.
- **Export and import** (INS-08,
  [security 4.5](04-security.md#export-file-ins-08)): *Export settings*
  asks for an export password twice and offers the switch *Include
  passwords* (on); then Android's file dialog saves
  `fhem-go-<date>.fhemgo`. *Import settings* opens such a file, asks for
  its password and offers *Take over app settings* (on). Imported instances
  are added; one with an address that already exists is skipped. The result
  names both numbers and reminds the user to delete the file. A wrong
  password asks again; any other error names its reason. Deriving the key
  takes a moment, so both show a progress indicator. The welcome screen
  and the instance list offer the import as well ([5.3.1](#531-setup-wizard-new-instance)).
- **About:** version, crash reports (read, share or delete the reports kept
  on the device; [security 4.7](04-security.md#47-logging-and-privacy)),
  licences, help for the FHEM configuration.

## 5.4 Tile types

The app chooses the tile type automatically; users can override it per
device. The tile type determines the **look** (icon, fill level, colour). If
`webCmd` or `devStateIcon` are set in FHEM, they determine the controls and
the state icon ([5.6](#56-mapping-fhem-widgets)); the app adds what they lack.

| Tile type | Detection (in this order) | Control |
|-----------|---------------------------|---------|
| **Dimmer** | `genericDeviceType=light` or sets `on`/`off` **and** a slider set `pct`/`dim`/`brightness`/`level` | Tap = toggle; drag horizontally across the tile = dim (fill level shows brightness) |
| **Colour light** | Like dimmer plus a `colorpicker` set | Like dimmer; the colour dot opens the colour picker |
| **Switch** | `genericDeviceType=switch` or sets `on` and `off` | Tap = toggle |
| **Shutter / blind** | `genericDeviceType=blind` or sets `up`/`down`/`stop` or `open`/`close` and/or slider `pct`/`position` | ▲ ■ ▼ plus a horizontal position slider |
| **Thermostat** | `genericDeviceType=thermostat` or set `desired-temp`/`desiredTemperature` | Actual value as the state, target value with − / + in the title line; detail with circular slider |
| **Contact** | Reading `state` with `open`/`closed`/`tilted` without sets | State with warning colour when open |
| **Sensor** | No control sets, numeric readings | Main value large with unit, further values small |
| **Scene / push button** | `noArg` commands, dashboard command tiles | Tap = send the command (optionally with confirmation) |
| **Generic** | Everything else | `STATE` plus `webCmd` buttons or the first widget |

`genericDeviceType` is not a core attribute, but it is maintained by voice
assistant modules (e.g. `gassistant`, `RHASSPY`) and is then a very good
signal.

The controls of switches, dimmers, shutters and thermostats in detail:

- **Tap** on the icon toggles, on a row as on a 1×1 tile, where the whole tile
  is the icon. That is FHEMWEB's default for every device with `on` and `off`
  ([5.6](#56-mapping-fhem-widgets)).
- **Row of a dimmer:** a slider for the level stands below the other controls,
  unless `webCmd` already has a slider for one of the level commands below.
  Everything FHEM sets, such as `webCmd` and `devStateIcon`, stays; the app
  only adds the slider.
- **1×1 tile of a dimmer:** it has no room for a slider, so dragging
  horizontally across the tile changes the level from where it is; the whole
  width is the whole range. It is sent when the finger is lifted. Back at the
  start, or if the system takes over the gesture, nothing is sent. Vertical and
  slanted movements scroll. The fill shows the level, for a lamp that is off
  nothing. While dragging and until FHEM confirms the command, the level in
  percent stands in place of the state. TalkBack reads and changes the level
  like that of a slider.
- **Level command:** the first of `pct`, `dim`, `level`, `brightness` and `bri`
  with a numeric widget. The current level is the reading of the same name,
  otherwise a state such as `dim 40` or `40 %`; without either the tile has no
  fill, and dragging a lamp that is on starts at the top.
- **Shutter:** ▲ ■ ▼ in the title line. Without `webCmd` they are the first
  pair the device has of `up`/`down`, `open`/`close` and `open`/`closed`, with
  `stop` if there is one; with `webCmd` they are its entries of these names,
  and the other entries stay below. A slider for the position follows, unless
  `webCmd` already has a control for it: `pct`, otherwise `position`, as a
  numeric widget or as an evenly spaced list such as `0,10,20,…,100`. The slider
  is horizontal on purpose: 0 means open for some devices and closed for others,
  so a picture of a closing shutter would be upside down for some.
- **Thermostat:** the target (`desired-temp`, otherwise `desiredTemperature`)
  with − and + in the title line, instead of the slider or the list of values
  FHEMWEB shows. This keeps the row low; large changes are made in the detail.
  It needs a linear numeric widget or a list whose numbers are evenly spaced,
  such as `off,on,5.0,5.5,…,30.0`; otherwise the control stays as FHEM
  describes it. Several taps become one command, one second after the last tap
  or as soon as the screen is left. From a value such as `off` the first tap
  goes to 20. The 1×1 tile shows the target behind the actual value, unless the
  state has several numbers and so usually names it already.
- **Thermostat in the detail:** a circular slider for the target with − and +
  and the values that are no numbers (`off`, `on`) as buttons. The mark outside
  the ring is the actual value (`measured-temp`, otherwise `temperature`). Only
  the handle can be dragged, so scrolling past the ring changes nothing.

## 5.5 Sliders

Sliders are the most important control after the switch. The design system
implements them as a component family of their own (`FhemSlider`).

### Variants

<p>
  <img src="images/sliders.png" width="760" alt="Sliders: variants and states">
</p>

1. **Row slider** in lists (room view).
2. **While dragging:** the handle becomes narrow, the value at the end of the
   label line grows. The mockup shows a value bubble instead; it would cover
   the buttons above.
3. **Pending:** the handle pulses until the event confirms it; a thin mark
   shows the last confirmed value.
4. **With steps** (`selectnumbers`, `step`): tick marks, snapping.
5. **Tile as slider** (dashboard): fill level = value.
6. **Vertical** for shutters, with ▲ ■ ▼ next to it. Not used: the position
   slider is horizontal ([5.4](#54-tile-types)).
7. **Circular slider** for thermostats and `knob`.
8. **Gradient slider** for `colorpicker` CT/HUE.
9. **Value lists** such as `desired-temp`: the numeric part as a slider,
   `off`/`on` as chips.

### Behaviour

| Aspect | Definition |
|--------|------------|
| Value range | `min`, `step`, `max` from the widget specification; decimals derived from `step` (as in `fhemweb.js`), floating point with `,1` |
| Current value | Reading with the same name as the set (`pct` → `pct`); on tiles otherwise the numeric part of `STATE`, as in FHEMWEB's room view, in the device detail otherwise none, as in FHEMWEB's detail view; non-numeric characters are removed as in FHEMWEB; outside the range → clamp to the limit |
| Steps | Snap to `step`; tick marks visible if there are at most 20 steps. A list of more than four evenly spaced numbers in `webCmd`, such as `0,10,20,…,100`, is a slider too; shorter lists stay buttons, lists with other values a menu |
| Name | The `webCmdLabel`, otherwise the command. Only a slider the app adds itself ([5.4](#54-tile-types)) is called brightness or position and shows percent |
| Value display | At the end of the label line, larger while dragging, with unit if known (%, K, °) |
| Haptics | Light tick per step if there are at most 20 steps, stronger at min/max |
| Sending | Default **on release**. Optionally **live**: at most every 300 ms, the last value is guaranteed to be sent on release. Configurable globally and per device |
| Pending | After release, the thumb stays at the target value and pulses subtly; a faint marker shows the last confirmed value. If the command fails, the thumb goes back |
| Colours | `colorpicker` CT and HUE show the colours of their values on the track; a CT range that ends below 1000 counts as mired and runs from cold to warm. CT is always shown in kelvin, converted from mired and rounded to 10 K, and HUE in degrees, even if the device counts in other steps, such as 0 to 65535. The device gets its own unit |
| Confirmation | Matching event → the thumb "snaps in" with a spring animation. If the device reports a different value, the thumb glides there |
| Conflicts | While the finger is on the slider, incoming values are not shown |
| Fine adjustment | − / + buttons and number field in the detail; long press on − / + repeats |
| Scrolling | Horizontal sliders in vertical lists only react after a clearly horizontal movement (touch slop, angle < 30°), so that scrolling does not change values by accident |
| Logarithmic | `selectnumbers,…,log` is shown on a logarithmic scale |
| Special values | Value lists such as `desired-temp:off,on,5.0,5.5,…,30.0` (thermostats): the numeric, evenly spaced part becomes the slider, `off`/`on` become chips next to it |
| Accessibility | Semantics with value range and `setProgress`; TalkBack swipe gestures change by one step; announcement e.g. "Living room ceiling, brightness 80 percent" |

## 5.6 Mapping FHEM widgets

| FHEM specification | Native control |
|--------------------|----------------|
| `on` + `off` (without spec) | Switch or switch tile |
| `noArg` | Button (tonal button); in groups as a button group |
| without spec | Button; an optional argument can be entered via "…" |
| `slider,min,step,max[,1]` | `FhemSlider` (variants see above) |
| `knob,…` | Circular slider |
| `selectnumbers,…,lin\|log` | `FhemSlider`, logarithmic if needed |
| Value list / `select` with ≤ 4 entries | Segmented buttons |
| Value list / `select` with > 4 entries | Dropdown menu (exposed dropdown); evenly spaced number lists → slider |
| `multiple`, `multiple-strict` | Bottom sheet with filter chips |
| `time` | Material 3 time picker (dialog) |
| `textField`, `textFieldNL` | Text field with a send button, without auto-correction |
| `textField-long` | Bottom sheet with a multi-line text field |
| `colorpicker,RGB/HSV/HSVp` | Bottom sheet with colour wheel, brightness slider and favourite colours |
| `colorpicker,CT/BRI/HUE` | Gradient slider |
| `iconRadio`, `iconButtons` | Segmented buttons with icons |
| `uzsuToggle` | Switch |
| `iconSwitch` | Round key with the FHEM icon, stepping through the values as in FHEMWEB |
| `shutter_v`, `shutter_h` | Shutter keys ▲ ■ ▼ and a position slider |
| `iconLabel` | Icon display |
| `bitfield`, `sortable…`, `uzsu…` (except `uzsuToggle`), `weekprofile`, `widgetList` | Version 1: text field with the raw value; own components later |
| unknown | Text field with the raw value and a notice |

### Precedence: FHEM configuration before automatic mapping

Whoever has already set up FHEMWEB should recognise their devices in the app.
Therefore the following applies to every device:

1. **Customisation in the app** (DEV-09) – set deliberately by the user,
   applies only in the app. Later this will include, per device, the choice
   whether the FHEM presentation (levels 2 and 3) or the app's automatic
   mapping (level 4) applies. Until then, the order below applies to all
   devices.
2. **Attribute on the device** – `webCmd`, `webCmdLabel`, `cmdIcon`,
   `devStateIcon`, `devStateStyle`, `showtime`, `widgetOverride`,
   `eventMap`, `alias_<room>`.
3. **Module default** – internals of the same name (e.g. `FHT`, `MAX` and
   `ZWave` thermostats set the internal `webCmd` to their target value
   command) and the FHEMWEB defaults (`on:off`, `desired-temp`). Some modules
   such as `HUEDevice` create attributes right away when the device is
   defined; those count as level 2.
4. **The app's automatic mapping** – tile type detection from
   `genericDeviceType` and `PossibleSets` ([5.4](#54-tile-types)). It only
   fills gaps.

<p>
  <img src="images/fhem-config.png" width="760" alt="FHEM configuration and how it appears in the app">
</p>

The rules in detail are in
[FHEM interface 2.8](02-fhem-interface.md#28-widget-specification). For the
device row (room view) this means:

| Part of the row | Source, in this order |
|-----------------|-----------------------|
| Icon on the left | Match in `devStateIcon` (icon and colour, per state) › `icon` › icon of the tile type |
| Tap on the icon | Command of the `devStateIcon` rule (with a widget → bottom sheet, `noFhemwebLink` → no action) › toggle on `on`/`off` |
| Name | `alias_<room>` › `alias` › device name |
| State | `showtime` → "3 min ago" › `STATE` (can be multi-line, all lines are shown); colour from `devStateIcon`/`devStateStyle`; hidden with `hideState` |
| Controls | `webCmd` with `webCmdLabel` and `cmdIcon` › module `webCmd` › FHEMWEB default › automatic tile type; the target of a thermostat, a switch or the shutter keys sit at the end of the title line. A colour is a button with a dot beside the other buttons, without its code; a fixed colour such as `rgb ff0000`, `ct 370` or `hue 120` is a round key with a dot, whose command only TalkBack reads; a dimmer or shutter without a level slider gets one below ([5.4](#54-tile-types)) |
| Tap on the row | Device detail |

Further rules:

- **Buttons from `webCmd`** appear as a button group in the order given in
  FHEM. The command matching the current state is highlighted. Entries with a
  widget specification become the matching control (slider, selection).
  As in FHEMWEB, a `webCmdLabel` entry stands before its control, and the
  button keeps the command as its text; label and control wrap together.
  `webCmdLabel` with line breaks results in several labelled rows.
- **Look set in FHEM** applies whatever the setting below says:
  - `cmdIcon`: the command becomes a round key with the FHEM icon of the
    instance; the command text stays its description for TalkBack.
  - `uzsuToggle,<off>,<on>`: a switch (FHEMWEB draws a toggle button).
    As in FHEMWEB, `webCmd` must list the command, e.g. `webCmd state` with
    `widgetOverride state:uzsuToggle,off,on`; the widget of `state` sends
    only the value (`set <device> on`).
  - `iconSwitch`: a round key as in FHEMWEB. It finds the current value,
    shows the icon given after the value that follows it and sends that
    value.
  - `shutter_v`, `shutter_h`: shutter keys ▲ ■ ▼ for up, stop and down and
    a slider for the position from 0 to 100.
- **In the title line:** the first switch of a device, otherwise the shutter
  keys of the first row that has any, sit at the right end of the title
  line, as in the mockups; rows left empty disappear. Shutter keys are the
  keys of `shutter_v`/`shutter_h` and, on a shutter tile
  ([5.4](#54-tile-types)), the commands `up`/`open`, `stop` and
  `down`/`close`/`closed` (also under their `eventMap` names), with their
  `cmdIcon` or otherwise the symbols ▲ ■ ▼. A thermostat has its target
  there. Controls in the title line show no `webCmdLabel`.
- **App-style controls** (setting, off by default after a new
  installation: the buttons as in FHEMWEB). FHEM decides which commands
  appear, in which order and what is sent; the setting only changes
  commands that FHEMWEB would draw as plain text buttons, so a device set up
  completely in FHEM looks the same either way. It is meant for users who
  do not know the FHEM means above or do not want to set up every device:
  - **On and off as a switch:** if a row of controls contains both `on` and
    `off` (also in upper case or under their `eventMap` names) without a
    `cmdIcon`, the two become one switch, together with `toggle` if the row
    lists it. The switch sends `on` or `off`, never `toggle`, so it sets the
    state it shows. While the command is pending it already shows the new
    position; if the command fails, it falls back. It is on in a state that
    says so, like the tile colour (a dimmer at any level above zero); an
    unknown state such as `not_allowed` shows it as off. The switch needs a
    state to show: the `state` reading, a `STATE` without `stateFormat`, or
    a state that says on or off. A device whose `stateFormat` shows
    something else, such as the values of an inverter, and that has no
    `state` reading keeps the `on` and `off` buttons, as in FHEMWEB. A
    switch with a real state is set up in FHEM: either a widget that takes
    its value from the reading named like the command
    (`attr <device> widgetOverride <set>:uzsuToggle,<off>,<on>` with
    `attr <device> webCmd <set>`; FHEMWEB then shows a switch too, and the
    app does so without this setting), or a `state` reading with `on` and
    `off`, for an MQTT2_DEVICE through its `readingList`.
  - A switch takes the `webCmdLabel` of `on` or `off`, which it shows only
    when it stays in a row. Other entries, such as `on-for-timer 600` or a
    `pct` slider, stay as they are.
- **Readable timer commands:** commands of the FHEM SetExtensions get
  understandable labels: `on-for-timer 300` → "⏱ 5 min", `on-till 22:00` →
  "until 22:00". The original command is sent unchanged.
- **Colours from `devStateIcon`** (`@red`, `@orange`, hex) keep their meaning
  but are mapped to theme tones: the hue stays, the lightness is adjusted for
  light and dark so that the contrast is right. Colour never stands alone; the
  state is always also shown as text.
- **Tiles on the dashboard** use the same sources but show at most one widget
  and three buttons; the rest is in the device detail.
- **Device detail:** the row is shown large at the top, below it all commands
  from `PossibleSets` – including those not in `webCmd` – as buttons and in
  the command picker ([5.3.5](#535-device-detail)).

## 5.7 Connection status

- Below the instance name in the title bar: **Live**, **Connecting …**,
  **Offline – as of 10:32** or **Login required**; in manual mode
  **Manual · as of 10:32**.
- When offline/stale, additionally a subtle banner with "Try again". If
  Android keeps the app out of the local network, the banner says so and
  offers "Allow access" instead, or "Open settings" once Android no longer
  asks ([Security](04-security.md#local-network-android-17)).
- In manual mode (EVT-06), the screens of the instance (home, rooms, room,
  device, charts, chart) load again when pulled down (Material 3 pull-to-refresh),
  and the title bar has a refresh button: not every device or user can pull
  (TalkBack, keyboard, some launchers). While loading, the pull indicator
  turns and the button is disabled; the tiles stay as they are.
- Commands are disabled while offline (no queue across restarts – a delayed
  "open garage door" is more dangerous than a lost one).

## 5.8 Accessibility

- All controls with meaningful content descriptions and state ("Floor lamp,
  off, switch").
- At least 48 dp touch area, also for − / + and chips.
- Font size up to 200 %: tiles grow in height, values are not cut off.
- Contrast according to WCAG AA, also in Dynamic Color palettes (checked in
  screenshot tests).
- States never through colour alone: additionally icon fill and text.
- Reduced motion when "Remove animations" is active in the system.

## 5.9 Tablets and foldables

- From medium width: navigation rail, room view in two panes (list + device
  detail, `ListDetailPaneScaffold`).
- Dashboards with more columns; tile sizes stay the same in grid units.
- Charts in landscape as full screen; on tablets next to the device list.
- Foldables: tabletop posture shows the chart at the top and the controls at
  the bottom.

<p>
  <img src="images/tablet.png" width="760" alt="Tablet: list and device detail side by side">
</p>

*Tablet in landscape: navigation rail, room list and device detail with chart
side by side.*
