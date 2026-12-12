# Handoff
_Updated 2026-12-11 16:38 · claude e3f76462 · host cachyos · branch main_

## Status
Robot runs `comp-ready-2` code plus the nectar gate toggle (user tested: "worked well"); no
camera crashes since `comp-ready-2`. This commit, not yet run on the robot: gate is hold-to-open
(operator D-pad up) and the alliance switch (B + D-pad left) works during INIT only.

## Verify
This session, after the last code change: `./gradlew :TeamCode:assembleDebug` OK,
`./gradlew -p sim compileJava` OK, script tests passed, `node tests/e2e/dashboard.e2e.mjs`
191 passed.

## Done
- Hold-to-open gate and INIT-only alliance: `docs/history.md` 2026-12-11,
  `dashboard/ROBOT-TEST.md` checks 19 and W6.

## Next steps
1. Deploy (press STOP first); run ROBOT-TEST check 19 and W6; test an auton with "intake reverse".
2. `./robot-sync pull` and commit the hardware map with `nectarGate` (fill in its hub/port in
   `docs/hardware.md`) and `settings/robot.json` (gate positions; repo copy is from late October).
3. Re-check the distance RPM after the camera move: one shot at 40.2 in and one at 52.2 in;
   re-measure the points if the shots changed.
4. Press STOP before every deploy. No more arc testing (risk to the Control Hub).
5. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `TeamCode/.../FieldCentricJava.java`, `TeamCode/.../mechanisms/NectarGate.java`, `robot-config/24621-Biobuzz-Main.xml`

## Suggestions (not discussed)
- Watch a practice match for buttons the operator hesitates on; Y may be redundant with RB.
- Print the Gamepad drawer (dashboard, G) as an operator cheat sheet.
- Lock the camera mount (two fasteners or a pin, threadlocker) and add a paint-pen witness mark.
- Replace the modified camera cable with a known-good one.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-11 16:38 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
<!-- /ctx:sessions -->
