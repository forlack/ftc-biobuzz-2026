# Handoff
_Updated 2026-12-11 15:56 · claude e3f76462 · host cachyos · branch main_

## Status
Robot runs `comp-ready-2` (`da73290`); no camera crashes since it went on (user, 2026-12-11).
`2003467` adds the `intakeReverse` auton function (from the user's work computer): built and
tested in the simulator, not yet confirmed deployed or tested on the robot. This commit only
reformats one-line methods (no behavior change).

## Verify
This session, after the last code change: `./gradlew :TeamCode:assembleDebug` and `-Ptuning`
OK, `./gradlew -p sim compileJava` OK, script tests 50 passed, `node tests/e2e/dashboard.e2e.mjs`
191 passed. Each reformatted file is identical to the previous commit with whitespace removed.

## Done
- `intakeReverse`: `Intake.reverse()`; intakeOn/intakeOff clear reverse. Rule for parameters:
  `dashboard/DEVELOPER.md` ("Rules for @AutoFunction").
- One-line methods expanded across TeamCode and sim; `@Override` on its own line.

## Next steps
1. Deploy (press STOP first) and test an auton with "intake reverse" then "intake on"/"intake off".
2. Re-check the distance RPM after the camera move: one shot at 40.2 in and one at 52.2 in;
   re-measure the points if the shots changed.
3. Next robot session: check the Tune tab, press **Save to robot**, then `./robot-sync pull`
   and commit `settings/robot.json` (repo copy is from late October).
4. Press STOP before every deploy.
5. No more arc testing (risk to the Control Hub).
6. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `TeamCode/.../mechanisms/Intake.java`, `settings/robot.json`, `TeamCode/.../mechanisms/Flywheels.java`

## Suggestions (not discussed)
- Lock the camera mount (two fasteners or a pin, threadlocker) and add a paint-pen witness mark.
- If the camera is mounted directly on metal, isolate it (printed bracket or nylon screws).
- Replace the modified camera cable with a known-good one.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-11 15:56 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
<!-- /ctx:sessions -->
