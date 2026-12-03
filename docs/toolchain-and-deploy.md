# Toolchain and Control Hub deployment

See [README](../README.md) for current deploy commands and hardware map activation.
The dashboard uses TCP port 8686. Press STOP on the Driver Station before installing
to free camera USB bandwidth.

## Repo modifications vs. stock SDK

- `build.common.gradle` sets `compileSdk 34` for Pedro's AndroidX dependencies.
- `build.dependencies.gradle` adds `com.pedropathing:revhub:3.0.1`.
- `TeamCode/build.gradle` includes the dashboard assets and generates settings and
  gamepad metadata. It enables `com.pedropathing:tuning:1.0.1` and `src/tuning/java`
  only for builds with `-Ptuning`.
- TeamCode uses Java 8 language features. For Gradle, use a compatible JDK starting
  at 17. The wrapper uses Gradle 9.1.0.

## Setup and support notes

The blocks below retain prior setup and troubleshooting results. Use the current
commands in the agent guide and README when following those procedures.

## Toolchain layout

The paths and JDK pin below describe the original Linux setup.

| Thing | Path |
|---|---|
| JDK 17 | `/usr/lib/jvm/java-17-openjdk` |
| Android SDK | `~/Android/Sdk` (platforms 30 + 34, build-tools 35, platform-tools) |
| FTC repo | `~/ftc/FtcRobotController` (branch `main`, forked from tag `v11.2`) |
| Env script | `~/ftc/env.fish` |
| Config backups | `~/ftc/backups/<timestamp>-controlhub/` |

System default `java` is **JDK 26** and is deliberately left alone. JDK 17 is scoped to the
build via `env.fish` — the FTC/AGP toolchain will not build on 26.

```fish
source ~/ftc/env.fish
cd ~/ftc/FtcRobotController
./gradlew :TeamCode:assembleDebug
```

---

## Daily workflow

Team code lives **only** here:
```
~/ftc/FtcRobotController/TeamCode/src/main/java/org/firstinspires/ftc/teamcode/
```
(The sibling `FtcRobotController/` module is the stock SDK — don't edit. Unrelated to the
legacy OnBotJava sources in `/sdcard/FIRST/java` on the hub.)

```fish
cd ~/ftc/FtcRobotController        # required — bare ./gradlew from ~/ftc fails
./gradlew :TeamCode:assembleDebug  # compile only
./gradlew :TeamCode:installDebug   # compile + push (Control Hub on USB)
adb forward tcp:8686 tcp:8686      # reapply after every install
```

**No `source env.fish` needed.** Gradle self-configures from two untracked files:

| File | Provides |
|---|---|
| `~/.gradle/gradle.properties` | `org.gradle.java.home` → JDK 17 (default is JDK 26, which fails) |
| `FtcRobotController/local.properties` | `sdk.dir` → Android SDK (also where AGP finds `adb`) |

Verified with `env -i HOME=... PATH=/usr/bin:/bin ./gradlew :TeamCode:assembleDebug` — builds
with zero environment variables.

`~/.gradle/gradle.properties` is user-global, so it pins **every** Gradle project to JDK 17.
Fine today (no other Gradle projects). If one later needs a different JDK, drop that line and
set it per-project instead.

`env.fish` is now optional — source it only to get `sdkmanager`/`avdmanager`/JDK 17 on PATH.

## Deploying to the Control Hub

### macOS Wi-Fi deploy helper (2026-09-12)

Run `./deploy` from the repository root. Private Wi-Fi configuration lives
outside Git in `~/.config/ftc/deploy-wifi.json`, mode 600. Never copy credentials or
personal network names into tracked files. The helper does not access Keychain.
`--check` validates setup without switching. When macOS hides the SSID, the
configured return network is used. Missing passwords are requested with hidden
input and saved to that file; an empty password marks an open network. `-r`
selects and remembers the robot Wi-Fi; `-c` selects and remembers the network to
come back to. With neither flag, both remembered
networks are used. Known names match case-insensitively with spaces and punctuation
ignored. `-h`/`--help` shows usage.

Live testing confirmed that supplying passwords explicitly fixed networksetup's
-3900 join failures. An ADB disconnect failure when no transport existed is now
nonfatal. The complete build, Wi-Fi switch, offline install, and return cycle
passed using credentials in memory; the private-file configuration is a later
change. Tests simulate cleanup after success, failure, timeout, and interruption.

USB on this personal Mac works through a dock's USB-A connection to the Control
Hub's USB-C port; the user confirmed an Android Studio deployment. Direct USB-C
failed to enumerate. Its cause is unconfirmed. The SDK's ADB 37.0.1 server is now
in use.

```fish
adb devices                              # confirm hub is on USB
./gradlew :TeamCode:installDebug
```

### Linux Wi-Fi deploy helper (`deploy-linux`, 2026-10-11)

Counterpart to the macOS `deploy` for this CachyOS box. Uses NetworkManager: `nmcli connection
up <saved connection>` to join the robot and to return, so it never touches a Wi-Fi password —
the robot network must be saved once via the Wi-Fi menu. Same flags as the Mac script (`-r`,
`-c`, `--stay`, `-m/--hardware-map`, `--map-only`, `--check`; `./update-hardware-map` runs
the right one with `--map-only`: push XML, `am force-stop` + relaunch the RC app, no build), same build-first ordering, same restore-in-`finally` with Ctrl+C
ignored during restore, same adb kill-server escalation. Prefers the SDK's adb from
`local.properties`. Tests: `tests/test_deploy_linux.py`.

**Do not run it from an agent session on this machine** — joining the robot network drops the
agent's internet mid-run.

### Deploying over Wi-Fi instead of USB

`persist.adb.tcp.port = 5555` is already set on our Control Hub, so adb-over-TCP is on
permanently and survives reboots — no `adb tcpip` step. The hub is its own AP at
**192.168.43.1**.

```fish
adb connect 192.168.43.1:5555
./gradlew --offline :TeamCode:installDebug
# dashboard: http://192.168.43.1:8686   (no adb forward needed on this network)
```

**`--offline` is mandatory here.** The robot network has no internet, and Gradle will otherwise stall
reaching Maven Central. Verified working — the build only needs the network to *download*
dependencies, and everything is already in `~/.gradle/caches`. Corollary: a new machine, or a
dependency version bump, must sync once on real internet first or `--offline` fails with "no
cached version". Android Studio's Run button does **not** pass `--offline`; toggle it in the
Gradle tool window or sync hangs.

**Multiple devices.** With both hubs on USB — and again if a Wi-Fi connection is added on top
— Gradle refuses to pick one. Name it:

```fish
ANDROID_SERIAL=CONTROL_HUB_SERIAL ./gradlew :TeamCode:installDebug   # Control Hub over USB
ANDROID_SERIAL=192.168.43.1:5555 ./gradlew --offline :TeamCode:installDebug
```

This also matters for plain adb commands: `adb -s CONTROL_HUB_SERIAL logcat` etc., or you may
be talking to the Driver Hub by mistake.

### Deploy troubleshooting (all hit 2026-09-12)

**adb over Wi-Fi wedges as `offline`.** `adb connect` then reports "already connected" and
no-ops, so it never re-handshakes and stays offline forever. `adb disconnect` alone does not
clear it — verified. Recovery, in order:

```fish
adb disconnect 192.168.43.1:5555
adb kill-server && adb start-server
adb connect 192.168.43.1:5555
```

If still offline, **power-cycle the Control Hub**. "Restart Robot" on the DS restarts only the
app, not adbd. Cause here was switching transports without a clean disconnect, leaving adbd
holding a dead session.

**`--offline` needs a real BUILD first, not a Gradle sync.** A sync resolves enough to
configure the project; it does not download everything `assembleDebug` needs. On a new machine
run `./gradlew :TeamCode:assembleDebug` on real internet until BUILD SUCCESSFUL, *then*
`--offline` works. Symptom otherwise: "Could not resolve all files for configuration".
Competition rule: build successfully on internet before leaving, and after any dependency bump.

**Two adb binaries is a trap.** adb is a client plus a server on port 5037, and **only the
server touches USB**. Running a different adb binary does nothing if an old server is still
alive — the new client just connects to the old server. Use `pkill -f adb` (not
`adb kill-server`, which can leave a zombie), and check ownership with `lsof -i :5037`. Keep
only the Android SDK's adb; delete any Homebrew one.

**Wi-Fi adb working while USB fails is not a contradiction.** TCP adb is just a socket; USB
adb has to claim the device. So a broken or blocked adb can work perfectly over Wi-Fi and see
nothing over USB.

**Check the OS's own USB tree before suspecting anything clever.** A charge-only cable is
indistinguishable from a policy block. Check `System Report -> USB` (or `ioreg -p IOUSB -w 0`; `system_profiler
SPUSBDataType` is unreliable on Apple Silicon) — if the device is not in the OS's own tree,
suspect cable, dongle, or port before anything clever. On that Mac the hub eventually appeared
with a different cable but adb still could not claim it, which is consistent with an
endpoint-management agent allowing enumeration but blocking interface claim. Unconfirmed.

### Gotcha: signature mismatch (one-time)
The factory RC app is FIRST-signed; your build is debug-signed. First deploy fails with
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`. adb **refuses safely** — nothing is destroyed.

Fix — uninstall first:
```fish
adb uninstall com.qualcomm.ftcrobotcontroller
adb install -r TeamCode/build/outputs/apk/debug/TeamCode-debug.apk
```
This is safe because **robot configs, OnBotJava sources, and Blocks live in `/sdcard/FIRST`**,
which is external storage and survives app uninstall. Back it up anyway:
```fish
adb pull /sdcard/FIRST ~/ftc/backups/$(date +%Y%m%d-%H%M%S)-controlhub
```
Note `adb uninstall -k` is **not supported** on this Android build — it errors out and tells
you to use `adb shell cmd package uninstall -k`. Plain uninstall is fine given the above.

**It does NOT recur per machine.** Corrected 2026-10-09 — earlier versions of this file
said each computer's `~/.android/debug.keystore` would cause a rejection when switching
machines. Wrong: `build.common.gradle` signs both debug and release builds with
`libs/ftc.debug.keystore`, **which is committed in the repo**, so every clone signs
identically. Evidence: on 2026-10-03 the Linux box installed over the Mac's build with no
rejection. The August mismatch was real only because the hub held the *factory* FIRST-signed
app. Switching between the Linux box, the Mac and any laptop needs no key copying.

---

## Setting up on another machine

Android Studio brings everything. **As of SDK 12.0 no separate JDK install is needed** — see
the JDK note below, which used to be the main obstacle and no longer is.

1. **Install Android Studio.** SDK 12.0 requires **Narwhal 3 Feature Drop or later**.
2. **Clone the repo.** Open the **`FtcRobotController/`** folder — the one containing
   `settings.gradle` — *not* its parent, and not the nested module of the same name.
3. **Gradle JDK → Embedded JDK**, before the first sync.
4. **Sync**, on real internet. Studio fetches Gradle 9.1, the FTC SDK, and Pedro.
5. **Then run an actual build**, still on internet:
   `./gradlew :TeamCode:assembleDebug`. A sync is *not* enough — see the `--offline` note in
   Deploy troubleshooting.
6. Deploy with the Run button or `./gradlew :TeamCode:installDebug`.

### macOS specifics

Verified on a work MacBook 2026-09-12.

- **Gradle JDK: Embedded JDK.** No Homebrew JDK, no `brew install openjdk`.
- **adb must come from the Android SDK, not Homebrew.** Homebrew's adb worked over Wi-Fi and
  could not see the hub over USB — TCP adb is just a socket, USB adb has to claim the device.
  Put the SDK's first on PATH and delete the Homebrew one:
  ```bash
  echo 'export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"' >> ~/.zshrc
  brew uninstall android-platform-tools
  ```
  macOS does **not** put adb on PATH for you, and needs no USB driver (unlike Windows).
- **`system_profiler SPUSBDataType` is unreliable on Apple Silicon** — often prints nothing
  useful. Use `ioreg -p IOUSB -w 0`, or the GUI System Report → USB.
- **A work-managed Mac may block adb from claiming USB devices** while still letting macOS
  enumerate them: visible in System Report, invisible to `adb devices`, with a fresh server and
  the correct binary. Consistent with an endpoint-management agent; unconfirmed on ours. Wi-Fi
  deploy sidesteps it entirely, since no USB is involved. Prefer a personal machine.
- **Personal GitHub on a work machine:** use a per-repo **deploy key** with write access rather
  than signing in — generate the key on the Mac, add the public half from another device, and
  no account credential ever lands on managed hardware.

### The JDK gotcha — RESOLVED as of SDK 12.0

Historical, kept because it bit us for weeks and the old advice is still all over the internet.

Under **Gradle 8.9** (SDK 11.x) the valid JDK window was **17–22**: AGP 8.7 needed ≥17, Gradle
8.9 accepted ≤22. Android Studio 2026.1 bundles **JBR 25**, so a fresh install failed on first
sync with *"select a JVM version that is at least 8 and at most 22."* That forced an explicit
JDK 17 and is why `~/.gradle/gradle.properties` on the Linux box pins
`org.gradle.java.home`.

**SDK 12.0 moved to Gradle 9.1 / AGP 8.13.2, and JBR 25 builds cleanly** — verified
2026-09-12 with `./gradlew -Dorg.gradle.java.home=/opt/android-studio/jbr`. So **Embedded JDK
is now the right answer** on a new machine, and the Linux JDK-17 pin is harmless but no longer
required.

### What doesn't travel (all gitignored, all auto-regenerated)

| Path | Regenerated by |
|---|---|
| `local.properties` | Studio, on first sync (holds the Android SDK path) |
| `.idea/` | Studio |
| `build/`, `.gradle/` | Gradle |

### Two Java versions — don't confuse them

| | Version | Why |
|---|---|---|
| **Your OpMode code** | Java **8** (`sourceCompatibility 1.8`) | what Android's runtime expects; unchanged from stock FTC |
| **The build toolchain** | JDK **17+** | AGP 8.13 needs ≥17; Gradle 9.1 is happy on JBR 25 |

Nothing in TeamCode uses Java 17 language features. The JDK version is purely about what runs
Gradle and AGP.

## Repo & remotes

Stock clone points `origin` at **FIRST's** repo, which you cannot push to. The team layout is:

```
origin    -> the team's own repo   (push/pull team work)
upstream  -> FIRST-Tech-Challenge/FtcRobotController   (pull future SDK releases)
```

With that, a new-season SDK bump is a merge from `upstream`, not a fresh clone and re-port.

GitHub **free accounts get unlimited private repos** (since 2019) and unlimited collaborators
(since 2020) — a private team repo costs nothing.

## Editor / IDE

**VS Code + `redhat.java` does NOT work for this project.** Verified 2026-08-04: the
extension installs and starts, but Eclipse JDT/Buildship cannot import **Android Gradle**
projects (`com.android.application`). Symptoms:

- `imu.` returns nothing; completion falls back to `editor.wordBasedSuggestions`, offering
  English words scraped from code comments ("about", "achieve", "actually")
- JDT log repeats `src/main/java/org/firstinspires/ftc/teamcode [in TeamCode] does not exist`
- Files are reported at a flat path (`/FieldCentricJava.java`) with no package
- **No `.classpath` is generated at all** — the definitive check:
  `find "$HOME/.config/Code - OSS/User/workspaceStorage/*/redhat.java/jdt_ws" -name .classpath`

No settings tuning fixes this; there is no classpath to work with. Use **Android Studio**
(IntelliJ + Android plugin resolves AAR deps natively) — also the official FTC tooling.

The current `.gitignore` excludes both `.vscode/` and `.idea/`.

## Environment gotchas

- Reapply `adb forward tcp:8686 tcp:8686` after `installDebug` when using the dashboard over USB.
- **Shell cwd resets between tool calls.** Always `cd ~/ftc/FtcRobotController &&`
  in the same command as `./gradlew`, or the build silently fails with
  `no such file or directory: ./gradlew`. Don't let a grep filter swallow that error.
- Verify compile-classpath claims with a **negative control** (import a bogus class, confirm
  it fails) — a clean build can otherwise be a no-op `UP-TO-DATE` task.
- The Driver Hub has **no `curl`**, so you can't probe the robot's HTTP endpoints from it.
  `ping` works.

---
