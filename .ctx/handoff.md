# Handoff
_Updated 2026-12-04 11:47 · claude e3f76462 · host cachyos-x8664 · branch main_

## Status
Robot code is `da73290`, tagged `comp-ready-2`, deployed and tested 2026-12-01. No code changes
since. The lower-hive aiming is fixed: the camera mount had moved; the user re-adjusted the
camera (no setting changed) and auto aim works again (2026-12-04).

## Verify
`python3 -B -m unittest discover -s tests`: 50 passed (run at commit time). Robot build not
needed (no code changed since `comp-ready-2`).

## Done
- Lower-hive aiming resolved by re-adjusting the camera. Tilt sensitivity, mount and
  pre-match check: `docs/robot-code.md` ("Distance RPM and aim"); `docs/history.md` 2026-12-03.

## Next steps
1. Re-check the distance RPM after the camera move: one shot at 40.2 in and one at 52.2 in;
   re-measure the points if the shots changed.
2. Next robot session: check the Tune tab, press **Save to robot**, then `./robot-sync pull`
   and commit `settings/robot.json` (repo copy is from late October).
3. Press STOP before every deploy.
4. No more arc testing (risk to the Control Hub).
5. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `settings/robot.json`, `TeamCode/.../mechanisms/Vision.java`, `TeamCode/.../mechanisms/Flywheels.java`

## Suggestions (not discussed)
- Lock the camera mount (two fasteners or a pin, threadlocker) and add a paint-pen witness mark.
- If the camera is mounted directly on metal, isolate it (printed bracket or nylon screws).
- Replace the modified camera cable with a known-good one.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos-x8664`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-04 11:47 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
- 2026-12-04 11:47 · claude `de1cdcb0` · Hooded flywheel shooter simulator
  - asked: /model
  - ended: The ball's spin now comes from its real wall thickness. There's a new **Ball wall thickness** slider (0.5 to 10 mm, 0.1 mm steps, default 2 mm), and the sim works out the ball's resistance to spinning from it. This is pushed and the live site has rebuilt. The sim was already treating the balls as h…
<!-- /ctx:sessions -->
