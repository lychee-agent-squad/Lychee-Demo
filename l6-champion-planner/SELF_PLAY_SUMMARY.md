# L6 Champion Self-Play Summary

This file records the L6 real-judge self-play tuning passes. The retained strategy is `l6-champion-v1`.

## Strategy Baseline

- Project: `l6-champion-planner`
- Jar: `target/official-l6-champion-planner-java-client.jar`
- Package: `com.huawei.game.demo.official.l6`
- Placement: outside `feature-validation-demos`; L6 is a champion/reference bot, not one of the 20 balance probes.

## Validation Runs

### L6 Self-Play v2

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-selfplay-v2-20260618-000133`
- Matches: 5
- Result: 5/5 OK, 5/5 both sides delivered, 0 client crashes, 0 invalid actions.
- Score pattern: blue side won all 5 before server-side red/blue balance fixes.
- Important result: the earlier null `targetNodeId` crash was fixed and did not recur.

### L6 vs D01-D20 Pre-Fix Matrix

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-vs-d01-d20-20260618-001042`
- Matches: 40
- D01-D07: legacy demos ended early with 0-0 compatibility results; do not use them for strength ranking.
- Effective high-tier result: L6 beat D15, D17, D19 in meaningful matches and exposed a PROCESS lockstep failure against D16/D18/D20 patterns.
- Failure mode: both clients could submit PROCESS on the same node in the same round, then both wait in the next round, repeating forever until score-tie timeout.

### PROCESS Lockstep Fix Check

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-process-lock-fixcheck-20260618-003132`
- Matches: D16, D18, D20 in both red/blue orientations.
- Result: 6/6 OK, all matches advanced beyond S02, no 0-0 PROCESS lockstep draw.
- D20 check:
  - `L6 vs D20`: L6 won 550-427, both delivered.
  - `D20 vs L6`: D20 won 552-421, both delivered.
- Note: red/blue score gaps are intentionally not compensated in L6 because the server will address side balance.

## Retained Fixes

- READY now carries `matchId` and `round` for strict server validation.
- L6 handles missing `targetNodeId` in busy/action-rejected events without crashing.
- PROCESS contention now uses stable player-id priority:
  - lower playerId retries immediately;
  - higher playerId yields for the process window;
  - this breaks same-strategy and D20-style lockstep without adding side-specific score hacks.

## Commands Used

```bash
mvn -q test
mvn -q -DskipTests package
```

Validation result records are generated under `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/`.
