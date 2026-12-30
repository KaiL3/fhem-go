# 8. Development setup

[← Overview](README.md)

What has to be installed on a Windows computer to build and test the app and
to start it in the emulator. On Linux and macOS the same applies with the
usual paths there.

The project itself installs nothing. On the first build, Gradle only
downloads libraries and its own distribution into the user cache (see
[8.6](#86-what-the-build-downloads-by-itself)).

## 8.1 Required

| No. | What | From | Where to (default) | Purpose |
|-----|------|------|--------------------|---------|
| 1 | **Android Studio**, current stable version (set up with 2026.2.3; the project uses AGP 9.5) | <https://developer.android.com/studio> | `C:\Program Files\Android\Android Studio` (freely selectable) | IDE, Gradle sync, emulator management. Contains a JDK (JetBrains Runtime, JDK 25 in 2026.2.3) under `…\Android Studio\jbr` – so no separate JDK is needed |
| 2 | **Android SDK** – components via *Tools → SDK Manager* in Android Studio | Google, via Android Studio | `%LOCALAPPDATA%\Android\Sdk` (freely selectable; the actual folder is shown at the top of the SDK Manager under *Android SDK Location*) | Compiling against Android 17 |
| 3 | **Git** | <https://git-scm.com/download/win> | `C:\Program Files\Git` | Version control; also brings a Perl (see [8.4](#84-fhem-test-instance)) |

Required SDK components (no. 2):

| Tab in the SDK Manager | Package | Note |
|------------------------|---------|------|
| SDK Platforms | **Android SDK Platform 37.2** (under Android 17, only visible with *Show Package Details*; not the entries with "beta" or "-ext") | `compileSdk` of the project. Since Android 17, platforms carry a minor version; Compose 1.13 needs at least 37.1 |
| SDK Tools | **Android SDK Build-Tools 36** | Used by AGP 9.5 |
| SDK Tools | **Android SDK Platform-Tools** | `adb` |
| SDK Tools | **Android Emulator** | Only for the emulator, see 8.2 |
| SDK Tools | *Optional:* **Android SDK Command-line Tools (latest)** | `sdkmanager` and `avdmanager` for the command line; not needed for the build |

An existing SDK can be reused: Android Studio only adds the missing packages
in the same folder. If something is missing at the first Gradle sync, Studio
offers to install it.

Gradle finds the SDK via `sdk.dir` in `local.properties` in the project
folder. Android Studio writes this file itself when the project is opened;
for command-line-only builds you create it by hand (colon and backslashes
escaped; the file does not belong in the repository):

```properties
sdk.dir=D\:\\Programme\\Android\\SDK
```

## 8.2 Emulator

| No. | What | From | Where to | Purpose |
|-----|------|------|----------|---------|
| 4 | **System image** *Google APIs Intel x86_64 Atom*, API 37 (on ARM computers the ARM 64 image) | Android Studio → *Device Manager → Create Virtual Device* | `<SDK>\system-images\…`, the virtual device under `%USERPROFILE%\.android\avd` | Emulator with current Android |
| 4a | *Optional:* a second system image with **API 33** | as no. 4 | `…\system-images\android-33\…` | Test on the minimum version (Android 13) |
| 5 | **Hardware acceleration:** Windows feature *Windows Hypervisor Platform* | *Turn Windows features on or off* (restart afterwards) | Part of Windows | Without acceleration the emulator is hardly usable |

Prerequisite for no. 5: virtualisation (Intel VT-x or AMD-V) is switched on
in the BIOS/UEFI. The Task Manager shows this under *Performance → CPU →
Virtualization*. If you cannot or do not want to use Hyper-V, install the
*Android Emulator hypervisor driver* via the SDK Manager instead of no. 5. The
former Intel driver HAXM is no longer supported.

## 8.3 Optional

| What | From | Where to | When useful |
|------|------|----------|-------------|
| **Own JDK 17 or newer** (e.g. Eclipse Temurin 21 or 25 LTS) | <https://adoptium.net> | `C:\Program Files\Eclipse Adoptium\jdk-…` | Only for builds without Android Studio, e.g. on a CI machine. Otherwise point `JAVA_HOME` to Studio's JBR |
| **Android smartphone** with developer options and USB or Wi-Fi debugging | – | – | Tests on real hardware (StrongBox, biometrics, performance) |
| **USB driver** of the manufacturer (for Pixel: *Google USB Driver* in the SDK Manager) | SDK Manager or manufacturer | `<SDK>\extras\google\usb_driver` | Only if `adb devices` does not find the device connected via USB. Wi-Fi debugging (Android 11 and newer) needs no driver |

## 8.4 FHEM test instance

Development needs a FHEM the app can talk to. The simplest is the demo from
`fhem-mirror` – it uses its own logs and its own configuration and leaves a
productive installation alone.

**Variant A – Perl from Git for Windows (nothing extra to install):**

```bash
# Git Bash
cd fhem-mirror/fhem
perl fhem.pl fhem.cfg.demo
```

- In the browser: <http://localhost:8083/fhem>
- In the emulator: `http://10.0.2.2:8083/fhem` (10.0.2.2 is the host
  computer). On Android 17 the app asks for access to nearby devices for
  this address, because it is in the local network; allow it. Alternatively,
  `adb reverse tcp:8083 tcp:8083` makes FHEM reachable in the emulator as
  `http://127.0.0.1:8083/fhem`, which needs no permission.
- Stop: enter `shutdown` in FHEMWEB's command line or press
  <kbd>Ctrl</kbd>+<kbd>C</kbd> in the terminal.

So far it has only been checked that Git's Perl 5.42 compiles `fhem.pl`
without errors (`perl -c`). Whether the demo runs completely with it is still
open.

> The demo configuration has no password and listens on all network
> interfaces (`8083` FHEMWEB, `7072` telnet). If the Windows firewall asks,
> allow access for *private* networks at most.

**Variant B – Strawberry Perl**, if variant A fails because of missing Perl
modules: <https://strawberryperl.com>, installed to `C:\Strawberry`. Then the
same commands in a normal command prompt.

**Variant C – an existing FHEM installation** (e.g. Raspberry Pi) with a
dedicated FHEMWEB instance for the app, as described in
[FHEM interface 2.9](02-fhem-interface.md#29-recommended-fhem-configuration).
This allows testing authentication, HTTPS and real devices.

WSL or Docker work as well, but are only worth it if they are already set up.

## 8.5 Disk space and hardware

| Item | Order of magnitude |
|------|--------------------|
| Android Studio | about 3 GB |
| SDK (platform, build tools, platform tools, emulator) | about 2–3 GB |
| System image plus virtual device | about 6–10 GB |
| Gradle cache (`%USERPROFILE%\.gradle`) | about 3–5 GB, grows over time |

Recommended: **at least 20 GB free on an SSD** and **16 GB RAM**. The Gradle
daemon is set to a 4 GB heap in `gradle.properties`; Android Studio and the
emulator come on top.

## 8.6 What the build downloads by itself

On the first build, Gradle downloads from the internet:

- the Gradle distribution 9.9.4 (about 150 MB) from `services.gradle.org`
  into `%USERPROFILE%\.gradle\wrapper\dists`; the wrapper checks the SHA-256
  checksum from `gradle-wrapper.properties`,
- all libraries and plugins from *Google Maven* and *Maven Central* into
  `%USERPROFILE%\.gradle\caches`.

There are no other sources. In particular, the build does not download a JDK
by itself (no toolchain resolution). Behind a proxy, the settings belong in
`%USERPROFILE%\.gradle\gradle.properties`, not in the project.

## 8.7 Checking that everything is there

In Git Bash (paths for a default installation):

```bash
STUDIO="/c/Program Files/Android/Android Studio"                 # or your own install location
"$STUDIO/jbr/bin/java" -version                                   # 17 or newer (2026.2.3: 25)
SDK="$LOCALAPPDATA/Android/Sdk"                                  # or the folder from the SDK Manager
ls "$SDK/platforms" "$SDK/build-tools"                            # android-37.2 and 36.0.0
ls "$SDK/licenses"                                                # android-sdk-license
"$SDK/platform-tools/adb" version
"$SDK/emulator/emulator" -accel-check                              # reports WHPX or AEHD
git --version
```

In the project folder (see also [building the app](../CONTRIBUTING.md#building-the-app)):

```bash
export JAVA_HOME="$STUDIO/jbr"
./gradlew --version          # Gradle 9.9.4
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew test               # unit tests of the JVM and Android modules
```

Checked on 2026-12-14 with Android Studio 2026.2.3 (JBR 25): `assembleDebug`
and `test` run without errors and warnings, all 14 unit tests pass. The first
build downloads all libraries and took a little over 4 minutes; later builds
are much shorter.

## 8.8 Versions

All versions are kept in one place in
[gradle/libs.versions.toml](../gradle/libs.versions.toml); Renovate proposes
updates. When a merged update changes a version in this table, update the
table as well. As of December 2026, matched to each other:

| Component | Version |
|-----------|---------|
| Gradle | 9.9.4 |
| Android Gradle Plugin | 9.5.3 (with built-in Kotlin, no `kotlin-android` plugin any more) |
| Kotlin / KSP | 2.5.0 / 2.3.16 |
| Compose BOM | 2026.12.00 (Compose 1.13, Material 3 1.5) |
| Hilt / Room | 2.61 / 2.8.5 |
| OkHttp (with Okio 3.18.1) | 5.5.1 |
| kotlinx.coroutines / kotlinx.serialization | 1.11.0 / 1.13.0 |
| Tests: JUnit Jupiter / Turbine / MockWebServer | 6.1.3 / 1.2.1 / 5.5.1 |
| Tests: Robolectric (database tests in `core:data` with room-testing at the Room version, Compose UI tests in `core:designsystem` with ui-test from the Compose BOM) | 4.18.1 |
| SDK | compileSdk 37.2, targetSdk 37 (Android 17), **minSdk 33 (Android 13)** |

compileSdk 37.2 is needed because Compose 1.13 requires at least platform
37.1. The minor version is set in `AndroidSdk.COMPILE_MINOR` in `build-logic`.

Best updated as a whole with Android Studio's *AGP Upgrade Assistant*. Kotlin
and the Compose compiler plugin must always have the same version.
