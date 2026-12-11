# Total Chaos Dashboard: developer guide

How to make your code show up on the dashboard. If you have used **FTC Dashboard**
(acmerobotics) or **Panels**, it works the same way: one annotation for settings, one line to
wrap telemetry.

## Quick start

```java
@Configurable                                    // 1. its public static fields become settings
@TeleOp(name = "My TeleOp")
public class MyTeleOp extends LinearOpMode {
    public static double ARM_UP = 0.8;           //    shown on the Tune tab, saved in robot.json

    @Override
    public void runOpMode() {
        new RobotSettings().load();              // 2. use the values saved in robot.json
        telemetry = new DashboardTelemetry(telemetry);   // 3. telemetry also goes to the dashboard
        waitForStart();
        while (opModeIsActive()) {
            telemetry.addData("Arm position", arm.getPosition());   // Driver Station + chart
            telemetry.update();                                   // once per loop
        }
    }
}
```

Imports: `org.firstinspires.ftc.teamcode.dashboard.Configurable`,
`org.firstinspires.ftc.teamcode.lib.RobotSettings`,
`org.firstinspires.ftc.teamcode.lib.DashboardTelemetry`.

## Cheat sheet

| I want to… | Write | Where it shows |
|---|---|---|
| Tune a number live and save it | `@Configurable` on the class, `public static double X = 1;` | Tune tab, `robot.json` |
| A live switch that is never saved | `@RobotSettings.NotSaved` on the field (back to the code value at every INIT) | Tune tab |
| Settings only needed sometimes (a tuner) | `@Configurable.Hidden` on the class as well | Tune tab, under **Hidden** until you click Show |
| Load saved values at INIT | `new RobotSettings().load();` | — |
| Show a value to drivers and chart it | `telemetry.addData("Name", value)` | Driver Station + Live tab |
| Show it formatted, still chartable | `telemetry.addData("Battery", "%.2f V", volts)` | Driver Station shows `12.35 V`, chart gets the number |
| Chart a value drivers don't need | `Dash.put("Name", value)` | Live tab only |
| A heading or instruction line | `telemetry.addLine("--- SHOOTERS ---")` | Driver Station only |
| Draw the robot on the field | `Dash.pose(x, y, headingRadians)` (Pedro inches) | Live tab field |
| End the loop | `telemetry.update()` (with the wrapper it also ends the dashboard frame) | — |
| Add a mechanism or an auton function | see [below](#a-mechanism-teleop-auton-and-dashboard-at-once) | Tune tab, Paths tab |
| Let the Gamepad drawer drive (practice) | `drive = DashboardGamepads.combine(gamepad1, 1);` once per loop, then read only `drive` | the Driver Station gamepad plus the drawer's |

**Numbers and booleans** can be charted (**+ Add chart** on the Live tab); text goes to the
telemetry table. Use the **same name** for the same thing everywhere (`Pollen RPM` in teleop,
auton and simulator), so one chart works for all of them.

## Coming from FTC Dashboard or Panels

| FTC Dashboard | Panels | Total Chaos Dashboard |
|---|---|---|
| `@Config` | `@Configurable` | `@Configurable` (ours: `teamcode.dashboard.Configurable`) |
| `telemetry = new MultipleTelemetry(telemetry, FtcDashboard.getInstance().getTelemetry())` | `PanelsTelemetry.INSTANCE.getTelemetry()` … `update(telemetry)` | `telemetry = new DashboardTelemetry(telemetry)` |
| `TelemetryPacket.put("x", v)` | `panels.addData("x", v)` | `Dash.put("x", v)` (dashboard only) |
| `packet.fieldOverlay()` | `PanelsField` | `Dash.pose(x, y, heading)` |
| (gamepad in the browser) | `PanelsGamepad…asCombinedFTCGamepad(gamepad1)` | `DashboardGamepads.combine(gamepad1, 1)` |
| Values reset on restart | Values reset on restart | **Save** keeps them in `robot.json`, with history |

What is different on purpose:

- **Settings are saved.** Tune live, press **Save to robot**, and the values survive restarts
  and go into Git with `./robot-sync pull`. Every save is kept in History.
- **Every loop is charted**, not a sample, so short spikes show.
- **The same code runs in the desktop simulator** (`./simulate`), so most of this can be tried
  without the robot.

## Rules that keep the robot fast

- **Read each sensor or motor once per loop** and reuse the number. Every hardware read is a
  call to the hub that costs loop time; `telemetry.addData("RPM", motor.getRPM())` in three
  places is three reads. Put telemetry in one method at the end of the loop
  (each mechanism's `telemetry()`, called from `Robot.telemetry()`, is the example).
- **Call `telemetry.update()` once per loop.** Each call is one dashboard frame.
- **Slow reads** (battery voltage) only a few times a second. The teleop shows how.
- **Nobody watching costs almost nothing**: values only go into a small buffer.
- **See the cost**: the Live toolbar and the `Dashboard ms` chart series show how much of each
  loop is spent in the dashboard (`Dash.put`, `Dash.frame`); it is measured, not guessed.

## What goes on the Driver Station

Keep the Driver Station to what the drivers act on; send everything else to the dashboard only.

- `telemetry.addData(...)`: Driver Station **and** dashboard. Teleop shows only Alliance,
  Flywheels, Intake, Hive, Aim (while held) and Battery V; the auton shows its route picker at
  INIT and Step while running, plus the same mechanism lines.
- `Dash.put(...)`: dashboard only (tables and charts): speeds, targets, `… error %`, F, PIDF,
  positions, settings status. Numbers chart; text that changes every loop costs bandwidth, so
  prefer a number (`Pollen error %`) over a sentence (`3385 / 3400 RPM (-0.4%)`).

## A mechanism (teleop, auton and dashboard at once)

Each mechanism is one class in `mechanisms/`: its hardware, its settings, its auton functions,
what it does every loop, and its telemetry. `mechanisms/Robot` makes them all; the teleop and
the autonomous both use that same `Robot`. An arm:

```java
package org.firstinspires.ftc.teamcode.mechanisms;

@Configurable                                   // UP / DOWN on the Tune tab, saved in robot.json
public class Arm implements Mechanism {
    public static double UP = 0.8;
    public static double DOWN = 0.2;

    private final Servo servo;
    private boolean up;

    public Arm(HardwareMap hardwareMap) {
        servo = hardwareMap.get(Servo.class, "arm");   // the name in the robot configuration
    }

    @AutoFunction(name = "armUp", label = "arm up", help = "Raise the arm.")
    public void up() {
        up = true;
    }

    @AutoFunction(name = "armDown", label = "arm down", help = "Lower the arm.")
    public void down() {
        up = false;
    }

    /** Once per loop (Robot calls it): the servo moves here. */
    @Override
    public void update() {
        servo.setPosition(up ? UP : DOWN);
    }

    @Override
    public void telemetry(Telemetry telemetry) {
        telemetry.addData("Arm", up ? "UP" : "DOWN");
    }
}
```

Then:

1. `mechanisms/Robot.java`: the field `public final Arm arm;` and, in the constructor,
   `arm = add(new Arm(hardwareMap));`. That is all: `robot.update()` and `robot.telemetry()`
   now include the arm.
2. Teleop (`FieldCentricJava`): a button with its label comment,
   `private final Button armButton = buttons.add(() -> operate.dpad_up);   // arm up`
   (the Gamepad drawer shows the label), and in `updateMechanisms()`
   `if (armButton.pressed()) robot.arm.up();` (it already ends with `robot.update()`).
3. `REQUIRED` in `dashboard/web/js/hardware.js`: add `arm`, so the Robot tab warns when the
   configuration lacks it.

After a deploy (or restarting `./simulate`): `Arm` is on the Tune tab, and **arm up** / **arm
down** are in the Auton Sequence's **Add to the sequence** (also as functions on a path). No
other file changes; the simulator lists them too (they do nothing there until someone
simulates an arm in `sim/SimOpModes.SimMechanisms` with the same names).

Rules for `@AutoFunction` (details in `lib/AutoFunction.java`):

- Public method on a mechanism that is a `public final` field of `Robot`.
- An action returns `void` and only sets what happens next; `update()` does the work. That way
  it can also fire part way along a path.
- Settings are `double` parameters marked `@AutoFunction.Param(name, label, unit, value, min, max)`;
  the editor shows a box for each. Any other parameter (a teleop `reverse(boolean held)`, say)
  throws when the functions are read, so leave such methods unannotated and add a zero-argument
  overload for the auton (`Intake.reverse()`).
- A `boolean` method is a condition (like `flywheelsReady`): not offered in the editor, but
  steps can wait for it. `listed = false` hides an action the same way (`triggersOn`).
- The name is permanent once an auton uses it: the robot refuses an auton naming a function it
  does not have.

### A timed function (a small sub-sequence)

A mechanism's functions are instant: they only say what should happen next. A function that
takes time, or uses several mechanisms, is a short list of steps in
`lib/AutoStepFunctions.java`; when the auton reaches it, those steps run in its place, one per
loop. `shoot` is one:

```java
.step("shoot", "shoot",
        "Spin up if needed, wait until ready (2 s limit), then run the triggers for a while.",
        (sequence, p) -> {
            sequence.run("flywheels on", flywheelsOn);
            sequence.waitUntil("wait for flywheels", flywheelsReady, 2);   // 2 s limit
            sequence.run("triggers on", triggersOn);
            sequence.waitSeconds(p.getDouble("seconds"));
            sequence.run("triggers off", triggersOff);
        },
        new Actions.Param("seconds", "Feed time", "s", 3.5, 0.1, 15))
```

A new one, "intake for N seconds": look the functions up by name at the top of `create()`,

```java
final Runnable intakeOn = robot.action("intakeOn");
final Runnable intakeOff = robot.action("intakeOff");
```

then add a `.step(...)` next to `shoot`:

```java
.step("intakeFor", "intake for", "Run the intake for a while, then stop.",
        (sequence, p) -> {
            sequence.run("intake on", intakeOn);
            sequence.waitSeconds(p.getDouble("seconds"));
            sequence.run("intake off", intakeOff);
        },
        new Actions.Param("seconds", "Seconds", "s", 1, 0, 10))
```

It appears in the Auton tab's function list with its setting. The steps you can use:
`run(name, action)`, `waitSeconds(s)`, `waitUntil(name, condition)` and
`waitUntil(name, condition, limitSeconds)` (gives up after the limit, so a sensor that never
says yes cannot stop the auton), and `turnTo(radians)`. Never wait any other way (no
`sleep()`): the loop must keep going round.

Settings saved before a class existed: when settings move from one class to another with the
same names, `@RobotSettings.MovedFrom("OldClass")` keeps older robot.json files working (that is
how the intake, flywheel and stinger settings left `FieldCentricJava`). A setting renamed in the
same class: `@RobotSettings.Renamed("OLD_NAME")` on the field (`MecanumDrive.DRIVE_SPEED` was
`INITIAL_SPEED`).

## How it works (for the curious)

- **Settings:** `TeamCode/build.gradle` lists every class with a line `@Configurable` when the
  app is built (`generated/.../ConfigurableClasses.java`); `RobotSettings` reads that list. No
  scanning on the robot. The simulator's build makes the same list from the same sources.
- **Telemetry:** `DashboardTelemetry` implements the SDK's `Telemetry` and passes everything to
  the Driver Station unchanged; `addData` also calls `Dash.put`, and `update` calls
  `Dash.frame`. `Dash` keeps the last 1,000 loops in RAM (~2 MB); the server streams them to browsers on
  the Live tab (built once for all viewers, names sent once, then numbers).
- **Server:** plain Java, port 8686, in the Robot Controller app and in the simulator.
  API list at the top of `TeamCode/.../dashboard/DashboardServer.java`.
- **Path editor:** the Auton tab, `dashboard/web/js/auton.js` (plain JS, no build). The old
  fork of the Pedro visualizer (github.com/forlack/Visualizer) is no longer used.
- **Tests:** `node tests/e2e/dashboard.e2e.mjs` drives the whole dashboard in a headless
  browser against the simulator.

## Robot log messages

The Robot tab's **Robot logs** shows saved events/errors, with filter, refresh and
download. **Android logcat** shows the last 300 accessible Android entries on demand
(native camera/USB errors may appear there; app permissions can restrict access).
Performance context is a separate source, not more driver telemetry.

```java
import org.firstinspires.ftc.teamcode.dashboard.RobotDiagnostics;

RobotDiagnostics.info("Intake", "Starting jam recovery");
RobotDiagnostics.warn("Vision", "No useful target during aim");
RobotDiagnostics.error("Camera", "Preview failed", exception);
```

Log transitions/errors, not every loop. Enqueueing does no file I/O; the dashboard
meter flushes once per second. Queue is bounded to 100 messages (oldest discarded),
messages to 2048 characters. Event storage rotates two 512 KB files; performance
samples rotate two 1 MB files in `/sdcard/FIRST/logs/`. A crash/power loss can lose
the last unflushed second. Logcat is read on demand and isn't copied into our
persistent files. A native fatal crash cannot be safely caught by Java; capture
`adb logcat -b all -d` promptly if it occurs. Files are not included in robot-sync;
download through Robot logs or `adb pull /sdcard/FIRST/logs`.
