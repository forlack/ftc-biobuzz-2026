# BioBuzz — Team 24621 Total Chaos

Robot code for FIRST Tech Challenge team 24621, Total Chaos.

This is a **fork of the official [FTC Robot Controller SDK](https://github.com/FIRST-Tech-Challenge/FtcRobotController)**.
Team robot code lives in `TeamCode/`. See the [toolchain notes](docs/toolchain-and-deploy.md#repo-modifications-vs-stock-sdk)
for the Gradle changes that integrate Pedro and the dashboard.

| | |
|---|---|
| FTC SDK | 12.0 (BIOBUZZ, 2026-2027) |
| Android Studio | Narwhal 3 Feature Drop or later |
| Pedro Pathing | revhub 3.0.1 / tuning 1.0.1 |
| Gradle / AGP | 9.1.0 / 8.13.2 |
| Dashboard | Total Chaos Dashboard (ours, port 8686; replaced Panels 2026-10-25) |
| JDK | Android Studio Embedded JDK (17+; JBR 25 verified) |

For FIRST's own documentation and SDK release notes, go to the source rather than a stale
copy here:

- [Upstream README](https://github.com/FIRST-Tech-Challenge/FtcRobotController/blob/master/README.md)
- [SDK releases and changelogs](https://github.com/FIRST-Tech-Challenge/FtcRobotController/releases)
- [FTC documentation](https://ftc-docs.firstinspires.org/)

Current tuning targets the competition robot. Keep the competition values in
`pedro/Constants.java` when consulting [test-platform measurements](docs/hardware.md).

## Robot data files

Three kinds of file, all edited from the dashboard and kept in Git with `./robot-sync pull`:

| On the robot (`/sdcard/FIRST/`) | In the repo | What it is |
|---|---|---|
| `settings/robot.json` | `settings/robot.json` | Tunable variables (RPMs, PIDF, stinger, drive speeds, which auton to run) |
| `autos/<name>.json` | `autos/<name>.json` | One auton each: start pose, paths, functions on paths, sequence |
| `24621-Biobuzz-Main.xml` | `robot-config/24621-Biobuzz-Main.xml` | Hardware map (the only one; the Driver Station's blank `24621-Biobuzz` entry is a leftover, ignore it) |

Plus `history/` (every saved version) and `snapshots/` (known good copies), made on the robot.
The old `paths/auto.java.txt` + `paths/auto.json` export is gone; `autos/saturday.json` is the
same Saturday route.

On the Linux desktop, save the robot Wi-Fi connection in NetworkManager once, then run
`./deploy-linux -r 24621-RC --stay` from your terminal. Deploy uploads autons the robot does
not have yet (never replacing one); `-m` also uploads the hardware XML.

## Getting started

1. Install **Android Studio** and let it install the Android SDK.
2. Clone this repo and open the **`FtcRobotController/`** folder — the one with
   `settings.gradle`, not its parent.
3. **Select Android Studio’s Embedded JDK before the first sync** (Settings → Build Tools → Gradle).
   See the [JDK setup notes](docs/toolchain-and-deploy.md#the-jdk-gotcha--resolved-as-of-sdk-120).
4. Sync. Gradle, the FTC SDK and Pedro download automatically.

### Deploy over USB

```bash
cd FtcRobotController
./gradlew :TeamCode:installDebug              # compile + push
adb forward tcp:8686 tcp:8686                 # dashboard; forwards drop on every install
```

Dashboard at <http://localhost:8686>.

### Deploy over the robot's Wi-Fi

On macOS, run `./deploy` from the repository root. It builds on your
normal Wi-Fi, joins the robot network, installs with Gradle offline, and attempts
to restore the previous network after success, errors, timeout, or Ctrl+C. If adb stops
responding it restarts the adb server and retries, which clears a wedged Wi-Fi transport.

Wi-Fi names and passwords live in a private file **outside this repository**:
`~/.config/ftc/deploy-wifi.json`. If a password is missing, the script asks for it
with hidden input and saves it there; press Return for an open network. It never
reads Keychain. Example structure:

```json
{
  "robot_ssid": "YOUR_ROBOT_WIFI",
  "robot_ip": "YOUR_ROBOT_IP",
  "return_wifi": "YOUR_NORMAL_WIFI",
  "passwords": {
    "YOUR_ROBOT_WIFI": "YOUR_ROBOT_PASSWORD",
    "YOUR_NORMAL_WIFI": "YOUR_NORMAL_PASSWORD"
  }
}
```

The script creates the file with mode 600. Passwords are plaintext in that local
file, readable only by your user (and administrators). Do not copy it into the
repository. `networksetup` takes passwords as process arguments, so they can
briefly be visible to local process inspection.

```bash
./deploy --check  # preflight only; no build or network changes
./deploy
```

The robot and main networks are remembered automatically. Use `-r` to select the
robot network and `-c` for the current network to come back to; either choice becomes
the new default. Names already in the private file match without regard to case,
spaces, or punctuation.

```bash
./deploy -r "ROBOT WIFI" -c "HOME WIFI"
./deploy -c Ender    # come back to Ender, use the remembered robot
./deploy             # uses both remembered networks
```

`-c` is also spelled `--current-wifi`, `--home-wifi` or `--return-wifi`.

**To run Pedro AutoTune** (the tuning page at <http://192.168.43.1:10158>), add `--tuning`.
Normal deploys leave AutoTune out, because its web server once crashed the robot at boot; the
next normal deploy removes it again.

**To stay on the robot's network afterwards** — for the dashboard, logs, or quick re-deploys — add
`--stay` (or `-s`):

```bash
./deploy --stay
# dashboard at http://192.168.43.1:8686, adb still connected
```

It still builds on your normal Wi-Fi first, so dependencies download while you have
internet. If joining the robot's network fails, it returns you to your Wi-Fi anyway, so you
are never left with no network. Re-join your normal Wi-Fi yourself when you are done.
`-h`/`--help` shows help. `--robot-ip` and `--config`
provide other overrides. Router-address
checks provide limited verification when macOS redacts SSIDs. If restoration
fails, reconnect manually; force-killing the script or shutting down the Mac
cannot run cleanup.

**School networks.** Open networks work: enter an empty password when prompted. A captive
portal may still require browser sign-in after reconnecting if its cached authorization has
expired. WPA2-Enterprise networks — a username and password or certificate — are not
supported by this script's restore step. It fails safely, telling you to pick the network
from the Wi-Fi menu, and the code is already deployed by that point. Do one `deploy` run on
that network early, when it does not matter, rather than finding out before a demo.

Where USB is available, prefer it: `./gradlew :TeamCode:installDebug` keeps your internet and
switches no networks. This script is for when USB is not an option.

**On Linux (NetworkManager), use `./deploy-linux`.** Same idea and the same flags (`-r`, `-c`,
`--stay`, `--check`), but simpler: NetworkManager already stores the robot network's password,
so the script never handles one. Join the robot network once from the Wi-Fi menu, then:

```bash
./deploy-linux -r "ROBOT WIFI" --check   # first time: name the saved connection, dry run
./deploy-linux                           # build, deploy, come back to your Wi-Fi
./deploy-linux --stay                    # ...or stay on the robot network for the dashboard
```

The robot network name is remembered in `~/.config/ftc/deploy-wifi.json` (names only, no
passwords). Run it from your own terminal — if an AI agent runs it, the agent loses its
internet connection while you are on the robot network.

Run `python3 -B -m unittest discover -s tests -v` for simulated cleanup tests.

For a manual deployment:

The Control Hub listens for adb on port 5555 permanently, so there is no setup step on the
robot. Unplug USB first, then join the robot's network:

```bash
adb connect 192.168.43.1:5555
./gradlew --offline :TeamCode:installDebug
# dashboard: http://192.168.43.1:8686   (no adb forward on this network)
```

`--offline` is required: the robot's network has no internet, and without it Gradle stalls
trying to reach Maven Central. It works because dependencies are already cached, so **do your
first sync on real internet** — on a new machine `--offline` will fail with "no cached
version." Android Studio's Run button does not pass `--offline`; use the toggle in the Gradle
tool window.

With more than one device attached, Gradle refuses to guess. Either unplug the others or name
the one you want:

```bash
ANDROID_SERIAL=192.168.43.1:5555 ./gradlew --offline :TeamCode:installDebug
```

### If the install is rejected

```
INSTALL_FAILED_UPDATE_INCOMPATIBLE
```

The **build** succeeded; the **push** was refused. Android will not replace an installed app
with an APK signed by a different key.

**Switching between your own computers does NOT cause this.** FIRST's build signs with
`libs/ftc.debug.keystore`, which is committed in this repo, so every clone signs with the same
key. You see this error only when the hub has an app signed some *other* way — the
factory-installed Robot Controller, or a build from a different team's repo.

```bash
adb uninstall com.qualcomm.ftcrobotcontroller
./gradlew :TeamCode:installDebug
```

Safe to do: robot configs, Blocks programs and OnBotJava sources live in `/sdcard/FIRST`,
which is external storage and survives an app uninstall. Back it up first if you want to be
certain:

```bash
adb pull /sdcard/FIRST ~/ftc/backups/$(date +%Y%m%d-%H%M%S)-controlhub
```


### The robot config is in the repo

The robot config — which device is on which port, under which name — normally lives only on
the hub. A copy is kept in `robot-config/24621-Biobuzz-Main.xml` so it travels with the code.

**Load it onto a hub** (a new hub, one that lost its config, or after editing the XML here) —
add `-m` / `--hardware-map` to a deploy, which uploads every `robot-config/*.xml` before
installing the app:

```bash
./deploy -m            # or ./deploy-linux -m
```

**Only the map changed?** `./update-hardware-map` uploads it and restarts the Robot Controller
app — no build, so it works with no internet or while already on the robot network:

```bash
./update-hardware-map          # Mac or Linux; add --stay to stay on the robot Wi-Fi
```

or by hand: `adb -s <serial> push robot-config/24621-Biobuzz-Main.xml /sdcard/FIRST/`

If `24621-Biobuzz-Main` is already the active config, the app restart from the deploy loads the
new file. Otherwise, on the Driver Station: **⋮ → Configure Robot → `24621-Biobuzz-Main` →
Activate.** Copying the file does not make it active. (The Driver Station also lists a blank
`24621-Biobuzz`, left from a map that got corrupted; it stays listed even after deleting the
file. Don't activate it.)

The file records **wiring**. If the other robot's devices are on different ports, the names
load fine but point at the wrong hardware — run **Motors Test** before driving.

**After changing the config on the Driver Station,** save it back so GitHub stays current:

```bash
adb pull /sdcard/FIRST/24621-Biobuzz-Main.xml robot-config/
git add robot-config && git commit -m "Update robot config" && git push
```

## Total Chaos Dashboard and simulator

Our own dashboard: live charts, settings, the path editor with robot actions, OpMode control
and the hardware map. Try it with no robot at all:

```bash
./simulate          # then open http://localhost:8686
```

On the robot: `./deploy-linux --stay` (Mac: `./deploy --stay`; the dashboard is in every build), then
<http://192.168.43.1:8686>. Test it with the repeatable checklist in
[dashboard/ROBOT-TEST.md](dashboard/ROBOT-TEST.md).
`./robot-sync pull|push|status` keeps the robot's files and Git in step.
Everything else: [dashboard/README.md](dashboard/README.md).

## What's here

Tunable numbers (RPMs, PIDF, stinger, drive speeds) are tuned and saved on the robot from
the dashboard's Tune tab and copied with `./robot-sync pull|push`, without rebuilding. See
[settings/README.md](settings/README.md). Where this is heading: [ROADMAP.md](ROADMAP.md).

All team code lives in `TeamCode/src/main/java/org/firstinspires/ftc/teamcode/`.

| OpMode | Driver Station name | Group | What it does |
|---|---|---|---|
| `FieldCentricJava` | Field Centric (Java) | Drive | Main teleop |
| `helpers.MotorsTest` | Motors Test | Diagnostics | Per-motor and robot-level direction checks |
| `helpers.LocalizationCheck` | Localization Check | Diagnostics | Pinpoint direction and distance check |
| `helpers.FlywheelTuner` | Flywheel Tuner | Diagnostics | Cycles the flywheels low/target until STOP; tune F, P, I, D live on the Tune tab and watch time to ready |
| `PedroAutonomous` | Pedro Pathing Autonomous | Autonomous | SD-card Pedro export: shoot, then park |
| `pedro.Tuning` | AutoTune web page | — | Pedro tuning procedures, enabled with `-Ptuning` |

## The teleop framework

`lib/` is framework; everything outside it is yours.

```
lib/Button.java          down() is a state, pressed()/released() are events
lib/MecanumDrive.java    motors, IMU, field-centric math, speed, PIDF
lib/DriveDashboard.java  the drive lines of the telemetry; ends each loop's telemetry
lib/DashboardTelemetry.java  telemetry to the Driver Station AND the dashboard
```

A teleop is one loop that **never waits**:

```java
while (opModeIsActive()) {
    readGamepad();
    updateDriveSettings();
    updateDriving();
    dashboard.update();
}
```

To add a mechanism, write one class in `mechanisms/` (hardware, settings, `@AutoFunction`
methods for the auton, `update()`, `telemetry()`) and add it to `mechanisms/Robot`; the teleop
and the autonomous both use `Robot`. Telemetry: `telemetry.addData(...)` shows on the Driver Station
and the Total Chaos Dashboard (numbers can be charted); `Dash.put(...)` is for a number only
the dashboard needs. New settings: `public static` fields in a `@Configurable` class. The
developer guide: [dashboard/DEVELOPER.md](dashboard/DEVELOPER.md).

**The one rule: never block the loop.** No `sleep()`, no `while (motor.isBusy())`. The Robot
Controller will stop the robot if the loop stops turning over, and gamepads only refresh
between iterations. Use a state machine instead — `PedroAutonomous` is the worked example.

`FieldCentricJava.java` (buttons) and `mechanisms/` (what they control) are the worked examples.

## More detail

[AGENTS.md](AGENTS.md) lists project rules, common commands, and links to the hardware,
toolchain, and tuning notes.

## License

FIRST's original code is under the license in [LICENSE](LICENSE). Team code in `TeamCode/`
is ours.

### Deploy ADB recovery

Both `./deploy` and `./deploy-linux` now disconnect the old robot transport, build
on internet Wi-Fi, join robot Wi-Fi, and call the dashboard's **Restart adb** endpoint
(`POST http://192.168.43.1:8686/api/adb/restart`). Then they restart laptop ADB,
connect and check `get-state` before syncing/installing. No new flag is needed.
This restarts robot ADB, not the robot or Robot Controller app. The dashboard must
be running/unlocked and its existing one-time restart permission granted. If HTTP
restart is unavailable, the helper explains why and tries normal ADB; it never
automatically unlocks the dashboard. Existing Wi-Fi restore/`--stay` behavior remains.
