# Total Chaos FTC Robot Controller

Team 24621's FTC SDK fork for BIOBUZZ. Open the repository root containing `settings.gradle`.

## Rules

- This repository is public. Keep student names, credentials, personal network names, and raw robot logs and backups out of Git. Wi-Fi settings live in `~/.config/ftc/deploy-wifi.json`.
- Ask before changing code. Commit and push only when requested. Check `git status` before committing because the team edits files between reviews. Build the exact code being committed and push only after the build exits successfully.
- The user runs Wi-Fi deploys from their own terminal. Joining the robot network drops the agent's internet. USB is available when explicitly authorized.
- Keep team OpModes and mechanisms in `TeamCode/` and leave the upstream `FtcRobotController/` module alone. Keep Java method bodies on separate lines. Use the checked-in hardware map and confirm hardware changes with the team.
- Fix the cause with small, readable changes. Don't pile on defensive guard code. Background threads catch `Throwable`, because an uncaught exception on any thread restarts the app. The dashboard must never sit on the robot's critical path.

## Commands

Run from the repository root.

| Task | Command |
|---|---|
| Build the robot APK | `./gradlew :TeamCode:assembleDebug` |
| Build with Pedro AutoTune | `./gradlew -Ptuning :TeamCode:assembleDebug` |
| Script tests | `python3 -B -m unittest discover -s tests -v` |
| Settings checks (`tests/java/*Check.java`) | `./gradlew -p sim compileJava`, then `javac` and `java` each check with classpath `sim/build/classes/java/main` plus the `org.json` jar from `~/.gradle/caches` |
| Dashboard simulator at localhost:8686 | `./simulate` |
| Dashboard browser test | `node tests/e2e/dashboard.e2e.mjs` |
| USB install and dashboard forward | `./gradlew :TeamCode:installDebug` then `adb forward tcp:8686 tcp:8686` |
| Wi-Fi deploy, stay connected | Linux `./deploy-linux --stay`, macOS `./deploy --stay` |
| Check or pull robot data | `./robot-sync status` or `./robot-sync pull` |
| Capture robot diagnostics | `./match-log` after a failure before cycling power, `./camera-log` during practice |

## Conventions and gotchas

- TeamCode uses Java 8 source compatibility. Gradle uses JDK 17 or a compatible Android Studio Embedded JDK. Do the first actual build on internet Wi-Fi before trying an offline install. Set `CHROME` to the Chromium executable if dashboard tests cannot find it.
- Keep the OpMode loop nonblocking. Use mechanisms and state machines for timed actions. Use `telemetry.addData` for Driver Station and dashboard telemetry and `Dash.put` for dashboard-only data.
- Make tunables `public static` fields in an `@Configurable` class. The robot's saved `settings/robot.json` wins over code defaults. Save live edits on the Tune tab, then pull with `./robot-sync pull`.
- Use `robot-config/24621-Biobuzz-Main.xml` as the hardware map. The Driver Station may still list a blank `24621-Biobuzz` entry. Activate `24621-Biobuzz-Main` and verify wiring with Motors Test after a map change.
- Press STOP before deploying. Reapply the USB dashboard forward after every install. The dashboard is at `http://192.168.43.1:8686` on robot Wi-Fi.
- Keep camera lifecycle changes small. Keep the shared, single-thread AprilTag processor and the USB keep-awake workaround. A flashing red auton INIT check calls for a camera replug or power cycle before re-INIT. See the camera investigation before changing recovery.
- Use competition-robot values in `pedro/Constants.java`. Test-chassis tuning is historical. Normal builds exclude AutoTune because its web server has crashed the RC app at boot.

## Docs

- [.ctx/handoff.md](.ctx/handoff.md) for current deployment status, robot follow-up, and open work.
- [README.md](README.md) for first setup, Control Hub deployment, and robot data files.
- [docs/toolchain-and-deploy.md](docs/toolchain-and-deploy.md) for build files, JDK setup, and adb troubleshooting.
- [docs/hardware.md](docs/hardware.md) for wiring sources, odometry mounting, and hardware checks.
- [docs/robot-code.md](docs/robot-code.md) for Pedro tuning, the autonomous state machine, velocity motors, aim lights, and camera keep-awake.
- [settings/README.md](settings/README.md) for saved settings and live switches.
- [dashboard/README.md](dashboard/README.md), [developer guide](dashboard/DEVELOPER.md), and [robot checklist](dashboard/ROBOT-TEST.md) for dashboard, simulator, and robot testing.
- [CAMERA-TROUBLESHOOTING.md](CAMERA-TROUBLESHOOTING.md) for vision, USB recovery, and evidence.
- [ROADMAP.md](ROADMAP.md) for future work.
- [docs/history.md](docs/history.md) for competition results, upgrades, and dated engineering notes.
- [docs/decisions](docs/decisions/) for the Gradle configuration cache and AutoTune decisions.
