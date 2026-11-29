package org.firstinspires.ftc.teamcode;

import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;

import org.firstinspires.ftc.teamcode.lib.DashboardTelemetry;
import org.firstinspires.ftc.teamcode.dashboard.Configurable;
import org.firstinspires.ftc.teamcode.dashboard.Dash;
import org.firstinspires.ftc.teamcode.dashboard.RobotDiagnostics;
import org.firstinspires.ftc.teamcode.lib.AutoRoute;
import org.firstinspires.ftc.teamcode.lib.AutoFunctions;
import org.firstinspires.ftc.teamcode.lib.AutoSequence;
import org.firstinspires.ftc.teamcode.lib.RobotFiles;
import org.firstinspires.ftc.teamcode.lib.RobotSettings;
import org.firstinspires.ftc.teamcode.lib.AutoStepFunctions;
import org.firstinspires.ftc.teamcode.mechanisms.AimLights;
import org.firstinspires.ftc.teamcode.mechanisms.Robot;
import org.firstinspires.ftc.teamcode.mechanisms.Vision;
import org.firstinspires.ftc.teamcode.pedro.Constants;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Runs an auton made in the dashboard's path editor: autos/ROUTE.json on the robot, one file
 * with the start pose, the paths, functions along the paths and the sequence in between.
 *
 * The route's functions (intake on, shoot, stinger down...) are the mechanisms' @AutoFunction
 * methods, run on the same mechanisms/Robot as the teleop.
 *
 * During INIT, gamepad 1 B + D-pad up/down picks another route file. Place the robot at the start pose shown.
 *
 * setPose() does not move the robot; it tells Pedro where the robot already is. Lie to it and
 * the follower immediately lurches to "correct".
 */
@Configurable
@Autonomous(name = "Pedro Pathing Autonomous", group = "Autonomous",
        preselectTeleOp = "Field Centric (Java)")
public class PedroAutonomous extends OpMode {

    /** Which route file in autos/ to run, without ".json". Chosen in the dashboard or with the D-pad at INIT. */
    public static String ROUTE = "saturday";
    /**
     * At INIT, open the camera just long enough to see frames arrive: then the lights turn green
     * (good to go) and the camera closes (the auton does not use it). No frames in CAMERA_CHECK_SECONDS: the
     * lights blink red and the camera is dead, so power-cycle the robot before the match (a
     * dead camera cannot be fixed in software, and it would restart the app at the auton's STOP).
     */
    public static boolean CAMERA_CHECK = true;
    public static double CAMERA_CHECK_SECONDS = 4;

    private Follower follower;
    private AutoSequence auto;
    private Pose start;
    private String source = "";
    private String problem = null;
    private String loadedRoute = "", loadedHash = "";
    private long nextRouteCheck;
    private boolean lastUp, lastDown;
    private long lastLoop;

    private Robot robot;
    private AimLights lights;
    private Vision cameraCheck;
    private long cameraCheckStart;
    /** "checking", "ok", "DEAD", or "off" (CAMERA_CHECK or Vision.VISION_ON off). */
    private String cameraState = "off";

    @Override
    public void init() {
        // Everything sent to telemetry also reaches the Total Chaos Dashboard.
        telemetry = new DashboardTelemetry(telemetry);
        // Same robot.json as teleop, so the flywheel and stinger numbers match.
        RobotSettings settings = new RobotSettings().load();
        // Dashboard only (the Driver Station shows the route picker and the run).
        Dash.put("Settings", settings.status());
        for (String warning : settings.warnings()) {
            Dash.put("Settings warning", warning);
        }

        follower = Constants.create(hardwareMap);

        robot = new Robot(hardwareMap, false); // These routes do not need the camera.
        // As before: stinger up and triggers stopped at INIT; nothing else moves until start
        // (the intake and flywheels start off).
        robot.stinger.up();
        robot.triggers.off();
        robot.update();

        lights = new AimLights(hardwareMap);
        if (CAMERA_CHECK && Vision.VISION_ON) {
            cameraCheck = new Vision(hardwareMap);   // opens the camera, only to check it
            cameraCheckStart = System.nanoTime();
            cameraState = "checking";
        }

        prepare();
    }

    /** Every INIT loop: see whether the camera sends frames, and show it on the lights. */
    private void updateCameraCheck() {
        long now = System.nanoTime();
        if (cameraState.equals("checking")) {
            cameraCheck.update();
            if (cameraCheck.working()) {
                cameraState = "ok";
                cameraCheck.close();   // healthy: close it now (in the background)
                RobotDiagnostics.info("Camera", "Auton camera check: OK");
                showInit();
            } else if (now - cameraCheckStart > (long) (CAMERA_CHECK_SECONDS * 1e9)) {
                cameraState = "DEAD";
                RobotDiagnostics.warn("Camera", "Auton camera check: no frames. Power-cycle the robot");
                showInit();
            }
        }
        if (cameraState.equals("DEAD")) {
            lights.set((now / 250_000_000L) % 2 == 0 ? AimLights.RED : AimLights.OFF);   // blink red
        } else if (cameraState.equals("checking")) {
            lights.set(AimLights.WHITE);
        } else if (cameraState.equals("ok")) {
            lights.set(AimLights.GREEN);   // good to go
        } else {
            lights.set(AimLights.OFF);
        }
    }

    /** Builds the sequence from the chosen auton file, autos/ROUTE.json. */
    private void prepare() {
        problem = null;
        auto = null;
        loadedRoute = ROUTE;
        loadedHash = "";
        File file = RobotFiles.file("autos/" + loadedRoute + ".json");
        try {
            if (loadedRoute == null || !loadedRoute.matches("[A-Za-z0-9_.-]+")) {
                throw new IllegalArgumentException("Invalid route filename");
            }
            if (!file.isFile()) {
                throw new IllegalArgumentException("No auton file " + file.getPath()
                        + ". Save one from the dashboard's Paths tab, or pick another with the D-pad.");
            }
            byte[] bytes = RobotFiles.readBytes(file);
            AutoRoute route = new AutoRoute(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            loadedHash = RobotFiles.hash(bytes);
            start = route.start;
            auto = route.build(follower, AutoStepFunctions.create(AutoFunctions.of(robot)));
            source = file.getPath() + " (\"" + route.name + "\")";
            follower.setPose(start);
            RobotDiagnostics.info("Autonomous", "Loaded " + source + " SHA " + loadedHash
                    + " start " + start.x() + "," + start.y() + "," + Math.toDegrees(start.heading()));
        } catch (Exception error) {
            problem = error.getMessage();
            auto = null;
            RobotDiagnostics.error("Autonomous", "Cannot load " + loadedRoute + ": " + problem);
        }
        showInit();
    }

    @Override
    public void init_loop() {
        updateCameraCheck();
        // Gamepad 1 B + D-pad up/down: deliberately select another route.
        boolean up = gamepad1.b && gamepad1.dpad_up;
        boolean down = gamepad1.b && gamepad1.dpad_down;
        if ((up && !lastUp) || (down && !lastDown)) {
            List<String> routes = routeNames();
            if (!routes.isEmpty()) {
                int index = routes.indexOf(ROUTE);
                index = (index + (up ? 1 : routes.size() - 1)) % routes.size();
                ROUTE = routes.get(index);
                prepare();
            }
        }
        lastUp = up;
        lastDown = down;
        // Check edits during INIT only; never swap route data during a running sequence.
        long now = System.nanoTime();
        if (now >= nextRouteCheck) {
            nextRouteCheck = now + 500_000_000L;
            if (!java.util.Objects.equals(ROUTE, loadedRoute)) {
                prepare();
            } else if (auto != null) {
                try {
                    String hash = RobotFiles.hash(RobotFiles.readBytes(RobotFiles.file("autos/" + loadedRoute + ".json")));
                    if (!hash.equals(loadedHash)) prepare();
                } catch (Exception error) {
                    problem = "Route file unavailable: " + error.getMessage();
                    auto = null;
                    RobotDiagnostics.error("Autonomous", problem);
                    showInit();
                }
            }
        }
        Dash.frame();
    }

    private static List<String> routeNames() {
        List<String> names = new ArrayList<>();
        File[] files = RobotFiles.file("autos").listFiles();
        if (files != null) {
            Arrays.sort(files);
            for (File file : files) {
                if (file.getName().endsWith(".json")) names.add(file.getName().replace(".json", ""));
            }
        }
        return names;
    }

    private void showInit() {
        telemetry.addData("Alliance", Alliance.name() + "   (set on the Tune tab before the match)");
        if (cameraState.equals("DEAD")) {
            telemetry.addData("CAMERA DEAD", "power-cycle the robot before the match");
        } else if (!cameraState.equals("off")) {
            telemetry.addData("Camera", cameraState);
        }
        if (problem != null) {
            telemetry.addData("ROUTE PROBLEM", problem);
            telemetry.addData("Route", ROUTE + "  (B + D-pad up/down to pick another)");
            Dash.put("Status", "Route problem: " + problem);
        } else {
            telemetry.addData("Route", ROUTE + "  (B + D-pad up/down to pick another)");
            telemetry.addData("File", loadedRoute + ".json · " + loadedHash.substring(0, 12));
            telemetry.addData("Steps", auto.stepCount());
            telemetry.addData("Start", String.format(java.util.Locale.US, "x %.1f, y %.1f, %.0f°",
                    start.x(), start.y(), Math.toDegrees(start.heading())));
            Dash.put("From", source);
            Dash.put("Status", "Route " + ROUTE + " ready: " + auto.stepCount() + " steps");
            Dash.put("Start", String.format(java.util.Locale.US, "%.1f, %.1f, %.0f°", start.x(), start.y(), Math.toDegrees(start.heading())));
        }
        telemetry.update();
    }

    @Override
    public void start() {
        try {
            if (auto == null || !java.util.Objects.equals(ROUTE, loadedRoute)
                    || !loadedHash.equals(RobotFiles.hash(RobotFiles.readBytes(
                    RobotFiles.file("autos/" + loadedRoute + ".json"))))) {
                prepare(); // Refresh a changed route before any mechanism or drive starts.
            }
        } catch (Exception error) {
            problem = error.getMessage();
            auto = null;
            RobotDiagnostics.error("Autonomous", problem);
            showInit();
        }
        if (auto == null) {
            requestOpModeStop();
            return;
        }
        RobotDiagnostics.info("Autonomous", "START " + loadedRoute + ".json SHA " + loadedHash);
        if (cameraState.equals("checking")) {
            cameraCheck.close();   // started before the check finished
        }
        lights.set(cameraState.equals("DEAD") ? AimLights.RED : AimLights.OFF);
        // Intake and flywheels run the whole match.
        robot.intake.on();
        robot.flywheels.on();
        robot.update();
    }

    @Override
    public void stop() {
        if (cameraState.equals("checking")) {
            cameraCheck.close();   // STOP during the check: close it ourselves, in the background
        }
        if (follower != null) follower.stop();
        if (robot != null) {
            robot.triggers.off();
            robot.intake.off();
            robot.flywheels.off();
            robot.update();
        }
    }

    @Override
    public void loop() {
        if (auto == null) return;
        follower.update();
        auto.update();
        robot.update();

        Pose pose = follower.pose();
        // The Driver Station: the alliance, what the auton is doing, the mechanisms, the battery.
        telemetry.addData("Alliance", Alliance.name());
        telemetry.addData("Step", auto.stepNumber() + "/" + auto.stepCount() + "  " + auto.stepName());
        robot.telemetry(telemetry);   // Flywheels, Intake, Hive
        robot.batteryTelemetry(telemetry);

        // Dashboard only: the same names the teleop and the simulator chart.
        Dash.put("Completion", follower.completion());
        Dash.put("X", pose.x());
        Dash.put("Y", pose.y());
        Dash.put("Heading", Math.toDegrees(pose.heading()));
        long now = System.nanoTime();
        if (lastLoop != 0) Dash.put("Loop ms", (now - lastLoop) / 1e6);
        lastLoop = now;
        Dash.pose(pose.x(), pose.y(), pose.heading());
        telemetry.update();   // also ends this loop's dashboard frame
    }
}
