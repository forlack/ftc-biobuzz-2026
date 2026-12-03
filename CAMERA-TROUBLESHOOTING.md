# Camera failures and robot restarts — investigation log

Updated 2026-12-01. Team 24621 Total Chaos.

## Summary (through 2026-12-01)

The dead camera ("STREAMING, 0 FPS", then a frozen STOP and an app restart) is a USB glitch
that hits while the camera is closed and people handle the robot: carrying, connector
handling, part swaps, a static spark. Kernel: `usb 1-1: reset`, `error -71`, `xhci_drop_endpoint
called with disabled ep`. Unplug and replug the webcam or power-cycle the robot to
recover it. Keep-awake prevents the wedge in reproductions, as described below. The
AprilTag crash (problem 3 of 11-14) is avoided with one thread; the INIT memory leak is fixed
(robot-verified). Hardware: the REV resistive grounding strap was already on the robot; on
2026-12-01 the floating chassis section was bonded to the main frame with frame-to-frame wires.
Next: the grounding test (handle the idle robot under `./camera-log`); if it still fails, a
known-good cable. Details and every capture below.

**Review (end of 2026-11-28): leading hypothesis for why the glitch wedges the camera only while
idle: USB autosuspend.** Confirmed and fixed 2026-12-01 (next section). The trigger is still a wiring
or static glitch; autosuspend would explain why that glitch wedges the camera instead of
clearing itself.

## 2026-12-01: autosuspend confirmed, keep-awake fix proven with an arc lighter

sysfs on the robot: `power/control` auto, `autosuspend_delay_ms` 2000, `runtime_status`
suspended while idle. Fix: `dashboard/android/CameraKeepAwake` holds the webcam's USB device open
from app start (no interface claimed), so it never sleeps; `Vision.KEEP_CAMERA_AWAKE` switches it.
Robot checks passed: idle `active`, INIT streams normally, `active` after STOP, switch off ->
`suspended`.

Arc-lighter test (capture `logs/2026-12-01/ftc-camera-20261201-173006-395968`, a small USB arc
lighter held close to frame metal near the camera cable / hub plug; it did nothing until close
to metal):
- Keep-awake **off**, camera asleep. 17:33: `usb 1-1: reset`, `device not accepting address 2,
  error -71`, `xhci_drop_endpoint called with disabled ep` (the 11-28 fingerprint); power-cycled.
  17:43: `usb 1-1: reset` again; auton INIT check "no frames. Power-cycle the robot". **Unplug
  and replug recovered it**: new device number, next INIT check OK.
- Keep-awake **on**, camera awake. 17:45, 17:46 (idle) and 17:48 (teleop streaming): each time
  a plain `USB disconnect` and re-enumeration as a new device within ~0.5 s, CameraKeepAwake
  let go and re-held it (~1 s), next auton check OK; the teleop one recovered on its own
  (lights white briefly, then normal).

Second run, same day (capture `ftc-camera-20261201-180241-352273`): right after a deploy the
auton check failed with kernel `Not enough bandwidth for altsetting 5` (the Nov 12 deploy-while-
streaming problem, not a spark: press STOP before deploying; replug recovered it). Keep-awake
off: spark -> `reset` + `error -71` -> wedged, replug recovered. Keep-awake on: spark idle and
spark in Field Centric -> clean `USB disconnect`, re-held, check OK / teleop recovered in ~1 s.
Same result as the first run. Teleop's camera-problem light changed to flashing white after
this (red means "aiming, no hive" there). Hardware idea: if the camera is mounted on metal,
isolate it (printed bracket or nylon screws) so frame static doesn't pass through its board.

Conclusion: the same glitch wedges a sleeping camera (the kernel's reset-resume path) and only
disconnects an awake one. Keeping it awake prevents the wedge. Static reaches it through the
frame, so the grounding still matters. No more arc tests (risk to the Control Hub).

## 2026-11-28 review: USB autosuspend, persist, and the idle wedge

**Evidence, from the logs and the upstream Linux v3.10 source:**
- The camera is an **Arducam OV9782** (USB 0c45:6366, serial UC852), sold by goBILDA. At boot
  the hub's kernel binds its own UVC driver: `uvcvideo: Found UVC 1.00 device ...` at ~2 s.
  In v3.10 `uvc_probe()` ends with `usb_enable_autosuspend(udev)` (uvc_driver.c:1917). That
  lets the kernel put the camera to sleep (USB suspend) whenever nothing holds it open.
  Upstream's default delay is 2 s (`power/autosuspend_delay_ms`).
- At every STOP the SDK closes the camera completely: streaming stops, alt setting 0,
  interfaces released, `UsbDeviceConnectionJNI: close` (e.g. 12:31:17.401). The app logs no USB
  activity until the next INIT. Opening the device file is what holds a device awake
  (`usbdev_open()` -> `usb_autoresume_device()`, devio.c:804); once it is closed, the camera
  can sleep.
- Every wedge with a kernel log (11-12, 11:44, 12:31, 13:02, 13:49) is a bare `usb 1-1: reset
  high-speed USB device number N`, with **no** "disabled by hub (EMI?)" and **no** disconnect.
  In v3.10, a connected device whose port lost its enable is:
  - **asleep** (and persist on) -> treated as a remote wakeup -> "reset-resume": the port is
    reset and the old device kept (hub.c:4331-4337, check_port_resume_type 2758-2766). The
    `"reset"` wording is from hub_port_init (hub.c:4003).
  - **awake** -> "Don't resuscitate" -> disconnect and re-enumerate as a new device.
- The two glitches while streaming took the awake path, and both recovered: 11:24 wall hit
  (`EMI?`, disconnect, new device number 3, SDK resumed in ~1 s) and 12:36 hand unplug.
- The SDK logs `libusb_reset_device() not called` at open, so the app is not the source of the
  resets. This also fits why the 11-07 USB reset experiment failed: a reset is the same path
  that wedges the camera.
- Persist itself depends on the kernel build (`CONFIG_USB_DEFAULT_PERSIST`): unknown for REV's
  kernel until checked.

**Wedge marker:** on 11-28, every wedged INIT logged `Uvc: [device.cpp:1829] transfer: not
processing/resubmitting, status=1(LIBUSB_TRANSFER_ERROR)` ~0.5 s after INIT, before
`successfully started streaming` (11:45:09, 12:32:29, 13:02:25, 13:49:33). No healthy INIT
did. A clean unplug while streaming logs `status=5(LIBUSB_TRANSFER_NO_DEVICE)` instead.
Wedged INITs also reach "streaming" faster (0.65-0.73 s vs 1.16-1.66 s).

**Check (read-only; run it next time on the robot).** Idle, at least 10 s after STOP, then again
with Field Centric INITed:
```
adb shell cat /sys/bus/usb/devices/1-1/power/control /sys/bus/usb/devices/1-1/power/runtime_status /sys/bus/usb/devices/1-1/power/persist /sys/bus/usb/devices/1-1/power/autosuspend_delay_ms
```
Hypothesis predicts idle `auto`, `suspended`, `1`, ~`2000`; streaming `active`. If idle shows
`on` or `active`, or persist is `0`, the hypothesis is wrong.

**If confirmed, possible fix (built 2026-12-01 as CameraKeepAwake and proven; see the 2026-12-01 section):** a small background piece in the
app keeps a `UsbDeviceConnection` to the camera open (no interfaces claimed, no transfers) and
reopens it after a re-enumeration. That keeps the camera awake, so an idle glitch should take
the clean disconnect path, as at 11:24. It would also cover the auton and the
auton-to-teleop changeover, which the auton camera check leaves the camera asleep through.
This is prevention, not recovery. Test: repeat the idle connector wiggle that reproduced the
wedge twice. Expect `EMI?`/disconnect lines instead of `reset`, and the next INIT streaming.
**Also predicted:** unplugging and replugging the camera recovers a wedged one, because it
becomes a new device. Untested.

**Other findings of the review:**
- **Camera cable:** still the hand-modified cable (spliced plug, exposed wires; table below).
  Replacing it with an intact, shielded, molded USB 2.0 cable is the top hardware item. Use a
  right-angle USB-A plug or adapter for clearance and strain-relieve both ends.
- **Multimeter, battery unplugged:** measure frame to battery negative, and frame to the
  camera's USB shell. Both should read open. A low reading means something electrical touches
  the frame, which is static's path into the hub. (Update 2026-12-01: the REV-31-1269 strap was
  already on, and the floating section is now bonded to the main frame.)
- **Pinpoint on I2C bus 0:** it shares the bus with the built-in IMU that field-centric drive
  reads every loop. Moving it to bus 1 isolates them. No I2C errors in any log; low priority.
- **Clean in the logs (11-14, 11-28):** no hub dropouts, I2C errors or low-battery warnings;
  no native crashes on 11-28. EOF (damaged frame) rate ~1.5-2/min at 120 FPS, lower per frame
  than 11-12.
- **Harmful Driver Station message:** after the background close the Camera line says
  "camera closed. INIT again to retry" (Vision.java). For a wedged camera, STOP restarts the
  app (~12 s) and the camera is still dead. Built the same day (`Vision.deadCameraLine`): once the close has not
  finished after ~1 s, show "CAMERA STUCK: keep driving, don't STOP or re-INIT, power-cycle
  after".
- **Drive-team rules:**
  - Teleop white mid-match = no aim this match. Fixed RPM still works at the 40 in sweet spot.
    Never STOP or re-INIT.
  - Align the robot first, INIT the auton last, then hands off. The check proves the camera
    only at that moment.
  - Blinking red = power-cycle. Ignored, the auton's STOP restarts the app at the changeover.
- **Recheck distance after camera work:** after any camera mount or cable work, check that
  `Hive X distance in` reads ~40.2 at the sweet spot. The RPM line is calibrated to the
  camera's reading.
- **Logging tools:** match-log and camera-log do not record the sysfs power state or flag the
  wedge marker. Adding both is proposed (read-only).

## 2026-11-28: vision-off trial passed; vision back on in stages

**Result:** 2 hours of practice with `VISION_ON = false` (camera still plugged in, robot
banged around) with no glitches. With the camera merely connected nothing failed, so the
camera stream and/or AprilTag processing is the common factor. The wall-hit freeze was a
single event, so a power glitch is less likely but not ruled out.

**Changes built 2026-11-28** (all in `mechanisms/Vision.java`, `SharedProcessor.java`,
`FieldCentricJava.java`; each has a Tune switch to back it out without a rebuild):

| Change | Why | Switch |
|---|---|---|
| AprilTag on 1 thread (`setNumThreads(1)`, SDK default 3) | Removes the worker pool, so the upstream workerpool race (problem 3) cannot run | none (code) |
| Detection only while aim is held (operator Y, right bumper, force shoot); camera keeps streaming | Detection runs seconds per match instead of all of it: far fewer chances for any native AprilTag fault, less CPU | `Vision.DETECT_ONLY_WHEN_AIMING` (true) |
| Close a dead camera ourselves: no frame for 4 s from camera start | So the SDK's close at STOP finds no dead camera (problem 2's STOP freeze) | `Vision.CLOSE_DEAD_CAMERA_SECONDS` (4; 0 = off) |

Aim lights now: **off** = camera fine, not aiming; **red / green** while aiming = hive not
seen / seen; **white** = no frame for 1 s (frames are timed even with detection off).
Driver Station `Hive` says "not looking (hold aim)" when not aiming; after a dead-camera
close, `Camera` says "no frames for 4 s ...: camera closed. INIT again to retry".

**Camera start time** (INIT to STREAMING, our events log, 233 teleop INITs): min 1.2 s,
median 1.4 s, 90% under 1.5 s, max 2.0 s. Opening the camera only when aiming was rejected:
the wait per press, and every open/close is where our failures have happened.

**STOP freeze evidence (11-14, match 1):** `received command: CMD_INIT_OP_MODE $Stop$Robot$`
12:00:32.686, our `runOpModeMethod exited` 12:00:32.717, `terminating 'OpModeThread'`
12:00:32.718, then **no log lines at all** until the new app process at 12:00:44.357 (the
RC sets a 20 s alive-notification timeout with the OS). No stack trace was captured. The
background close is a best effort: if closing a dead camera hangs inside EasyOpenCV/libuvc,
the SDK's own close at STOP may still wait on it.

**Test plan** (`./camera-log` running throughout; `./match-log` after every match):
1. STOP on the DS, deploy, power-cycle. `heap` + Enter as a baseline.
2. Leak: 20 x (INIT Field Centric, wait for STREAMING, STOP), then `heap`. Pass: native
   memory roughly flat (before the fix: ~28 MB per INIT).
3. Aim: lights off until Y; Y facing the hive -> green and it aims; release -> off. RB and
   force shoot aim too. Camera FPS ~45-55 while aiming (1 thread keeps up).
4. Dead camera, in INIT and in PLAY: unplug while streaming -> white and "camera closed"
   within ~4 s; STOP -> no DS freeze, no restart; replug + INIT -> camera back.
5. Long vision-on practice with hits, including the competition sequence (short teleop
   INIT, minutes idle, auton, teleop).
If something fails: `DETECT_ONLY_WHEN_AIMING` off isolates change 2; `VISION_ON = false`
stays the competition fallback.

### Pit and practice results (2026-11-28, new build)

Logs: `logs/2026-11-28/` (gitignored).

- **Memory leak fixed (robot-verified).** 17 INIT/STOP cycles (11:11-11:12): native memory
  between sessions 7 MB before the first camera INIT, then flat at 50-56 MB (the one shared
  detector), no upward trend; heap dump 44 MB. Before the fix: +28-40 MB per INIT.
- **Camera rate:** with detection off the camera runs at ~120 FPS (detection used to hold it
  to 45-55); while aiming, 1-thread detection gives ~30 FPS. App CPU ~155% of a core while
  driving, ~175% while aiming. Side effect: ~2.4x more MJPEG decodes per second than before
  (one libturbojpeg crash was seen 2026-10-31); watch for it. Unexplained: two 3-4 s
  bursts at ~365% CPU while aiming (11:17:50, 11:23:27), nothing in logcat.
- **Dying battery (11:19):** 12.3 V at rest, 10-11 V driving, collapsing to 6.4 V; at 7.2 V
  the Control Hub reported "battery too low to run motors and servos". The aim lights run on
  servo power, so they went dark: looked like a camera dropout, but the camera streamed
  ~120 FPS throughout. Battery to be load-tested/retired. (`batteryMinV` logging now works.)
- **Wall hit -> camera USB dropout, recovered in ~1 s (11:24:32, fresh battery).** Kernel:
  `hub 1-0:1.0: port 1 disabled by hub (EMI?), re-enabling...`, `usb 1-1: USB disconnect`,
  camera re-enumerated 0.22 s later. SDK: `UsbResiliantWebcam` detach -> reopen, `successfully
  started streaming` at 11:24:33.08. Aim lights white for ~1 s (correct); the 4 s dead-camera
  close did not trigger (correct); no hub, IMU or Pinpoint errors; aiming worked afterwards.
  First wall-hit USB dropout caught with the kernel log intact. "(EMI?)" is the kernel's
  generic guess for a link that dropped unexpectedly: static discharge at the wall (robot
  charged by driving on foam tiles) or a connector losing contact under the shock. Same kind
  of event as the 11-14 wall-hit hub freeze, but mild. The team added foam support (shock
  padding) earlier that day, which may help.
  Why no crash this time: the kernel re-enabled the port by itself, and the SDK's resilient
  webcam handles a detach/reattach during streaming. On 11-14 (Linux 3.10 kernel) the hub
  froze outright; whether that was a harder discharge, a different failure path, or a
  power glitch is unknown.
  Hardware next: zip-tie the camera cable near both plugs, short good cable, ferrite on the
  camera USB cable away from motor wires, REV resistive grounding strap (REV-31-1269,
  FTC-legal) to bleed static.
- **Dead camera caught with the kernel log (11:37-11:47, `logs/2026-11-28/ftc-match-20261128-114844`).**
  Teleop stopped normally 11:37:44; the robot sat idle and **was carried from the table to
  the field** (user). Meanwhile the kernel reset the camera's USB twice (~11:44: `usb 1-1:
  reset high-speed USB device number 3`; the second followed by `xhci_drop_endpoint called
  with disabled ep`). Teleop INIT 11:45:09: camera opened, `successfully started streaming`,
  **zero frames** (STREAMING, 0 FPS: the same failure as the 11-14 matches and the 11-12
  "zombie"). Our 4 s dead-camera close fired at 11:45:13 and **hung** (CLOSING_CAMERA_DEVICE
  for 2+ min; the robot drove normally). STOP 11:47:26: our OpMode exited, the log went
  silent, the app restarted ~12 s later (kernel at the same moment: `Signal while waiting for
  configure endpoint command`, `Not enough bandwidth for altsetting 0`). Restart did not
  recover the camera: **hard reboot needed.**
  Conclusions: (1) the dead camera follows USB resets that happen **while idle, when the
  robot is handled/moved** (static from carrying, or cable flex), not only on wall hits; this
  fits 11-14 (queue INIT, carried to the field, dead camera) and 11-12. (2) The
  CLOSE_DEAD_CAMERA_SECONDS close does **not** prevent the restart at STOP: closing a dead
  camera hangs inside the SDK whoever does it. Kept for its Driver Station message only.
  (3) Only a power cycle recovers it; software cannot.
  Next: hardware (cable strain relief, ferrite, grounding strap, carry the robot by the
  frame without touching the camera/cable). Procedure: carry the robot powered off where
  possible; on the field before the match, INIT Field Centric and check the aim lights are
  not white (STOP, then INIT the auton); white -> power-cycle before the match.
- **Shake and static tests (11:59-12:04):** no USB events, no dropout, streaming or idle.
- **Cable wiggle reproduced it once (12:07-12:10, before `./camera-log` was started, so no
  kernel log).** Streaming fine until STOP 12:07:47; the cable was wiggled; next INIT 12:08:17:
  STREAMING 0 FPS, our close hung, STOP -> app restart (12:08:52). After the app restart, INIT
  12:09:10 still 0 FPS (**Restart Robot does not recover it**). Hard reboot 12:09:45 fixed it.
  The logged wiggle tests right after (12:11-12:12: middle of cable, camera connector, pull)
  showed no kernel USB events and no dropout. Intermittent, as a marginal connector would be.
- **Connector wiggle reproduced it with the kernel log (12:31, `logs/2026-11-28/ftc-match-20261128-123241`).**
  Teleop STOP 12:31:17; wiggling the camera's connectors while idle: kernel `usb 1-1: reset
  high-speed USB device number 2` (~12:31:20), then (~12:31:31) `reset`, `Device not responding
  to set address` x2, **`device not accepting address 2, error -71`** (EPROTO: the camera did
  not answer during re-enumeration, a signal/contact failure), `reset`, `xhci_drop_endpoint
  called with disabled ep`. INIT 12:32:29: STREAMING, 0 FPS, our close hung. Same signature as
  the 11:44 carry event (`reset` then `xhci_drop_endpoint called with disabled ep`). **Cause
  confirmed: an intermittent connection in the camera's USB connectors/cable**; moving the
  robot flexes it. The resets happen while idle because a contact glitch drops the link and
  the host resets the device; the camera is left wedged until its power is cut.
- **Unplug test passed (12:36, camera unplugged and replugged by hand while streaming in INIT).**
  INIT 12:35:52 streaming; kernel `usb 1-1: USB disconnect` (~12:36:02), camera back ~10 s
  later (`new high-speed USB device number 3`). Our close fired 12:36:07 and **completed**
  (CAMERA_DEVICE_CLOSED: the device was gone, not wedged); STOP 12:36:19 with **no** app
  restart; INIT 12:36:20 streamed at 122 FPS. So two different failures: a clean disconnect
  (device removed) is recoverable in software, while a failed reset (`error -71`, device still
  listed but unresponsive) wedges the camera, hangs any close, restarts the app at STOP and
  needs its power cut. Unplug + replug probably clears the wedged case too (it cuts the
  camera's power); unconfirmed.
- **Long wiggle test after that (12:37-12:40), idle and streaming, 10 INITs: no kernel USB
  events, no dropout.** Intermittent: the connection may have reseated after the replug.
- **Static spark killed the camera (13:02, `logs/2026-11-28/ftc-match-20261128-130609`).**
  Teleop ran 12:50:48-13:02:13 with the camera streaming normally to the end. Someone
  touched the robot and got a big static spark; kernel: one `usb 1-1: reset high-speed USB
  device number 4` (kernel clock ~1658.8 s; after STOP, mapping its clock to the wall
  clock is uncertain by ~15-25 s), nothing else. INIT 13:02:25: STREAMING, 0 FPS, our close
  hung. **Static discharge is a confirmed trigger.** Team suspects part of the chassis floats
  electrically (3D-printed parts between metal sections), so it charges separately and
  discharges near the camera. Next: continuity-check every metal section to the main frame,
  bond floating sections with wire, REV resistive grounding strap.
- **Idle death while replacing parts (13:43-13:49, `logs/2026-11-28/ftc-match-20261128-134946`).**
  Teleop STOP 13:43:41; ~6 min idle while the team swapped parts on the robot. Kernel (~40 s
  before the next INIT): `reset`, `Device not responding to set address` x2, `device not
  accepting address 2, error -71`, `reset`: byte-for-byte the 12:31 connector-wiggle
  fingerprint. INIT 13:49:33: STREAMING, 0 FPS, our close hung. Pattern across the day: every
  wedged camera followed a glitch **while the camera was closed (idle)** during handling
  (carrying, wiggling, tools on the frame, a spark); the one glitch during streaming (11:24)
  was a clean disconnect that the SDK recovered. Hands on the connector during the wiggle
  tests are also a static path, so "connector" and "static" may be one cause: discharge into
  the camera's USB lines while handling the robot.
- **Hardware changes (2026-11-28 afternoon):** a second ferrite bead on the camera USB cable,
  and the connector glued more securely. Validation: `./match-log` at the end of every
  session; pass = no `usb 1-1: reset` / `error -71` / `disconnect` lines over several
  practices, plus the carry test (carry the robot powered on, then INIT: lights not white).
- **Not yet tested:** whether unplugging and replugging the camera recovers a *wedged* camera
  (after an `error -71` reset) faster than a hard reboot.

## 2026-11-14 competition: three separate problems

Logs: `logs/2026-11-14/` (gitignored). Times are robot clock (about 1h04m behind the
laptop until ~14:00, then matching it). Current plan (user, 2026-11-14): run with
`VISION_ON = false` for a while and see if the robot stays stable. One full match
with vision off and hard hits was clean (no logs pulled).

**Problem 1: hub froze after hitting a wall (~14:36:10).** Teleop camera was streaming
at 41-54 FPS. Our 1 Hz diagnostics stop dead at 14:36:09 with no crash, error or
warning (the SDK log ends earlier: unflushed writes were lost). The hub booted from
scratch about 3 3/4 minutes later (clock reset), i.e. only after a power cycle. The
Pinpoint's light stayed on (it is powered from the Control Hub's I2C port), so the hub
had power: the Android side froze hard, it was not a power cut or an app crash (an app
crash restarts itself in ~12 s with the clock intact). Candidates: a millisecond power
glitch (XT30 into the Control Hub, power switch, battery connector) hanging the SoC
while the hub's microcontroller rode through; the camera's USB connection glitching
under the hit and locking up the kernel (Linux 3.10; this is a plausible mechanism, not
a documented Control Hub failure); static. The kernel log could not help (wiped by the
power cycle). Next: wiggle test with teleop running and the camera streaming (tug the
Control Hub XT30, power switch, camera USB at both ends); secure the camera cable at
the hub's USB port; on a repeat, note Control Hub and Expansion Hub LEDs before
power-cycling. Control Hub OS 1.1.6 (current); its kernel is Linux 3.10.245 built by
REV 2025-05-08: there is no newer kernel to update to.

**Problem 2: teleop camera dead in two matches (11:58 and 12:26), then STOP froze the
DS and the app restarted.** Camera open, MJPEG negotiation and "streaming started" all
succeeded, then no pictures: diagnostics for the 12:26 match show STREAMING at 0 FPS
every second of teleop (aim lights white; the drive team saw red briefly at the start).
At the end-of-match STOP our OpMode finished cleanly, then nothing was logged for
~11-12 s (no Fatal signal) and the app restarted with the clock intact: most likely the
SDK hung closing the dead camera and restarted the app (unproven: no log in the gap).
Not the memory leak (fresh boot, second camera session), not deploy-while-running, not
AprilTag (it never got a frame). Ruled out by pit tests: PLAY pressed immediately after
INIT (6 + 11 tries, all 45-55 FPS), low battery, auton followed by teleop (worked in
earlier practices). Common to both failed matches and to no pit test: fresh boot, a
short teleop INIT/STOP in the queue (camera check), minutes idle plus auton (4.5 / 12
min), then teleop = second camera session -> dead. The 14:36 match skipped the queue
INIT and the camera worked (one data point). Static on the event field is still
possible. Pit test not yet run: power on, teleop INIT until lights red/green, STOP,
wait 5-10 min, auton, teleop INIT + PLAY. On any field failure, run `./match-log`
BEFORE power-cycling (the kernel log shows whether the camera's USB reset).

**Problem 3: app crash inside AprilTag (09:05:26, during camera work).** SIGSEGV on an
AprilTag worker thread. The unwind tables (`llvm-dwarfdump --eh-frame` on the AAR's
arm64 `libapriltag.so`, BuildID 682e02eb...) show `connected_components` ends at
0x32028; the crash (pc 0x32270) is in the next, unnamed function, which is
`do_unionfind_line2` (the union-find root-chasing loop reading `parent[root]`); its
caller (lr 0x32564) is `do_unionfind_task2`, whose code reads `struct unionfind_task`
fields at the source's offsets. Source: SDK 12.0 uses org.openftc:apriltag 2.1.0
(OpenFTC/EOCV-AprilTag-Plugin), which pins AprilRobotics/apriltag 6319d84
(2024-06-08). Upstream fixed a workerpool race on 2024-06-24 (`aa5951a` predicate for
spurious wakeups, `c16bba6` wait for worker start; neither in 6319d84): a spuriously
woken worker can be counted as finished twice, so the main thread moves on and frees
the union-find buffers (~600 KB, returned to the OS, so any later read faults) while
another worker is still in union-find. Fits the location, the fault type and the
rarity (once in many hours). About 70% likely, not proven (one dump; memory corruption
from elsewhere is still possible). Fixes, after the competition and with permission:
`AprilTagProcessor.Builder.setNumThreads(1)` (SDK default 3; one thread never uses the
workerpool; measure FPS), or force org.openftc:apriltag 2.2.0 (May 2026, has both
fixes, on Maven Central, but 109 upstream commits and unchecked with SDK 12.0). Worth
reporting to FIRST (ask the SDK to move to plugin 2.2.0). This bug cannot freeze the
hub (problem 1) or stop the camera sending pictures (problem 2).

**Tools added.** `./match-log`: after a match, pulls kernel log (dmesg; lost on power
cycle), all logcat buffers, `robotControllerLog.txt(.1)` (survives reboots), our
diagnostics (`/sdcard/FIRST/logs`, 1 Hz camera state/FPS, CPU, memory; about 1 hour),
the SDK's `matchlogs`, usb/meminfo/ps, and writes `summary.txt` (uptime, kernel USB
events after startup, crash lines). Read-only. `./camera-log` and `./match-log` save to
`logs/<date>/`. How to tell incidents apart: app restart = new process with the clock
intact (~12 s); hub boot = log timestamps restart at 12-31 16:00 (clock reset).

## 2026-11-14: memory leak on every camera INIT (SDK bug, fixed in our code)

Symptom: repeated INIT/STOP made the robot slower each time, then it crashed/rebooted.
Capture `ftc-camera-20261114-102902-*`: 20 Field Centric INIT/STOP cycles, then a heap
dump (`heap` in `./camera-log`). App Native Heap 4.8 MB -> 568 MB (~28 MB per INIT),
low-memory killer active during the dump, crash after.

Cause: FTC SDK 12.0 `VisionPortal.Builder.addProcessor()` puts every processor in a
private static list `attachedProcessors` and never removes it (bytecode: only
`contains`/`add`). Each AprilTagProcessor keeps its native detector and Mats (freed
only in `finalize()`). Heap dump: 1 VisionPortalImpl alive (ours, latest), 17
AprilTagProcessorImpl held only by that list. Reported upstream:
https://github.com/FIRST-Tech-Challenge/FtcRobotController/issues/2366 (2026-11-14).

Fix (`mechanisms/SharedProcessor.java`, `Vision.sharedTags()`): one AprilTagProcessor
for the life of the app; each new portal gets a tiny pass-through `VisionProcessor`
(only those pile up in the SDK list). Only the newest pass-through forwards frames, so
two sessions never use the shared processor at once. A leftover result from the last
session is dropped at open. The SDK refuses the same processor twice, so passing the
shared processor directly is impossible. Verified: robot and sim builds; desktop check
of the pass-through logic. **Robot check pending:** 20 INIT/STOP cycles + `heap`;
expect one AprilTagProcessorImpl and flat native memory (~47 MB after the first).
Remove when the SDK fixes #2366.

## 2026-11-12 practice: three captures with ./camera-log

Background: 4 days stable at home plus a 1-hour Smoke Test on a stand, then a camera
dropout at practice. Captures are in `logs/2026-11-12/ftc-camera-*` (gitignored; moved from the Desktop).
Time mapping used below: app `monotonicMs` = `/proc/uptime` = kernel dmesg seconds
(within ~1 s); libusb's bracketed timestamps are NOT kernel time.

**1. "Zombie" camera after a STOP (capture 153719, dead battery in the robot).**
Run healthy to the end (48 FPS at STOP). First STOP that session: Expansion Hub 2
unresponsive ~0.25 s (`timeout: abandoning waiting 250ms ... mod=2`, then `REV Hub #2
has reconnected`). Second STOP: camera closed normally, then the kernel logged
`usb 1-1: reset high-speed USB device number 2` twice, 0.8 s and 6.4 s after STOP,
with no OpMode running and nothing in logcat (our code has no USB reset). Re-INIT 4
minutes later: open, MJPEG 640x480 negotiation, alt setting and "streaming started"
all succeeded with no errors, but the camera never sent a frame (STREAMING, 0 FPS).
Later a DS Restart Robot reported the Expansion Hub missing; a hard reboot fixed it.
The team then found a nearly dead battery had been put in by mistake. Two unrelated
devices (RS-485 hub and USB camera) failing together points at power (brownout),
which matches the battery. Not proven: voltage was not logged then.

**2. Deploying while TeleOp was running (capture 155941).** The install killed the
app with the camera streaming. Kernel: `Signal while waiting for configure endpoint
command`, `Not enough bandwidth for altsetting 0`. The new app's first INIT failed:
`setInterfaceAltSetting(1, 5) failed ... UVC_ERROR_IO`, kernel `Not enough bandwidth
for altsetting 5`. The xHCI bandwidth stayed reserved for the killed app. Our code
was not involved (fails before any frame). The Oct 31 "insufficient USB bandwidth"
error is likely the same thing. **Rule: press STOP on the DS before deploying;** if
forgotten, reboot after the deploy. (Not built: deploy refusing while an OpMode runs.)

**3. Long clean session (capture 160334, good battery, ~22 min).** 7 TeleOp runs:
7 clean starts and stops, 0 kernel USB resets, 0 bandwidth/UVC errors, 0 hub
dropouts, no crashes. libusb "transfer still being processed" pairs only at each
STOP (harmless). 31 "failed to send EOF" (damaged frames), about 1-4 a minute, evenly
spread: the link still drops data sometimes. Use EOFs per minute as the cable-health
number before/after any cable or strain-relief change.

**4. Power switch (same day, after capture 3): leading suspect now.** With a new
battery the robot would not turn back on until someone touched the main power switch's
spade connectors; nothing felt loose. An intermittent main power contact explains all
of it: stable sitting still at home, failures after bumps on the field, the Expansion
Hub and the camera dropping out together (a flicker browns out both: the hub loses its
link, the Control Hub's USB 5 V to the camera dips -> kernel USB resets -> zombie
camera), and failures right after STOP, when people handle the robot. The dead battery
may have added to it or been a coincidence. A spade can be bad without feeling loose:
spread female terminal, crimp loose on the wire, oxidized/burnt contact, worn switch.
Next: inspect and tug each crimp; wiggle test with the robot on, TeleOp INIT and
`./camera-log` running (watch for `unresponsive`, `has reconnected`, `regained power
after a complete power loss`, `reset high-speed USB device`); replace the switch or
re-crimp with new terminals and add strain relief; then drive hard again while logging.

**5. Found (same day): half-plugged XT30 to the Control Hub.** While replacing the
power switch the team found one XT30 connector, the one feeding the Control Hub, only
half plugged in. An intermittent main power feed to the Control Hub matches every
symptom above. Switch replaced and connector seated. Confirm with a hard field session
under `./camera-log`: expect no USB resets, no hub dropouts, no zombie camera. If the
camera still fails with power solid, go back to the camera cable (EOF count) and the
decoder-crash notes below. Check every XT30 is fully seated during pre-match checks.

**Recovery, from these logs.** The zombie state survives a kernel USB reset and a full
re-INIT, so software cannot recover it; only removing the camera's power does (hard
reboot; unplugging/replugging the camera is untested since the Nov 7 re-INIT fix and
is the best quick try). DS Restart Robot worked once and failed once: some failures
are app-side and recoverable that way, the zombie state is not. Order to try:
Restart Robot, then replug camera + INIT, then hard reboot. Mark each with Enter +
a note in `./camera-log`.

**Prevention.** A solid main power switch and connectors (see 4), charged batteries; strain relief on
the camera cable. In software only indirect help: the drive slew rate
(`MecanumDrive.SLEW_RATE_ON`) reduced the battery dip from 9.5 V to ~10.5 V.

**Software changes 2026-11-12:**
- Aim lights turn **white** when the camera is not working (`Vision.working()`: no
  frame in the last 1 s, including STREAMING with 0 FPS, camera off, failed or
  missing). Otherwise red (no hive) / green (hive). White is 2200 us (goBILDA Product
  Insight #4: above 1900 us is solid white). Expect ~1 s of white at INIT while the
  camera starts. Field Centric only. Deployed and running on the robot.
- Diagnostics samples (once a second) now include `batteryMinV` (lowest battery
  reading since the last sample, null with no OpMode) and `batteryReads`. Reads are
  the existing 4 Hz ones, so millisecond spikes are missed; for those, look for the
  hubs' own messages in logcat (`unresponsive`, `has reconnected`, `regained power
  after a complete power loss`). Not yet on the robot.

## Fixed: camera dead after re-INIT (cause found, robot-tested 2026-11-07)

**Cause (our code).** At OpMode STOP the SDK's EasyOpenCV closes the camera through
its own OpMode listener (`OpenCvCameraBase$OpModeNotifications.onOpModePostStop` ->
`closeCameraDevice()`), but never tells the VisionPortal. `VisionPortalImpl` only
sets `CAMERA_DEVICE_CLOSED` inside its own `close()`, which nothing called, so the
old portal reported `STREAMING` forever. Our 2-second guard (added earlier on Nov 7)
waited for CLOSED on every later INIT, timed out, skipped vision, and never forgot
the old session: camera dead until the app restarted; unplug/replug could not help.
Verified in the SDK 12.0 / EasyOpenCV 1.7.3 sources and bytecode in the Gradle cache.

**Fix (`mechanisms/Vision.java`, TeleOp `finally` calls `robot.vision.close()`):**

- At STOP we call `VisionPortal.close()` ourselves, on a background thread (it can
  block while a camera is still opening; an OpMode stuck in STOP makes the SDK
  restart the robot). EasyOpenCV's own close then finds the camera closed: its close
  is synchronized and skips a null camera, so the two cannot collide.
- INIT opens a new session only once the last one reports CLOSED (asking it to
  close if STOP never did), waiting up to 2 s. If it never closes, vision is skipped
  with "INIT again, or Restart Robot". A new HardwareMap (the SDK makes one per robot
  start) means the robot restarted, so the old session is forgotten.
- Aim drops the target when no new frame arrives for 0.5 s (`getFreshDetections()`),
  so a frozen camera cannot keep steering toward an old bearing.
- `enableLiveView(false)`: the hub has no screen; the dashboard preview is separate.
- Driver Station line `Camera:` shows the portal state. Wait for STREAMING before STOP.

**Robot test 2026-11-07:** repeated INIT / STOP: camera reached STREAMING every time.
About 8 minutes of TeleOp on the ground (no hard hits), stock modified cable:
`adb logcat` counted 22 "failed to send EOF" and 0 UVC errors.

**Still open: the mid-drive restart after the camera feed dies.** The most likely
mechanism is a native crash in MJPEG decoding: EasyOpenCV's
`mjpegBufToRgbaMat` calls libjpeg-turbo 3.0.3 `tj3Decompress8` into a 640x480
buffer without `tj3DecompressHeader` or a check that the frame is complete, and the
Oct 31 log has a SIGABRT (stack corruption) in `tj3Decompress8`. A native crash
cannot be caught in Java. Damaged frames (missing EOF) come from the USB link, so a
clean cable is the first fix. Next crash: `adb shell cat /proc/uptime` (hub reboot
vs app crash) and `adb logcat -d -b crash` before power cycling.

Possible later software step (not done): a patched EasyOpenCV that drops frames
without JPEG start/end markers (`FF D8` ... `FF D9`), checks the header size, and
requests a lower frame rate. EasyOpenCV always asks for the camera's maximum
(`getMaxFramesPerSecond`, 120 at 640x480); VisionPortal cannot change it.
YUY2 (no decoder) exists only at 1280x800 / 1280x720 @ 10 fps: ruled out (lag).

## Earlier finding: repeated INIT was a reproduction case

Latest robot observation from the team:

1. INIT TeleOp: camera preview works.
2. Press INIT again: camera dies.
3. INIT another one or two times: robot can crash/reboot.

This is stronger evidence than the earlier intermittent failures. It points the
next investigation at camera teardown/recreation during repeated INIT, including
INIT -> INIT without PLAY. It does **not** establish which layer fails. We have
not captured a fatal trace for this exact sequence. A reported robot reboot may
be an RC app/event-loop restart or a full hub reboot; distinguish using uptime.

Follow-up comparison: with `VISION_ON = false`, the team can repeatedly STOP,
INIT, re-INIT, STOP, and INIT without problems. This narrows the reproduction to
the camera-enabled execution path. It does not distinguish an SDK/session
lifecycle problem from camera/USB faults triggered by active streaming. The team
did not specify a new physical cable change for this comparison.

**Do not keep pressing INIT to recover a dead camera.** The team has observed
that doing so can escalate the failure. Capture logs before rebooting when possible.

## Software after removing the failed recovery experiment (before the fix above)

- No automatic USB reset or camera reopen/retry loop.
- No `RESET_CAMERA` Tune switch, hidden Android ioctl code, or USB reset helper.
- Normal STOP relies on SDK camera cleanup. TeleOp's `finally` calls
  `Vision.stopUpdates()` to suppress our target/preview callbacks only.
- Before opening a new portal, Vision waits at most two seconds for the previous
  portal to report `CAMERA_DEVICE_CLOSED`. If it does not, vision is skipped;
  the software does not deliberately overlap camera sessions.
- Autonomous uses `new Robot(hardwareMap, false)` and opens no camera. Current
  routes do not need vision. Future `hiveSeen` autonomous conditions need an
  explicit decision about enabling the camera.
- `VISION_ON = false` before INIT skips camera startup. `CAMERA_FEED_ON = false`
  disables only browser preview; AprilTag processing can still run.
- Settings now load before the dashboard opens. INIT still loads settings and
  resets NotSaved switches; unchanged saved files preserve live tuning.

Skipping a stuck camera is intended to leave driving available. We have not
proven immunity to native camera crashes or USB electrical faults. The two-second
guard does not abort a blocking SDK call or reset the physical device.

## Hardware and configuration

| Item | Known configuration |
|---|---|
| Hub | Control Hub v1.0; Android 7.1.2 / API 25 |
| RC SDK dependencies | FTC 12.0.0 |
| Camera | goBILDA global shutter, SKU 3122-0004-0001; OV9782 sensor; logs identify UC852 |
| USB port | Team confirmed Control Hub USB 3.0 port |
| Connection | Plug modified for clearance against a rail; wires attached at 90 degrees near exposed plug wiring; USB 3 plug/cable joined to USB 2 camera wiring |
| Hardware map | `24621-Biobuzz-Main.xml`; camera name `Webcam 1` |
| Capture | 640x480 MJPEG; log reports negotiated 120 FPS |
| Calibration | fx/fy 545.584; cx 350.588; cy 223.150 |
| Browser preview | Decoded frame re-encoded as JPEG quality 85, maximum 10/s while requested; off by default in code |
| Dashboard | `http://192.168.43.1:8686` |

The resolution, MJPEG format, and intrinsics match the goBILDA manual. Capture
FPS and browser preview FPS are different; limiting preview to 10/s does not
limit USB capture to 10/s. No capture-rate limit has been implemented.

The extra USB 3 SuperSpeed conductors are not needed for USB 2 operation if
properly isolated. The modified connector's data-pair geometry, shielding,
solder joints, power/ground, and strain relief remain unverified. No intact-cable
comparison has yet established or ruled out the modification as a cause.

## Observed symptoms

- Camera may fail after code installation or when transitioning between OpModes.
- Accidental TeleOp START -> STOP -> autonomous INIT/PLAY preceded a reported crash.
- Camera can die while the rest of the robot continues working.
- Dead camera means no browser image, no auto aim, and aim lights no longer
  respond to targets. The lights are commanded indicators, not an independent
  camera-health test.
- Restarting TeleOp often does not restore the camera. Rebooting the robot/DS has
  restored operation in reported tests. Unplug/replug alone is not established
  as a reliable recovery.
- User could not reproduce a crash in a camera-unplugged test. Reconnecting and
  repeatedly switching OpModes also sometimes ran without crashing. Intermittency
  prevents treating either observation as proof of a root cause.
- TeleOp once turned/drove without intended controller input. Reconnecting or
  restarting the controller restored control in a later incident. No captured
  input trace explains it. Camera errors alone do not establish a drive command.
- Autonomous occasionally strafed incorrectly or stopped early, then worked
  after reboot. A Pinpoint/localizer, wiring, or startup-state cause remains
  unproven. Repeated route logs loaded the same Double route/hash/start pose.
- First dashboard access after joining robot Wi-Fi sometimes loads nothing for
  approximately 30 seconds, then works. It occurred before the latest settings
  fix. Relationship to camera failures remains unproven.

## What the logs actually show

### USB stream startup failure

```text
UvcStream: 640x480 120fps
UvcDevice: setInterfaceAltSetting(1, 5) failed
Uvc: libusb_set_interface_alt_setting() failed: rc=-1(UVC_ERROR_IO)
UvcStreamHandle: uvc_stream_start()=-1(UVC_ERROR_IO)
UvcDeviceHandle: java.io.IOException: unable to start streaming
CameraManager: camera reports error ... OtherError
```

This confirms USB-level stream startup failed. It does not distinguish bad
signal/power, device firmware, resource allocation, or driver/session state.

### Shutdown with pending transfers

```text
libusb: Device handle closed while transfer was still being processed,
        but the device is still connected as far as we know
libusb: A cancellation hasn't even been scheduled on the transfer
        for which the device is closing
```

These occurred at TeleOp STOP, including runs without a crash. They also returned
after our extra asynchronous close was removed. They indicate incomplete USB
transfer cleanup; they may be consequences of another failure, not the first
cause. Similar errors appear after the fatal exception in a historical FTC report.

### Missing end-of-frame marker

```text
UvcStream: frame=...: previous frame failed to send EOF
```

Observed repeatedly, sometimes while the robot continued operating. Indicates
a frame-boundary problem in the USB stream. Not enough to identify cable vs.
camera firmware/driver, and not a reliable predictor of a crash by itself.

### Portal did not finish closing

```text
Previous camera session is still closing; vision skipped
```

Generated by our two-second guard. The prior portal did not report CLOSED, so we
did not open another. Explains why re-INIT can leave vision unavailable, but not
why cleanup first got stuck.

### Other evidence and limits

- An older Oct 31 Desktop log contains a fatal SIGABRT with stack corruption in
  `libturbojpeg.so`, including `tj3Decompress8`. This is a real native decoder
  crash; it is not a captured trace for every Nov 7 incident.
- That older log also contains a USB altsetting bandwidth allocation failure.
- Downloaded Nov 7 snapshots show roughly 33-39 MB Java usage against a 512 MB
  heap limit, hundreds of MB system memory available, and low-memory false.
  These snapshots do not show memory exhaustion; post-failure snapshots cannot
  exclude a transient issue at an earlier instant.
- Some dashboard/session recreations occurred while hub uptime continued to
  increase: those particular events do not prove a full hub power reboot.
- A previous snapshot contains a Robocol receive timeout around the reported DS
  failure. Robot-side logs do not contain the Driver Station app's crash trace.
- Latest pre-recovery download contained an I2C read expecting 1 byte but getting
  0 and a 676 ms setup/config-command delay. Device and relevance are unknown.
- Zoom/pan/tilt `error -9` probes are generally unsupported-control queries,
  distinct from the stream-start errors. The Problems view filters these probes.
- `Camera: off (not used by this OpMode)` and `off (Vision.VISION_ON)` are expected
  disabled states currently logged as WARN. They are not camera crash evidence.
- Status once reported STREAMING despite native start errors and zero FPS.
  Portal state alone is not proof of fresh frames.

## Experiments and changes, in order

| Experiment/change | Result |
|---|---|
| Hard reboot robot and DS | Restored operation in reported tests; failures later recurred. Does not identify cause. |
| Reduce/disable browser preview | User saw only a few ms loop improvement; vision still active. Preview alone did not explain added loop time. |
| Camera unplugged | No crash reproduced during that test window. |
| Reconnect camera and alternate auton/TeleOp | Sometimes stable, with EOF errors still appearing. |
| Adjust modified USB wiring | Team adjusted it while testing; no demonstrated resolution. |
| Stop opening camera in autonomous | Implemented; avoids unnecessary autonomous camera startup. Camera failures still occurred in TeleOp. |
| Clear selected targets when portal is not STREAMING | Implemented; prevents using a target while explicitly stopped/disconnected. Does not detect all stale frames. |
| Add explicit asynchronous camera close at STOP | Added after the original failures. Did not demonstrate a fix; therefore cannot explain the original failures. |
| Remove that explicit close; SDK owns STOP cleanup | Implemented. Camera failures and pending-transfer errors still occurred. |
| Wait up to 2 s for prior session CLOSED | Implemented. Detects stuck cleanup and skips vision; does not recover it. |
| Low-level USB reset, five attempts with 2 s waits | **Repeated robot tests did not recover the failed camera. Removed at user's request.** |
| Repeated INIT without PLAY | First INIT preview works; another INIT kills camera; another one or two can precede reboot. Latest concrete reproduction case. |
| Repeated STOP/INIT/re-INIT with VISION_ON false | Team reports no problems. Camera-disabled comparison is stable; camera-enabled lifecycle remains implicated, without identifying hardware vs. software. |
| Close the portal ourselves at STOP; INIT waits for a truthful CLOSED | **Fixed re-INIT.** See "Fixed" at the top. Robot-tested Nov 7. |

The removed USB experiment used Android UsbManager to open only the configured
webcam and reflected Android 7 `Os.ioctlInt`/`MutableInt` to request Linux
`USBDEVFS_RESET` (`0x5514`). It was a bus reset, not a power cycle. A worker
requested cleanup and tried reopening after confirmed CLOSED. A one-shot
`RESET_CAMERA` Tune switch enabled manual tests. Native calls could outlast the
polling timeout. The team saw five attempts and repeatedly no recovery. No new
download was available to distinguish ioctl rejection from later reopen failure,
but **the recovery failed its practical robot test either way**. Do not reintroduce
it or present more retries as a solution without new evidence and authorization.

Other Nov 7 fixes (dashboard OpMode-state reporting, reduced LED/logcat noise,
auton route read/hash guards, B+D-pad route selection, deploy ADB fallback,
saved-settings startup) are not proven fixes for the camera. No Pedro constants,
motor directions, or Pinpoint directions were changed for this investigation.

## Logging and evidence files

Locally reviewed files (not copied into Git):

- Desktop `robot-crash-log.txt`: older Oct 31 Android/native crash evidence.
- Downloads `robot-problems.json`: Nov 7 13:48 download.
- Downloads `robot-problems(1).json`: Nov 7 14:10 download.
- Downloads `robot-problems(2).json`: Nov 7 14:53 download; after app startup,
  camera had not yet initialized in that session. No new UVC error in that snapshot.

These JSON downloads are **combined bounded snapshots, not full robot logs**.
They contain event tails, a current diagnostic context, and an on-demand Android
logcat tail. Event files persist across app sessions; old warnings remain visible.
Full reboot may lose Android logcat. The hub clock jumped by roughly an hour in
reviewed data, so wall-clock timestamps and newest-first sorting can mislead.
Compare session IDs, monotonic milliseconds, uptime, and process IDs where present.

Current capture behavior:

- App events are queued and flushed about once a second, not written per loop.
- Camera status reports about once a second while Vision updates.
- Performance samples about once a second; two files up to 1 MB each.
- Events use two files up to 512 KB each. Viewer tails are bounded.
- Android logcat is collected on demand, not continuously; current Problems
  collection requests warnings/errors plus UvcStream debug lines for EOF, up to
  300 entries. Repeats are grouped in the browser; downloaded JSON retains raw data.
- LED transition event spam was removed; LED command telemetry remains.

Capture promptly after failure, before power cycling if possible:

**Laptop capture helper:** run `./camera-log` on robot Wi-Fi (or
`./camera-log --serial USB_SERIAL` over USB). It discovers SDK ADB, saves unfiltered
logcat to a timestamped `~/Desktop/ftc-camera-*` folder, and prints camera/USB
messages and warnings/errors live. Leave it running during practice. When the
camera drops, press Enter (or type a note and Enter) to mark the time and save USB
state, uptime/boot ID, processes, memory, available kernel messages, and saved app
logs **before re-INIT/reboot**. Logcat continues during snapshots; q or Ctrl+C ends
recording. ADB disconnects trigger reconnection without restarting ADB or the robot;
gaps and possible replay of buffered lines are reported. Kernel logs may be denied.
The helper only reads the robot and never clears logs or changes settings.
Type `heap` (optionally `heap cycle 5`) + Enter to also save a Java heap dump of the
robot app (`heap.hprof` in that snapshot folder) for the INIT memory leak. The app
pauses for a few seconds while it writes, so never while driving. The dump goes to
`/data/local/tmp` on the robot, is pulled, then deleted. Every snapshot (baseline too)
now saves `memory.txt` (`dumpsys meminfo`).

1. Robot tab -> Problems -> Download, then also inspect Events for lifecycle order.
2. If ADB works, preserve all available Android buffers and uptime:

```sh
adb connect 192.168.43.1:5555
adb -s 192.168.43.1:5555 logcat -d -b all -v threadtime > camera-failure-logcat.txt
adb -s 192.168.43.1:5555 shell cat /proc/uptime > camera-failure-uptime.txt
adb -s 192.168.43.1:5555 shell dumpsys meminfo com.qualcomm.ftcrobotcontroller > camera-failure-memory.txt
adb -s 192.168.43.1:5555 pull /sdcard/FIRST/logs camera-failure-app-logs
```

Record which button was pressed, whether PLAY ever ran, whether STOP was pressed
between INITs, preview/tag/FPS behavior, and whether only the app or the whole
hub restarted. Keep captured logs local until reviewed for private information.

## Research and what it does—and does not—establish

- [goBILDA camera manual](https://www.gobilda.com/content/user_manuals/3122-0004-0001_user_guide.pdf):
  OV9782, recommended 640x480 MJPEG, calibration, USB 3 port connection.
- [OV9782 VisionPortal power-cycle report, January 2024](https://ftc-community.firstinspires.org/t/visionportal-opencv-pipeline-requires-robot-power-cycle-to-function-after-running-once/980):
  similar failure after one run; developer advised removing manual cleanup in
  that older SDK. Similarity is not proof of a current SDK 12 bug.
- [Same reporter's later MJPEG failure](https://ftc-community.firstinspires.org/t/solved-mjpeg-mode-cameras-wont-call-processframe-sometimes/1058):
  their intermittent startup issue was resolved by removing a USB adapter.
- [Historical shutdown-race discussion](https://ftc-community.firstinspires.org/t/crash-in-easyopencv-when-attempting-to-stop-streaming-on-a-visionportal/792)
  and [original crash log](https://gist.github.com/AusreisserSF/2e70a2d190cb9cb68b3f33fae52feda2):
  automatic/manual cleanup interaction; same libusb messages after a fatal error.
- [FIRST SDK release notes](https://github.com/FIRST-Tech-Challenge/FtcRobotController#version-91-20240215-115542):
  SDK 9.1 fixed a stopStreaming-immediately-followed-by-close race; 9.2 fixed
  another close error. Our SDK is newer; do not call these known current defects.
- [FIRST vision resource guidance](https://ftc-docs.firstinspires.org/en/latest/apriltag/vision_portal/visionportal_cpu_and_bandwidth/visionportal-cpu-and-bandwidth.html):
  SDK automatic shutdown, avoiding rapid lifecycle toggles, monitoring FPS,
  disabling unused RC LiveView, and fresh-detection access.
- [FIRST USB port practices](https://ftc-docs.firstinspires.org/en/latest/robot_building/best_practices/robot-best-practices.html#usb-port-selection-best-practices):
  USB 2 shares a bus with Wi-Fi. **Our camera is confirmed on USB 3**, so that
  particular shared-bus concern is not an explanation established for this robot.
- [libusb device reset documentation](https://libusb.sourceforge.io/api-1.0/group__libusb__dev.html):
  bus reset can require rediscovery; it is not removal of physical USB power.

## Remaining work, not implemented

1. Capture the fatal/native crash trace for INIT -> INIT, then a minimum stock
   ConceptAprilTag-style OpMode to compare with our TeleOp under the same conditions.
   Include cancelled INIT and rapid INIT/STOP transitions. Do not repeatedly crash
   the robot just to collect redundant warnings.
2. Compare with an intact cable/plug, temporarily moving hardware for clearance.
   Keep USB 3, resolution, settings, and test sequence fixed so one factor changes.
3. Done (Nov 7): aim drops the target after 0.5 s without a fresh frame.
4. Done (Nov 7): LiveView disabled. No capture-FPS cap (needs a patched EasyOpenCV),
   exposure/gain controls, or new camera manager was added.
5. Investigate dashboard initial-connect latency separately: first connection
   delay vs. fast TCP/slow state response. Idle state updates currently read hub
   battery voltage directly; a stall there is a code suspect, not a proven cause.
6. If investigating unintended motion, inspect both DS and virtual gamepad input.
   Physical controller unplug does not exclude a browser that owns virtual control.
   Locking the dashboard releases virtual controls. Aim can request rotation from
   operator Y/shoot or driver forceShoot; no trace has identified which input, if
   any, was active during the reported unintended movement.

The re-INIT failure's cause is confirmed and fixed (top of this file). The mid-drive
restart has no confirmed cause yet. Do not describe the failed reset experiment as
working recovery.
