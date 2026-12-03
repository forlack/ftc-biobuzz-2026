# Total Chaos handoff

Status from the 2026-12-01 robot session and commit `da73290`.

- **On the robot.** The team deployed the camera INIT leak fix, single-thread AprilTags,
  detection only while aiming, the auton INIT camera check, and USB keep-awake. The
  keep-awake tests passed, including recovery after re-enumeration. Use
  [the camera investigation](../CAMERA-TROUBLESHOOTING.md) for the evidence and recovery steps.
- **In Git.** Teleop uses flashing white for a camera fault and two green blinks on
  camera start or recovery. The 2026-12-01 notes record the indicator update as built
  and pending deployment. Confirm the installed version during the next robot session.
- **Next robot session.** Check the Tune tab and Save to robot, then run
  `./robot-sync pull` to capture the settings. The last session records those settings
  as unsaved. Confirm grounding while the idle robot is handled under `./camera-log`,
  then check auton INIT. Stop arc testing.
- **Parked work.** Auton tip detection with a recovery branch, keeping the camera streaming from auton INIT,
  and a flywheel-speed gate for shots. See [the roadmap](../ROADMAP.md) for planning.

## 2026-12-01 session notes

This snapshot records the sequence of review findings, deployment, and testing.
The keep-awake test results supersede the earlier proposed fix and the initial
power-cycle-only recovery guidance. The latest indicator behavior is in the summary above.

**Camera wedge: cause proven and fixed (2026-12-01, arc-lighter test, capture
`logs/2026-12-01/ftc-camera-20261201-173006-395968`).** A small USB arc lighter held close to
frame metal near the camera cable. `KEEP_CAMERA_AWAKE` off (camera asleep): 2 of 2 glitches
wedged it (kernel `usb 1-1: reset`, `error -71`, `xhci_drop_endpoint`; auton check "no frames").
On (camera awake): 3 of 3 glitches were a plain `USB disconnect` + re-enumeration as a new
device; CameraKeepAwake re-held it in ~1 s, the next auton check was OK, and one glitch during
teleop streaming recovered by itself. **Unplug + replug the camera recovers a wedged camera**
(new: previously only a power cycle was known). The arc only did anything close to metal:
static enters through the frame. No more arc tests (risk to the Control Hub).

**Lights (2026-12-01, built, pending deployment):** Auton INIT: off while checking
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
