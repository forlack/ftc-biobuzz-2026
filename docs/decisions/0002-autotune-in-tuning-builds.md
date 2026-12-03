# Include AutoTune only in tuning builds

Normal builds exclude Pedro AutoTune. Use `-Ptuning` for an APK that includes it,
or `--tuning` with either Wi-Fi deploy helper. See `TeamCode/build.gradle` for the
source set and dependency condition.

The boot failure that drove this choice:

## Known issue: AutoTune's web server can crash the RC app at boot

Seen 2026-10-09: `FATAL EXCEPTION ... java.net.SocketException: Socket is closed` at
`NanoHTTPD$ServerRunnable.run` during hub boot, which force-finished
`FtcRobotControllerActivity`. It recovered, but if that happens at a match the robot is dead
until the app restarts. If it repeats, load the `tuning` dependency only when tuning (or move
the `@Tuner` methods out of the competition build).
