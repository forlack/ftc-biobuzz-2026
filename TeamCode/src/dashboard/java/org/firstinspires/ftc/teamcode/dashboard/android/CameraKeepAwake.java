package org.firstinspires.ftc.teamcode.dashboard.android;

import android.content.Context;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;

import com.qualcomm.ftccommon.FtcEventLoop;

import org.firstinspires.ftc.ftccommon.external.OnCreateEventLoop;
import org.firstinspires.ftc.teamcode.dashboard.RobotDiagnostics;
import org.firstinspires.ftc.teamcode.mechanisms.Vision;

/**
 * Keeps the webcam awake while the robot is idle (Vision.KEEP_CAMERA_AWAKE).
 *
 * Linux puts an unused USB device to sleep after 2 s (the Control Hub's camera: power/control
 * "auto", runtime_status "suspended" while idle). A USB glitch while the camera slept (static,
 * carrying the robot) wedged it until a power cycle; while streaming the same glitch only
 * disconnects it, and the SDK recovers. Linux keeps a USB device awake while any program has it
 * open, so this holds the webcam open the whole time: no interface claimed, nothing sent, the
 * SDK still opens and streams the camera as before.
 *
 * Once a second: open the webcam if it is not held, let go of it if it was unplugged or reset
 * (and open it again when it comes back), let go of it if the setting is off. Every failure is
 * caught: at worst the camera sleeps, as before.
 *
 * Check on the robot: adb shell cat /sys/bus/usb/devices/1-1/power/runtime_status
 * says "active" while idle.
 */
public final class CameraKeepAwake {
    private static Thread thread;

    private final UsbManager usb;
    private UsbDeviceConnection held;
    private String heldName;
    private boolean toldNoPermission;

    private CameraKeepAwake(Context context) {
        usb = (UsbManager) context.getSystemService(Context.USB_SERVICE);
    }

    @OnCreateEventLoop
    public static synchronized void start(Context context, FtcEventLoop eventLoop) {
        if (thread != null) {
            return;   // Restart Robot: the one from the app's start keeps running
        }
        CameraKeepAwake keeper = new CameraKeepAwake(context.getApplicationContext());
        thread = new Thread(keeper::run, "biobuzz-camera-awake");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        while (true) {
            try {
                check();
                Thread.sleep(1000);
            } catch (InterruptedException stop) {
                return;
            } catch (Throwable error) {
                // Never take the robot down: try again in a second.
                letGo("error: " + error);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException stop) {
                    return;
                }
            }
        }
    }

    private void check() {
        UsbDevice camera = findCamera();
        if (held != null && (!Vision.KEEP_CAMERA_AWAKE || camera == null || !camera.getDeviceName().equals(heldName))) {
            letGo(camera == null ? "webcam gone (unplugged or reset)" : "setting off or a new device");
        }
        if (held == null && Vision.KEEP_CAMERA_AWAKE && camera != null) {
            if (!usb.hasPermission(camera)) {
                if (!toldNoPermission) {
                    toldNoPermission = true;
                    RobotDiagnostics.warn("Camera", "Can't keep the webcam awake: no USB permission yet");
                }
                return;
            }
            held = usb.openDevice(camera);
            if (held != null) {
                heldName = camera.getDeviceName();
                RobotDiagnostics.info("Camera", "Keeping the webcam awake (" + heldName + ")");
            }
        }
    }

    private void letGo(String why) {
        if (held == null) {
            return;
        }
        held.close();
        held = null;
        RobotDiagnostics.info("Camera", "Stopped keeping the webcam awake: " + why);
    }

    /** The first USB device with a video interface (UVC), or null. */
    private UsbDevice findCamera() {
        for (UsbDevice device : usb.getDeviceList().values()) {
            for (int i = 0; i < device.getInterfaceCount(); i++) {
                if (device.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_VIDEO) {
                    return device;
                }
            }
        }
        return null;
    }
}
