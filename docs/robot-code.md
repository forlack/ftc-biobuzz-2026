# Pedro, autonomous, and mechanism tuning

The current package is `org.firstinspires.ftc.teamcode.pedro` under TeamCode.
`Constants.java` and `ForesightConstants.java` hold competition-robot settings.
`Tuning.java` lives under `TeamCode/src/tuning/java` and is enabled with `-Ptuning`.
Treat the old values in the [Pedro tuning history](history.md#pedro-tuning-history)
as test data. Confirm direction with Localization Check before tuning. Tune velocity
and zero-power acceleration on the competition surface before PID.

## Pedro AutoTune

On a new robot, open the AutoTune page at `http://192.168.43.1:10158` with a tuning
build installed. Run Mecanum → Pinpoint → Foresight, then Tests. The procedures
print the Java values to put in `Constants.java`. Use the historical test results
linked above for procedure details.

### Pinpoint `setOffsets` argument order

Counter-intuitive and easy to get backwards. From Pedro's own `PinpointLocalizer.java:60`:

```java
setOffsets(constants.forwardPodY, constants.strafePodX, constants.distanceUnit);
// → odo.setOffsets(xOffset, yOffset, unit);
```

So the driver's **first** argument is `forwardPodY` and the **second** is `strafePodX`:

```java
pinpoint.setOffsets(2.125, 6.15, DistanceUnit.INCH);   // test chassis: forwardPodY, strafePodX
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

## Autonomous framework (`lib/AutoSequence`)

### Auton files

`PedroAutonomous` reads `autos/<ROUTE>.json` (lib/AutoRoute) at INIT; see the dashboard
guide at [dashboard/README.md](../dashboard/README.md#routes-autosjson). Android 7: FileInputStream only.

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

## Distance RPM and aim

The [November 28 tuning record](history.md#distance-based-flywheel-rpm-2026-11-28-deployed-user-works-well)
contains the measured RPM points and the far-shot fixes. Current saved values on the
robot take precedence. After a camera mount change, repeat the range check and RPM
measurements. Preserve the team's upper-CELL selection behavior.

The up/down split is very sensitive to the camera's tilt. Hive heights come from
`CAMERA_PITCH_UP_DEG`, and a tilt error moves them by about range x sin(error): ~0.7 in per
degree at 40 in, ~1.6 in at 90 in, ~2.1 in at 120 in. A down CELL (~30.2 in) sits only ~8 in
below the 38 in cutoff, so ~5 deg of tilt at 90 in (~4 deg at 120 in) makes it read as up.
On 2026-12-03 a moved mount did exactly that; re-adjusting the camera fixed it.
- Keep the mount rigid (two fasteners or a pin, no slot to rotate in, threadlocker) and keep
  a paint-pen witness mark across bracket and frame for a quick pre-match check.
- After any bump or repair: facing an up CELL, `Hive Y height in` should read ~45 in at every
  range. Heights that grow with range mean the tilt changed; a constant offset means camera
  height. Distance RPM uses the same geometry, so re-check its two points after a mount change.

## Aim lights and camera keep-awake

Read when changing the aim lights, the auton camera check, or camera power handling.

- `mechanisms/AimLights` drives both goBILDA PWM lights (`aimLight1`/`aimLight2`). `blinkRed()`
  and `blinkWhite()` flash at 1 Hz (0.5 s on, 0.5 s off). Call them every loop.
- Auton INIT (`PedroAutonomous.CAMERA_CHECK`): off while checking (about 1 s), then green
  (good) or flashing red (dead camera: replug it or power-cycle before the match).
- Teleop (`FieldCentricJava.updateAimLights`): flashing white when `Vision.broken()` (no webcam,
  did not start, no first frame within 3 s, or frames stopped; not while starting or when off on
  purpose); two green blinks when the camera starts or comes back; otherwise off. While aim is
  held: solid red = hive not seen, green = seen. Red is never used for a camera fault in teleop,
  so it can't be mistaken for "no hive".
- `dashboard/android/CameraKeepAwake` (Android-only source set, not in the simulator) holds the
  webcam's USB device open from app start so Linux never autosuspends it; it re-opens after an
  unplug or reset. Switch: `Vision.KEEP_CAMERA_AWAKE` (default on). Check on the robot:
  `adb shell cat /sys/bus/usb/devices/1-1/power/runtime_status` says `active` while idle.
  Why: see the 2026-12-01 section of [CAMERA-TROUBLESHOOTING.md](../CAMERA-TROUBLESHOOTING.md).
