<!-- Pull requests go to `develop`. The rules are in AGENTS.md, the way in is CONTRIBUTING.md. -->

## What and why

<!-- What does this change, and why? Name the issue, e.g. "Fixes #12", and the requirement ID if there is one. -->

## How it was tested

<!-- Tests added or run; for a change in the UI: tried on a device or an emulator? Screenshots help. -->

## Checklist

- [ ] `./gradlew test lintDebug assembleDebug` passes without new lint findings.
- [ ] New behaviour is covered by tests; a bug fix comes with a test that fails without it.
- [ ] The documentation is updated (see the table in AGENTS.md).
- [ ] Identifiers, comments and docs are in English; new UI strings exist in `values/` and `values-de/`.
- [ ] No private data, no secrets, no new library without the maintainer's approval, no code from FHEM.
- [ ] I agree that this contribution is published under GPL-3.0-or-later.
