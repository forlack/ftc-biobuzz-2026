# Handoff
_Updated 2026-12-11 16:05 · claude e3f76462 · host cachyos · branch main_

## Status
Robot runs `comp-ready-2` (`da73290`); no camera crashes since (user, 2026-12-11). Pushed but not
yet run on the robot: `intakeReverse` auton function, and the nectar gate (servo `nectarGate`,
operator D-pad up, auton up/down) plus B + D-pad left alliance toggle. Teleop and auton fail at
INIT until the active hardware map has a servo named `nectarGate`.

## Verify
This session, after the last code change: `./gradlew :TeamCode:assembleDebug` OK,
`./gradlew -p sim compileJava` OK, script tests passed, `node tests/e2e/dashboard.e2e.mjs`
191 passed.

## Done
- Nectar gate and alliance toggle: `docs/history.md` 2026-12-11, `docs/hardware.md` table,
  `dashboard/ROBOT-TEST.md` checks 19 and W6.

## Next steps
1. User adds `nectarGate` to the hardware map, then `./robot-sync pull` and commit the XML
   (and fill in its hub/port in `docs/hardware.md`).
2. Deploy (press STOP first); set `NECTAR_GATE_UP` / `NECTAR_GATE_DOWN` on the Tune tab, Save to
   robot; run ROBOT-TEST check 19 and W6; test an auton with "intake reverse".
3. Re-check the distance RPM after the camera move: one shot at 40.2 in and one at 52.2 in;
   re-measure the points if the shots changed.
4. Next robot session: check the Tune tab, press **Save to robot**, then `./robot-sync pull`
   and commit `settings/robot.json` (repo copy is from late October).
5. Press STOP before every deploy. No more arc testing (risk to the Control Hub).
6. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `TeamCode/.../mechanisms/NectarGate.java`, `TeamCode/.../FieldCentricJava.java`, `robot-config/24621-Biobuzz-Main.xml`

## Open questions
- Is down (blocking) the right start position for the gate? Asked 2026-12-11, not answered.

## Suggestions (not discussed)
- Lock the camera mount (two fasteners or a pin, threadlocker) and add a paint-pen witness mark.
- If the camera is mounted directly on metal, isolate it (printed bracket or nylon screws).
- Replace the modified camera cable with a known-good one.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-11 16:05 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
<!-- /ctx:sessions -->
