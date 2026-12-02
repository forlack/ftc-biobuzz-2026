# FTC Workspace — Agent Notes

Living context for this workspace. Update as things change.

Last updated: 2026-12-01

---

## Current state (2026-12-01). Read this first.

**Camera wedge: cause proven and fixed (2026-12-01, arc-lighter test, capture
`logs/2026-12-01/ftc-camera-20261201-173006-395968`).** A small USB arc lighter held close to
frame metal near the camera cable. `KEEP_CAMERA_AWAKE` off (camera asleep): 2 of 2 glitches
wedged it (kernel `usb 1-1: reset`, `error -71`, `xhci_drop_endpoint`; auton check "no frames").
On (camera awake): 3 of 3 glitches were a plain `USB disconnect` + re-enumeration as a new
device; CameraKeepAwake re-held it in ~1 s, the next auton check was OK, and one glitch during
teleop streaming recovered by itself. **Unplug + replug the camera recovers a wedged camera**
(new: previously only a power cycle was known). The arc only did anything close to metal:
static enters through the frame. No more arc tests (risk to the Control Hub).

**Lights (2026-12-01, built, not deployed):** no white any more. Auton INIT: off while checking
(~1 s), green = good, flashing red (1 Hz) = dead camera. Teleop: two quick green blinks when the camera starts (or comes back), flashing white (1 Hz) only for a camera problem
(`Vision.broken()`: no webcam, did not start, no first frame within 3 s, or frames stopped; not
while starting or when off on purpose), otherwise off; solid red / green only while aiming
(hive not seen / seen). Detection only while aiming stays (user asked; recommended keeping).


**On the robot (user deployed):** leak fix, 1 AprilTag thread, detection only while aiming,
dead-camera background close, distance-based flywheel RPM (user: "works well"), far-shot fixes
(median distance, sticky CELL, 2 s green hold, decimation 2 while aiming; user: "can see much
better"), auton INIT camera check (green / flashing red), shared `AimLights`, CameraKeepAwake. **Not saved
yet:** the user has not pressed **Save to robot** since deploying, so the new settings run on
their code defaults (missing keys keep the default) and any live Tune edits are lost on restart.
Next time connected: check values on the Tune tab, then Save to robot (robot.json on the robot
is the source of truth; the Tune tab no longer shows code defaults).

**Camera failures, root cause (2026-11-28, many captures):** a USB glitch at the camera while
the robot is **idle (camera closed) and being handled**: carrying, cable/connector wiggle,
swapping parts, a static spark. Kernel fingerprint: `usb 1-1: reset`, often `device not
accepting address 2, error -71`, then `xhci_drop_endpoint called with disabled ep`. The camera
is then wedged: next INIT STREAMING 0 FPS, any close hangs, STOP restarts the app, Restart
Robot does not help; a power cycle or (2026-12-01) unplug + replug the camera recovers it. No failure
while driving all day; the one glitch while streaming (11:24 wall hit) was a clean disconnect
the SDK recovered, and a hand unplug while streaming also recovered cleanly. Static is a
confirmed trigger (spark at 13:02); connector handling reproduces it too (hands on the
connector are also a static path). Team suspects a floating chassis section (3D-printed parts
between metal). Done: 2nd ferrite, connector glued, foam support; the floating section is
now bonded to the main frame with frame-to-frame wires (2026-12-01). The REV resistive
grounding strap (REV-31-1269) was already on the robot before all this (frame to a hub XT30),
so it could not drain the floating section. **Validate the grounding:** `./camera-log` running, robot on and idle,
carry/handle/wiggle the connector as before, auton INIT after each round; pass = green lights
and no `usb 1-1: reset` / `error -71`. **If it still fails (hardware):** known-good camera
cable, then check every 3D-printed joint has a bond wire across it (continuity to the frame). **Procedure:** carry powered off; auton INIT
camera check;
flashing red -> replug the camera (or power-cycle), INIT again, before the match; `./match-log` after any failure before
power-cycling. Code cannot recover a wedged camera (USB reset experiment failed 2026-11-07;
the app has no root), but keeping it awake (CameraKeepAwake) prevents the wedge.

**Review findings (end of 2026-11-28; details in CAMERA-TROUBLESHOOTING.md "2026-11-28 review"):**
- **Leading hypothesis for the idle-only wedge: USB autosuspend plus persist.** The kernel's
  uvcvideo driver enables autosuspend; after STOP the SDK closes the camera, so it sleeps. A
  link glitch on a sleeping camera takes the kernel's reset-resume path (bare `usb 1-1:
  reset`) and wedges it; an awake camera disconnects and re-enumerates cleanly.
- **Confirm first** with the read-only sysfs `cat` in that section.
- **Possible fix (prevention, user decides, not built):** keep an open handle on the camera.
- **Wedge marker:** `status=1(LIBUSB_TRANSFER_ERROR)` ~0.5 s after INIT.
- **Hardware, top item:** replace the modified camera cable. Then multimeter the frame
  isolation (strap already on; floating section bonded 2026-12-01).
- **Proposed, not built:** change the harmful DS text "INIT again to retry" for a stuck
  camera; drive-team rules (no STOP/re-INIT mid-match; align, then auton INIT last).
- **Settings backup:** the repo `settings/robot.json` is stale (late Oct). Save to robot,
  `./robot-sync pull`, commit.

**Camera kept awake (2026-12-01, deployed, robot-tested):** sysfs confirmed autosuspend
(`power/control` auto, delay 2000 ms, `runtime_status` suspended while idle).
`dashboard/android/CameraKeepAwake` holds the webcam's USB device open from app start
(`UsbManager.openDevice`, no interface claimed), so it never sleeps; lets go on unplug/reset and
re-opens; `Vision.KEEP_CAMERA_AWAKE` (default on) switches it. Robot tests passed: idle ->
`active`, INIT streams normally, still `active` after STOP, switch off -> `suspended`. Whether
it prevents the wedge is only provable over practices/matches (the wiggle no longer reproduced
the failure after the reseat).

**Parked ideas (user):** auton "wait for tip" with a recovery sequence if the CELL didn't tip
(needs the camera in the auton and branching in the auton format; later). Option: keep the
camera streaming from auton INIT (only if a handling-while-streaming experiment shows it
protects). Shot gate on flywheel speed if the RPM change lags.

**Workflow notes:** commits made on school Wi-Fi can't push (GitHub blocked there); the user
pushes from home. Dashboard e2e needs `CHROME=` pointing at the Playwright Chromium in
`~/Library/Caches/ms-playwright/chromium-1255/...` on this Mac.


## Auton INIT camera check (2026-11-28, deployed)

`PedroAutonomous.CAMERA_CHECK` (default on, skipped if `Vision.VISION_ON` is off): auton INIT
opens the camera only to check frames arrive. Lights: off while checking (up to
`CAMERA_CHECK_SECONDS`, 4), then **green = good to go** (the camera is closed again in the
background; the auton does not use it) or **flashing red = dead camera, replug it or power-cycle before
the match** (DS: "CAMERA DEAD"). At START the lights go off (solid red if dead). Why: matches
start with auton INIT, and every dead camera on 2026-11-28 came from a USB glitch while idle;
a dead camera left open would restart the app at the auton's STOP, so the rule is no
exceptions. Lights moved to `mechanisms/AimLights` (shared with teleop, tryGet).
Dashboard e2e "bytes per loop < 250" check is noisy (229-254 on the same code).

## Distance-based flywheel RPM (2026-11-28, deployed; user: works well)

Tune tab no longer shows "code default" / "robot.json:" under each setting (user: robot.json
on the robot is the source of truth).

`Flywheels.DISTANCE_RPM_ON` (default on since the 2026-11-28 points) + `NEAR_IN`/`FAR_IN` and `POLLEN_/NECTAR_NEAR_RPM`
/ `_FAR_RPM` on the Tune tab: while aim is held (teleop `aimRequested()`) and the hive is
seen, both targets follow a straight line through the near and far points by the hive's
floor distance (`Hive X distance in`, = HiveFinder range), extrapolated past them, capped at
`DISTANCE_RPM_MIN`/`MAX` (3000/4500). Points (user, 2026-11-28): 40.2 in -> pollen 3400 /
nectar 3500 (the robot's fixed RPMs; code defaults differ, robot.json wins), 52.2 in -> 3500 /
3600; shots are sensitive to RPM. Teleop keeps the last distance seen during the hold (a
flicker doesn't change the speed); release -> fixed RPMs (user's choice; a shot gate on
flywheel speed can come later). Only 40-52 in is measured: farther is extrapolated. Range
depends on the unmeasured camera mount settings (height 10, pitch 30):
re-measure the points if the mount or those settings change. Dashboard: `Flywheel distance in`.
**Far-shot flicker fixes (2026-11-28, deployed; user: much better):** user saw target RPM move and lights flash
red/green on far shots. Teleop now uses the median of the last
`Flywheels.DISTANCE_MEDIAN_READINGS` (9) new readings during the aim hold; HiveFinder sticks
to the cluster picked during the hold (no flipping between CELLS); lights stay green
`Vision.SEEN_HOLD_SECONDS` (2) after the last sighting (aim turn still stops when the hive is
lost: a stale angle would overshoot); `Vision.AIM_DECIMATION` (2, SDK default 3) while aiming
for better far detection (slower). Dashboard: `Hive height in`, `Hive ignored` (reasons, e.g.
"down: 36.2 in high"). Suspected root cause: the up/down split (HIVE_UP_MIN_HEIGHT_IN 38) uses
heights from the unmeasured camera mount (CAMERA_HEIGHT_IN 10, PITCH 30), so far CELLS may be
misjudged; measure the mount. (User: the Y height stays steady at range, so the up/down
split is fine; do not change the upper-CELL selection logic.)

## Vision back on, staged (2026-11-28)

Vision-off trial result (user): **2 hours reliable with `VISION_ON = false`** (camera still
plugged in), so the trouble is camera streaming / AprilTag, not general wiring. Three
changes built (both builds pass), deployed by the user for a pit test:
1. **`setNumThreads(1)`** on the shared AprilTagProcessor: no worker threads, so the
   apriltag workerpool race (problem 3 below) cannot happen. Check Camera FPS while aiming.
2. **Detection only while aiming** (`Vision.DETECT_ONLY_WHEN_AIMING`, default true): the
   camera streams all the time, `SharedProcessor` times every frame but passes it to
   AprilTag only while teleop's `aimRequested()` (operator Y, RB, force shoot) is held, INIT
   and PLAY (`Vision.setAiming`, called each loop before `update()`). Aim lights: **off** =
   camera fine, not aiming; red/green while aiming; white = no frame for 1 s (frame timing
   works with detection off). DS `Hive`: "not looking (hold aim)". Switch off on the Tune tab
   (re-INIT) for full-time detection. Opening the camera only when aiming was rejected:
   start takes 1.2-2.0 s (median 1.4 s, 233 INITs) and open/close is where failures happen.
3. **Dead camera closed during the match** (**does NOT prevent the STOP restart**, robot test
   11:45 2026-11-28: the close itself hung; kept only for its DS message) (`Vision.CLOSE_DEAD_CAMERA_SECONDS`, default 4,
   0 = off): no frame for 4 s from camera start -> our background close, so the SDK's close at
   STOP has nothing dead to close (on 11-14 the log went silent right after our OpMode exited
   at STOP, then the app restarted ~12 s later, twice). DS Camera line says "camera closed.
   INIT again to retry". Unproven: if that close hangs inside the SDK, STOP may still wait.
Also undeployed until now: the leak fix (a36c598) and battery logging.
Test plan (user runs, `./camera-log` throughout): 20 INIT/STOP + `heap` (native flat);
aim/lights/FPS; unplug the camera while streaming in INIT and PLAY (white within ~4 s, STOP
must not freeze, replug + INIT recovers); long vision-on practice incl. the queue sequence.
`./match-log` after every match. Fallbacks: Tune switches above; `VISION_ON = false`.
On "is it us": no data on other teams; don't claim we use vision more than others.
**Results 2026-11-28 (deployed):** leak fixed (17 INITs, native flat 50-56 MB). Camera
~120 FPS with detection off, ~30 FPS while aiming. A dying battery (6.4 V) killed servo
power, so the aim lights went dark: not a camera fault. **Wall hit -> kernel `port 1
disabled by hub (EMI?)`, camera USB disconnect, re-enumerated in 0.2 s, SDK
UsbResiliantWebcam resumed streaming in ~1 s** (lights white ~1 s, no crash, 4 s close did
not trigger). Points at static discharge or connector shock for the 11-14 freeze. Next:
camera cable strain relief, ferrite, REV grounding strap; the unplug test is still pending.
Team added foam support (shock padding) that day. **13:02: a big static spark touching the robot -> one kernel `usb 1-1: reset` -> dead camera at the next INIT: static is a confirmed trigger.** Suspect a floating chassis section (3D-printed parts between metal); continuity-check and bond it. (2026-12-01: bonded with frame-to-frame wires; the REV strap was already on.)
**Dead camera reproduced 11:45 (kernel log intact):** robot idle and carried table -> field,
kernel reset the camera USB twice, next INIT STREAMING 0 FPS, our close hung, STOP -> app
restart, hard reboot needed. Dead camera = USB resets while handled/moved (static or cable
flex); only a power cycle recovers it. Later the same day: connector wiggle reproduced it (kernel `device not accepting address 2, error -71`, then a wedged camera); a hand unplug/replug while streaming was a clean disconnect: our close finished, STOP did not restart the app, the next INIT streamed (the background close does help there). Procedure offered: carry powered off; on the field
INIT teleop and check lights not white before the auton; white -> power-cycle.

## Competition 2026-11-14: three separate problems; running with vision off

Details: CAMERA-TROUBLESHOOTING.md (top section). Plan (user): run with
`VISION_ON = false` for a while and see if the robot stays stable (one hard match with
vision off was clean).
1. Hub froze after a wall hit (Pinpoint light stayed on, so power was present; needed a
   power cycle). Power glitch at the Control Hub XT30/switch vs the camera's USB under
   the hit. Next: wiggle test with the camera streaming, secure the camera cable.
2. Teleop camera dead (STREAMING, 0 FPS) in two matches, then STOP froze the DS and the
   app restarted. Not reproduced in the pits. Both failures followed a short teleop INIT
   in the queue minutes earlier; the one match without it worked. Unproven.
3. AprilTag SIGSEGV (09:05): upstream workerpool race (fixed 2024-06-24, after the
   apriltag 6319d84 inside org.openftc:apriltag 2.1.0 that SDK 12.0 bundles). ~70%.
   Proposed after the competition, not built: `setNumThreads(1)`, or plugin 2.2.0.
`./match-log` (run after a match, before power-cycling) and `./camera-log` save to
`logs/<date>/` (gitignored). None of the above is a code change on the robot.

## Camera INIT memory leak (2026-11-14)

SDK 12.0 bug: `VisionPortal.Builder.attachedProcessors` (static) keeps every processor
forever; a new AprilTagProcessor per INIT leaked ~28-40 MB native, and repeated INITs
slowed then crashed the robot (heap dump proof in CAMERA-TROUBLESHOOTING.md). Reported:
FtcRobotController issue #2366. Fix: `mechanisms/SharedProcessor` + `Vision.sharedTags()`
(one processor per app, a pass-through per portal). Built; robot check (20 cycles +
`./camera-log` `heap`) pending. Until verified: power-cycle before matches.

## Practice camera update (2026-11-12)

Three `./camera-log` captures; details in CAMERA-TROUBLESHOOTING.md (top section).
- Dead battery (put in by mistake): Expansion Hub dropped out at STOP, kernel reset the
  camera's USB twice after another STOP, camera then "zombie" (STREAMING, 0 FPS) until
  a hard reboot. Brownout is the leading explanation (not proven: no voltage logged).
- Deploying with TeleOp running leaves USB bandwidth reserved: next INIT fails with
  `UVC_ERROR_IO` / `Not enough bandwidth`. Press STOP before deploying, else reboot.
- 22 min with a good battery: no failures; ~1.5 damaged frames (EOF) a minute.
- Later the same day a new battery would not power on until the main power switch's
  spade connectors were touched: an intermittent power switch/connection is now the
  leading suspect for all of it (weakens the dead-battery explanation). Next: wiggle
  test while logging, replace/re-crimp the switch.
- **Found:** replacing the switch revealed the XT30 feeding the Control Hub only half
  plugged in. Switch replaced, connector seated. Needs a hard field session with
  `./camera-log` to confirm the camera failures are gone.
- Zombie camera cannot be recovered in software. Try Restart Robot, then replug the
  camera, then hard reboot.
- New: aim lights white when the camera has sent no frame for 1 s (`Vision.working()`),
  deployed. Diagnostics samples log `batteryMinV` / `batteryReads` (not yet deployed;
  4 Hz reads miss millisecond spikes, the user knows).

`./camera-log` is a laptop-only, read-only capture helper: unfiltered logcat saved
to Desktop, camera/USB and warnings/errors printed live, Enter (or a note + Enter)
marks a failure and saves diagnostics while logcat continues. q / Ctrl+C stops.
Verified on the robot 2026-11-12. `heap` + Enter also saves a heap
dump (2026-11-14, fake-ADB tested only) for the camera INIT memory leak: each Field
Centric INIT leaves ~40 MB native memory (Nov 12 diagnostics: 47 -> 87 -> 128 MB after
each STOP); repeated INITs slow the robot, then it reboots. Power-cycle before matches.

## Camera investigation update (2026-11-07)

Read [CAMERA-TROUBLESHOOTING.md](CAMERA-TROUBLESHOOTING.md) before changing camera
lifecycle/recovery. Camera dead after re-INIT: cause found and fixed (EasyOpenCV
closes the camera at STOP without updating the VisionPortal; we now call
`VisionPortal.close()` ourselves), robot-tested. The mid-drive restart is still
open (suspect: native MJPEG decode crash on damaged USB frames). The USB reset
experiment failed and stays removed. Keep camera changes minimal: the user does not
want piles of guard code.

`MecanumDrive.SLEW_RATE_ON` / `SLEW_RATE` (power per second, 4 = 0 to full in
0.25 s; slowing down stays instant): off by default. User's first test: battery dip
9.5 V without, about 10.5 V with. Field test with a fresh battery pending.

## Current state (2026-10-31). Read this first.

The webcam and auto aim ran on the robot on 2026-10-31 and work (user). What changed that day
(operator Y aim, B combos, logs, deploy ADB recovery, camera preview off by default, the
crash notes): "Webcam and hardware map — 2026-10-31" at the end of this file.

- **Hardware map: `robot-config/24621-Biobuzz-Main.xml`** (on the hub `24621-Biobuzz-Main.xml`)
  is the only map. The Driver Station still lists a blank `24621-Biobuzz` that it will not let
  go of, even after the file was deleted; ignore it and keep `24621-Biobuzz-Main` active.
  The simulator's default map and the test fixture (`tests/fixtures/24621-Biobuzz-Main.xml`)
  use the same name. Older notes below that say `24621-Biobuzz.xml` are history.
- Settings tuned at the end of the 2026-10-31 practice are still only on the robot: the user
  will `./robot-sync pull` them.

How to help the user:
- **The user deploys, not the agent.** Joining the robot's Wi-Fi drops this laptop's internet
  (and the agent's session). Give the commands (`./deploy --stay` / `./deploy-linux --stay`),
  or use USB (keeps internet). Wi-Fi credentials never go in Git.
- **No code changes without asking**; Java bodies on their own lines (no one-line methods);
  don't invent hardware. Commit / push only when asked.
- Aim is a **PD** controller (user removed I, 2026-10-30). Defaults: `AIM_P` 0.02, `AIM_D` 0
  (new, to test), `AIM_D_MIN_DEG` 1 (D is off within 1° of the target, so camera noise there
  cannot twitch it), **`AIM_MAX_TURN` 0.75**, `AIM_TOLERANCE_DEG` 1. D (turn per
  degree-per-second) brakes as the angle closes; it uses the rate between two *different*
  camera readings (frames come slower than loops) and drops to 0 after 0.2 s of the same
  reading. Simulator, start ~43° off: P 0.02 D 0 overshoots 2.4°; P 0.02 D 0.002 0.8°; P 0.04
  D 0.004 0.6° and settles fastest (±1° in 0.8 s). Real camera noise makes D jumpier: start
  small. **On target (within `AIM_TOLERANCE_DEG`, 1°) it sends no turn at all** (user's
  request): the simulated angle wobbles about ±0.5° with the robot still, and P chasing it
  flipped the turn 14 times in 1.5 s (a visible twitch; D was already off inside 1°). With the
  hold: turn 0, no flips. If it hunts at the 1° edge on the robot, the next step is a little
  hysteresis or averaging the angle; if 1° is too loose for shooting, lower the tolerance.
  Aim is on **operator Y** (and RB / force shoot) since 2026-10-31, with `AIM_LEFT_TRIM_DEG`.
  The values the team tuned on the robot win over these defaults. They tune live on the Tune tab (Vision card); **Save to robot**, then
  `./robot-sync pull` + commit to keep them.
- Next projects: ROADMAP.md webcam steps 7 (aim step in the auton) and 8 (distance ->
  flywheel RPM table), then B (trigger gating).

---

## Total Chaos Dashboard + simulator — 2026-10-23 (built on branch `dashboard`; **merged into `main` 2026-10-25**, a56f46e)

Built 2026-10-23 against the simulator, robot-tested 2026-10-24/25, merged into `main`
2026-10-25 (work continues on `main`). Full guide: `dashboard/README.md`. Robot test procedure + log: `dashboard/ROBOT-TEST.md`.

**Current state (2026-10-25), read this first:**
- Everything below is on `main`. Robot-verified: dashboard tabs, Tune (save, undo, live
  switches reset at INIT, INTAKE_ON/FLYWHEELS_ON follow operator X/A), auton files incl. path
  speed %, gamepad drawer (Linux Firefox with a Logitech in X mode; Mac Chrome in D mode),
  Restart adb, Delete files, the mechanisms refactor (autons), hardware map 24621-Biobuzz
  (now 24621-Biobuzz-Main, 2026-10-31).
  Log: `dashboard/ROBOT-TEST.md`.
- Open: ~60 ms loop spikes every ~0.5 s (not the dashboard, no frequent GC in logcat; next
  suspect the SDK's own periodic hub traffic); auto-reconnect after a Wi-Fi drop is built
  (2026-10-30: api.js connectLive drops a socket silent for 3 s, or stuck connecting 5 s,
  and on the browser's `online` event; e2e pauses the sim with SIGSTOP to test it); "Use
  this map" on the robot still gives Driver Station steps (switching from the app is unbuilt).
  ROBOT-TEST checks all done (user, 2026-10-27). Planned work: ROADMAP.md "Next project ideas".
- The Pedro visualizer tab and its build are removed (2026-10-25); the Auton tab is the editor.

**Handoff / state (2026-10-23, history):**
- Name: **Total Chaos Dashboard** (team Total Chaos 24621; BIOBUZZ is the season's game).
  Visible strings renamed; internal names (`org.biobuzz.sim`, `biobuzz.*` storage keys,
  `assets/biobuzz/`, Visualizer branch `biobuzz`, the BIOBUZZ field image) deliberately kept.
- (Superseded: the branch was robot-tested and merged; see Current state above.) The sim on
  the Mac needs Java (Android Studio's JBR as JAVA_HOME); the dashboard itself works from the
  Mac's browser.
- **Teleop telemetry** (2026-10-23): all of it in `FieldCentricJava.updateTelemetry()`, each
  motor speed read once per loop (was 3 hub reads per motor); `telemetry.addData` for lines
  shown on both, `Dash.put` for chart-only values (targets, `Flywheels on/ready`, sticks,
  `Loop ms`). Names match PedroAutonomous and the sim. Next idea after the first robot
  baseline: `LynxModule` bulk caching (AUTO) to cut hub reads further; compare with
  `./dashboard-load`.
- **Memory:** `Dash` ring buffer is 1,000 frames (~2 MB measured on the JVM with the teleop's
  ~23 values; it was 4,000 / 7-10 MB). Control Hub: RK3328 quad Cortex-A53, **1 GB RAM**
  shared with Android. Each loop still allocates two small maps (~2 KB of garbage per loop,
  ~200 KB/s at 100 Hz, even with no viewer); if robot loop times show GC spikes, reuse maps.
- Flywheel Tuner on this branch also feeds the Live tab's Flywheels chart (RPM only, no target
  lines); results still applied with A and saved to robot.json.
- **First robot test (2026-10-24, from Linux):** dashboard works on the hub. Load card with
  Field Centric running and nobody on Live: loop 23.4 ms (43/s), Dashboard in loop 0.28 ms,
  dashboard CPU 1.8% of a core, whole app 86% of a core (~21% of the hub). Deploy issue that day:
  `installDebug` "Adb connection Error:EOF" with Android Studio open (it manages adb too); fixed
  by quitting Studio. Old flywheel tuner gave identical wheels P 30 vs 100 (see below).
- **Loop spikes found and fixed (2026-10-24):** on the robot `Loop ms` averaged ~20 ms with
  spikes to 55-77 ms every ~0.5 s, in `Time drive ms` and `Time intake+servos ms` (sections that
  are only hub calls) at once. Cause: the dashboard's state message (every 500 ms while any
  browser is open) read every hub's battery voltage on the server thread, so the OpMode's hub
  calls waited. Now `DashboardServer.battery()` never touches the hubs while an OpMode runs (it
  shows the OpMode's `Battery V` via `Dash.latestNumber`), and AndroidDashboard caches the
  active hardware map name for 5 s. **Rule: nothing on a dashboard thread may make hub calls
  while an OpMode runs.** Not yet re-measured on the robot.
- **Loop time (2026-10-24):** teleop uses `LynxModule` bulk caching (MANUAL, cleared at the top
  of each loop) and sends section timers `Time drive ms` (incl. IMU), `Time intake+servos ms`,
  `Time shooter ms`, `Time sensors+telemetry ms` (incl. bulk reads). Not yet run on the robot:
  compare `Loop ms` to 23.4 ms and see which section dominates before optimising further
  (suspects: Control Hub IMU read; repeated servo/target writes, which the SDK may already skip).
- **Flywheel Tuner is now a hand-tuning loop (2026-10-24, user's call):** two automatic
  versions (procedure + desktop model, in git history before this change: `lib/FlywheelTuning`,
  `tests/java/FlywheelTuningCheck.java`, commit 0962556) disagreed with the robot: they chose
  P 25 while P 50 visibly reached the setpoint faster. Their score weighted steady wobble; what
  matters is recovering quickly after a shot. Now `helpers/FlywheelTuner` cycles both wheels
  between LOW_PERCENT (70) of target for LOW_SECONDS (1) and the target for HIGH_SECONDS (2)
  until STOP, applying the Tune tab's FLYWHEEL_F (compensated) and per-wheel P/I/D live, and
  reports per cycle: time to ready (within RPM_TOLERANCE, teleop's "ready"; avg of last 5),
  overshoot, average error over the last 0.5 s (DS + dashboard; `… time to ready s` and
  `… overshoot RPM` chartable). Save with the Tune tab. Per-wheel `*_FLYWHEEL_I` settings stay.
- **Tune tab hiding (2026-10-24):** `@Configurable.Hidden` (nested in `dashboard/Configurable`)
  on a class lists it under "Hidden" at the bottom of the Tune tab (FlywheelTuner has it);
  every group has Hide, hidden ones have Show; overrides per browser in localStorage
  `biobuzz.hiddenGroups`. Display only: hidden settings still load and save. RobotSettings
  describe() sends `hidden`; the sim's mirror generator copies the annotation.
- **Live telemetry table clears** when the active OpMode stops or changes (app.js showState →
  `live.clearTelemetry(state.time)`); frames older than that robot time still reach the charts
  but not the table (they are in flight when Stop returns). Charts keep their history.
- **Loop spikes still there after the battery-read fix (user deployed 0962556):** so the
  dashboard was not the cause. Next evidence: `adb logcat -v time | grep -iE "GC|art"` during
  teleop (GC pauses ~2/s would explain it), else the SDK's own periodic hub traffic.
- **Virtual gamepad built (2026-10-25), sim-verified only.** Drawer at the bottom of every tab
  (`web/js/gamepad.js`; handle "Gamepad", G toggles, lights up when a laptop controller is
  detected via the browser Gamepad API; SVG controller with draggable sticks, buttons, LT/RT;
  right-click latches a button; per-pad legend of Field Centric's controls). Robot side:
  `dashboard/VirtualGamepads` (shared core, static like Dash): one owner (websocket connection
  id) per pad, inputs older than 0.25 s read as nothing, control ends when the active OpMode
  changes/stops, when the browser's socket closes, and on Lock (also refused while locked).
  Websocket messages: `{type:control,pad,take}` → reply `{type:control,pad,owner,error}`;
  `{type:gamepad,pad,axes[6],buttons bits}` at 20/s; subscribe `gamepads:true` while the drawer
  is open gets `{type:gamepads,pads:[…]}` (DS + virtual combined, on change, built by the one
  broadcaster thread); `hello` carries the connection `id`; state has `gamepads:[owner1,owner2]`.
  The DS mirror is `RobotHost.driverStationGamepad` (Android: the active OpMode's
  gamepad1/2 fields, memory only, no hub call). Teleop: `lib/DashboardGamepads.combine(gamepad1, 1)`
  (Android-only; returns the real Gamepad untouched when nobody drives, else a reused copy:
  stronger stick, OR of buttons). The browser releases control when its tab is hidden.
  Sim teleop now reads VirtualGamepads with Field Centric's button map (lib/Button is now in
  the sim build) and field-centric math; the demo driver runs only while nobody drives. Needs
  the robot test (ROBOT-TEST check 14).
- **Text telemetry is re-sent once a second** (TelemetryStream): before, unchanged text was
  sent only once, so after the table cleared on Stop, re-running an OpMode left unchanged text
  rows (Intake ON, Driver…) missing until they changed.
- **2026-10-25 (later):** drawer redrawn PS5 / Logitech F310 style (team uses Logitech;
  labels stay A B X Y). Deploy scripts print the dashboard URL (:8686), not Panels'.
  Auton Sequence "Add" form shows the function's settings (wait seconds, shoot time…) to fill
  in before adding (visualizer `addValues`, per function). **Restart adb** (Robot tab card,
  `GET /api/adb`, `POST /api/adb/restart`, RobotHost.adbStatus/restartAdb): Android toggles
  `Settings.Global.ADB_ENABLED` 0 → 1 (always back to 1 in finally; AndroidDashboard.start
  also re-enables it if found 0) and waits for port 5555. Needs WRITE_SECURE_SETTINGS
  (TeamCode manifest) granted once with `adb shell pm grant com.qualcomm.ftcrobotcontroller
  android.permission.WRITE_SECURE_SETTINGS`; **unverified whether the toggle revives a stuck
  Wi-Fi adbd on the Control Hub** (ROBOT-TEST check 15). User reported: laptop-side adb reset
  never helps when it sticks; logcat showed no frequent GC lines (ART only logs slow GCs, so
  GC is unlikely to be the 0.5 s loop spikes).
- **Path top speed (2026-10-25):** Auton Sequence pencil on a "follow" row sets the
  path's `speedPercent` (1-99, % of Foresight `maxAchievableForwardVelocity`, so it follows
  Pedro recalibration; replaced the short-lived in/s `maxSpeed`; exported/imported, used in the
  time estimate; robot: `maxVelocityConstraint` = top × %/100; sim 27.1 in/s at 40% = 27.4). **Verified on the robot 2026-10-25** (user: worked and validated).
  Drive expo (`MecanumDrive.EXPO_CONTROLS`, `lib/StickCurve`) was built, robot-tested and
  removed the same day: the user did not like it; drive sticks stay linear (deadzone only).
  Path time limit (not built, user's call): Pedro's
  `timeoutConstraint` only limits end-of-path correcting; AutoSequence's follow step waits
  for `!follower.isBusy()` with no time limit, so a robot blocked mid-path waits until the
  30 s end.
- **Mechanisms refactor (2026-10-25), sim-verified only:** `mechanisms/` holds `Intake`,
  `Flywheels` (both wheels + transports, voltage-compensated F, `compensatedF`), `Feeder`
  (triggers), `Stinger`, and `Robot` (public final fields of each, battery read at 4 Hz,
  `update()`, `telemetry()`, bulk-read helpers, static `batteryVoltage`). FieldCentricJava keeps
  only buttons, drive and the section timers (same names); PedroAutonomous builds `Robot` and
  calls `robot.update()` each loop (INIT still only sets stinger up and triggers off).
  Teleop's `Flywheels.FLYWHEELS_ON` switch stays teleop-only (auton sets the instance state;
  auton stop must not switch the next teleop's flywheels off). Settings moved out of
  FieldCentricJava (same field names) into Intake / Flywheels / Stinger with
  `@RobotSettings.MovedFrom("FieldCentricJava")`: load and the Tune tab's "in file" fall back
  to the old section; the next Save writes the new layout. `lib/Mechanisms` and
  `PedroAutonomous.RobotMechanisms` are gone. **Auton functions** = `@AutoFunction` methods
  (`lib/AutoFunction`, registry `lib/AutoFunctions`: reflection over Robot's public final
  fields; void = action, boolean = condition, `listed=false` hidden (feedOn/feedOff), double
  params with `@AutoFunction.Param`; listed ones sorted by label). `AutoStepFunctions.create(AutoFunctions)`
  adds wait + the listed functions + steps (waitForFlywheels, shoot, turnTo) that use function
  names. AndroidDashboard lists via `AutoFunctions.describe(Robot.class)` (no hardware). Sim:
  the mirror generator also copies each `@AutoFunction` signature with an empty body
  (conditions return true) and `@RobotSettings.MovedFrom`, and generates `RobotStub` from
  Robot.java's `public final X y;` lines; `SimOpModes.functions()` =
  `AutoFunctions.of(new RobotStub()).override(simMechanisms)` (override throws on a name the
  robot lacks). Reflection needs `setAccessible(true)` (SimMechanisms is not public). e2e 125
  incl. old-robot.json migration and the unchanged function list. Robot test: ROBOT-TEST 4, 17.
- **Tune/files round (2026-10-25):** live switches (`@RobotSettings.NotSaved`) reset to their
  code values at every `RobotSettings.load()` (INIT); `reload()` (dashboard) does not reset
  them. `@RobotSettings.Renamed("OLD")` on a field reads the old key (load + "in file").
  `MecanumDrive.DRIVE_SPEED` (renamed from INITIAL_SPEED) is read live by getDefaultSpeed();
  the unused changeDefaultSpeed/SPEED_STEP/MIN_/MAX_ALLOWED_SPEED were removed (a saved value
  only warns until the next Save). `Intake.INTAKE_I` added (sim too). Tune rows: "code default
  X · robot.json: Y", and ↶ undo on yellow rows (sets inFile, else default). `DELETE
  /api/file` (autons and maps; refuses robot.json and the active map; history kept) with a
  Delete button in the Robot tab's Files list. Hardware map renamed in the repo:
  `robot-config/24621-Biobuzz.xml` (+ `24621-Biobuzz-backup.xml`); sim default map and tests
  follow. On the robot the user must make the copies (Robot tab Save as copy), Activate
  24621-Biobuzz on the DS, then Delete the old maps. "practice1"/"auton practice" autons on
  the robot were not made by our code or tests (someone used Save as new).
- **INTAKE_ON replaces INTAKE_ENABLED (2026-10-25, user's choice):** the intake now works like
  the flywheels: `Intake.INTAKE_ON` is teleop's on/off live switch (NotSaved, true at every
  INIT), flipped by operator X and the Tune tab alike; teleop calls `robot.intake.set(INTAKE_ON)`
  each loop. No master "disabled" lock any more (auton uses the instance state via
  intakeOn/intakeOff, unaffected by the switch). Tune tab redraws when the robot's settings
  fingerprint (state `settingsFingerprint`) differs from what it shows. e2e 137; the test sim
  starts with `--no-seed` and only 24621-Biobuzz.xml + autos/saturday.json.
- **Auton editor branch `auton-editor` (started 2026-10-25), phase 1 done (sim-verified):**
  auton files are **version 3** (lib/AutoRoute): `start`, then `steps` with inline
  `{drive: {name, segments: [{via?, to}], heading, speedPercent?, events?}}` or `{action}`.
  A drive starts at the previous drive's end pose (no stored start). Multiple segments = one
  Pedro compound path (`Paths.path(...)`), driven through without stopping. Headings: travel
  (tangent / reverseTangent), keep (constant at start heading), turn (linear, shorter way in
  [-180°, 180°), so exactly 180° goes clockwise like v2's linear(270, 90); optional `by`), face
  (facingPoint). End heading is carried as an unwrapped angle (wrapping flipped the 180° turn
  and moved saturday's park by ~0.8 in). v2 is refused at INIT/upload with a conversion hint;
  `tools/autos_v2_to_v3.py` converted autos/saturday.json and Double.json exactly (sim: same
  steps, time and end pose as main). **AutoSequence fixes:** on-path markers were checked on the
  first update after follow(), before Pedro ran the new path, so they saw the previous path's
  completion (1.0) and all fired at the start (pre-existing bug, now skipped once); for compound
  paths Pedro's completion and remainingDistance are per segment (and it switches segment a
  few inches early), so FollowStep tracks segment changes via `follower.currentSegment()` and
  measures whole-drive progress with segment lengths (`follow(path, lengths)`). The old
  visualizer Paths tab converts v2<->v3 on save/open (lossy for waypoints and face-a-point,
  which it reports). e2e 143. Next: phase 2, the new editor (plain JS dashboard tab).
- **Auton editor phase 2, first version (2026-10-25, branch `auton-editor`):** `dashboard/web/js/auton.js`,
  tab "Auton" (the old visualizer tab is now labelled "Pedro"). Edits the v3 JSON directly:
  layout() mirrors AutoRoute (drive starts at the previous end pose; end heading per type;
  turn = shorter way). Canvas field (`dashboard/web/fields/biobuzz.webp`, now also used by the
  Live tab), handles: start body + heading dot, selected drive's `to` / `via` / ◆ events / face
  point, every drive's end point. + Drive (click), double-click splits a segment with de
  Casteljau (same shape), right-click removes, Smooth makes the bends collinear through a
  waypoint, heading dropdown, speed %, events, + Function, undo/redo (JSON snapshots), Save /
  Save as (PUT with X-Base-Hash; the robot validates) / History. Time estimate: trapezoid with
  68.5 in/s × speed %, accel 50, decel 40 (+ step times). The state pill shows only the state
  when the dropdown already names the OpMode (keeps the top bar on one line at 1600 px). e2e 156
  (adds, drags, waypoint, smooth, face, event, undo, Save as, then the sim runs it). Not yet:
  preview animation / Run in simulator, alliance mirror, snapping to tiles.
- **Auton editor round 2 (2026-10-25):** timed functions on drives: `Actions.addOnPath` puts a STEP
  action (shoot) in its own `AutoSequence` started by a marker (`alongside()` / `newAlongside()`)
  and updated every loop next to the main steps, so the robot keeps driving; `finished()` waits
  for them; `betweenDrivesOnly("wait", "waitForFlywheels", "turnTo")` keeps those as steps
  (catalog `onPath`). Editor: drafts in localStorage `biobuzz.auton.draft:<path|(new)>` (restored
  on open with Discard; saving clears), full-width ▶ Preview + scrubber (trapezoid profile per
  drive, headingAlong per type), function pickers as menus (`.auton-menu`), cards per section,
  heading arrows (start, drive ends, waypoints), timed events drawn as squares + thick span to the
  profile-predicted end with text along the curve, labels for every function (steps stacked at
  their point), face-a-point placing mode (appears 16 in above the end pose, follows the mouse,
  click places; held clicks keep dragging until release). e2e 163.
- **Preview turns first (2026-10-25, user saw it on the robot):** when a drive's heading at its
  start (face a point, face travel) differs from the robot's by more than 10°, Pedro turns the
  robot in place, then drives (sim: ~280°/s, 180° ≈ 0.65 s, 90° ≈ 0.35 s). timeline() adds a
  turn phase (0.1 s + |Δ|/300°/s) and poseAt() rotates in place during it; times and the total
  include it. The preview bar is a gradient by step (drive colours as on the field, paler while
  turning first, functions grey; function rows are grey too, since the second drive colour is
  blue). Estimate accel/decel now 90/70 in/s² (sim ~100). e2e 165.
- **Face away + robot size (2026-10-25):** heading `face` takes `"away": true` (robot:
  `Interpolator.facingPoint(p).reverse()`; editor: +180° in layout/headingAlong, select option
  "Face away from a point", placed like face). Robot size (front to back = `length`, side to
  side = `width`, 6-30 in) in the Auton file card writes `route.robot`; inputs are
  `auton-robot-*` because the old visualizer bundle already uses `robot-width`. Sim: start 180,
  face (20,40) away → turns in place to 0°, drives. e2e 167.
- **Live clears at INIT; lock covers the editors (2026-10-25):** live.clearField(time) on a new
  INIT (trail wiped; frames from before not drawn again; canvas `data-trail` for the tests). The
  server already refuses every non-GET /api and gamepad take while locked; now the Auton tab
  (change() refuses; canvas and keys ignore; Preview, file pick and History still work) and the
  hardware map editor are view only too. Snapshots hold robot.json, every autos/*.json and every
  *.xml map (managedNames), not which map is active. Preview vs real robot: saturday preview
  6.7 s, sim ~8 s, real robot 13 s (user timed): needs per-step times from the robot. e2e 171.
- **Preview Play/Pause, ⏮ and Loop (2026-11-09):** the button says ▶ Preview / ❚❚ Pause /
  ▶ Play and follows the state every frame (dragging the bar used to pause but leave "Stop").
  Pause cancels the animation frame (a quick pause-play could run two loops, double speed).
  ⏮ goes back to 0 and plays; ↻ Loop (honey when on; on by default, per page) starts again
  at the end. No ✕ close (the user didn't want it); the time shows only seconds elapsed (the
  total is in the Sequence header). e2e 182, screenshot 6b-auton-preview.png.
  Auton file card: the picker is a honey-outlined 📂 dropdown (opens a file); the old "Name"
  box is now "✎ Label" (dashed, with a hint): it is only the label inside the JSON
  (route.name, shown on the robot as From: autos/x.json ("Label")), not the file name, which
  Save as… asks for. tune.js: toggleFavorite bumps `starring` again after its save, so a
  reload that started during the save can't flip the star back (the e2e hit it every run).
  The robot size boxes moved from the Auton file card to their own "Robot Rendered Size" card
  at the bottom (UI only: still saved in each auton as route.robot; only the preview uses it).
  Sequence rows: thin grey border + 5px left edge in their colour (--step: a drive's path colour
  in the same COLORS order, functions grey, Start green). Selected row = outlined all round and
  tinted in its colour; the separate Selected card's border and heading use the same colour. The
  step the preview is on shows a green ▶ for its number. The user tried and rejected full
  coloured borders on every row (selection hard to see) and settings rolling down under the row.
  Robot Rendered Size card is last (after the help text). Sequence header says "Estimated time
  X s" (red with ": over 30 s!" past 30); ↶ ↷ there are undo/redo.
  Field robots: solid ones (start, drive ends, preview) show FRONT inside the front edge instead
  of the heading arrow (turned to never read upside down); faint ones keep the small arrow.
- **Dashboard heartbeat (2026-11-11):** a laptop that switched off Wi-Fi stayed a "viewer" for
  minutes (its reader blocked forever, its sender stuck writing; TCP gives up after ~15 min).
  TelemetryStream.serve pings each WebSocket every 2 s (browsers pong by themselves, no page
  change); DashboardServer sets a 10 s read timeout, and the reader closes the socket when it
  ends (frees a stuck sender). e2e: a raw socket that never answers is dropped, a real one stays.
- **Live tab (2026-11-11):** ▾ collapse on the Field card (not drawn while collapsed) and on the
  Camera card (replaces the Show checkbox; collapsed = no picture requests, so the robot stops
  making them). Both remembered per browser (biobuzz.fieldShown / biobuzz.cameraShown). Chart
  legends: click a line to show only it, click again for all (uPlot setSeries; .off dims). e2e 190.
- **Smoke Test teleop (2026-11-11, helpers/SmokeTest.java, Diagnostics, Tune: Hidden):** soak
  test on a stand. Camera runs as in teleop; every EVERY_SECONDS (10) the next of 5 devices
  runs ON_SECONDS (1) at POWER (1.0, user wanted full power, configurable): drive (all four
  together, through MecanumDrive's directions), intake, shooterPollen, shooterNectar, every servo
  together (4 transport/trigger CR servos + stinger down then up): 5 devices, 50 s a round. Aim lights ignored. Each start is logged
  ("Smoke test" in the robot log) to match a restart to a device. Raw power by name (not the
  mechanism classes). The simulator only lists Field Centric and the auton, so it is
  compile-checked only; first robot run pending.
- **Robustness audit (2026-11-11):** Stop interrupts the OpMode thread at once
  (LinearOpMode.internalOnStopRequested → shutdownNow), so our sleep(20) and Vision's 2 s
  INIT wait end immediately; the auton (iterative) never waits in loop()/stop(). No lock is
  shared between the OpMode and a network write (Dash, RobotDiagnostics, VirtualGamepads,
  RobotSettings are in-memory). Every dashboard thread catches Throwable; Vision's camera-close
  thread and picture encoder now do too (were RuntimeException: an Error there would restart
  the app). Browser: camera picture requests time out after 5 s (a lost request used to stop
  the feed until a refresh). Telemetry card: resize: vertical, height remembered
  (biobuzz.telemetryHeight). Open: FieldCentricJava uses hardwareMap.get for aimLight1/2, so a
  map without them stops teleop at INIT (offered tryGet). e2e 191.
- **Stop timing (2026-11-11, from the SDK's OpModeManagerImpl bytecode):** the SDK gives an
  OpMode's stop() 900 ms (detectStuck(900, "stop()")); if it is still stuck after a force stop it
  calls AppUtil.restartApp: that was likely the old stop/re-INIT "reboots" (old Vision closed the
  portal inside the OpMode, and VisionPortal.close() can block uninterruptibly). EasyOpenCV closes
  the camera in onOpModePostStop, after that timer. libusb "Device handle closed while transfer
  was still being processed" at each stop with the camera streaming (INIT or running) is that close
  cutting off a frame in flight: harmless while the camera reopens at the next INIT.
- **Unsaved changes dialog (2026-11-09):** opening an auton (or New) that has a draft in this
  browser shows #draft-dialog: "Discard them" (back to the robot's copy) or "Keep editing"
  (Esc keeps too); it says when the robot's copy changed since (Save will ask). Came from the
  Mac/PC preview difference: the Mac had old unsaved edits. The small Discard banner stays. e2e 186.
- **Preview fitted to the simulator; Pedro tab removed (2026-10-25):** user timed saturday at
  13 s on one carpet, 8.7 s on another (surface). Preview profile now fitted to sim straight
  drives (6-100 in, 50%, turn 180°): cruise 68.5×1.065, accel = decel 230 in/s², +0.1 s end
  settle, turning while driving stretches the drive by Σ|Δheading|/235 °/s (driveProfile());
  shoot = seconds + 0.1. Within ~0.05 s of the sim per drive; saturday 7.6 s (sim ~8). The
  Pedro tab, dashboard/web/visualizer/, ./build-visualizer and the server's visualizer/
  fallback are gone; a saved tab that no longer exists opens Live. The ~/ftc/Visualizer
  checkout and GitHub fork are left untouched (not used). e2e 145 (the Pedro UI checks went
  with it; saturday's test edits are now made through the API).
- **Mechanisms cleanup (2026-10-26, uncommitted until the user's robot test):** `Mechanism`
  interface (optional update()/telemetry()); Robot keeps a list (`x = add(new X(...))`), one
  `robot.update()` per loop in teleop (`updateMechanisms()`) and auton (also at INIT); Flywheels
  gets the battery via a DoubleSupplier. Bulk reads removed everywhere (user: no timing gain).
  Feeder renamed Triggers (the team's name; telemetry `Triggers`, hidden functions
  `triggersOn`/`triggersOff`). Buttons named `...Button`; Button.toggle()/active removed
  (unused; toggles flip the Tune-tab switches so dashboard and button agree). StandardActions
  renamed AutoStepFunctions (user's pick); `waitUntil(name, cond, limitSeconds)` replaces the
  hand-made timeout in shoot / waitForFlywheels. Teleop timing charts: `Time mechanisms ms`
  replaces intake+servos / shooter. User prefers no one-line methods (mechanisms/ expanded).
  Gamepad drawer legend: option A (user's pick) — `gamepad-controls.gradle` (repo root,
  applied by TeamCode and sim builds) reads each @TeleOp's end-of-line `// label` comments on
  lines that read a gamepad (vars from DashboardGamepads.combine) into controls.json (APK
  assets/biobuzz/, sim classpath /web/; SimHost falls back to it). Teleop header controls
  table removed (user: too many places). Snapshots record `hardwareMap` in manifest.json;
  restore warns which map to pick on the DS when the robot uses another. e2e 147.
- **Robot clock + snapshot delete (2026-10-26):** user saw 1969 history/snapshot names (Control
  Hub clock at epoch until the DS connects; their files were 4-58 min after boot).
  lib/RobotClock: every /api request may send X-Client-Time (api.js, getFile, robot-sync);
  while the robot clock < 2020 that time is used for history/snapshot names (History's time
  comes from the version name, RobotHistory.savedAt; snapshots from manifest time). Setting
  file mtimes was tried and REMOVED: the user checked on the hub, `adb ls` still showed 1969
  (Android shared storage refuses setLastModified). Files list sends 0 for a <2020 mtime; UI
  shows "date unknown" (api.js formatTime). Sim `--unset-clock` starts the robot clock at 0.
- **Test fixtures (2026-10-26, user's request):** e2e uses tests/fixtures/autos/saturday.json
  and tests/fixtures/24621-Biobuzz-Main.xml (frozen; renamed from 24621-Biobuzz.xml 2026-10-31), never the team's real autos/ or robot-config/;
  deploy unit tests patch ROOT / HARDWARE_MAP_DIR to a scratch dir. Park pose check back to the
  fixture's (13.2, 96.07).
  DELETE /api/snapshots?id= + Delete button (locked: refused, greyed). e2e park pose now read
  from autos/saturday.json (the pulled one ends at 16, 96). e2e 148.
- **Flywheel voltage compensation simplified (2026-10-27, user's request):** F = FLYWHEEL_F x
  12.5 / volts (volts limited 9..14, rounded 0.01); FLYWHEEL_F_AT_10V removed (code, repo
  robot.json; the robot's copy warns "unknown" until the next Save/push). Gives 13.75 at 10 V
  vs. the old calibrated 12: watch for overshoot on a low battery. The robot's robot.json had
  compensation OFF and flywheel P 75 / I 0.5 (code defaults P 100/125, I 0).
  Then (same day): driving dips the battery to ~10 V and the scaled F spiked the flywheels ~4%
  (user, robot). F now uses the battery averaged over FLYWHEEL_VOLTS_AVERAGE_SECONDS (default
  1, Tune tab; FlywheelCompensation.Average, exponential, every loop; 0 = raw). Chart
  `Flywheel averaged V`. Robot, tuner and sim all use it. User (2026-10-28): holding tight
  12-13.5 V with the 1 s average; I turned off works, one wheel slightly low.
- **F per flywheel + favorite OpModes (2026-10-28):** FLYWHEEL_F split into POLLEN_FLYWHEEL_F
  and NECTAR_FLYWHEEL_F (both default 11, both compensated; telemetry `Pollen/Nectar
  compensated F`). RobotSettings.Renamed is one-to-one, so the robot's old FLYWHEEL_F warns
  "unknown" until the next Save; both new ones start at 11 (= the old value). The hub runs the
  flywheel PIDF, so I cannot be capped from our code (option kept: our own capped trim).
  OpMode dropdown: ☆ button, Favorites optgroup first (localStorage biobuzz.favoriteOpModes,
  default Field Centric (Java) + Pedro Pathing Autonomous). e2e 151.
- **Alliance + Vision + camera feed (2026-10-30, uncommitted until the webcam is tested):**
  teamcode/Alliance (String ALLIANCE RED/BLUE, saved; Tune dropdown via tune.js CHOICES; teleop
  operator dpad left/right; "Alliance" first telemetry line in teleop and auton INIT).
  mechanisms/Vision (Robot.vision): tryGet WebcamName "Webcam 1" (none: telemetry says so),
  AprilTagProcessor with getBioBuzzTagLibrary, 640x480, inches/degrees; picks a cluster of our
  color, HIVE_TARGET ANY/SCORING/AUDIENCE, height above the tiles >= HIVE_UP_MIN_HEIGHT_IN (38);
  best = most of its tags, then nearest. Camera feed: dashboard/CameraFeed (plain Java; only
  while asked in the last 2 s) <- VisionPortal.getFrameBitmap (annotated) scaled 320x240 JPEG
  60, max 5/s, on a single-thread executor; GET /api/camera; js/camera.js card. Uses
  TextUtils.join (String.join needs API 26; the hub is API 25). Sim: alliance buttons and
  "Hive: no camera in the simulator". e2e 158.
- **Simulated camera (2026-10-30):** geometry from the Competition Manual Section 9 (TU06,
  downloaded to check): HIVE pivots x 59.25 / 84.75, y 72, 43.95 in up; CELLS 18.84 in apart,
  12.04 deep; tips 30 deg; tag clusters on each CELL's underside facing down; SCORING = CELL away
  from the audience (high y), AUDIENCE = audience side. lib/BiobuzzField (positions), lib/
  HiveFinder (shared choice; Sighting.fromCamera turns the SDK's camera x/y/z into ground range,
  bearing (+ = turn left) and height above tiles using Vision.CAMERA_HEIGHT_IN / PITCH_UP_DEG),
  sim/SimCamera (FOV 60x46, 130 in, tags read up to 70 deg side-on, small noise). Up CELL tags
  ~45.6 in, down ~30.2 in -> HIVE_UP_MIN_HEIGHT_IN 38. Unverified on the robot: the SDK's
  cluster pose is the cluster ORIGIN (offset from the tags), so the real height may differ by
  a few inches; check `Hive height in`. Simulator settings RED_HIVE_UP / BLUE_HIVE_UP (match start: red AUDIENCE (south) up, blue SCORING (north) up, per the user). SimCamera.picture() draws the camera's view (cells, projected tags, readable = green) for the Camera card.
- **Sim sends nothing while stopped (2026-10-30):** SimHost's 20 Hz idle telemetry (battery,
  RPMs, pose, "No OpMode running") was removed at the user's request, so after Stop the table
  empties and the charts freeze, like the robot.
- **Simulator demo off by default (2026-10-30):** Simulator.DEMO_DRIVING / DEMO_SHOOTING start
  false (user's choice); `./simulate --demo` turns both on, and the e2e test starts with it.
- **Aim, telemetry cleanup, Live layout (2026-10-30):** lib/AimController (PI on the hive's
  signed angle, + = left/CCW; PI at first, PD since 2026-10-30 (AIM_D added, I removed by the
  user); output turn stick + = clockwise; resets on release/lost hive); Vision.AIM_P 0.02,
  AIM_D 0, AIM_D_MIN_DEG 1, AIM_MAX_TURN 0.75 (was 0.6), AIM_TOLERANCE_DEG 1. **Driver Y** holds aim, robot
  and sim (taken out for a student project in 1203a9e, put back from da92596 at the user's
  request, moved from operator Y to driver Y); while held it replaces the turn stick, and
  MecanumDrive.drive(..., exactTurn) skips the stick deadzone for it. Sim run: 40 deg off -> on
  target in ~0.5 s, ~1 deg overshoot. **Driver Station telemetry (user's layout):** teleop =
  Alliance, Flywheels (READY/spinning up/OFF), Intake, Hive (short: cluster · in · angle), Aim
  (while held), Battery V; auton INIT = Alliance, Route picker (+ problem), Steps, Start;
  auton run = Alliance, Step, Flywheels, Intake, Hive, Battery V. Everything else is Dash.put
  (dashboard only): RPMs/targets/`… error %` numbers, F, hub PIDF, Triggers, Stinger, drive
  Speed %/Heading, Settings status/warnings, X/Y/Heading, Hive ignored/problem.
  lib/Readouts (percentOff, rpmLine) shared with the sim. Live tab: Field card (Path checkbox,
  zoom) then Camera card below (Show checkbox, zoom), right column scrolls when full; zoom =
  fixed centered view dimming the rest with a 100vmax shadow (`.side` is sticky, so it is
  lifted with z-index while zoomed — a body overlay drew over it). Camera feed: long-poll
  `GET /api/camera?after=N` (X-Picture), Vision.CAMERA_FEED_FPS (10); sim pictures drawn on
  their own thread. Gamepad drawer sorts controls: sticks, A B X Y, LB RB, LT RT, D-pad,
  rest, combos last. Tune tab groups flow
  in CSS columns with honey titles. e2e 165.
- **Lock without a PIN; Tune cards drag (2026-10-30):** user asked for no PIN: the top-bar
  padlock is one click to lock / unlock (POST /api/lock {action}); the robot still holds it
  (settings/dashboard-lock.json, `locked` in /api/state), so every browser is view only until
  someone clicks again. It stops accidents, not people. Tune cards move by their ⠿ grip
  (localStorage `biobuzz.groupOrder`; new groups go after the saved ones; a redraw waits until
  the drag ends). e2e 167.
- **Tune favorites (2026-10-31):** ☆ next to each setting stars it; the stars live on the robot
  in `settings/favorites.json` (`{"favorites": ["Group.NAME", ...]}`, saved with PUT /api/file
  against its hash, so one browser never drops another's star). Shared by every browser, refused
  while locked, has History, and `./robot-sync` pulls it into Git. The toolbar's **★ Favorites
  only** (per browser, localStorage `biobuzz.favoritesOnly`) shows just the starred rows and
  drops cards left empty; a hidden group stays hidden. A second browser sees new stars when it
  opens the Tune tab or reloads. e2e 178.
- **Next project ideas (2026-10-27):** ROADMAP.md "Next project ideas" is the one list of
  planned work: A dashboard-built timed functions, B teleop trigger gating on flywheel speed,
  C Auton tab extras (alliance mirror, snapping, reorder, run in sim), D auto reconnect (done),
  E hardware map switching from the dashboard.
- Ideas discussed, not built: packaging as its own repo/library (two artifacts: core dashboard,
  and a Pedro add-on); robot pose on the field in teleop once Pinpoint coordinates are trusted;
  a per-viewer Detail selector; min/max thinning; listing USB cameras from the robot.

Key facts for agents:

- **Shared plain-Java core** (compiled into the app AND the desktop sim):
  `dashboard/{DashboardServer,Dash,RobotHost,Base64Codec,VirtualGamepads}`, `lib/{RobotFiles,RobotSettings,
  Actions,AutoStepFunctions,AutoFunction,AutoFunctions,AutoRoute,AutoSequence}`, `pedro/ForesightConstants`.
  No Android or FTC SDK imports in these, Java 8 syntax, Android 7 APIs only (no
  java.nio.file, no java.util.Base64, no String.join). `-Pdashboard` lint: no NewApi.
- `RobotFiles.root()` is /sdcard/FIRST, or the sim's SD card (`biobuzz.storage` property).
- **Server** on port 8686: static page + JSON API + websocket telemetry (`Dash.put`/`frame`,
  every loop, ring buffer). Files API limited to settings/robot.json, autos/*.json,
  root *.xml (history/ and snapshots/ read-only); PUT validates (routes are fully built against the action list) and supports
  `X-Base-Hash` conflict refusal.
- **Panels removed on this branch (2026-10-23)**: no `com.bylazar` dependency or Maven repo
  (verified: 0 references in the APK; `-Ptuning` still resolves). The dashboard replaces it and
  is in **every** build (`-Pdashboard` / `--dashboard` still accepted, no effect). Lost with
  Panels: the browser virtual gamepad (replaced 2026-10-25 by the Gamepad drawer) and the
  `SAVE_TO_ROBOT` switch (use the Tune tab's Save).
- **Developer API** (guide: `dashboard/DEVELOPER.md`, modelled on FTC Dashboard/Panels):
  `@Configurable` (`teamcode.dashboard.Configurable`) marks settings classes;
  `TeamCode/build.gradle` generates `teamcode.generated.ConfigurableClasses.ALL` from sources
  containing a `@Configurable` line, and `new RobotSettings()` uses it (no runtime scanning; a
  DexFile scan was rejected because TeamCode classes span 7 dex files in debug APKs). The sim
  build generates its own list + mirrors the same way (`sim/build.gradle`). Telemetry:
  `telemetry = new DashboardTelemetry(telemetry)` (implements the SDK `Telemetry`, delegates
  to the Driver Station, `addData` → `Dash.put`, `update` → `Dash.frame`; the SDK skips its
  internal auto-update for non-`TelemetryInternal` telemetry, like FTC Dashboard's
  MultipleTelemetry, so one frame per `update()`). New `Mechanisms` methods should be
  `default` no-ops so the sim needs no change.
- **Android hook** `TeamCode/src/dashboard/java/.../AndroidDashboard` (`@OnCreateEventLoop`,
  starts after 5 s, all errors swallowed). Page packed as `assets/biobuzz/` (originally to
  avoid Panels' `assets/web/`; kept).
- **Routes** `autos/*.json` v2 (`lib/AutoRoute`): start, paths (points = start, controls, end;
  heading linear/constant/tangential; speedPercent; events {at, action, params}), steps
  ({follow} | {action, params}). `PedroAutonomous.ROUTE` (a robot.json setting) picks the file,
  D-pad at INIT cycles; no file → INIT shows the problem (the old `paths/` Java-export
  reader, `update-paths` and their tests were removed on this branch 2026-10-23).
- **Simulator** `sim/` (own Gradle build, `./simulate`): compiles the shared core from TeamCode
  plus generated mirrors of the settings classes (same simple names, so robot.json is shared;
  regenerated from the real sources every build). Physics: hub velocity PIDF formula, 20 ms
  velocity sampling, voltage-dependent motor, shots, battery sag, mecanum chassis with Pedro's
  real Follower/Foresight through `SimPedro` Localizer/Drivetrain adapters.
- **Visualizer fork** github.com/forlack/Visualizer branch `biobuzz`: `src/lib/robot/`
  (RobotPanel, route export/import, field markers), `robotEvents` on paths, `robotAction` on
  sequence wait items, service worker removed (it cached the dashboard's `/`). Side panel
  has two tabs (2026-10-24): **Paths** (start point, selected path) and **Auton Sequence**
  (RobotPanel); both stay mounted, the choice is remembered in localStorage. (History: the
  tab and its build were removed 2026-10-25.)
- `./robot-sync` (HTTP to the dashboard, adb fallback; state in `.robot-sync.json`, ignored).
- Tests: `python3 -m unittest discover -s tests`; `node tests/e2e/dashboard.e2e.mjs` (165
  browser checks vs a fresh sim on 8687; headless Chromium from ~/.cache/ms-playwright).
  Kill a stray test sim with `pkill -f "[-]-port 8687"` (a bare `pkill -f biobuzz-sim` matches
  the agent's own shell). The user's `./simulate` runs from a private copy of the build, so
  rebuilding never crashes it, but it must be restarted to pick up changes.
- **Hardware maps** (`web/js/hardware.js`): any `*.xml` on the robot can be opened (picker marks
  the active one "(in use)", read from `RobotConfigFileManager.getActiveConfig()`); New map
  (Control Hub + IMU, optional Expansion Hub at an address, default 2), Save as copy, add/remove
  the one Expansion Hub, Control Hub always listed first (file order kept), webcams and other
  root-level USB devices shown for renaming (serials come from a Driver Station scan). Saving
  an unchanged map reproduces 2222-Config.xml byte for byte (checked 2026-10-23).
  `POST /api/hardware/active` → `RobotHost.useHardwareMap`: the sim switches (remembered in
  `<sdcard>/.sim-active-config`); Android returns Driver Station steps. `REQUIRED` in
  hardware.js lists the device names the Java code needs; keep it in step.
- **Adding things** (settings, Dash values, auton functions via Mechanisms + AutoStepFunctions +
  SimMechanisms): see "Adding things" in dashboard/README.md.
- **Robot cost: measured by the dashboard itself, in loop ms.** Dash times its own put/pose/
  frame calls and adds `Dashboard ms` to every frame (`Dash.COST_KEY`; direct in-loop cost).
  The user cares about loop time, not CPU %: the Live toolbar shows `Loop X ms · dashboard +Y ms
  · KB/s`. `/api/state` "load" (Robot tab Load card): viewers, loopMs, dashboardMs, KB/s, and
  for diagnosis dashboard CPU (send thread, % of one core) and whole-app CPU (/proc/self/stat,
  % of one core, assumes 100 ticks/s). `Loop ms` itself is still sent by each OpMode (a
  central one in Dash.frame would also time the sim's 20 Hz idle frames). `./dashboard-load [--url ...]` prints 0/1/2 viewers. Sim on
  the desktop after the stream rewrite: ~0.3% of a core total for 1-3 viewers, 14 KB/s
  (~145 B/loop) per viewer (was 40 KB/s, 410 B/loop), no loop-time change (the sim paces
  itself at 100 Hz, so only the robot can show a loop-time cost). Not yet measured on
  the Control Hub. Knob (setting, Tune tab): `DashboardConfig.MAX_SAMPLES_PER_SECOND` (0 = every
  loop). Stream (`TelemetryStream`): one thread builds each batch once (20/s) for all viewers;
  names sent once per connection then values by position, text only on change; viewers not on
  the Live tab send `{type:subscribe, frames:false}` and get status only. Browser decoder:
  `dashboard/web/js/frames.js`. Teleop battery read throttled to
  4 Hz (a voltage read is a hub transaction).

## Competition update — 2026-10-24

**Merged into `dashboard` on 2026-10-24** (merge of main `3d9495f`): compensation and
STINGER_DOWN 0.42 brought over; the formula is in `lib/FlywheelCompensation.java` (plain Java,
shared with the simulator; FieldCentricJava.compensatedFlywheelF delegates). On this branch
the "Panels" settings below are on the Tune tab; teleop's one 4 Hz battery read (lowest hub)
feeds both the F and `Battery V`; teleop and auton show `Flywheel compensated F`. The route
changes went into `autos/saturday.json` (start y 9, path2 end heading 90°); the main-only
Pedro export reader (`PedroPathExport`, `paths/`) stays removed here. Check the robot's saved
robot.json: a saved `FLYWHEEL_F = 12` overrides the new 11 default. **`FLYWHEEL_FIXED_F` removed
on this branch** (user's call, 2026-10-24): compensation off now uses `FLYWHEEL_F` at every
voltage (11, not main's 12; set FLYWHEEL_F = 12 for the pre-competition behaviour). A saved
FLYWHEEL_FIXED_F in robot.json only gives a settings warning; the next Save drops it. FlywheelTuner still writes
one FLYWHEEL_F (now meaning F at 12.5 V).

**Drive velocity mode removed on this branch** (2026-10-24, user's request): it was never
reachable (no button toggled it, START_IN_VELOCITY_MODE was false), so `MecanumDrive` lost
START_IN_VELOCITY_MODE, TUNE_PIDF and VEL_P/I/D/F; the drive motors are always
RUN_WITHOUT_ENCODER (raw power), as before. The Driver Station "Drive mode" line went with it.
Saved values for those names only give a settings warning until the next Save.

Local competition main now applies voltage-compensated flywheel F in TeleOp and
PedroAutonomous: linear F=11 at 12.5 V, F=12 at 10 V, clamped outside this range.
Panels FLYWHEEL_VOLTAGE_COMPENSATION (default true) toggles this live in both
OpModes; false uses FLYWHEEL_FIXED_F (default 12, prior competition behavior).
Panels FLYWHEEL_F is the 12.5 V endpoint; FLYWHEEL_F_AT_10V is the low endpoint.
Voltage sampled at 4 Hz, lowest positive finite hub reading, previous value if invalid.
F is rounded to 0.01 and sent only when coefficients change. Intake PIDF unchanged.
Dashboard shows battery V and applied F. Prior discussions never landed compensation.
Current path start updated to (56,9,270°), park endpoint heading now 90°; sequence remains path1, shoot 3.5s, path2 park.
Reader now accepts Pedro imports/class wrapper as well as snippets; exclude webpage text.
Stinger-down default is 0.42. User confirmed autonomous and TeleOp auto-queue worked
on competition day. Panels telemetry intermittently froze; cause unconfirmed (hub
unreachable for log inspection). Do not attribute the earlier auton failure conclusively
to export format: user reports no file edit at that time, and failure logs are unavailable.
After competition, user requested these tested changes pushed to main and will integrate
into dashboard themselves. Dashboard branch has not been deployed or merged here.

## Robot settings and the no-rebuild roadmap — 2026-10-22

- **Event Saturday 2026-10-24** with one autonomous (the current path-file route). Keep
  changes before then low-risk; roadmap steps 2–4 come after.
- **`robot.json`:** `lib/RobotSettings` saves every public static setting of
  `FieldCentricJava.SETTINGS` (`FieldCentricJava`, `MecanumDrive`) to
  `/sdcard/FIRST/settings/robot.json` when Panels `RobotSettings.SAVE_TO_ROBOT` is turned on
  (teleop loop), and loads it at INIT in teleop and `PedroAutonomous`. Reloads only when the
  file's mtime changed, so unsaved Panels edits survive re-INIT. Bad values warn and keep
  the default; an unreadable file falls back to `robot.json.bak`, then to code defaults.
  `@RobotSettings.NotSaved` marks live switches (`FLYWHEELS_ON`). Repo copy:
  `settings/robot.json` via `./robot-sync pull|push`. Details: `settings/README.md`.
- **AutoTune is opt-in.** Its NanoHTTPD server starts unconditionally whenever the
  `tuning` library is in the APK (a Sinister `OnCreateEventLoop` hook; no off switch), and it
  crashed the RC app at boot once. `Tuning.java` and `procedures/` moved to
  `TeamCode/src/tuning/java`; `TeamCode/build.gradle` adds that folder and the dependency
  only with `-Ptuning`. Deploy with `./deploy-linux --tuning` (or `./deploy --tuning`) to tune;
  a normal deploy removes it again. Verified: normal APK has no autotune classes.
- **Flywheel Tuner** (`helpers/FlywheelTuner`, Diagnostics): *superseded on branch
  `dashboard` 2026-10-24 (see the top section); this describes main's.* Both flywheels at their
  robot.json target RPMs. F from a two-point speed-vs-power line (0.4 and 0.8 power, no
  encoder) solved for the power at target: F = 32767 × power / target ticks/s. P from step
  tests (70% → 100%) at 0.25–3× the current P: fastest settle within 2% with overshoot ≤ 5%
  and wobble ≤ 1.5%; fallback = closest to target. A applies (shared FLYWHEEL_F = average of
  the two) and saves robot.json. Scoring checked in a desktop simulation; untested on hardware.
- `@Sorter` annotations removed from `FieldCentricJava` (Panels order only; user found it
  bulky).
- **Roadmap** for autos as JSON and our own Pedro visualizer with robot actions on paths:
  `ROADMAP.md`.

## Desktop handoff — 2026-10-22 (main; superseded on branch `dashboard`)

On `main` the auton is the pasted Pedro export in `paths/` (auto.java.txt + auto.json,
uploaded by deploy and `./update-paths`). On `dashboard` those are removed: `autos/*.json`
holds whole autons and deploy uploads only autons the robot does not have. Hub is Android
7.1.2: use FileInputStream, never java.nio.file. Intake default 700 RPM. Run deploy-linux
from the user's terminal, never an agent session. Never invent hardware changes.

## Hardware

> **Current code targets Team 24621's competition robot.** The test-platform notes
> below are historical; current Pinpoint and Foresight values were supplied on 2026-10-17.
>
> Everything about the *setup* transfers to the competition bot — SDK version, Pedro
> integration, Panels, the OpMode structure, the toolchain. **The measured constants do
> not.** Pod offsets, `xVelocity`/`yVelocity`, zero-power acceleration, predictive braking,
> and `mass` are all properties of this specific chassis. Budget a full re-tune when the
> competition robot exists: Offsets Tuner → velocity → zero-power → PIDs.

| Device | Serial / Address | OS | Notes |
|---|---|---|---|
| REV Driver Hub | `B67DRMNXYT` | Driver Hub OS **1.2.0** (current) | `PX30_RDS`, Android 10 |
| REV Control Hub | `0ef75e560c41cbdf` | Control Hub OS **1.1.6** (current) | `ch_v1_box`, Android 10 |

### Robot configuration (`2222-Config.xml`)

Forward/backward (X) odometry pod physically flipped on 2026-10-15: current Pedro
`xPodDirection` is FORWARD, `yPodDirection` remains REVERSED. Measured competition-robot offsets (2026-10-17) are
`xPodOffset = 0.20296776388573837` inches and `yPodOffset = 0.2779039060036967` inches. Historical test-chassis measurements below
do not describe this mounting. Verify with Localization Check: pushing forward increases X.

Hardware names are case-sensitive. Updated from the XML on 2026-10-10:

| Device | Name | Hub | Port | Type |
|---|---|---|---|---|
| Motor | `frontLeft` | Control Hub (173) | 0 | goBILDA 5202 |
| Motor | `backLeft` | Control Hub (173) | 1 | goBILDA 5202 |
| Motor | `intake` | Control Hub (173) | 2 | goBILDA 5202 |
| Motor | `shooterNectar` | Control Hub (173) | 3 | goBILDA 5202 |
| CR servo | `transportNectar` | Control Hub (173) | 0 | continuous rotation |
| CR servo | `triggerNectar` | Control Hub (173) | 1 | continuous rotation |
| Motor | `frontRight` | Expansion Hub 2 (2) | 0 | goBILDA 5202 |
| Motor | `backRight` | Expansion Hub 2 (2) | 1 | goBILDA 5202 |
| Motor | `shooterPollen` | Expansion Hub 2 (2) | 2 | goBILDA 5202 |
| CR servo | `transportPollen` | Expansion Hub 2 (2) | 0 | continuous rotation |
| CR servo | `triggerPollen` | Expansion Hub 2 (2) | 1 | continuous rotation |
| Servo | `stinger` | Expansion Hub 2 (2) | 2 | positional |
| Odometry | `pinpoint` | Control Hub (173) | I2C bus 0 (shares it with the IMU; DS slot 1) | goBILDA Pinpoint |
| IMU | `imu` | Control Hub (173) | I2C bus 0, port 0 | Control Hub BHI260AP |

The drivetrain is split across both hubs. Motor names changed from `FrontLeft`,
`BackLeft`, `FrontRight`, `BackRight` to `frontLeft`, `backLeft`, `frontRight`,
`backRight`; TeleOp, Pedro and Motors Test use the new names. Existing intake and
pollen-trigger code keeps the same names despite the port changes. TeleOp now controls
both shooters, both transport servos and both triggers. Intake toggles on B; bumpers
hold the matching gates open. Shooters and transports run continuously after PLAY.
The pollen shooter, transport and trigger use REVERSE direction with positive power.

**The config XML is versioned** at `robot-config/2222-Config.xml` (pulled 2026-10-09). Push
it to a hub with `./deploy -m` / `./deploy-linux -m` (pushes `robot-config/*.xml` to
`/sdcard/FIRST/` before the install, so the app restart loads it), then Activate on the DS if
it isn't already the active config. Re-pull and commit
after every DS config change, or the repo copy goes stale. See README.

Drivetrain is **mecanum**. TeleOp IMU orientation: logo **DOWN**, USB **LEFT** (updated 2026-10-10).
Motor directions: `frontRight`/`backRight` FORWARD, `frontLeft`/`backLeft` REVERSE. All BRAKE.

The **Pinpoint** is the key asset for Pedro — it's a dedicated odometry computer, so Pedro
should use its `PinpointLocalizer` rather than drive-encoder odometry.

**Odometry pod mounting:** goBILDA **4-bar** pods, both on the robot's **back bar**, ~6"
apart. Chassis is ~16×16", so the center of rotation is ~8" from the back edge. Measured
offsets are `strafePodX = 6.15` and `forwardPodY = 2.125` (Offsets Tuner, mean of 4 spins,
2026-08-04). The earlier figures `-7.0` / `3.2` were taken before `strafeEncoderDirection`
was corrected to REVERSED and are **invalid** — see `Constants.java`.

Pedro models only **one offset per pod**: the perpendicular distance that determines how
rotation contaminates that pod's reading. The forward pod's fore/aft position and the strafe
pod's left/right position are not part of the math, so the 6" spacing never appears in
`Constants.java`.

### Where to mount pods on the NEXT robot

**Minimize each pod's offset from the center of rotation.** Rotating at rate `w`, a pod at
perpendicular distance `d` reads a spurious `w * d`. The Pinpoint cancels it using the
configured offset, but the leftover error scales with `d` — both from heading-rate error and
from error in the measured offset. At `d = 0` there is nothing to cancel.

| Pod | Ideal | Test platform |
|---|---|---|
| Forward / parallel | on the centerline, `forwardPodY ~ 0` | 2.125" |
| Strafe / perpendicular | at the center of rotation, `strafePodX ~ 0` | **6.15"** |

> **Do NOT apply 3-pod reasoning here.** In a classic dead-wheel setup two parallel pods
> derive heading from their difference, so a wide separation improves angular resolution.
> The **Pinpoint has its own IMU** for heading (`recalibrateIMU`, `resetPosAndIMU`,
> `yawScalar`), so pod SEPARATION is irrelevant. Only each pod's offset from the center of
> rotation matters, and smaller is better.

This is a refinement, not a correctness issue — the offsets exist so imperfect mounting works.
It matters most in autos with lots of rotation, where the error accumulates.

### Dead-wheel odometry math (reference — the Pinpoint does this in firmware)

Worth understanding because it is *why* the offsets exist. **This is the classic 3-pod
derivation, which our Pinpoint does NOT use for heading** — it has its own IMU.

Two parallel pods, `gap` apart, with +X forward, +Y left and counter-clockwise positive:

```
dTheta   = (dR - dL) / gap               # R travels further => turning LEFT (CCW, positive)
dForward = (dL + dR) / 2                 # symmetric pods; cancels rotation
dStrafe  = dPerpPod - dTheta * d_perp    # remove the perpendicular pod's rotation share
```

`d_perp` is the perpendicular pod's fore/aft offset — exactly `strafePodX`. **That
subtraction is what the offsets are for.** Get its sign wrong and the robot spirals.

Mind the sign convention: a point on the **left** moves *backward* when rotating CCW, so the
left pod reads **less**. Hence `(dR - dL)`, not the reverse.

Then rotate the robot-frame delta into field coordinates. Using the mid-step heading is the
cheap approximation:

```
theta_mid = theta + dTheta/2
dx_field  = dForward*cos(theta_mid) - dStrafe*sin(theta_mid)
dy_field  = dForward*sin(theta_mid) + dStrafe*cos(theta_mid)
```

The robot actually traces an arc, not a chord. The exact integration (the "pose exponential"
that Pedro and Road Runner use) is:

```
dx_arc = ( dForward*sin(dTheta) + dStrafe*(cos(dTheta) - 1) ) / dTheta
dy_arc = ( dForward*(1 - cos(dTheta)) + dStrafe*sin(dTheta) ) / dTheta
# then rotate by the PREVIOUS heading; guard dTheta ~ 0 to avoid dividing by zero
```

The two agree to many decimals at small `dTheta`; the difference shows up in fast tight
turns, where the chord cuts the corner and the error accumulates across a whole auto.

**Robot network:** competition SSID is `24621-RC`, team **24621**. The Control Hub
is the AP at **192.168.43.1**. Credentials remain outside Git in private deploy settings.
The historical filename `2222-Config.xml` does not determine the Wi-Fi or team name.

The laptop's normal WiFi (10.0.0.x) **cannot reach the robot**. To talk to the
Control Hub, either plug in USB (preferred — keeps internet) or join its Wi-Fi.

---

## Software versions

Both sides must match or the Driver Station nags about it (warning only, but it fails
competition inspection).

- FTC SDK / Robot Controller: **12.0** (BIOBUZZ, 2026-2027 season)
- Driver Station app: **12.0** — must be updated to match, or the DS nags
- Pedro Pathing: **2.1.2** — builds clean against 12.0, verified 2026-09-12
- Panels dashboard: **fullpanels 1.0.13** (Field 1.0.7; BIOBUZZ field images)
- Gradle **9.1.0** (repo wrapper), AGP **8.13.2**, JDK **17**
- Android Studio **Narwhal 3 Feature Drop or later** is now required by FIRST

### Upgraded 11.2 -> 12.0 on 2026-09-12 (release day)

`git merge v12.0` conflicted on **README.md only**. Both gradle files auto-merged
correctly — the SDK deps went to `12.0.0` and our three Pedro/Panels lines survived
untouched, as did `compileSdk 34`. Stock 12.0 still ships `compileSdkVersion 30`, so that
bump is still ours to carry.

The toolchain jump is the real content of this release: Gradle 8.9 -> 9.1.0 and AGP 8.7.0
-> 8.13.2, and the root `build.gradle` moved from `buildscript { classpath ... }` to a
`plugins {}` block. JDK 17 still works. Gradle warns that deprecated features make the
build incompatible with **Gradle 10** — that is upstream's problem to fix, not ours.

**Breaking change we dodged:** AprilTag detections are now singleton-or-cluster, and legacy
`for (AprilTagDetection d : detections)` loops no longer compile. Nothing in `TeamCode/`
uses AprilTag, so we were unaffected — but the reference artifact's AprilTag boilerplate is
now out of date, and any new vision code must check `instanceof AprilTagSingleDetection`
first. See <https://ftc-docs.firstinspires.org/apriltag-clusters>.

> **BIOBUZZ AprilTags MOVE**, so FIRST says they are not suitable for absolute field
> localization. Odometry carries the localization load this season; tags are for aiming.

> `v11.2.1` was a source-only tooling patch with no APK assets — superseded by 12.0.

---

## Toolchain layout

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

## Repo modifications vs. stock SDK

Two tracked files differ from upstream. Both are required by Pedro.

**`build.dependencies.gradle`**
```gradle
maven { url = "https://mymaven.bylazar.com/releases" }   // Panels only

implementation 'com.pedropathing:ftc:2.1.2'        // Maven Central; pulls in :core
implementation 'com.pedropathing:telemetry:1.0.0'  // Maven Central
implementation 'com.bylazar:fullpanels:1.0.13'     // bylazar maven
```

**`build.common.gradle`** — `compileSdkVersion 30` → `compileSdk 34`.
Pedro's androidx transitives refuse to compile against 30. `minSdk`/`targetSdk` are
**unchanged**, so runtime behavior matches stock. The official Pedro Quickstart makes the
same bump, so this is sanctioned, not a hack.

`local.properties` (points at the SDK) is gitignored and won't follow to a team repo.

---

## Panels dashboard

> **Branch `dashboard`:** Panels is removed there (replaced by the Total Chaos Dashboard).
> This section describes `main`.

Auto-starts — **no glue code required**. `com.bylazar.panels.Panels` carries
`@WebHandlerRegistrar`, `@OnCreateEventLoop`, and `@OpModeRegistrar`, so the SDK's
annotation scanner wires it up when the RC app boots.

| Port | Purpose |
|---|---|
| **8001** | HTTP / dashboard UI |
| **8002** | WebSocket (live data — forward this too or the UI stays static) |
| 5800/5801/5805/5807 | Limelight proxy plugin |

**Access over USB** (no need to join robot WiFi):
```fish
adb forward tcp:8001 tcp:8001
adb forward tcp:8002 tcp:8002
# then http://localhost:8001
```
**Access over robot WiFi:** `http://192.168.43.1:8001`

> Hitting `/` immediately after RC boot returns the 27-byte string
> `Panels has not started yet.` — that's a startup race, not a failure. It resolves within
> seconds. `/app` serves the real UI the whole time.

### Panels shows *only* what an OpMode sends it

It is not a passive monitor — it draws nothing unless running code calls into it. A blank
dashboard with a lone "Templates" button almost always means **no Panels-aware OpMode is
running**, not a broken install. Templates only define widget layout; they don't produce data.

**Blocks OpModes cannot drive Panels.** The API is Java-only (`PanelsTelemetry`,
`PanelsField`, `@Configurable`). Team 24620's existing teleop `Field Centric (Best)` is a
Blocks program, so it will never populate the dashboard. Pedro Pathing is likewise Java-only
— porting that teleop to a Java OpMode in TeamCode is a prerequisite for both.

Debug order when the dashboard looks dead:
1. `adb logcat | grep -iE "switch to OpMode"` — is a Panels-aware OpMode actually running?
2. Did you press **PLAY**, not just INIT?
3. Is port **8002** forwarded? Without it the page renders but never updates.
4. Gamepad values need a controller bound on the DS (**Start + A**).

### Why "Enable/Disable Panels" has no Android icon on the DS

Cosmetic upstream omission, not a problem with our setup. The DS picks an OpMode's icon from
`OpModeMeta.Source` (`ANDROID_STUDIO`, `BLOCKLY`, `ONBOTJAVA`, `BUILTIN`). Panels builds its
entry with `setName`/`setFlavor`/`setGroup` and never calls `setSource`, and the `Builder`
constructor leaves `source = null` — so there is no icon to draw. Our OpModes get
`ANDROID_STUDIO` automatically from the `@TeleOp` annotation scanner.

### The gamepad plugin is a virtual controller (browser → robot)

Common misread. Panels' gamepad feature does **not** display the Driver Station's controller.
`Plugin.onMessage` accepts `gamepad0`/`gamepad1` JSON **from the browser** and feeds it into
the robot; `asCombinedFTCGamepad()` merges it with the real DS gamepad. It's for driving the
robot from a controller plugged into your laptop.

The OpMode must opt in, in Java:
```java
Gamepad g = PanelsGamepad.INSTANCE.getFirstManager().asCombinedFTCGamepad(gamepad1);
```
Blocks cannot call this, so browser gamepad input is unreachable from Blocks OpModes.

API (verified against the AARs, not docs):
```java
TelemetryManager t = PanelsTelemetry.INSTANCE.getTelemetry();
t.addData("k", v); t.update(telemetry);   // passing telemetry mirrors to Driver Station

FieldManager f = PanelsField.INSTANCE.getField();
f.setOffsets(FieldPresets.INSTANCE.getPEDRO_PATHING());
f.setStyle(fill, outline, width); f.moveCursor(x, y); f.circle(r); f.update();
```
`@Configurable` on a class exposes its `public static` fields for live editing in the browser.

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
adb forward tcp:8001 tcp:8001; adb forward tcp:8002 tcp:8002   # forwards drop on every install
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

### Live variable tuning

Any `public static` field on a `@Configurable` class appears in the Panels **Configurables**
panel and can be edited while an OpMode runs — changes land on the next loop iteration.
Supports double/int/boolean/String/enum. Must be `static`; instance fields are not scanned.

**Values are not persisted** — they revert to source defaults on RC restart. Bake keepers
into the source.

Verified live on the hub via the WebSocket:
`{"fieldName":"NORMAL_MULTIPLIER","type":"DOUBLE","value":"0.5"}`

> Configurables are pushed over the **WebSocket (8002)** in an `initialConfigurables` message
> on client connect — they are **not** on any HTTP endpoint. Probing `/api/configurables`
> proves nothing. `scratchpad/wsprobe.py` is a dependency-free raw-WS client for checking.

---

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
# dashboard: http://192.168.43.1:8001   (no adb forward needed on this network)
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
ANDROID_SERIAL=0ef75e560c41cbdf ./gradlew :TeamCode:installDebug   # Control Hub over USB
ANDROID_SERIAL=192.168.43.1:5555 ./gradlew --offline :TeamCode:installDebug
```

This also matters for plain adb commands: `adb -s 0ef75e560c41cbdf logcat` etc., or you may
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
4. **Sync**, on real internet. Studio fetches Gradle 9.1, the FTC SDK, Pedro and Panels.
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

`FtcRobotController/.vscode/settings.json` exists with completion tuning. Harmless, but moot
for Java. `.vscode/` is NOT in `.gitignore` (only `.idea/` is), so it shows in `git status`.

## Environment gotchas

- **After `installDebug`, port forwards go stale.** The RC app restarts as a new process and
  the old forward points at a dead socket — `curl` returns nothing (exit 52) even though
  Panels is running fine. Fix: `adb forward --remove-all` then re-add both ports. Check
  logcat for `PANELS:` lines before assuming Panels is broken.
- **Shell cwd resets between tool calls.** Always `cd /home/chase/ftc/FtcRobotController &&`
  in the same command as `./gradlew`, or the build silently fails with
  `no such file or directory: ./gradlew`. Don't let a grep filter swallow that error.
- Verify compile-classpath claims with a **negative control** (import a bogus class, confirm
  it fails) — a clean build can otherwise be a no-op `UP-TO-DATE` task.
- The Driver Hub has **no `curl`**, so you can't probe the robot's HTTP endpoints from it.
  `ping` works.

---

## Status

Done:
- [x] Toolchain from scratch; builds with zero environment variables
- [x] SDK 12.0 (BIOBUZZ, 2026-2027), merged on release day 2026-09-12
- [x] Panels 1.0.17 (BIOBUZZ field images)
- [x] **Pedro Pathing 3.0.1**, merged 2026-10-03 and verified on the test chassis:
      AutoTune ran, Tests pass, Localization Check reads correctly, the out-and-back test path
      returns to its start
- [x] Found and fixed a real AutoTune bug (Pinpoint pods always reported FORWARD); our copy is
      fixed and **upstream PR #115 merged 2026-10-08**
- [x] Teleop framework (`lib/`) hardware-verified; stick deadzone added
- [x] Autonomous framework `lib/AutoSequence` with follow / run / wait / `at()` markers /
      `aimAt()` / `turnTo()`
- [x] First mechanisms written by the student: `intake` motor (toggle) and `triggerPollen`
      CR servo (hold), plus `toggle()`/`active` added to `Button`

Next:
- [ ] **Tune the velocity motors** with F = 12 as the start (see Velocity motors below):
      check each settles at target, then trim F per motor, then P
- [x] Re-copied upstream `PinpointTuner.java` and `ForesightTuner.java` (2026-10-14); both now
      match Quickstart master exactly. Pedro libs are still the latest (revhub 3.0.1, tuning 1.0.1)
- [ ] Upstream **Quickstart PR #120** (opened 2026-10-14): `Tests.java` Line/Curve/Interpolation
      ignored the Distance input (a local `double distance = 48;` shadowed the field). Fixed
      locally the same way and verified on hardware; re-copy upstream once it merges
- [x] Removed `PanelsDemo`, `TemplateTeleOp`, `TemplateAutonomous` and `NEXT_STEPS.md`;
      moved `MotorsTest` and `LocalizationCheck` into `helpers/` (2026-10-22)
- [ ] Optional: rename the robot SSID and config file to the real team number; delete the
      16 MB of stale `/sdcard/FIRST/java/srcBackups/` zips

Competition-robot Pinpoint and Foresight results supplied on 2026-10-17 are applied in
`pedro/Constants.java`. Drivetrain names/directions are unchanged. Run the Tests procedure
after deployment to validate these values on hardware.

---

## OpModes in TeamCode

| Class | DS name | Group | Purpose |
|---|---|---|---|
| `FieldCentricJava` | Field Centric (Java) | Drive | Java port of the Blocks teleop |
| `helpers.MotorsTest` | Motors Test | Diagnostics | Robot- and motor-level direction checks |
| `helpers.LocalizationCheck` | Localization Check | Diagnostics | Pinpoint direction and distance check |
| `helpers.FlywheelTuner` | Flywheel Tuner | Diagnostics | Cycles the flywheels low/target until STOP; tune F, P, I, D live on the Tune tab |
| `PedroAutonomous` | Pedro Pathing Autonomous | — | Out-and-back path, state machine |
| `pedroPathing.Tuning` | Tuning | — | Official Pedro tuning suite (menu of routines) |

---

## Pedro Pathing

Files live in `TeamCode/.../teamcode/pedroPathing/`:

- **`Constants.java`** — hand-written for this robot. Mecanum + Pinpoint localizer.
- **`Tuning.java`** — copied **verbatim** from the official Pedro Quickstart (1792 lines,
  one `@TeleOp` that presents a menu via `SelectableOpMode`). Don't hand-edit; re-fetch from
  the Quickstart if it needs updating.

`Tuning.java` depends on exactly one thing: `Constants.createFollower(hardwareMap)`.

### Driving the Tuning menu

`Tuning` extends `SelectableOpMode`, which presents **nested folders** — the top level is only
`Localization`, `Automatic`, `Manual`, `Tests`, `Swerve` (ignore Swerve; we're mecanum).
Entries like "Localization Test" live one level down.

Input is handled in **`init_loop()`**, so you navigate **after INIT and before PLAY**:

| Button | Action |
|---|---|
| D-pad Up/Down | move highlight |
| **Right Bumper** | select / enter folder |
| **Left Bumper** | go back |

Gamepad must be bound on the DS (**Start + A**) or nothing registers.

**Offsets Tuner** (in the Localization folder) derives `forwardPodY`/`strafePodX` by spinning
the robot — more accurate than measuring to an eyeballed center of rotation.

**Pinpoint confirmed alive on the I2C bus:**
`goBILDA® Pinpoint Odometry Computer  odo  module 173; bus 1; addr7=0x31`

`GoBildaPinpointDriver` ships in **FTC SDK 11.2** (`com.qualcomm.hardware.gobilda`) — no
external driver dependency needed.

### Constants still to fill in

`Constants.java` marks these `TODO-MEASURE` / `TODO-TUNE` / `TODO-CONFIRM`. Paths will not
follow correctly until they're real:

| Value | Source |
|---|---|
| ~~`forwardPodY` = 3.2, `strafePodX` = -7.0~~ | **DONE** — Offsets Tuner, 2026-08-03 |
| ~~`encoderResolution` = 4-bar~~ | **DONE** — confirmed by team |
| ~~`mass` = 5.0 kg~~ | **DONE** — confirmed by team |
| `xVelocity` / `yVelocity` | Forward/Lateral **Velocity** tuners (Automatic folder) |
| `forward`/`lateralZeroPowerAcceleration` | Zero Power Acceleration tuners |
| PIDF coefficients | PID tuners, translational → heading → drive |

Tuning order matters — later steps assume earlier ones are correct. Do velocity and
zero-power-acceleration **before** PIDs: those are feedforward, so bad values make the PIDs
fight wrong predictions. Tuning PIDs first is wasted effort.

Run tuners on the **competition surface** — foam tiles vs. hard floor changes both velocity
and braking.

**Deploy state (2026-08-04):** the hub runs a build functionally identical to the repo. Edits
since the last successful `installDebug` are comments only. Constants are complete enough to
follow paths now; remaining placeholders (`xVelocity`, `yVelocity`, zero-power accel, PIDs)
affect *quality* of following, not whether it runs.

### ⚠ Upstream bug: lateral tuners say "right", actually go LEFT

**Both** lateral tuners in the *Automatic* folder command `setTeleOpDrive(0, 1, 0, true)`
(positive lateral) while their telemetry says the robot will run **to the right**. Positive
lateral is **LEFT**.

Proof, from Pedro's own reference teleop in the same file (~line 183):
```java
follower.setTeleOpDrive(-gamepad1.left_stick_y, -gamepad1.left_stick_x, ..., true);
```
FTC's `left_stick_x` is positive to the right, so negating it means stick-right passes a
NEGATIVE lateral. For that teleop to be correct, negative lateral = right, therefore
**positive lateral = left** (standard +Y convention). Pedro's own docs also say left.

Affected lines (upstream master, 2026-08-04): **486**, **662** (javadoc), **691**.

Reported upstream twice — Quickstart **#12** (closed 2025-09-27) and **#22** (closed
2025-12-27) — and **neither fix landed**. Quickstart has issues **disabled**, which likely
explains the bulk closures.

**FIXED UPSTREAM.** A PR from this workspace was merged on 2026-08-05:
<https://github.com/Pedro-Pathing/Quickstart/pull/84> — approved by BeepBot99, merge commit
`d3aea9c`. Note the repo: **`Pedro-Pathing/Quickstart`**, not `Pedro-Pathing/PedroPathing`
(where #84 is an unrelated PR by another author). The local `Tuning.java` still carries the
old text until it is re-copied from upstream.

**Impact is cosmetic** — lateral velocity and deceleration are symmetric, so tuning numbers
are still valid. But it cost this team hours: the robot moved left as instructed-otherwise,
and we wrongly suspected motor directions and localizer config. **Trust the robot, not the
telemetry text, on lateral direction.**

### Pedro 3.0.0 — released 2026-09-10; ADOPTED 3.0.1 on 2026-10-03

Historical reasoning below, kept for context. We took **3.0.1** after it had a patch release.

We build against **2.1.2**. v3.0.0 is a major release and changes things we have already
done, so it was deliberately deferred rather than skipped:

- **Foresight** replaces Predictive Braking — our measured `kLinear 0.0574 / kQuad 0.00376`
  are Predictive Braking constants and would stop applying.
- **New Path API**, "much less verbose" — breaking changes to `PedroAutonomous`.
- **Pose Factory** — a new way to build poses, so `Constants.java` likely shifts.
- **AutoTune** — a robot-hosted tuning webpage that replaces the `Tuning.java` OpMode.

Reasoning for waiting: it was two days old, and taking it the same day as the SDK 12.0 jump
would have made any failure impossible to attribute. The argument *for* taking it is real
though — we are between robots, every constant gets re-measured on the competition chassis
anyway, and AutoTune could make that re-tune much cheaper. **Evaluate on a branch, not in
place.** If we take it, re-copying the old `Tuning.java` is wasted work.

### Pedro 3 AutoTune — what we learned (2026-10-03, branch `pedro-3`)

Ran all four procedures on the test chassis. Mecanum and Foresight output was used as-is.
**The Pinpoint strafe pod came out wrong and had to be hand-corrected:**

| | AutoTune said | Correct, proven on hardware |
|---|---|---|
| `yPodDirection` | FORWARD | **REVERSED** |
| `yPodOffset` | −6.58 | **+6.58** |

Symptoms of the inverted strafe axis: the Tests **hold test drifted when pushed** (it
corrected in the direction of the push), the **pod test stalled and failed**, and the line
test overshot. First run, the student spun the robot clockwise when it asked for
counter-clockwise — but re-runs still showed FORWARD. **Root cause found and fixed
2026-10-03:** the stock tuner reads its answer *after Stop*, when the Pinpoint has already
reset `y` to 0, so `y < 0` is always false and every pod reports FORWARD regardless of the
push. Instrumented log: y = −14.96" during a 15" left push, then `FINAL y=0.0`. Our
`PinpointTuner.java` keeps the last pre-Stop reading; verified on hardware, it now returns
REVERSED / +6.62 on its own. Reported upstream as **Quickstart PR #115**, <https://github.com/Pedro-Pathing/Quickstart/pull/115> (opened 2026-10-03; **merged 2026-10-08** by maintainer BaronClaps). Still worth the
Localization Check Run **Localization Check** (Diagnostics):
pod end away from you, push LEFT, and `y` must go UP.

Flipping the encoder direction flips the offset's sign, so keep the measured magnitude and
negate it.

Other 3.x gotchas hit:
- **Natural deceleration is POSITIVE in 3.x** (tuner: 35.6 / 56.2). The 2.x zero-power
  accelerations were negative; carrying one over made Tests throw a config error.
- **AutoTune is only in `--tuning` builds** (see the 2026-10-22 note at the top).
- **There is no Tuning OpMode on the Driver Station.** AutoTune is the web page at
  `http://localhost:10158` (USB, after `adb forward tcp:10158` and `tcp:12649`) or
  `http://192.168.43.1:10158` on robot Wi-Fi. It launches its own OpModes.
- The web servers take ~30 s after app start to bind, and adb forwards drop on every
  install — re-add them.

### Pinpoint `setOffsets` argument order

Counter-intuitive and easy to get backwards. From Pedro's own `PinpointLocalizer.java:60`:

```java
setOffsets(constants.forwardPodY, constants.strafePodX, constants.distanceUnit);
// → odo.setOffsets(xOffset, yOffset, unit);
```

So the driver's **first** argument is `forwardPodY` and the **second** is `strafePodX`:

```java
pinpoint.setOffsets(2.125, 6.15, DistanceUnit.INCH);   // forwardPodY, strafePodX
```

goBILDA names each argument after the pod's *measuring* axis, not the axis the offset runs
along — so the **forward** pod's offset goes in the **x** slot. Encoder directions take the
obvious order: `setEncoderDirections(forward, strafe)` = `(FORWARD, REVERSED)` for us.

Offsets only correct rotational contamination, so a robot pushed in straight lines reads
correctly even with them at zero; errors appear only when it rotates. Good demo: zero the
offsets, spin in place, watch x/y wander.

### Pinpoint has no ticks-to-inches multipliers

`ThreeWheelConstants`, `TwoWheelConstants`, and `DriveEncoderConstants` all expose
`forwardTicksToInches`/`strafeTicksToInches`. **`PinpointConstants` does not** — the Pinpoint
converts in firmware from the declared pod type. So the Localization folder's *Forward Tuner*
and *Lateral Tuner* multipliers have nowhere to be stored, and should already read ~1.0.

If they aren't 1.0, the only knobs are:

| Field | Meaning |
|---|---|
| `customEncoderResolution` | ticks per **`distanceUnit`** (INCH here — Pedro passes `constants.distanceUnit` to `setEncoderResolution`) |
| `yawScalar` | heading scale |

4-bar = **19.894367 ticks/mm = 505.3169 ticks/inch**; swingarm = 13.262912 ticks/mm.
To apply multiplier *M*: `customEncoderResolution = 505.3169 / M`.

**One value covers both axes** — forward and strafe cannot be corrected independently. If they
disagree, that's wrong pod type / slipping pod / bad offsets, not a resolution problem.

Don't confuse these with the **Velocity** tuners in the *Automatic* folder — those produce
`xVelocity`/`yVelocity` on `MecanumConstants` and are a required step.

### External tools (both verified live)

| URL | Use |
|---|---|
| https://visualizer.pedropathing.com | Draw paths on a field, export `PathBuilder` Java |
| https://javadoc.io/doc/com.pedropathing | Authoritative 2.1.2 API reference |

> The visualizer may emit **Pedro 1.x** code, which will not compile against 2.1.2. Tells:
> `Constants.setConstants(FConstants.class, LConstants.class)` or a two-arg `Follower`
> constructor. Translate to the 2.x `FollowerBuilder` API if so.

### The Blocks → Java port

`FieldCentricJava` is a faithful port of Blocks `Field Centric (Best)`. **Sign conventions
were preserved exactly, not "fixed":**
- `x` and `theta` are negated; `y` is **not** — despite a Blocks comment claiming it is.
  This is only correct because `frontLeft`/`backLeft` are REVERSE. Don't "correct" it
  without re-testing drive feel.
- Powers use a flat 0.25 / 0.5 multiplier with **no normalization** (no divide-by-max).

Added on top of the original: Panels telemetry (mirrored to the DS), live `@Configurable`
tunables, and the Panels virtual gamepad via `asCombinedFTCGamepad(gamepad1)` — which no-ops
to plain `gamepad1` when no browser gamepad is connected.

As of the 2026-08-27 refactor the math lives in `lib/MecanumDrive.drive()` and the
tunables (`SLOW_SPEED`, `INITIAL_SPEED`, …) are `@Configurable` statics on
`MecanumDrive`, not on the OpMode. Panels finds them either way — its `ClassFinder` scans the
whole classpath for `@Configurable`, it does not look only inside OpModes (verified against
`configurables-1.0.5.aar`).

> The Driver Station also lists `FieldCentricBest (Blocks to Java)` — an older OnBotJava
> auto-conversion living in `/sdcard/FIRST/java`, unrelated to this port. And the original
> Blocks `Field Centric (Best)` is still there as a fallback. Three similar names; pick
> **Field Centric (Java)**.

---

## Autonomous framework (`lib/AutoSequence`)

### Auton files

`PedroAutonomous` reads `autos/<ROUTE>.json` (lib/AutoRoute) at INIT; see the dashboard
section at the top of this file. Android 7: FileInputStream only.

Built 2026-10-03 for Pedro 3. Same rule as teleop: **never block** — `update()` once per loop
advances when the current step finishes.

```java
auto = new AutoSequence(follower)
        .follow(toShootSpot)                       // drive a Path
        .at(0.7, () -> arm.setPower(1))            // fire part way along that path
        .aimAt(GOAL)                               // stand still, turn to face a point
        .run(() -> shooter.setVelocity(SHOOT))     // one-shot action
        .waitUntil(() -> shooterAtSpeed())         // gate on a condition
        .waitSeconds(0.4)
        .follow(home);
```

- `at(fraction, action)` uses `follower.completion()`. A marker the path never reaches **still
  fires at step end** — skipping it silently would strand a mechanism.
- `aimAt(pose)` / `turnTo(radians)` hold position via `follower.hold()` until heading error
  < `AIM_TOLERANCE_DEGREES` (2°). For aiming *while* driving use
  `Paths.line(a, b).facingPoint(GOAL)` instead — no step needed.
- BIOBUZZ shape: intake runs the whole match (set in `start()`), so the real steps are drive,
  aim, shoot. `PedroAutonomous.java` is the worked example.

## Velocity motors (`lib/VelocityMotor`)

Written by the student 2026-10-10 — a flywheel lesson, generalized. Used for
`shooterPollen`, `shooterNectar` (28 ticks/rev, the default) and `intake` (145.1 ticks/rev).
Each motor has its **own** PIDF, set only through `setPIDF()`; the fields are private
(2026-10-11) because writing `shooter.P = 50` changed the number without sending it to the
motor. Read them with `getP()`…`getF()`.

**Defaults: P = 200, I = 0, D = 0, F = 12** (F set 2026-10-11, was 0).

**Why F matters — the "always 200 RPM low" symptom.** With F = 0 the shooter settled about
200 RPM under target (4000 asked, ~3800 read) every time. That is steady-state error from
P-only control: P outputs power only from error, so the wheel settles where the error is just
big enough to supply the power it needs to hold speed. More P shrinks the gap but never closes
it. F supplies that baseline power with no error required. Side effect of the old setup:
`atSpeed()` uses `RPM_TOLERANCE = 100`, so sitting 200 low meant **"ready" never went true**.

**F = 32767 / max ticks per second.** 6000 RPM × 28 / 60 = 2800 → F ≈ 11.7; intake 1150 RPM ×
145.1 / 60 ≈ 2781 → F ≈ 11.8. Hence 12 for all three to start. Refine per motor by running at
full power, reading `getVelocity()`, and using the measured value. Then: settles low → raise F
or add a little I; settles high → lower F; oscillates → P is now too strong on top of F.

## Student lessons

### Live mechanism RPM tuning (2026-10-10)

`FieldCentricJava.java` exposes Panels Configurables for `INTAKE_RPM` (300),
`POLLEN_FLYWHEEL_RPM` (3850), and `NECTAR_FLYWHEEL_RPM` (4050). FieldCentricJava
reads them every loop and reports target and measured RPM through DriveDashboard. Intake
still requires its toggle; flywheels run continuously after PLAY. All three motors use
lib/VelocityMotor with RUN_USING_ENCODER and setVelocity. RPM conversion assumes
28 ticks/revolution; confirm the actual motors. Current PIDF is P=200, I=D=F=0, applied
in the constructor, and needs hardware tuning. setPIDF(p, i, d, f) applies new coefficients
immediately. PIDF fields are not live Panels settings.
Live edits reset on RC app restart; save chosen defaults in FieldCentricJava.java. Motors Test is not
listed in Configurables. This OpMode uses a Configurable annotation directly by user preference.

## Known issue: AutoTune's web server can crash the RC app at boot

Seen 2026-10-09: `FATAL EXCEPTION ... java.net.SocketException: Socket is closed` at
`NanoHTTPD$ServerRunnable.run` during hub boot, which force-finished
`FtcRobotControllerActivity`. It recovered, but if that happens at a match the robot is dead
until the app restarts. If it repeats, load the `tuning` dependency only when tuning (or move
the `@Tuner` methods out of the competition build).

## Process rule: build what you commit, before pushing

On 2026-10-09 a commit was pushed that did not compile: the student had changed
`FieldCentricJava` to use a new `Button.toggle()` that was still uncommitted, and the
pre-push build check ran in a chain that pushed even when it failed. Fixed within a minute,
but `main` was broken. **Build the exact tree being committed, and push only if that build
passes** (`./gradlew ... | grep -q SUCCESSFUL && git push`). The student edits files between
reviews, so re-check `git status` right before committing.

## Hub contents (cleaned 2026-09-12)

`/sdcard/FIRST` was pruned so the Driver Station lists only our Android Studio OpModes.
**Full backup first:** `~/ftc/backups/20260912-144553-controlhub-FIRST/` (150 files, 17 MB,
including `2222-Config.xml`, blocks, and the OnBotJava sources).

Deleted: all 7 OnBotJava sources in `/sdcard/FIRST/java/src`, all 16 build artifacts in
`/sdcard/FIRST/java/build` (the jar/dex there is what actually registers those OpModes, so
deleting sources alone is not enough), and the one **autonomous** Blocks program,
*Example Auto-Odo with Explanations in English*.

Kept: the four Blocks **teleops** — *Field Centric (Best)* (the original our Java port came
from), *Pinpoint*, *Robot Centric (Better)*, *Robot Centric (Simplified)*. Also kept
`/sdcard/FIRST/java/srcBackups/` (16 MB of old build zips — dead weight, safe to delete).

Registration is re-scanned on RC app restart; `am force-stop` then relaunch is enough, and
the log line to grep for is `OpmodeRegistration: registered {Class} as {DS name}`.

---

## Rejected: Gradle configuration cache

Gradle suggests it on every build. **Tested 2026-09-12 and not adopted.** It works — no
incompatibility errors — but the gain is irrelevant here:

| Build | Time |
|---|---|
| incremental, no config cache | 881 ms |
| incremental, cache reused | 401 ms |

It only speeds up the *configuration* phase. Our costs are elsewhere: a clean build is ~90 s
(compile + dex) and `installDebug` ~27 s (pushing the APK). Enabling it persistently also
means editing `gradle.properties`, an upstream file, adding a merge conflict for half a
second — and it is still `[Incubating]`, failing in confusing serialization errors that a
student has no way to interpret. Use `./gradlew --configuration-cache` ad hoc if ever needed.

## Webcam and hardware map — 2026-10-31

Canonical map is robot-config/24621-Biobuzz-Main.xml; user activated it and removed
other root XML files on the hub. DS still shows a stale blank 24621-Biobuzz entry;
not resolved. Restored webcam map was pulled into ~/ftc-dashboard-demo (detached
old dashboard worktree); its pulled settings/autos/history remain there, uncommitted.
Camera name Webcam 1, serial UC852. goBILDA global shutter 3122-0004-0001:
640x480 requires MJPEG; Vision now explicitly requests MJPEG and factory intrinsics
fx=fy=545.584, cx=350.588, cy=223.150. Source:
https://www.gobilda.com/content/user_manuals/3122-0004-0001_user_guide.pdf
Hardware map changes preserve all motor/servo/Pinpoint ports. Camera initializes at
TeleOp INIT, but dashboard frame capture currently runs only after PLAY; INIT-only
dashboard preview has not been implemented.

### Operator aiming update — 2026-10-31

TeleOp auto aim is now operator/gamepad2 Y (hold), also requested by operator
right-bumper shoot and driver forceShoot. Driver Y no longer requests aim.
Only a finite nonzero correction from the selected alliance hive overrides driver
rotation and enables exact-turn driving. No target or within tolerance restores
normal driver rotation; translation remains driver-controlled throughout.

### INIT and telemetry cleanup — 2026-10-31

TeleOp INIT now reads operator D-pad left/right for alliance selection, updates only
vision and telemetry (no mechanism commands), and supports dashboard camera preview.
Battery telemetry refreshes at the existing 4 Hz limit during INIT too.
Live telemetry defaults to concise status/RPM/battery/alliance/hive/aim values;
Show all or search exposes diagnostics. Numeric stream, chart picker and CSV remain
unchanged. Hive ignored is no longer published by Vision or displayed in the table.
Frontend check: node tests/test_telemetry_summary.mjs.

### Source telemetry reduction — 2026-10-31

Removed publications (not merely hidden): full hub PIDF strings, raw drive sticks,
default speed and stop-mode constants, per-section timing, duplicate flywheel
on/ready and hive seen/height, duplicate motor percent errors, path busy/done.
Keep RPM actual/target, applied F, averaged/measured voltage, mechanism states,
alliance/hive range+bearing, aim error/turn, active speed/heading, autonomous
step/progress/pose, Loop ms and dashboard load. Standard flywheel error charts
compute percent locally. Existing custom charts for removed keys stop receiving
new samples. See dashboard/README.md for the job-to-measurement mapping.

### Deploy robot-side ADB recovery — 2026-10-31

Mac/Linux deploy now disconnect stale transport before online build, join robot
Wi-Fi, disconnect again, POST dashboard /api/adb/restart (same as Robot tab button;
20 s timeout, no automatic retry), then existing laptop kill-server/connect/get-state
verification and install. HTTP unavailable/locked/missing permission reports a warning
and falls back to normal connect. Does not reboot hub or auto-unlock dashboard.
Tests mock robot restart so no real HTTP/robot mutations occur in deploy test runs.

### Guarded operator controls and preview — 2026-10-31

Operator toggles require held Start: Start+X intake, Start+A flywheels.
Alliance: Start+D-pad left BLUE, Start+D-pad right RED, during INIT and PLAY.
Aim Y, shoot right bumper, reverse D-pad down and stinger left bumper remain direct.
Button combos still use pressed edges so holding a combo toggles once.
Dashboard webcam preview now encodes the full 640x480 bitmap at JPEG quality 85,
without downscaling; only when viewed, existing CAMERA_FEED_FPS limit unchanged.
AprilTag processing remains 640x480 MJPEG with the same calibration.

### B modifier, install retry and aim trim — 2026-10-31

Start combos interfered with DS pairing; user reports Back ineffective. Current
operator modifier is B: B+A flywheels toggle, B+X intake toggle, B+D-pad left/right
BLUE/RED during INIT and PLAY. Earlier Start/Back instructions are superseded.
Aim left trim is Vision.AIM_LEFT_TRIM_DEG (default 0), positive rotates further
left to correct rightward shots. Shared AimController supports trim; sim passes it.
Deploy install failures now disconnect/reconnect/verify ADB and retry install once
with --no-daemon (fresh Gradle monitor). No repeated robot restart during retry.
Retry failure propagates through existing network restore; interrupts not retried.

### Camera preview isolation — 2026-10-31

Vision.CAMERA_FEED_ON defaults false, dashboard-editable/persistable. Gates only
dashboard bitmap requests/JPEG encoding; VisionPortal capture, MJPEG decoding,
AprilTag processing and aiming continue. Callback rechecks flag for pending requests.
Simulator honors the flag. Existing VISION_ON controls camera construction at INIT,
not a live camera shutdown. To fully disable vision, set VISION_ON=false then STOP
and re-INIT. Preview flag is a diagnostic isolation tool, not a confirmed crash fix.
Desktop captured log: 12:19 SIGABRT stack corruption in libturbojpeg decompression;
12:41 camera start UVC_ERROR_IO with kernel insufficient USB bandwidth. No observed
OutOfMemoryError; do not conflate these incidents or assert preview was root cause.

### Robot-tab log viewer — 2026-10-31

Robot logs defaults to saved events/errors, with filter/refresh/download. Other
sources: previous events, performance context, previous performance, Android
logcat (on-demand only, permissions limited, 300 entries/96KB/3sec subprocess cap).
New RobotDiagnostics.info/warn/error(source,message[,throwable]) queues messages,
no drive-loop disk writes. Existing dashboard meter flushes at 1Hz: 2x512KB event
files, 2x1MB performance files, tails bounded 64KB. Queue100, message2048 chars.
Camera state transitions/problems and caught preview encoding exceptions logged;
Android OpMode lifecycle recorded. Background samples retain CPU/loop + Java
heap use/limit, native allocated, OS available/low-memory, camera state/FPS and
preview/report age; no extra driver telemetry. OS-native crash logs are not
automatically persisted; use logcat/ADB. Last unflushed second may be lost.
Log I/O failure exposed in viewer. Logs aren't yet robot-sync-managed.

### Verified on robot — 2026-10-31

User confirmed the Robot tab log viewer works and captures logs. All current
webcam, B-modifier controls, INIT alliance/preview, telemetry cleanup, deploy ADB
recovery/retry, aim trim and single Main hardware map are being committed together.
Preview remains CAMERA_FEED_ON=false by default for diagnostic isolation; saved
robot settings can override defaults. No confirmed camera crash root cause yet.

## Aim indicator lights — 2026-11-07

FieldCentricJava controls two goBILDA PWM RGB indicators named aimLight1 and
aimLight2 on Control Hub servo ports 2/3, configured as Servo in Main XML.
Both update at INIT and PLAY: red = no selected-alliance hive, yellow = visible
but not aligned, green = abs(bearing + AIM_LEFT_TRIM_DEG) <= AIM_TOLERANCE_DEG.
Independent of aim/shoot button and flywheel readiness. All logic stays in TeleOp.
Explicit PWM range 600–2400 us, red1100/yellow1300/green1500 per product chart:
https://www.gobilda.com/rgb-indicator-light-pwm-controlled/
Only color transitions send servo commands. Deploy code plus updated hardware map
(`./deploy -m --stay`), keep 24621-Biobuzz-Main active.

LED troubleshooting 2026-11-07: indicators reported dark. Red moved from exact
1100 us off/on boundary to 1120 us; explicit PWM enable on each color transition.
Robot logs source "Aim lights" records commanded color/pulse (not proof of light
output). Need hardware verification; only Field Centric controls LEDs, not auton.

Aim lights telemetry ("Aim lights" line on the DS and in the dashboard summary) was removed
2026-11-11 at the user's request: the lights work, the diagnostics are no longer needed.

2026-11-07 follow-up: user manually changed LEDs to red/no target, green/any valid
target, removed yellow/alignment gating; preserve that test behavior. Removed
unused computed aim error from LED method. Deploy no longer kills healthy laptop
ADB on initial connect; retry disconnects transport and escalates server reset
after three failures. Gradle install failure falls back to reconnect + direct SDK
adb install -r -t of already-built APK. Manual Gradle install worked for user; exact
race/root cause remains unconfirmed.

2026-11-07 reliability review: camera/robot glitches root cause still unknown;
hardware USB connection/power and native camera/USB errors remain candidates.
No broad restart/extra camera manager added: EasyOpenCV already closes at STOP.
Dashboard LinearOpMode state now reads isStarted/isStopRequested, so delayed
dashboard startup cannot leave a running teleop displayed stopped. Old dashboard
listener unregistered on replacement. Vision clears selected target while camera
is not STREAMING, preventing stale auto-aim/green indication. LED event logging
removed (commanded LED telemetry retained). Android logcat is on-demand only, now
*:W warnings/errors; no continuous logcat collector. Existing bounded samples/event
files remain. No Pedro/route/motor mapping changes in this review.

2026-11-07 Problems view: default Robot log source combines current/previous robot
WARN/ERROR events, on-demand Android W/E/F plus UvcStream:D (keeps EOF), and
fresh active camera/OS low-memory faults. Repeats grouped with counts/first/last;
known unsupported zoom/pan error-9 probes omitted. Download retains raw JSON
snapshot. No automatic polling of Problems/logcat or extra background collector.
Recent accessible tails only; not a guarantee of full fault capture.
Autonomous robustness: INIT records route file/hash/start; refreshes route changes
during INIT and checks exact bytes at PLAY, reloads changed valid file before
motion. No forced re-INIT. Invalid/missing route prevents start. Route stays fixed
while running. No Pedro tuning/localizer direction changes.

Auton route controller selection now requires gamepad1 B+D-pad up/down; plain
D-pad ignored. New path guard and Problems view approved by user. No forced
re-INIT on valid route edits: refresh at INIT/PLAY before motion only.

2026-11-07 log/UI follow-up: explanatory boilerplate removed; empty Problems
view says "No problems found." Logs now newest-first; grouped Problems sorted
by latest occurrence. Hive telemetry requested axes X=horizontal ground range
(inches), Y=estimated hive height above floor (inches), not native camera x/y.
No selected target shows --. Driver Station and dashboard summary both show these.

### Camera lifecycle hardening — 2026-11-07

User reproduced accidental TeleOp START -> STOP -> autonomous INIT/PLAY, then
camera/startup errors and reboot. Auton routes do not use camera, but Robot's
constructor previously opened one anyway. PedroAutonomous now calls
new Robot(hardwareMap,false), so it does not create VisionPortal. TeleOp uses
try/finally to request Vision.close even on cancelled INIT/errors. Close requested
once per Vision instance on daemon worker, not blocking STOP. A new Vision
serializes opening and waits <=2s for prior portal CAMERA_DEVICE_CLOSED; if still
closing, skips vision and reports warning instead of opening overlapping sessions.
No automatic reopen/retry. Closed instances return no target and skip preview.
Native/cable/USB faults remain possible; hardware transition test still needed.
Existing autonomous hiveSeen conditions now see false because vision is disabled
in autonomous; current routes use no vision. Future vision-based auton must opt in.

### Saved tuning at dashboard startup — 2026-11-07

AndroidDashboard now calls RobotSettings.loadSaved() before serving Tune, so a fresh
app loads settings/robot.json before displaying or saving values. Previously saved
settings loaded only at OpMode INIT or manual Load from robot. Startup uses the
existing unchanged-file guard and does not reset live switches: recreating the
dashboard during an OpMode preserves unsaved tuning and on/off state. OpMode INIT
still resets NotSaved switches and preserves tuning when robot.json is unchanged.
RobotSettingsStartupCheck covers startup, dashboard recreation, and INIT behavior.

### Camera cleanup isolation test — 2026-11-07

Original crashes/dead camera predate our explicit asynchronous VisionPortal.close()
hardening. User approved removing that extra close after finding older FTC reports
of manual/automatic cleanup races (related stopStreaming/close bug fixed in SDK 9.1;
we run 12.0, so no confirmed match). Vision.stopUpdates() now only disables our
target/preview callbacks at STOP; SDK automatic cleanup owns camera shutdown.
Next TeleOp still waits up to 2 seconds for CAMERA_DEVICE_CLOSED before opening
another portal, without requesting another native close. Auton still opens no
camera. This isolates a possible additional conflict, not a proven original fix.

### USB camera reset experiment removed — 2026-11-07

Team repeatedly tested the five-attempt low-level USB reset and it did NOT recover
failed cameras. Removed at user's request: UsbCameraReset helper, retry workers,
startup watchdog, RESET_CAMERA Tune switch, and failure-triggered explicit closes.
Do not reintroduce or claim successful recovery. Normal STOP remains SDK-owned;
stopUpdates suppresses our callbacks and the two-second prior-session guard stays.

Latest reproduction: first TeleOp INIT preview works; pressing INIT again kills
camera; another one or two INITs can precede a robot crash/reboot. Original camera
failures predate our explicit-close experiment. Need fatal trace for this sequence.
Full evidence, chronological experiments/results, research, logging instructions,
and open questions: [CAMERA-TROUBLESHOOTING.md](CAMERA-TROUBLESHOOTING.md).

Follow-up: team reports repeated STOP/INIT/re-INIT works without problems when
VISION_ON=false. This isolates the observed failure to camera-enabled activity;
it does not establish SDK lifecycle vs. USB/camera hardware as the cause.
