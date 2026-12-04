# Handoff
_Updated 2026-12-03 17:41 · claude b15a179f · host Beckys-MacBook-Air.local · branch main_

## Status
Robot code is `da73290`, tagged `comp-ready-2`, deployed and tested 2026-12-01. No code changes
since. Open robot issue: auto aim sometimes picks the down (lower) CELL; likely the camera pitch
setting no longer matches the mount (details: `docs/history.md` 2026-12-03).

## Verify
`python3 -B -m unittest discover -s tests`: 50 passed (run at commit time). Robot build not
needed (no code changed since `comp-ready-2`).

## Done
- Diagnosed the lower-hive aiming: not resolution (640x480 and intrinsics unchanged); likely
  `Vision.CAMERA_PITCH_UP_DEG`. Expected heights ~45.6 in up, ~30.2 in down, cutoff 38.
- Camera exposure/gain: none set (auto); SDK has no contrast control. User declined tuning.

## Next steps
1. On the robot: read `Hive Y height in` at a near and a far distance with a CELL up and down;
   correct `CAMERA_PITCH_UP_DEG` (or `CAMERA_HEIGHT_IN`) on the Tune tab; record the heights.
2. Next robot session: check the Tune tab, press **Save to robot**, then `./robot-sync pull`
   and commit `settings/robot.json` (repo copy is from late October).
3. Press STOP before every deploy.
4. No more arc testing (risk to the Control Hub).
5. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `TeamCode/.../mechanisms/Vision.java`, `TeamCode/.../lib/HiveFinder.java`, `settings/robot.json`

## Suggestions (not discussed)
- If the camera is mounted directly on metal, isolate it (printed bracket or nylon screws).
- Replace the modified camera cable with a known-good one.
- Check the camera mount for movement before re-tuning pitch.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `Beckys-MacBook-Air.local`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-03 17:41 · claude `b15a179f` (this session; summarized above) · Project onboarding via /continue
- 2026-12-03 14:44 · claude `6976158a` · Practice field camera crash logger
  - asked: /model
  - ended: Pulled; this Mac is now up to date with `main` (latest `f834fda`). That's a strong result: the hypothesis was confirmed on the robot, and the fix held under repeated arc-lighter tests. **Confirmed (12-01):** while idle the camera showed `power/control` auto, `autosuspend_delay_ms` 2000, and `runtim…
<!-- /ctx:sessions -->
