# Mockups

[← UI/UX design](../05-ui-ux.md)

Static HTML/CSS mockups in the style of Material 3 Expressive. They only
illustrate the concept and are **not app code**: the app itself is built with
Jetpack Compose. The data is made up (chart curves from a random generator
with a fixed seed).

| File | Contents | Image |
|------|----------|-------|
| `mockup.css` | Colour tokens (light/dark, seed `#006a60`), chart palette, all components | – |
| `mockup.js` | Icons, sample data, line/sparkline/circular slider drawing as SVG | – |
| `dashboard.html` | Favourite dashboard; `?theme=dark`, `?sheet=instances` | `dashboard-light.png`, `dashboard-dark.png`, `instance-switcher.png` |
| `room.html` | Room view with groups | `room.png` |
| `device.html` | Device detail of a dimmer | `device-detail.png` |
| `thermostat.html` | Device detail of a thermostat | `thermostat.png` |
| `chart.html` | Chart with two stacked panels; `?theme=dark` | `chart.png`, `chart-dark.png` |
| `events.html` | Event monitor | `event-monitor.png` |
| `setup.html` | Setup wizard; `?dialog=cert` | `setup-wizard.png`, `certificate-dialog.png` |
| `tablet.html` | Tablet in landscape (list-detail) | `tablet.png` |
| `sliders.html` | Overview of the slider variants | `sliders.png` |
| `fhem-config.html` | FHEM attributes (`webCmd`, `devStateIcon` …) and how they appear in the app | `fhem-config.png` |
| `icon.html` | Store icon: the launcher icon (`app/src/main/res/drawable/ic_launcher_foreground.xml`) as a full square | `fastlane/metadata/android/en-US/images/icon.png` (512 × 512) |

Every page can be opened directly in the browser.

## Regenerating the images

`render.ps1` renders all pages with a Chromium browser (Chrome, Edge or Brave)
in headless mode into `../images/` – at double pixel density and with a
transparent background. The store icon goes to the fastlane metadata instead;
render it again whenever the launcher icon changes:

```powershell
.\render.ps1                                   # all images
.\render.ps1 -Only chart.png,chart-dark.png    # selected ones only
.\render.ps1 -Only icon.png                    # the store icon
.\render.ps1 -Browser "C:\path\to\chrome.exe"  # specify the browser explicitly
```

Alternatively, the browser is set via the environment variable
`MOCKUP_BROWSER`. If running scripts is blocked,
`powershell -ExecutionPolicy Bypass -File render.ps1` helps.
