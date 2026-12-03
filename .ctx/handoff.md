# Handoff
_Updated 2026-12-02 16:54 · claude e3f76462 · host cachyos-x8664 · branch curate-agent-notes_

## Status
Robot code is `da73290`, tagged `comp-ready-2`, deployed and tested 2026-12-01. The camera wedge
is fixed and proven (CameraKeepAwake). Only notes changed since; no code changes pending.

## Verify
`python3 -B -m unittest discover -s tests`: 50 passed (run at commit time). Robot build not
needed (no code changed since `comp-ready-2`).

## Done
- Agent notes reorganized: AGENTS.md slimmed, detail moved to `docs/` (curate).
- Handoff corrected (lights were listed as undeployed; keep-awake as not built).
- Aim lights and keep-awake documented: `docs/robot-code.md`. 2026-12-01 results:
  `docs/history.md`, `CAMERA-TROUBLESHOOTING.md` (2026-12-01 section).

## Next steps
1. Next robot session: check the Tune tab, press **Save to robot**, then `./robot-sync pull`
   and commit `settings/robot.json` (repo copy is from late October).
2. Press STOP before every deploy.
3. No more arc testing (risk to the Control Hub).
4. Shooting consistency (mechanical) is the team's current priority.

## Key files
- `settings/robot.json`, `TeamCode/.../FieldCentricJava.java`, `TeamCode/.../mechanisms/Vision.java`

## Suggestions (not discussed)
- If the camera is mounted directly on metal, isolate it (printed bracket or nylon screws).
- Replace the modified camera cable with a known-good one.

<!-- ctx:sessions -->
## Sessions since last handoff
Ran on host `cachyos-x8664`. Their transcripts exist only on that machine: elsewhere, this summary is all there is, so don't search for them.
- 2026-12-02 16:54 · claude `e3f76462` (this session; summarized above) · Update obsolete FTC station app for Rev driver hub
<!-- /ctx:sessions -->
