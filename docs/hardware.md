# Robot hardware and odometry

Use [the active hardware map](../robot-config/24621-Biobuzz-Main.xml) for current
device names and ports. The old `2222-Config.xml` and test-chassis measurements below
record earlier wiring and tuning. Use `pedro/Constants.java` for the current
competition robot. See [README](../README.md#the-robot-config-is-in-the-repo) for
uploading, activating, and backing up the map. Run Motors Test after hardware changes.
For USB camera wiring and diagnostics, see [the camera investigation](../CAMERA-TROUBLESHOOTING.md).

## Earlier hardware and test chassis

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
| REV Driver Hub | `DRIVER_HUB_SERIAL` | Driver Hub OS **1.2.0** (current) | `PX30_RDS`, Android 10 |
| REV Control Hub | `CONTROL_HUB_SERIAL` | Control Hub OS **1.1.6** (current) | `ch_v1_box`, Android 10 |

### Historical robot configuration (`2222-Config.xml`)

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
| Servo | `nectarGate` | added 2026-12-11; hub and port not yet in the repo's XML | | positional, blocks the nectar shot |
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
