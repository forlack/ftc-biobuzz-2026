package org.firstinspires.ftc.teamcode.mechanisms;

import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.dashboard.Configurable;
import org.firstinspires.ftc.teamcode.dashboard.Dash;
import org.firstinspires.ftc.teamcode.lib.AutoFunction;
import org.firstinspires.ftc.teamcode.lib.FlywheelCompensation;
import org.firstinspires.ftc.teamcode.lib.RobotSettings;
import org.firstinspires.ftc.teamcode.lib.VelocityMotor;

import java.util.function.DoubleSupplier;

/**
 * Both flywheels (Pollen and Nectar) and the transports that feed them: the transports run
 * whenever the flywheels do. F follows the battery (see FlywheelCompensation).
 */
@Configurable
@RobotSettings.MovedFrom("FieldCentricJava")
public class Flywheels implements Mechanism {
    /** Teleop's on/off switch (operator A flips it too). They start on. A switch, not saved. */
    @RobotSettings.NotSaved
    public static boolean FLYWHEELS_ON = true;
    /**
     * Each wheel's F follows the battery: its F x 12.5 / battery volts (see
     * FlywheelCompensation). Off: each wheel's F at any voltage.
     */
    public static boolean FLYWHEEL_VOLTAGE_COMPENSATION = true;
    /** Compensate from the battery averaged over this long, so a dip from driving is ignored. */
    public static double FLYWHEEL_VOLTS_AVERAGE_SECONDS = 1;

    // Pollen flywheel.
    public static double POLLEN_FLYWHEEL_RPM = 3400;
    public static double POLLEN_FLYWHEEL_F = 11; // F at 12.5 V (and always, with compensation off)
    public static double POLLEN_FLYWHEEL_P = 100;
    public static double POLLEN_FLYWHEEL_I = 0;
    public static double POLLEN_FLYWHEEL_D = 0;

    // Nectar flywheel.
    public static double NECTAR_FLYWHEEL_RPM = 3650;
    public static double NECTAR_FLYWHEEL_F = 11; // F at 12.5 V (and always, with compensation off)
    public static double NECTAR_FLYWHEEL_P = 125;
    public static double NECTAR_FLYWHEEL_I = 0;
    public static double NECTAR_FLYWHEEL_D = 0;

    // Distance shots: while aim is held and the camera sees our hive, both targets follow
    // its distance (Vision's `Hive X distance in`, across the floor) along the straight line
    // through a NEAR and a FAR point, continued past them for closer and farther shots, and
    // kept between DISTANCE_RPM_MIN and DISTANCE_RPM_MAX. Otherwise, and with this off, the
    // fixed RPMs above. Points measured 2026-11-28: sweet spot 40.2 in at 3400 / 3500, and
    // 52.2 in at +100 each (about 8.3 RPM per inch).
    /** On: RPMs follow the hive distance while aiming. Off: the fixed RPMs above. */
    public static boolean DISTANCE_RPM_ON = true;
    /** The near point's distance, inches (as `Hive X distance in` shows it). */
    public static double NEAR_IN = 40.2;
    /** The far point's distance, inches. Must be more than NEAR_IN. */
    public static double FAR_IN = 52.2;
    public static double POLLEN_NEAR_RPM = 3400;
    public static double POLLEN_FAR_RPM = 3500;
    public static double NECTAR_NEAR_RPM = 3500;
    public static double NECTAR_FAR_RPM = 3600;
    /** Teleop uses the median of this many recent distance readings while aiming. */
    public static int DISTANCE_MEDIAN_READINGS = 9;
    /** The distance line never asks for less than this, RPM. */
    public static double DISTANCE_RPM_MIN = 3000;
    /** The distance line never asks for more than this, RPM (a misread distance can't overspeed). */
    public static double DISTANCE_RPM_MAX = 4500;

    private final VelocityMotor pollen, nectar;
    private final CRServo transportPollen, transportNectar;
    private final DoubleSupplier batteryVolts;
    private final FlywheelCompensation.Average averageVolts = new FlywheelCompensation.Average();
    private boolean on;
    private double pollenF = POLLEN_FLYWHEEL_F;
    private double nectarF = NECTAR_FLYWHEEL_F;
    private double distanceIn = Double.NaN;

    /** {@code batteryVolts}: the battery now (Robot reads it), for the voltage-compensated F. */
    public Flywheels(HardwareMap hardwareMap, DoubleSupplier batteryVolts) {
        this.batteryVolts = batteryVolts;
        pollen = new VelocityMotor(hardwareMap, "shooterPollen", DcMotorSimple.Direction.REVERSE);
        pollen.setPIDF(POLLEN_FLYWHEEL_P, POLLEN_FLYWHEEL_I, POLLEN_FLYWHEEL_D, POLLEN_FLYWHEEL_F);
        nectar = new VelocityMotor(hardwareMap, "shooterNectar", DcMotorSimple.Direction.FORWARD);
        nectar.setPIDF(NECTAR_FLYWHEEL_P, NECTAR_FLYWHEEL_I, NECTAR_FLYWHEEL_D, NECTAR_FLYWHEEL_F);
        transportPollen = hardwareMap.get(CRServo.class, "transportPollen");
        transportPollen.setDirection(DcMotorSimple.Direction.REVERSE);
        transportNectar = hardwareMap.get(CRServo.class, "transportNectar");
    }

    @AutoFunction(name = "flywheelsOn", label = "flywheels on", help = "Spin both flywheels up to their target RPMs.")
    public void on() {
        on = true;
    }

    @AutoFunction(name = "flywheelsOff", label = "flywheels off", help = "Stop both flywheels.")
    public void off() {
        on = false;
    }

    public void set(boolean on) {
        this.on = on;
    }

    public boolean isOn() {
        return on;
    }

    /** The hive's distance to shoot from, inches; NaN for none (the fixed RPMs). */
    public void aimDistance(double inches) {
        distanceIn = inches;
    }

    /** A wheel's target: the fixed RPM, or the distance line (see DISTANCE_RPM_ON). */
    private double targetRpm(double fixedRpm, double nearRpm, double farRpm) {
        if (!DISTANCE_RPM_ON || !Double.isFinite(distanceIn) || FAR_IN <= NEAR_IN) {
            return fixedRpm;
        }
        double along = (distanceIn - NEAR_IN) / (FAR_IN - NEAR_IN);
        double rpm = nearRpm + along * (farRpm - nearRpm);
        return Math.max(DISTANCE_RPM_MIN, Math.min(DISTANCE_RPM_MAX, rpm));
    }

    /** Both wheels within VelocityMotor.RPM_TOLERANCE of their targets (reads both speeds). */
    @AutoFunction(name = "flywheelsReady")
    public boolean ready() {
        return on && pollen.atSpeed() && nectar.atSpeed();
    }

    /** A wheel's F ({@code fAt12_5V}) for this battery voltage, from the settings above. */
    public static double compensatedF(double fAt12_5V, double volts) {
        return FlywheelCompensation.f(volts, FLYWHEEL_VOLTAGE_COMPENSATION, fAt12_5V);
    }

    /**
     * Once per loop: PIDF from the Tune tab with F for the averaged battery, the targets, and
     * the transport servos (on whenever the flywheels are).
     */
    @Override
    public void update() {
        double volts = averageVolts.update(batteryVolts.getAsDouble(), FLYWHEEL_VOLTS_AVERAGE_SECONDS);
        pollenF = compensatedF(POLLEN_FLYWHEEL_F, volts);
        nectarF = compensatedF(NECTAR_FLYWHEEL_F, volts);
        if (POLLEN_FLYWHEEL_P != pollen.getP() || POLLEN_FLYWHEEL_I != pollen.getI()
                || POLLEN_FLYWHEEL_D != pollen.getD() || pollenF != pollen.getF()) {
            pollen.setPIDF(POLLEN_FLYWHEEL_P, POLLEN_FLYWHEEL_I, POLLEN_FLYWHEEL_D, pollenF);
        }
        if (NECTAR_FLYWHEEL_P != nectar.getP() || NECTAR_FLYWHEEL_I != nectar.getI()
                || NECTAR_FLYWHEEL_D != nectar.getD() || nectarF != nectar.getF()) {
            nectar.setPIDF(NECTAR_FLYWHEEL_P, NECTAR_FLYWHEEL_I, NECTAR_FLYWHEEL_D, nectarF);
        }
        pollen.setTargetRPM(on ? targetRpm(POLLEN_FLYWHEEL_RPM, POLLEN_NEAR_RPM, POLLEN_FAR_RPM) : 0);
        nectar.setTargetRPM(on ? targetRpm(NECTAR_FLYWHEEL_RPM, NECTAR_NEAR_RPM, NECTAR_FAR_RPM) : 0);
        transportPollen.setPower(on ? 1 : 0);
        transportNectar.setPower(on ? 1 : 0);
    }

    /**
     * Driver Station: READY / spinning up / OFF. Dashboard: the numbers (speeds, targets, % off,
     * F, hub PIDF). Reads each wheel's speed once.
     */
    @Override
    public void telemetry(Telemetry telemetry) {
        double pollenRpm = pollen.getRPM();
        double nectarRpm = nectar.getRPM();
        boolean ready = on
                && Math.abs(pollenRpm - pollen.getTargetRPM()) < VelocityMotor.RPM_TOLERANCE
                && Math.abs(nectarRpm - nectar.getTargetRPM()) < VelocityMotor.RPM_TOLERANCE;
        telemetry.addData("Flywheels", !on ? "OFF" : ready ? "READY" : "spinning up");
        Dash.put("Pollen compensated F", pollenF);
        Dash.put("Nectar compensated F", nectarF);
        Dash.put("Flywheel averaged V", averageVolts.volts());
        Dash.put("Pollen RPM", pollenRpm);
        Dash.put("Pollen target", pollen.getTargetRPM());
        Dash.put("Nectar RPM", nectarRpm);
        Dash.put("Nectar target", nectar.getTargetRPM());
        if (Double.isFinite(distanceIn)) {
            Dash.put("Flywheel distance in", distanceIn);
        }
    }
}
