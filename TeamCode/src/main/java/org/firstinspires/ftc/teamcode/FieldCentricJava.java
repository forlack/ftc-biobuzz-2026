package org.firstinspires.ftc.teamcode;

import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.Gamepad;
import com.qualcomm.robotcore.hardware.ServoImplEx;
import com.qualcomm.robotcore.hardware.PwmControl;

import org.firstinspires.ftc.teamcode.dashboard.Dash;
import org.firstinspires.ftc.teamcode.lib.AimController;
import org.firstinspires.ftc.teamcode.lib.Button;
import org.firstinspires.ftc.teamcode.lib.HiveFinder;
import org.firstinspires.ftc.teamcode.lib.DashboardGamepads;
import org.firstinspires.ftc.teamcode.lib.DashboardTelemetry;
import org.firstinspires.ftc.teamcode.lib.DriveDashboard;
import org.firstinspires.ftc.teamcode.lib.MecanumDrive;
import org.firstinspires.ftc.teamcode.lib.RobotSettings;
import org.firstinspires.ftc.teamcode.mechanisms.Flywheels;
import org.firstinspires.ftc.teamcode.mechanisms.Intake;
import org.firstinspires.ftc.teamcode.mechanisms.Robot;
import org.firstinspires.ftc.teamcode.mechanisms.Vision;

/**
 * Field-centric teleop. Java version of the Blocks OpMode "Field Centric (Best)".
 *
 * The loop never waits for anything -- read AGENTS.md before adding to it.
 *
 * The mechanisms (intake, flywheels, triggers, stinger) live in mechanisms/: this OpMode only
 * maps buttons to them. Their settings are on the Tune tab under each mechanism's name.
 *
 * The controls are the buttons below: the comment at the end of each line is its label, and
 * the dashboard's Gamepad drawer shows those labels.
 */
@TeleOp(name = "Field Centric (Java)", group = "Drive")
public class FieldCentricJava extends LinearOpMode {

    // Drive and dashboard.
    private MecanumDrive chassis;
    private DriveDashboard dashboard;
    private Robot robot;
    private Gamepad drive;
    private Gamepad operate;

    // goBILDA PWM RGB indicators, Control Hub servo ports 2 and 3.
    // Explicit 600–2400 us range: red 1120 us (above off threshold), green 1500 us,
    // white 2200 us (goBILDA: anything above 1900 us is solid white).
    private ServoImplEx aimLight1, aimLight2;
    private static final double LIGHT_RED = (1120.0 - 600) / 1800;
    private static final double LIGHT_GREEN = (1500.0 - 600) / 1800;
    private static final double LIGHT_WHITE = (2200.0 - 600) / 1800;
    /** Below 1100 us the light is off (goBILDA chart). */
    private static final double LIGHT_OFF = (800.0 - 600) / 1800;
    private double lastLightPosition = -1;

    // Must be ABOVE the buttons -- they register themselves during construction.
    private final Button.Group buttons = new Button.Group();

    // Drive controls. Each lambda reads the current drive gamepad when buttons.update() runs.
    // The comment at the end of a line is its label in the dashboard's Gamepad drawer
    // (read at build time by ../gamepad-controls.gradle): change the button, change the label.
    private final Button slowModeButton        = buttons.add(() -> drive.left_bumper);               // hold: slow
    private final Button turboButton           = buttons.add(() -> drive.right_bumper);              // hold: turbo
    private final Button resetFrontButton      = buttons.add(() -> drive.b);                         // reset forward
    private final Button forceShootButton      = buttons.add(() -> drive.a && drive.right_bumper);   // hold: force shoot

    // Mechanism controls.
    private final Button aimButton             = buttons.add(() -> operate.y);                       // hold: aim at the hive
    private final Button intakeToggleButton    = buttons.add(() -> operate.b && operate.x);                       // B + X: intake on / off
    private final Button intakeReverseButton   = buttons.add(() -> operate.dpad_down);               // hold: reverse intake
    private final Button flywheelsToggleButton = buttons.add(() -> operate.b && operate.a);                       // B + A: flywheels on / off
    private final Button triggersButton        = buttons.add(() -> operate.right_bumper);            // hold: shoot and aim
    private final Button stingerButton         = buttons.add(() -> operate.left_bumper);             // hold: stinger down
    private final Button blueAllianceButton    = buttons.add(() -> operate.b && operate.dpad_left);               // B + D-pad left: alliance BLUE
    private final Button redAllianceButton     = buttons.add(() -> operate.b && operate.dpad_right);              // B + D-pad right: alliance RED

    private final AimController aim = new AimController();
    /** The hive's distance during this aim hold (median of recent readings), inches; NaN when not aiming. */
    private double aimDistanceIn = Double.NaN;
    private final java.util.ArrayDeque<Double> distanceReadings = new java.util.ArrayDeque<>();
    private HiveFinder.Sighting lastDistanceSighting;
    private RobotSettings settings;
    private long lastLoop;

    @Override
    public void runOpMode() {
        // First, before anything reads a setting: robot.json replaces the defaults.
        settings = new RobotSettings().load();   // every @Configurable class
        // Everything sent to telemetry also reaches the Total Chaos Dashboard.
        telemetry = new DashboardTelemetry(telemetry);

        // Hardware names must match the active robot config exactly (each mechanism has its own).
        chassis = new MecanumDrive(hardwareMap);
        robot = new Robot(hardwareMap);
        try {
            aimLight1 = hardwareMap.get(ServoImplEx.class, "aimLight1");
            aimLight2 = hardwareMap.get(ServoImplEx.class, "aimLight2");
            aimLight1.setPwmRange(new PwmControl.PwmRange(600, 2400));
            aimLight2.setPwmRange(new PwmControl.PwmRange(600, 2400));

            // Dashboard.
            dashboard = new DriveDashboard(chassis, telemetry);
            telemetry.addData("Alliance", allianceLine());
            dashboard.showReady("Field Centric (Java)");

            // Pre-start controls and camera preview, without commanding any mechanisms.
            while (opModeInInit()) {
                readGamepad();
                robot.vision.setAiming(aimRequested());   // detection only while aim is held
                updateAlliance();
                robot.vision.update();
                updateAimLights();
                telemetry.addData("Status", "Ready — operator B + D-pad: left BLUE / right RED");
                telemetry.addData("Alliance", allianceLine());
                robot.vision.telemetry(telemetry);
                robot.batteryTelemetry(telemetry);
                telemetry.update();
                sleep(20);
            }
            waitForStart();
            if (!opModeIsActive()) {
                return;
            }
            chassis.resetHeading();

            while (opModeIsActive()) {
                readGamepad();
                robot.vision.setAiming(aimRequested());   // detection only while aim is held
                updateAlliance();
                updateDriving();
                updateMechanisms();
                updateAimLights();
                updateTelemetry();
                dashboard.update();
            }
        } finally {
            robot.vision.close();
        }
    }

    /**
     * Reads the gamepad once, so everything below sees the same thing. The dashboard's
     * Gamepad drawer adds to it when someone takes control there (practice only); otherwise
     * these are the Driver Station gamepads unchanged.
     */
    private void readGamepad() {
        operate = DashboardGamepads.combine(gamepad2, 2);
        drive = DashboardGamepads.combine(gamepad1, 1);
        buttons.update();
    }

    /** White: camera down. Off: camera fine, aim not held (no detection). Red/green while aiming: hive not seen / seen. */
    private void updateAimLights() {
        double position = LIGHT_RED;
        if (!robot.vision.working()) {
            position = LIGHT_WHITE; // Camera off, failed, or no frames: tell the drivers it is down.
        } else if (!robot.vision.detecting()) {
            position = LIGHT_OFF; // Camera fine, not looking for tags (aim not held).
        } else if (robot.vision.seenRecently()) {
            position = LIGHT_GREEN; // Hive seen (held Vision.SEEN_HOLD_SECONDS, far tags flicker), not aligned.
        }
        // Only write on color changes, avoiding two extra hub commands every loop.
        if (position != lastLightPosition) {
            aimLight1.setPosition(position);
            aimLight2.setPosition(position);
            aimLight1.setPwmEnable();
            aimLight2.setPwmEnable();
            lastLightPosition = position;
        }
    }

    private static double median(java.util.Collection<Double> values) {
        double[] sorted = new double[values.size()];
        int i = 0;
        for (double value : values) {
            sorted[i++] = value;
        }
        java.util.Arrays.sort(sorted);
        int middle = sorted.length / 2;
        if (sorted.length % 2 == 1) {
            return sorted[middle];
        }
        return (sorted[middle - 1] + sorted[middle]) / 2;
    }

    private boolean aimRequested() {
        return aimButton.down() || triggersButton.down() || forceShootButton.down();
    }

    private void updateDriving() {
        // left_stick_y is negative when you push the stick forward, so flip it.
        double strafe = drive.left_stick_x;     // drive (field-centric)
        double forward = -drive.left_stick_y;   // drive (field-centric)
        double turn = drive.right_stick_x;      // turn
        // Operator Y or either shoot control requests aim. Only take over rotation
        // while a valid alliance hive is visible and the controller is correcting.
        boolean correcting = false;
        if (aimRequested()) {
            double correction = aim.update(robot.vision.hive(), Vision.AIM_P, Vision.AIM_D, Vision.AIM_D_MIN_DEG,
                    Vision.AIM_MAX_TURN, Vision.AIM_TOLERANCE_DEG, Vision.AIM_LEFT_TRIM_DEG);
            correcting = Double.isFinite(correction) && Math.abs(correction) > 1e-6;
            if (correcting) turn = correction;
        } else {
            aim.reset();
        }

        // Start from the driver's default speed, then let any mode override it. Adding
        // turbo or a precision mode is one more line here -- MecanumDrive never changes.
        double speed = chassis.getDefaultSpeed();
        if (slowModeButton.down()) {
            speed = MecanumDrive.SLOW_SPEED;
        } else if (turboButton.down()) {
            speed = MecanumDrive.TURBO_SPEED;
        }

        chassis.drive(strafe, forward, turn, speed, correcting);

        // After the driving on purpose, so this loop still uses the old heading.
        if (resetFrontButton.down()) {
            chassis.resetHeading();
        }
    }

    /** The alliance we are, for the first telemetry line, and how the operator changes it. */
    private static String allianceLine() {
        return Alliance.name();
    }

    private void updateAlliance() {
        // The alliance (set before the match on the Tune tab); the operator can switch it.
        if (blueAllianceButton.pressed()) {
            Alliance.set(true);
        }
        if (redAllianceButton.pressed()) {
            Alliance.set(false);
        }
    }

    /** The operator's buttons say what each mechanism should do; robot.update() then does it. */
    private void updateMechanisms() {
        // Flips the same switch the Tune tab shows (it starts on), like the flywheels' A.
        if (intakeToggleButton.pressed()) {
            Intake.INTAKE_ON = !Intake.INTAKE_ON;
        }
        robot.intake.set(Intake.INTAKE_ON);
        // Holding reverse wins over the toggle, and only lasts while held.
        robot.intake.reverse(intakeReverseButton.down());
        robot.triggers.set(triggersButton.down() || forceShootButton.down());
        robot.stinger.set(stingerButton.down());
        // Flips the same switch the Tune tab shows, so the button and the dashboard always agree.
        if (flywheelsToggleButton.pressed()) {
            Flywheels.FLYWHEELS_ON = !Flywheels.FLYWHEELS_ON;
        }
        robot.flywheels.set(Flywheels.FLYWHEELS_ON);
        // While aim is held, the flywheels follow the hive's distance (the last one seen during
        // this hold, so a flicker doesn't change the speed); otherwise their fixed RPMs.
        // The median of the last few readings, so one noisy far reading can't swing the speed.
        HiveFinder.Sighting hive = robot.vision.hive();
        if (!aimRequested()) {
            aimDistanceIn = Double.NaN;
            distanceReadings.clear();
        } else if (hive != null && hive != lastDistanceSighting) {
            distanceReadings.addLast(hive.range);
            while (distanceReadings.size() > Math.max(1, Flywheels.DISTANCE_MEDIAN_READINGS)) {
                distanceReadings.removeFirst();
            }
            aimDistanceIn = median(distanceReadings);
        }
        lastDistanceSighting = hive;
        robot.flywheels.aimDistance(aimDistanceIn);

        robot.update();
    }

    /**
     * Everything the drivers and the dashboard see, in one place. The Driver Station gets only
     * what the drivers act on (Alliance, Flywheels, Intake, Hive, Aim while held, Battery V);
     * every other value is Dash.put (dashboard tables and charts only). The names match the
     * autonomous and the simulator, so the same charts work everywhere.
     */
    private void updateTelemetry() {
        long now = System.nanoTime();
        // The Driver Station: only what the drivers act on. Everything else is Dash.put (dashboard only).
        telemetry.addData("Alliance", allianceLine());
        robot.telemetry(telemetry);   // Flywheels, Intake, Hive
        if (aimRequested()) {
            telemetry.addData("Aim", !robot.vision.seen() ? "no hive in view"
                    : aim.onTarget() ? "ON TARGET" : String.format(java.util.Locale.US, "turning · angle %+.1f°", aim.error()));
        }
        robot.batteryTelemetry(telemetry);
        Dash.put("Aim error deg", aim.error());
        Dash.put("Aim turn", aim.turn());
        settings.update((caption, value) -> Dash.put(caption, String.valueOf(value)));
        if (lastLoop != 0) Dash.put("Loop ms", (now - lastLoop) / 1e6);
        lastLoop = now;
    }
}
