package org.firstinspires.ftc.teamcode.mechanisms;

import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.PwmControl;
import com.qualcomm.robotcore.hardware.ServoImplEx;

/**
 * The two goBILDA PWM RGB indicators ("aimLight1" / "aimLight2", Control Hub servo ports 2/3),
 * shared by teleop and the auton's camera check. Colors from the goBILDA chart
 * (https://www.gobilda.com/rgb-indicator-light-pwm-controlled/). Only color changes are sent.
 */
public class AimLights {
    public static final double RED = (1120.0 - 600) / 1800;
    public static final double GREEN = (1500.0 - 600) / 1800;
    /** goBILDA: anything above 1900 us is solid white. */
    public static final double WHITE = (2200.0 - 600) / 1800;
    /** Below 1100 us the light is off (goBILDA chart). */
    public static final double OFF = (800.0 - 600) / 1800;

    private final ServoImplEx one, two;
    private double last = -1;

    /** Missing lights in the hardware map: set() does nothing. */
    public AimLights(HardwareMap hardwareMap) {
        one = hardwareMap.tryGet(ServoImplEx.class, "aimLight1");
        two = hardwareMap.tryGet(ServoImplEx.class, "aimLight2");
        if (one != null) {
            one.setPwmRange(new PwmControl.PwmRange(600, 2400));
        }
        if (two != null) {
            two.setPwmRange(new PwmControl.PwmRange(600, 2400));
        }
    }

    /** Red, flashing once a second (0.5 s on, 0.5 s off): auton INIT, dead camera. Call every loop. */
    public void blinkRed() {
        blink(RED);
    }

    /** White, flashing once a second: teleop, camera problem (red there means "aiming, no hive"). */
    public void blinkWhite() {
        blink(WHITE);
    }

    private void blink(double color) {
        set((System.nanoTime() / 500_000_000L) % 2 == 0 ? color : OFF);
    }

    /** One of the colors above. */
    public void set(double color) {
        if (color == last) {
            return;
        }
        last = color;
        if (one != null) {
            one.setPosition(color);
            one.setPwmEnable();
        }
        if (two != null) {
            two.setPosition(color);
            two.setPwmEnable();
        }
    }
}
