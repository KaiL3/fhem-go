# 9. Maintenance and releases

[← Overview](README.md)

How the repository is run: branches, continuous integration, the release
build and the releases on GitHub. It is written for the maintainer; how to
contribute is in [CONTRIBUTING.md](../CONTRIBUTING.md), the reasons behind
the build and CI setup are in
[architecture 3.14](03-architecture.md#314-build-and-ci).

## 9.1 Branches

| Branch | Purpose |
|--------|---------|
| `develop` | All development: features, fixes, documentation and Renovate's updates. Default branch on GitHub; pull requests go here. |
| `main` | The released state only. It receives `develop` through a pull request when a release is made; the release is tagged on `main` (`v0.1.0` …). |

Nobody commits to `main` directly. A CI check rejects pull requests into
`main` that do not come from `develop` of this repository. Merge them with a
**merge commit**, never squash or rebase: otherwise `main` and `develop`
drift apart and the next release pull request shows old commits again.

## 9.2 Continuous integration

GitHub Actions build every push to `develop` and `main` and every pull
request: unit tests, lint, debug and release build, plus a check of the links
in the documentation. Renovate opens weekly pull requests against `develop`
for new versions of libraries, plugins, the Gradle wrapper, actions and runner
images. Details in
[architecture 3.14](03-architecture.md#314-build-and-ci).

Setting up the repository on GitHub:

1. Push `main` and `develop`, then make `develop` the default branch
   (*Settings → General → Default branch*): pull requests target it, and
   Renovate reads its configuration there.
2. Install the GitHub app [Mend Renovate](https://github.com/apps/renovate)
   for the repository; it reads `.github/renovate.json5` and only works on
   `develop`.
3. In the repository's security settings (*Settings*, section *Security*),
   switch on the dependency graph and Dependabot alerts (public repositories
   have the graph already). Dependabot version updates stay off, Renovate
   does them. Secret scanning with push protection is on. Code scanning:
   CodeQL in the default setup with the language *GitHub Actions* only,
   which checks the workflows, e.g. for script injection and permissions
   that are too wide. *Java/Kotlin* stays off: CodeQL supports Kotlin
   only up to 2.4 while the project uses 2.5 (December 2026), with
   Renovate Kotlin is usually newer than what CodeQL supports, and Kotlin
   needs a build of its own in an advanced setup. Android Lint covers
   part of the Android checks.
4. Protect the branches with rulesets (*Settings → Rules → Rulesets*):
   - `main`: pull request required, merge method *merge commit* only,
     required status checks `Branch policy`, `Build, test, lint` and
     `Documentation links`, no force push, no deletion.
   - `develop`: no force push, no deletion.

## 9.3 Release build and signing

```
gradlew.bat assembleRelease    # app/build/outputs/apk/release/
```

The release build is shrunk with R8. It is signed if `keystore.properties`
exists in the project root (ignored by git):

```
storeFile=<absolute path to the key store>
storePassword=…
keyAlias=…
keyPassword=…
```

Without the file the APK stays unsigned, which is what F-Droid builds. Keep
the key store and its password outside the repository and back them up: an
installed release can only be updated with an APK signed by the same key.

## 9.4 Releases

The workflow `release.yml` builds, signs and publishes a GitHub release when a
version tag is pushed. F-Droid will later build the final tags itself from
the source code; betas are only published on GitHub.

| Tag | Lies on | GitHub release |
|-----|---------|----------------|
| `vX.Y.Z-beta.N`, e.g. `v0.2.0-beta.1` | `develop` | pre-release |
| `vX.Y.Z`, e.g. `v0.2.0` | `main` | release, marked as the latest |

**Beta:**

1. On `develop`: set `versionName` in `app/build.gradle.kts` to the beta
   version (`0.2.0-beta.1`), raise `versionCode` by 1, add
   `changelogs/<versionCode>.txt` in `fastlane/metadata/android/en-US/` and
   `de-DE/` ([format](#changelogs)). Commit and push.
2. Tag and push the tag:
   `git tag -a v0.2.0-beta.1 -m "FHEM Go 0.2.0-beta.1"`,
   `git push origin v0.2.0-beta.1`.
3. Approve the run in *Actions* (environment `release`).

**Final release:**

1. On `develop`: `versionName` `0.2.0`, `versionCode` + 1, changelogs as
   above. Commit and push.
2. Pull request `develop` → `main`, merged with a merge commit.
3. Tag the merge commit on `main`: `git switch main`, `git pull`,
   `git tag -a v0.2.0 -m "FHEM Go 0.2.0"`, `git push origin v0.2.0`.
4. Approve the run in *Actions*.

### Changelogs

F-Droid shows `changelogs/<versionCode>.txt` as plain text of at most
500 bytes, and the release workflow turns both languages into the release
notes. So that users see at a glance what is new and what was fixed, a
changelog consists of sections in this order; each is optional, none is
empty:

| `en-US` | `de-DE` | For |
|---------|---------|-----|
| `Important:` | `Wichtig:` | what users have to do or know, e.g. before the next update |
| `New:` | `Neu:` | new features |
| `Improved:` | `Verbessert:` | changes to existing features |
| `Fixed:` | `Behoben:` | bug fixes |

Each item is one line starting with `- `; an empty line separates the
sections:

```text
New:
- Export and import of the configuration (Settings).

Fixed:
- The welcome screen scrolls in landscape.
```

`.github/scripts/changelog.sh` checks this format, for example
`bash .github/scripts/changelog.sh check en-US < fastlane/metadata/android/en-US/changelogs/4.txt`,
and writes the release notes, in which the section lines become headings.
The changelogs up to `versionCode` 3 are still prose.

### Release workflow

Before anything is built, `.github/scripts/check-release.sh` checks the tag:
its format, the branch it lies on, `versionName` equal to the tag,
`versionCode` higher than in every earlier release (otherwise Android refuses
the update) and the changelogs in both languages with their format. It can
be run locally before pushing a tag:
`bash .github/scripts/check-release.sh v0.2.0`. The
workflow then runs the unit tests and the signed release build without any
Gradle cache, compares the signing certificate with the expected one and
publishes the APK with its SHA-256 checksum; the changelogs become the
release notes ([Changelogs](#changelogs)). Beta testers can install and update the app from the GitHub
releases with [Obtainium](https://github.com/ImranR98/Obtainium) (with
pre-releases switched on).

Setting up once on GitHub:

1. *Settings → Environments → New environment* `release`:
   - *Required reviewers:* the maintainer, so that every release needs an
     approval.
   - *Deployment branches and tags:* selected tags only, pattern `v*`.
   - Secrets `RELEASE_KEYSTORE_BASE64` (the key store, Base64-encoded),
     `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
   - Variable `RELEASE_CERT_SHA256`: the SHA-256 fingerprint of the signing
     certificate (`keytool -list -v -keystore …` or
     `apksigner verify --print-certs …`); colons are allowed.

   With the GitHub CLI in Git Bash, the key store does not pass through the
   clipboard and the passwords are asked for interactively:

   ```bash
   base64 -w0 /path/to/release.jks | gh secret set RELEASE_KEYSTORE_BASE64 --env release
   gh secret set RELEASE_STORE_PASSWORD --env release
   gh secret set RELEASE_KEY_ALIAS --env release
   gh secret set RELEASE_KEY_PASSWORD --env release
   gh variable set RELEASE_CERT_SHA256 --env release --body "<fingerprint>"
   ```
2. *Settings → Rules → Rulesets → New tag ruleset* for `v*`: restrict
   creation, update and deletion, with only the maintainer allowed to
   bypass.
