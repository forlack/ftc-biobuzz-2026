# Handoff
_Updated 2026-12-11 17:31 · claude e3f76462 · host cachyos · branch main_

## Status
Competition is 2026-12-12. Robot runs `56b09ba`; all robot tests passed 2026-12-11 (nectar gate
hold-to-open and teleop resting setting, alliance switch INIT only and saved across a power
cycle). No code changes since. No camera crashes since `comp-ready-2`.

## Verify
`56b09ba` was built and tested before its commit (APK, sim, script tests, Java settings checks,
dashboard e2e 191 passed) and passed on the robot. This commit changes notes only.

## Done
- Robot test results logged: `dashboard/ROBOT-TEST.md` (2026-12-11 row), `docs/history.md`.

## Next steps
1. `./robot-sync pull` and commit the hardware map with `nectarGate` (fill in its hub/port in
   `docs/hardware.md`) and `settings/robot.json` (repo copy is from late October).
2. Test an auton with "intake reverse" (not confirmed on the robot yet).
3. Re-check the distance RPM after the camera move: one shot at 40.2 in and one at 52.2 in;
   re-measure the points if the shots changed.
4. Press STOP before every deploy. No more arc testing (risk to the Control Hub).
5. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `robot-config/24621-Biobuzz-Main.xml`, `settings/robot.json`, `docs/hardware.md`

## Suggestions (not discussed)
- Tag `56b09ba` as the competition build (like `comp-ready-2`).
- Watch a practice match for buttons the operator hesitates on; Y may be redundant with RB.
- Print the Gamepad drawer (dashboard, G) as an operator cheat sheet.
- Lock the camera mount (two fasteners or a pin, threadlocker) and add a paint-pen witness mark.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-11 17:31 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
<!-- /ctx:sessions -->
