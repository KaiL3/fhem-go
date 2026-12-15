# 6. Charts

[← Overview](README.md)

## 6.1 Goal

FHEM users have already created their charts as **SVG devices** with `.gplot`
definitions. The app shows exactly these charts – but **rendered natively**
instead of as an image: with touch zoom, crosshair, dark mode and Material
colours. The user does not have to create anything new.

<p>
  <img src="images/chart.png" width="260" alt="Chart, light">
  <img src="images/chart-dark.png" width="260" alt="Chart, dark">
</p>

*Mockup: `temp4hum4.gplot` with two y axes, drawn with the option "Chart
axes in separate panels" as two stacked panels with a shared time axis;
crosshair at 19:40. By default the second axis is on the right of one chart,
as in FHEM.*

```mermaid
flowchart LR
  A["jsonlist2 TYPE=SVG"] --> B["PlotDefinition<br/>(LOGDEVICE, GPLOTFILE,<br/>LOGFILE, attributes)"]
  B --> C["GET /fhem/gplot/GPLOTFILE.gplot"]
  C --> D[GplotParser]
  D --> E["Compute time range<br/>(PlotRangeCalculator)"]
  E --> F["get LOGDEVICE LOGFILE - from to spec…"]
  F --> G[LogDataParser]
  G --> H["Reduction (M4)"]
  H --> I["FhemChart<br/>(Compose Canvas)"]
  D -. not supported .-> J["Fallback: SVG_showLog<br/>as image"]
```

## 6.2 Finding and assigning plots

- `jsonlist2 TYPE=SVG` returns all plots with the internals `LOGDEVICE`,
  `GPLOTFILE`, `LOGFILE` (from `define <name> SVG <logdev>:<gplot>:<logfile>`)
  and the attributes `room`, `group`, `alias`, `title`, `label`,
  `fixedrange`, `fixedoffset`, `startDate`, `plotReplace`, `plotfunction`,
  `endPlotNow`, `endPlotToday`, `plotWeekStartDay`, `nrAxis`.
- **List view "Charts":** grouped by `room`, name = display name
  (`alias_<room>` › `alias` › device name,
  [2.8.6](02-fhem-interface.md#286-display-name-sorting-and-room-icons)), as
  in the chart section of a room. The title bar of a chart shows `alias` or
  the device name.
  Visible entries lazily load a small preview of the day (sparkline).
- **Assignment to devices** (for the device detail): from the data source
  lines of the `.gplot` file:
  - DbLog: `#DbLog <device>:<reading>:…` names the device directly.
  - FileLog: `#FileLog 4:<regex>:…` – the regex is tested against
    `<device> <reading>:` of all known devices (this is what the log lines
    look like: `YYYY-MM-DD_HH:MM:SS <device> <reading>: <value>`).
  - The result is cached per plot.

## 6.3 Loading and parsing the `.gplot` file

### Loading

- `GET /<webname>/gplot/<GPLOTFILE>.gplot` – FHEMWEB serves readable files
  from `www/gplot` statically (`FW_answerCall` → `FW_serveSpecial`).
- If the file is missing, FHEM uses `template.gplot`; so does the app.
- Cache in `plot_definition_cache`; invalid on `global-MODIFIED <svg>`, after
  24 hours or via pull-to-refresh. (Whether saving in the FHEM plot editor
  produces an event has not been checked – hence the time limit.)
  **Version 0.1.0:** the definitions are cached in memory for 10 minutes
  per instance; the Room table follows with the live updates (CHT-06).

### Structure (example `temp4hum4.gplot`)

```
set terminal png transparent size <SIZE> crop
set output '<OUT>.png'
set xdata time
set timefmt "%Y-%m-%d_%H:%M:%S"
set title '<L1>'
set ytics nomirror
set y2tics
set grid xtics y2tics
set y2label "Temperature in C"
set ylabel "Humidity (%)"

#FileLog 4:temperature:10:
#FileLog 4:humidity:50:

plot \
  "< egrep 'temperature' <IN>" using 1:4 axes x1y2 title 'Measured temperature' with lines,\
  "< egrep 'humidity' <IN>"    using 1:4 axes x1y1 title 'Humidity (%)' with lines
```

### Parser rules (analogous to `SVG_readgplotfile`)

1. Strip `\r` from lines; replace placeholders from `plotReplace` (`%KEY%`
   and `<KEY>`; simple values only, Perl expressions `{…}` are not evaluated
   → fallback, see 6.7).
2. **Data sources:** lines `#<type or device> <spec>`:
   - If `<type>` is the type of the `LOGDEVICE` (e.g. `FileLog`, `DbLog`),
     the source is the `LOGDEVICE`.
   - If it is the name of an existing device, that device is the source.
   - Several specs of the same source are combined into one request; their
     order determines the assignment to the lines.
   - `<SPECn>` is replaced from the attribute `plotfunction` (deprecated, but
     supported).
3. **Plot statement:** from the line starting with `plot` to the end; lines
   separated by `,` (continuations with `\`). The n-th line belongs to the
   n-th data source spec.
4. **Per line**, the parser reads: `axes x1y1|x1y2` (determines the axis,
   see 6.5), `title '…'`, `ls <class>`, `lw <width>`, `with <type>`.
5. **Global settings:**

| Statement | Use |
|-----------|-----|
| `set title '…'` | Chart title; `<L1>`… from the attribute `label` (separated by `::`) |
| `set ylabel` / `set y2label` | Title of the respective axis; the unit is extracted for the value display ("Temperature in C" → °C, if recognisable) |
| `set yrange [min:max]` / `set y2range` | Fixed limits of the respective axis, an empty side = automatic |
| `set ytics` / `set y2tics` | Show the axis's scale; lists such as `("off" 0, "on" 1)` become text labels |
| `set grid …` | Grid lines of the named axes; in a chart with two axes only those of the first axis that asks for them, because the two scales do not line up |
| `set terminal`, `set output`, `set xdata`, `set timefmt`, `set readonly` | ignored |

### Title and label

In FHEM, `title` and `label` of the SVG device are **Perl expressions**
(`AnalyzeCommand(undef, "{ $title }")`), typically:

```
attr SVG_Climate title "Living room: $data{currval1} °C (min $data{min1}, max $data{max1})"
```

The app supports the common form: a quoted string with `$data{<key><n>}`
variables. It computes `min`, `max`, `avg`, `sum`, `cnt`, `currval`,
`currdate`, `firstval`, `firstdate`, `mindate`, `maxdate` as well as
`minAll`/`maxAll` itself from the loaded data. Everything else (function
calls, `ReadingsVal(…)`) is not evaluated; then the `alias` or the device
name appears as the title.

## 6.4 Retrieving data

### Time range

`PlotRangeCalculator` reproduces `SVG_calcOffsets` (pure Kotlin function,
unit tests with reference values produced by FHEM):

| Zoom | Time range (without `endPlotNow`) | With `endPlotNow` |
|------|-----------------------------------|-------------------|
| `hour` / `<n>hour` | full hour(s) | rolling up to now (5-minute grid) |
| `qday` | 6-hour block (0–6, 6–12, …) | rolling 6 h |
| `day` / `<n>day` | calendar day(s) 00:00–23:59:59 | rolling 24 h |
| `week` | calendar week from `plotWeekStartDay` (0 = Sunday) | up to today (`endPlotToday`) |
| `month` | calendar month | up to today (`endPlotToday`) |
| `year` / `<n>year` | calendar year(s) | up to today (`endPlotToday`) |

- Initial zoom: `fixedrange` of the SVG device (also with an offset, e.g.
  `day -1`, or as a fixed date), otherwise `day`.
- `fixedoffset` and `startDate` are taken into account;
  `endPlotNow`/`endPlotToday` can be set on the SVG device or on the FHEMWEB
  instance.
- Paging changes the offset (−1/+1), like the arrows in FHEMWEB.

### Request

Like `SVG_getData`, one command per data source:

```
get <source> <file> - <from> <to> <spec1> <spec2> …
```

- `<from>`/`<to>` in the format `YYYY-MM-DD_HH:MM:SS`.
- `<file>` = `LOGFILE` of the SVG device if the source is the `LOGDEVICE` or
  a DbLog (for FileLog usually `CURRENT`, for DbLog `HISTORY`), otherwise
  `CURRENT`.
- `-` as the output file returns the data in the response.
- Sent via POST like every command ([2.7](02-fhem-interface.md#27-sending-commands));
  parallel requests for different sources.

### Parsing the response (`LogDataParser`)

```
2026-12-14_00:04:12 21.3
2026-12-14_00:19:12 21.2
…
#4:temperature:10:
2026-12-14_00:04:12 48
…
#4:humidity:50:
```

- Value lines `<timestamp> <value>`; a line `#<spec>` terminates the series.
- Non-numeric values are skipped (FHEM already does conversions via the
  spec's `fn` field).
- The parser reads the response as a stream; year views can have many tens of
  thousands of points.
- Timestamps are the local time of the FHEM server. By default the app
  assumes that server and phone are in the same time zone; a different server
  time zone can be set per instance.

### Loading and caching

- Requests can be cancelled (a zoom change cancels running requests).
- Progress indicator for requests taking longer than 500 ms (Material 3
  loading indicator).
- In-memory cache (LRU) per plot and time range; completed past time ranges
  stay valid for the session, the current time range is refreshed on events
  (6.6).

## 6.5 Rendering

### Line types

| gnuplot `with` | Rendering in `FhemChart` |
|----------------|--------------------------|
| `lines` | Polyline |
| `cubic`, `quadratic`, `quadraticSmooth` | Smoothed polyline (monotone cubic interpolation, so that no overshoots occur) |
| `steps` | Steps: the value applies until the next point |
| `fsteps` | Steps: the value applies from the previous point |
| `histeps` | Steps changing halfway between two points |
| `bars`, `ibars` | Bars (width from the time grid) |
| `needles` | Thin vertical strokes |
| `points[:shape[:size]]` | Points |
| `horizontalLineFrom`, `horizontalLineTo` | Horizontal line segments |

### Colours and styles

| `ls` class (from `svg_style.css`) | Rendering |
|-----------------------------------|-----------|
| `l0` … `l7` | Colour 1–8 of the chart palette (fixed order) |
| `l8` | Neutral grey ("other") |
| `l<n>dot` | Dashed in colour n |
| `l<n>fill` | Area below the line in the line colour with 10 % opacity |
| `l<n>fill_stripe`, `l<n>fill_gyr` | Area like `l<n>fill` (stripes and traffic light colours are not reproduced) |
| `lw <n>` | Line width in dp (default 2 dp) |

The chart palette is **fixed** and not derived from Dynamic Color: colours
derived from a wallpaper can be confusingly similar for people with colour
vision deficiencies. The eight colours have been checked for distinctness
(also for red-green deficiency) and for contrast against the chart area –
stepped separately for each mode:

| Slot | FHEM | Hue | Light | Dark |
|------|------|-----|-------|------|
| 1 | `l0` | Blue | `#257de0` | `#338ced` |
| 2 | `l1` | Orange | `#f47230` | `#e76624` |
| 3 | `l2` | Aqua | `#00b894` | `#00a888` |
| 4 | `l3` | Yellow | `#f2a600` | `#d28e05` |
| 5 | `l4` | Magenta | `#ee7fac` | `#e24d8b` |
| 6 | `l5` | Green | `#008a17` | `#0aac23` |
| 7 | `l6` | Violet | `#6a4ce2` | `#9887ef` |
| 8 | `l7` | Red | `#ec4647` | `#eb6263` |

- The assignment follows the line, not its position: if a line is hidden, the
  others keep their colour.
- Colour is never the only feature: legend with names, values in the text
  colour. Legend, table and crosshair values show a short sample of the line
  instead of a colour dot: dotted, thick, filled, points or bars as drawn.
  FHEM files often give two lines the same colour (`l0` and `l0dot`); the
  sample keeps them apart. Some light tones (e.g. yellow, aqua) do not reach full contrast
  against the area in light mode; legend, value display and table view cover
  this.
- The colours of the FHEM classes (`l0` = red in `svg_style.css`) are
  deliberately not taken over, because FHEM's order puts red and green right
  next to each other.

### Axes

- X axis: time with an adaptive grid (hour → 10 min, day → 3 h, week →
  weekdays, month → days, year → months); dates in the device language.
- **Two y axes as in FHEM (default):** if the definition uses `x1y1` and
  `x1y2`, `y1` is drawn on the left and `y2` on the right of one chart. Each
  axis keeps its title and its crosshair values on its own side of the
  header. A definition with only one axis (also only `y2`) has its scale on
  the left.
- **Option "Chart axes in separate panels"** (settings, display): **one
  stacked panel per axis**, each with its own title and unit, but with the
  same time axis and a shared crosshair. Two scales in one picture suggest
  relationships (crossings, distances) that only result from the choice of
  scales: with `yrange [-10:30]` on the left and `y2range [10:60]` on the
  right, an outside temperature of 8 °C is drawn at the height of 32.5 °C.
  The option avoids this; it is off by default because FHEM users know the
  shared chart.
- Further axes (`y3` …) always get a panel of their own.
- Height per panel at least 120 dp, in landscape divided by their number.
- The right gutter depends on the definition, not on the visible lines:
  hiding all lines of one axis does not move the time axis.
- Automatic "nice" division (1-2-5 grid) unless a `yrange` is set.
- Grid lines as hairlines (1 px, `outlineVariant` with 30 % opacity); axis
  labels in the text colour, never in a line colour.

### Data reduction

- Before drawing, every series is reduced per pixel column to its first,
  lowest, highest and last point (**M4**). Unlike LTTB, which the concept
  first planned, this keeps every peak and every step exact and needs no
  allocation per point, so it can run on every frame while zooming or
  panning; it works on the original arrays of the visible range.
- Points that fall into the same pixel column are therefore never drawn
  twice; tens of thousands of points stay smooth.

## 6.6 Interaction

| Gesture | Effect |
|---------|--------|
| One-finger drag (horizontal) | Crosshair: vertical line through all panels; the values are shown in the header above the chart, on the side of their axis, the time as a marker on the time axis (nothing lies under the finger); light tick when snapping to data points |
| Two fingers (pinch) | Zoom on the time axis (within the loaded data) |
| Two-finger drag | Pan within the zoomed range |
| Double tap | Reset zoom |
| Swipe at the edge / arrows | Previous/next time range (loads more data) |
| Time range chips | Hour, 6 h, day, week, month, year |
| Tap on the legend | Show/hide a line; long press shows only this line |

- Below the chart: min, max, average and current value per visible line.
- Full screen in landscape; on tablets next to the device.
- Accessibility: the chart has a text summary ("Temperature today between 20.8
  and 22.9 degrees, currently 21.4") and an optional table view of the
  values.

### Live updates

- If the end of the time range is in the future (current time range) and an
  event arrives that matches a line, the plot is reloaded with throttling (at
  most every 30 s, only while visible) – corresponding to `longpollSVG` in
  FHEMWEB.
- "Matches" means: the DbLog spec names `<device>:<reading>`; the FileLog
  regex matches the synthetic log line `<device> <reading>: <value>`.
- Later extension: append the new point directly instead of reloading.

## 6.7 Limits and fallback

**Version 0.1.0** has no fallback yet (CHT-07, phase 2): a plot that cannot
be rendered natively shows the reason instead, e.g. an unknown data source.

Not rendered natively are:

- Perl expressions in `plotReplace` or `fixedrange` (except simple values),
- unknown data source types (modules with their own `get` format),
- gnuplot features beyond the table above.

In these cases the app shows the SVG rendered by FHEM:

```
GET /<webname>/SVG_showLog?dev=<svg>&logdev=<LOGDEVICE>&gplotfile=<GPLOTFILE>
    &logfile=<LOGFILE>&pos=zoom=<zoom>;off=<offset>
```

- Displayed with an SVG renderer **without script execution** (Coil SVG), not
  in a WebView. Zoom chips and paging keep working via `pos`.
- A small note "Simplified view" explains why interaction is missing.

## 6.8 Ad-hoc charts (later)

For every numeric reading in the device detail: "Show history", if a log
source contains it:

- DbLog: `get <dblog> HISTORY - <from> <to> <device>:<reading>::`
- FileLog: a FileLog whose regex (`DEF`) matches `<device>:<reading>` →
  `get <filelog> CURRENT - <from> <to> 4:<device>.<reading>\x3a::`

The app creates a temporary plot definition for this; it can be saved as a
dashboard tile.
