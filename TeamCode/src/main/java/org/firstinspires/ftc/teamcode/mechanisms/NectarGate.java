package org.firstinspires.ftc.teamcode.mechanisms;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;

import org.firstinspires.ftc.robotcore.external.Telemetry;
import org.firstinspires.ftc.teamcode.dashboard.Configurable;
import org.firstinspires.ftc.teamcode.dashboard.Dash;
import org.firstinspires.ftc.teamcode.lib.AutoFunction;

/** The servo gate in front of the nectar shooter: up or down. It starts down. */
@Configurable
public class NectarGate implements Mechanism {
    /** Servo positions, 0 to 1. Set them on the Tune tab. */
    public static double NECTAR_GATE_UP = 0;
    public static double NECTAR_GATE_DOWN = 0.5;

    private final Servo servo;
    private boolean down = true;

    public NectarGate(HardwareMap hardwareMap) {
        servo = hardwareMap.get(Servo.class, "nectarGate");
    }

    @AutoFunction(name = "nectarGateUp", label = "nectar gate up", help = "Raise the nectar gate.")
    public void up() {
        down = false;
    }

    @AutoFunction(name = "nectarGateDown", label = "nectar gate down", help = "Lower the nectar gate.")
    public void down() {
        down = true;
    }

    /** Teleop: up only while the operator holds the button. */
    public void setUp(boolean up) {
        down = !up;
    }

    /** The servo moves here, not when up()/down() is called. */
    @Override
    public void update() {
        servo.setPosition(down ? NECTAR_GATE_DOWN : NECTAR_GATE_UP);
    }

    @Override
    public void telemetry(Telemetry telemetry) {
        Dash.put("Nectar gate", servo.getPosition());   // dashboard only
    }
}
