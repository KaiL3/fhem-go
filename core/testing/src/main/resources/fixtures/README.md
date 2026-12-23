# Test fixtures

Responses recorded read-only from a real FHEM installation in December 2026,
then anonymised. They are loaded with
`io.github.kail3.fhemgo.core.testing.Fixtures`.

| File | Content | Recorded with |
|------|---------|---------------|
| `jsonlist2-sample.json` | 18 devices, complete `jsonlist2` entries | `GET /fhem?cmd=jsonlist2&XHR=1` |
| `events-sample.txt` | 111 lines of the event stream, two minutes, 8 devices | `GET /fhem?XHR=1&inform=type=status;filter=.*;fmt=JSON` (long polling) |
| `events-initial-states.txt` | The state line of 10 devices, sent right after opening | as above with `filter=<devices>;since=1` |
| `self-signed.p12` | Self-signed EC certificate for `CN=fhem.example` with its key, password `fhem-test`; test material only, not recorded | `keytool -genkeypair -keyalg EC -storetype PKCS12 -validity 36500` |
| `user-ca.pem` | EC certificate of a test certificate authority `CN=FHEM Go Test CA` (basic constraints CA), as a user installs it for an own home PKI; its key was discarded | `keytool -genkeypair -ext bc:c`, then `-exportcert -rfc` |
| `user-ca-localhost.p12`, `user-ca-other-host.p12` | EC server keys with certificates issued by that CA and the chain up to it, for `localhost` and `127.0.0.1` or for `fhem.example` only; password `fhem-test` | `keytool -genkeypair`, `-certreq`, `-gencert -ext SAN=…` with the CA, `-importcert` of the reply |

## Anonymisation

- Device, room, group and alias names were renamed and translated into
  English (e.g. a German room name became `GF.LivingRoom`); `stateFormat`
  labels were translated the same way. Values written by modules themselves
  stay as they are (e.g. `absolut` in `CUL_HM` registers).
- HomeMatic addresses, serial numbers, IP and MAC addresses, Zigbee IDs,
  `FUUID`s, intertechno house codes and serial device paths were replaced by
  consistent placeholders (`1A0001`, `ABC0000001`, `192.0.2.x`,
  `02:00:00:…`).
- Readings and internals with credentials or network data (passwords, Wi-Fi
  names, raw radio telegrams, client connections) were removed; three devices
  keep only an allow-list of their readings (`myGoE`, `MQTT2_Fridge`,
  `MyObis`).
- In the event HTML, the body of inline SVG icons was removed; the opening
  `<svg …>` tag with `class` and `data-txt` is unchanged. Quotes and line
  breaks are escaped as FHEMWEB does it (`"`, `\u000a`).

## Cases covered

| Case | Device |
|------|--------|
| `PossibleSets` with a leading space, select via plain list, `textField` | `GF.Shutter.Office` (ROLLO) |
| `PossibleSets` with double spaces, commands without spec | `Socket3` (IT) |
| Command without a name (`:slider,0,1,100`) and `webCmd state` | `Radio_Volume` (dummy) |
| Colour sliders `CT` (mired and kelvin), `BRI`, `HUE`, colour picker `RGB` | `HUEDevice6`, `HUEDevice7` |
| `devStateIcon` in Perl form and the resulting state HTML | `HUEDevice*` |
| `devStateIcon` rules with colours, `cmdIcon` | `GF.Shutter.Office`, `myGoE` |
| `noArg` as an option inside a list, long value lists, rooms with `hidden` | `HM_1A0004_Clima`, `GF.LivingRoom.Heating.Clima` |
| `eventMap`, `webCmd` with arguments, `webCmdLabel`, `widgetOverride` | `GF.Heating.HotWater.Pump` |
| Multi-line `STATE` (`\n`) | `myGoE` |
| HTML in `STATE` (`<br>`), `webCmd` consisting of `:` only | `MQTT2_Fridge`, `MyObis` |
| Reading names with dots, reading names ending in `_ts` | `MyObis`, `MQTT2_Fridge` |
| No set commands at all, several rooms | `Outdoor.Temperature`, `Weather.Town` |
| Unreachable device | `HUEDevice4` |
| FHEMWEB instance | `WEB` |
