# Security policy

FHEM Go stores passwords for FHEM and sends commands to a home automation
system, so security problems matter. How the app protects credentials,
connections and backups is described in
[docs/04-security.md](docs/04-security.md).

## Supported versions

Fixes go into the next release. Only the latest release and the latest beta
on the [releases page](https://github.com/KaiL3/fhem-go/releases) are
supported; please check that the problem still occurs there.

## Reporting a vulnerability

Please **do not open a public issue**. Report it privately with
[*Report a vulnerability*](https://github.com/KaiL3/fhem-go/security/advisories/new)
in the repository's Security tab. Describe:

- what an attacker can do, and under which conditions (for example only in
  the same network, only with access to the unlocked phone);
- how to reproduce it, with the app version and the Android version;
- leave out real passwords, addresses and device names of your installation.

FHEM Go is a spare-time project; reports are answered as soon as possible.
Once a fix is released, the advisory is published, naming the reporter if
they wish.

## Not in scope

Vulnerabilities in FHEM or FHEMWEB themselves belong to the FHEM project
([fhem.de](https://fhem.de)). Recommendations for a safe FHEM setup are in
[security 4.8](docs/04-security.md#48-hardening-fhem).
