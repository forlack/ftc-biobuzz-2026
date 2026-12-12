# Handoff
_Updated 2026-12-11 17:19 · claude e3f76462 · host cachyos · branch main_

## Status
Competition is 2026-12-12. Robot tested working: nectar gate hold-to-open, alliance switch INIT
only. This commit, not yet run on the robot (user deploying and testing now): alliance switched
in teleop INIT is saved to robot.json; `NECTAR_GATE_TELEOP_DOWN` sets where the gate rests in
teleop (auton always starts down).

## Verify
This session, after the last code change: `./gradlew :TeamCode:assembleDebug` OK, sim compiles,
script tests passed, `RobotSettingsSaveOneCheck` and `RobotSettingsStartupCheck` PASS,
`node tests/e2e/dashboard.e2e.mjs` 191 passed.

## Done
- Alliance save and gate teleop default: `docs/history.md` 2026-12-11; robot checks W6 and 19 in
  `dashboard/ROBOT-TEST.md`; how to run the Java checks: `AGENTS.md` Commands.

## Next steps
1. Deploy (press STOP first); run ROBOT-TEST W6 (pick alliance in INIT, "(saved)", power cycle,
   still chosen; nothing after START) and 19 (gate with the setting on and off; auton starts down).
2. `./robot-sync pull` and commit the hardware map with `nectarGate` (fill in its hub/port in
   `docs/hardware.md`) and `settings/robot.json` (repo copy is from late October).
3. Re-check the distance RPM after the camera move: one shot at 40.2 in and one at 52.2 in;
   re-measure the points if the shots changed.
4. Press STOP before every deploy. No more arc testing (risk to the Control Hub).
5. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `TeamCode/.../FieldCentricJava.java`, `TeamCode/.../mechanisms/NectarGate.java`, `TeamCode/.../lib/RobotSettings.java`

## Suggestions (not discussed)
- Watch a practice match for buttons the operator hesitates on; Y may be redundant with RB.
- Print the Gamepad drawer (dashboard, G) as an operator cheat sheet.
- Lock the camera mount (two fasteners or a pin, threadlocker) and add a paint-pen witness mark.
- Replace the modified camera cable with a known-good one.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-11 17:19 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
<!-- /ctx:sessions -->
