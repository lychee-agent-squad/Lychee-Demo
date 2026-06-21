# L6 Champion Self-Play Summary

This file records the L6 real-judge self-play tuning passes. The retained strategy is `l6-champion-v1`.

## Strategy Baseline

- Project: `l6-champion-planner`
- Jar: `target/official-l6-champion-planner-java-client.jar`
- Package: `com.huawei.game.demo.official.l6`
- Placement: outside `feature-validation-demos`; L6 is a champion/reference bot, not one of the 20 balance probes.

## Current Verification Snapshot

- Runtime status: no validation server, demo client, or matrix-runner processes are currently running.
- Server baseline: the backend jar was rebuilt from the clean `Lychee-Arena-Server` worktree on 2026-06-19 09:30. D15 was rerun after that rebuild because earlier red-side runs exposed stale runtime/process-lifecycle exits.
- Coverage: existing latest OK evidence covers D01-D20 in both L6-as-RED and L6-as-BLUE orientations. Not every opponent was rerun after the server rebuild; only D15 needed rebuild confirmation.
- Latest post-Candidate-A checks:
  - D11 improved from `585-407` / `431-634` to `748-0` / `0-694`.
  - D15 smoke passed: `L6 vs D15` `634-419`; `D15 vs L6` `417-631`.
  - D20 smoke passed: `L6 vs D20` `683-427`; `D20 vs L6` `426-685`.
  - All post-Candidate-A matches were `OK`, `breakReason=replay_over`, `parseErrors=0`, and `actionErrorCounts={}`.
- Latest old-weak-cluster rerank:
  - Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerank-old-weak-cluster-d08d10d16-20260620-200032`
  - D08/D10/D16 in both orientations were 6/6 OK, `breakReason=replay_over`, `parseErrors=0`, and `actionErrorCounts={}`.
  - New weakest observed margin in that cluster: `L6 vs D08` `598-423` (+175). The reverse orientation `D08 vs L6` was `0-694`.
- D08 red-side repeat checks:
  - Normal id-order rerun: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-d08-red-repeat-normal-20260620-201306`, `L6 vs D08` `595-410`.
  - Second normal id-order rerun: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-d08-red-repeat-normal2-20260620-202603`, `L6 vs D08` `598-410`.
  - Inverted id-order rerun: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-d08-red-repeat-inverted-20260620-201306`, `L6 vs D08` `634-431`.
  - Both normal reruns reproduced the low-score pattern. The inverted rerun scored higher because extra mid-route tasks refreshed on S10/S11/S13 and L6 arrived late enough to claim them.
- Candidate-D smoke:
  - Normal smoke dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-candidate-d-normal-smoke-20260620-2040`
  - Inverted D08 smoke dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-candidate-d-d08-inverted-smoke-20260620-2040`
  - `L6 vs D08` normal improved to `737-409`; inverted improved to `673-422`.
  - D15 smoke stayed clean: `L6 vs D15` `677-429`; `D15 vs L6` `429-679`.
  - D20 smoke stayed winning: `L6 vs D20` `677-513`; `D20 vs L6` `429-686`.
  - All Candidate-D smoke matches were `OK`, `breakReason=replay_over`, `parseErrors=0`, and `actionErrorCounts={}`.
- Candidate-D D01-D20 rerank:
  - Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-candidate-d-rerank-d01-d20-20260620-205311`
  - Result: 40/40 `OK`, L6 won 40/40, average L6 score `690.08`, average margin `+332.40`, `parseErrors=0`, and no action error count regressions in the parsed results.
  - New weakest margins:
    - `D14 vs L6`: `503-593` (+90)
    - `L6 vs D20`: `675-512` (+163)
    - `D05 vs L6`: `419-593` (+174)
    - `L6 vs D05`: `592-418` (+174)
    - `L6 vs D06`: `702-503` (+199)
- Candidate-E D14 race repeat:
  - Normal repeat dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-candidate-e-d14-race-normal-20260620-213438`
  - Inverted repeat dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-candidate-e-d14-race-inverted-20260620-213438`
  - `D14 vs L6` normal repeat did not reproduce the low-score race: L6 won `0-742`, claimed S09 `T_005`, and D14 did not deliver.
  - `D14 vs L6` inverted also did not reproduce it: L6 won `449-688` and still claimed S09 `T_005`.
  - `L6 vs D14` repeated the stable red-side result: `688-449`.
- Next bounded target: do not implement Candidate E unless the D14/S09 race reproduces in multiple independent runs. If more tuning is approved now, inspect the stable low-margin D05 pair or the still-relevant `L6 vs D20` result instead.

## Optimization Queue

Future passes should stay narrow and evidence-driven. No D-series source should be edited.

### Candidate A: lead-aware guard throttling (accepted)

- Evidence: in `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-process-remaining-backoff-target-20260619-0630/matches/M005_L6_vs_D11`, L6 as RED set guards at S10 and S11, delivered at round 444, then waited until D11 delivered at round 586. L6 won `585-407`, but only scored `delivery=200`, `goodFruit=167`, `tasks=75`.
- Comparison: in `M006_D11_vs_L6`, L6 as BLUE did not rely on the same guard chain and scored `634`, winning `431-634`.
- Implemented rule: when L6 already has meaningful task score and the opponent has `taskScore=0` and is clearly behind the guard node, skip proactive `SET_GUARD` and keep moving. Keep anti-guard and rush gate behavior unchanged.
- Result: accepted after the D11 targeted check and D15/D20 smoke regression below.

### Candidate B: S04 tempo override against D20-style pressure

- Evidence: in `M003_L6_vs_D20`, L6 reached S04 at round 78, claimed `T_002` at round 82, completed S04 `BOARD` at round 89, then reached S07 at round 173. D20 reached S07 at round 166 and completed `T_004` at round 170.
- Proposed rule: when L6 is behind an opponent at S04 and a midline S07 task/resource race is likely to decide the next 30-point swing, consider processing S04 immediately instead of taking the local S04 task first.
- Risk: this can trade a guaranteed S04 task for an uncertain S07 contest, so it should not be the first change unless Candidate A is verified.
- Verification: add a unit test around S04 task-vs-board priority, run D20 both orientations only, then compare task score, S07 arrival, and final score.

### Candidate C: freshness-resource pivot

- Evidence: in `M003_L6_vs_D20`, D20 finished with `freshness=79.72` while L6 finished with `70.21`; D20 used `ICE_BOX` at round 359, while L6 did not obtain a comparable freshness resource on that line.
- Proposed rule: evaluate a route/resource pivot that values reachable `ICE_BOX` higher when opponent score is likely to come from fresh delivery rather than task score.
- Risk: route/resource pivots can disrupt the current 40/40 win baseline and should be deferred until Candidates A/B are measured.

### Candidate D: conditional S07 value route after S04 (accepted)

- Evidence: in `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerank-old-weak-cluster-d08d10d16-20260620-200032/matches/M428_L6_vs_D08` and the normal repeat run, L6 as RED used `SHORT_HORSE` at S04, routed through `S04 -> S05 -> S09`, completed only S04/S09 tasks, delivered early at round 436, and scored `598` / `595`.
- Comparison: in `M168_D08_vs_L6`, L6 as BLUE reached S07, completed `T_004`, then completed S09 `T_005`, used `FAST_HORSE` and `ICE_BOX`, delivered later at round 474, but scored `694`.
- Repeat nuance: the inverted id-order D08 rerun scored `634` without the S07 route because the match seed refreshed extra S10/S11/S13 tasks. The low-score normal run had no such 200-round refresh, so skipping S07 left L6 with no deterministic mid-route compensation.
- Proposed rule: after S04, if the active S07 task is still reachable before expiry and L6 has only the S04 task score, route through S07 before S09 instead of spending `SHORT_HORSE` into `S04 -> S05 -> S09`. This targets the deterministic S07+S09 60-point package, not speculative waiting for future refreshes.
- Minimal insertion point: extend `nextHopTowardUsefulTask` / `earlyS07BreakthroughTask`. The existing hook already routes toward S07 from S02 under task-score pressure; Candidate D should add only an S04-after-BOARD case, not touch global movement, resource claiming, or anti-guard logic.
- TDD: added `L6ChampionPlannerAgentTest.routesFromS05ToS07WhenS04ShortcutWouldMissDeterministicTaskPackage`; it first failed with target `S09`, then passed after the S05/S07 package hook was implemented.
- Result: accepted after unit tests, package build, D08 normal/inverted checks, and D15/D20 smoke. The D20 red-side margin narrowed compared with the previous smoke, so the next full rerank should verify the new weakest opponent before more tuning.

### Candidate E: D14/S09 race guard for S07 package (observation only)

- Evidence: in `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-candidate-d-rerank-d01-d20-20260620-205311/matches/M294_D14_vs_L6`, L6 as BLUE took the S07 package but D14 as RED had already recovered from S05 and reached S09 at round 216, completing `T_005` at round 219. L6 completed S07 `T_004` at round 226 but then reached S09 at round 293, after `T_005` was already gone.
- Comparison: in `M428_L6_vs_D08`, L6 as RED reached S07 at round 220 and still completed S09 `T_005` at round 295 because D08 did not claim the S09 task first. Candidate D is still correct for D08.
- Proposed rule: before applying the S05-to-S07 package hook, estimate whether an opponent is already positioned to claim the active S09 task first. If the opponent is at/near S05, has lower process priority, is moving toward S09, or otherwise appears likely to arrive before L6's S07 detour completes, skip the S07 package and preserve S09 tempo.
- Repeat check: a targeted normal rerun of `D14 vs L6` produced `0-742`, and an inverted rerun produced `449-688`; both had L6 claim S09 `T_005`. The low rerank result is therefore not stable enough to justify code changes.
- Decision: do not implement yet. Over-tightening this guard could undo the D08 gain. Reconsider only if the D14/S09 race reproduces in multiple independent runs; if implemented later, it needs a failing D14-state unit test and a D08-state regression test that keeps `S05 -> S07`.

## Lead-Aware Guard Throttle Check

- Change: L6 now skips proactive guard placement when it already has at least 60 task points, the opponent has 0 task points, and the opponent is still upstream rather than touching the guard node. Anti-guard, forced-pass, and gate rush behavior are unchanged.
- TDD:
  - Added `L6ChampionPlannerAgentTest.skipsProactiveS11GuardWhenAlreadyAheadAndOpponentHasNoTaskScore`.
  - The test first failed because the old strategy returned `SET_GUARD S11`.
  - After the change, it passed and returned `MOVE S12`.
- Runner support: `tools/feature_demo_matrix.py` now has `--include-l6`, so L6 can be selected with pairs like `L6:D11` and `D11:L6` without editing D-series demos.
- Unit verification:
  - `mvn -q -Dtest=L6ChampionPlannerAgentTest#skipsProactiveS11GuardWhenAlreadyAheadAndOpponentHasNoTaskScore test`
  - `mvn -q test`
  - `mvn -q -DskipTests package`
  - `python3 -m unittest /Users/wangminghai/projects/teamCompetition/tests/test_feature_demo_matrix.py`
- Targeted D11 verification:
  - Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-lead-guard-throttle-d11-20260620-0907`
  - `D11 vs L6`: L6 won as BLUE, `0-694`, delivered at round 474. Previous comparable evidence was `431-634`.
  - `L6 vs D11`: L6 won as RED, `748-0`, delivered at round 486. Previous comparable evidence was `585-407`.
  - Both matches were `OK`, `overReason=TIME_LIMIT`, `breakReason=replay_over`, and `parseErrors=0`.
- D15/D20 smoke regression:
  - Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-lead-guard-throttle-d15d20-smoke-20260620-195021`
  - `D15 vs L6`: L6 won as BLUE, `417-631`; both delivered, L6 delivered at round 452.
  - `L6 vs D15`: L6 won as RED, `634-419`; both delivered, L6 delivered at round 452.
  - `D20 vs L6`: L6 won as BLUE, `426-685`; both delivered, L6 delivered at round 466.
  - `L6 vs D20`: L6 won as RED, `683-427`; both delivered, L6 delivered at round 466.
  - All four matches were `OK`, `breakReason=replay_over`, `parseErrors=0`, and `actionErrorCounts={}`.
- Current conclusion: Candidate A is accepted. It improves D11 by preserving L6's own tempo while still letting useful pressure happen earlier, and the D15/D20 smoke regression did not show a win-rate or action-validity regression.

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

### Task Fuel and Process Offset Sweep

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-sweep-10parallel-20260618-132206`
- Matches: D01-D20 in both orientations.
- Result: 40/40 OK, L6 won 40/40, all recorded matches completed with replay output.
- Key prior loss fixed:
  - Before: `D07 vs L6` could beat L6 by exploiting S02 PROCESS mirror timing and resource-gated task retries.
  - After: `D07 vs L6` ended `566-652`; `L6 vs D07` ended `704-503`.
- Weakest current margin:
  - `L6 vs D15`: L6 won `544-537`, only +7. D15 remains the next best regression target.
- Runner note: an earlier 20-parallel sweep was discarded after a transient server class-loading failure during resource completion. A single-match smoke and the 10-parallel sweep completed normally.

### S13 Chip-Guard D15 Regression Sweep

- Targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d15-chipguard-20260618-141322`
- Full sweep run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-chipguard-20260618-142419`
- Trigger: `L6 vs D15` was the weakest prior match at `544-537` (+7). Replay showed L6 choosing `FORCED_PASS` against a defense-6 S13 guard, winning the PASS window, then paying a long forced-pass tax.
- Fix: when S13 is blocked late and one failed `BREAK_GUARD` can reduce defense into a one-action follow-up clear, L6 now chips the guard with `BREAK_GUARD(goodFruit=2,badFruit=0)` instead of immediately forcing passage.
- D15 targeted result:
  - `L6 vs D15`: `749-0`
  - `D15 vs L6`: `528-651`
- D01-D20 regression:
  - 40/40 OK, L6 won 40/40.
  - Aggregate L6 score: average `691.33`, average diff `+292.23`, 0 invalid actions.
  - New weakest margins: `L6 vs D16` `559-550` (+9), `L6 vs D20` `563-554` (+9), `D16 vs L6` `551-563` (+12).

### S09 Claim-Task Fuel Preservation Sweep

- Targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d16-d20-preserve-horse-20260618-150510`
- Full sweep run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-preserve-horse-20260618-151339`
- Trigger: after the S13 fix, the weakest margins were D16/D20. Replay showed L6 claiming `FAST_HORSE` at S07, immediately using it as a move buff, then reaching S09 and having `CLAIM_TASK T_004` rejected with `RESOURCE_NOT_ENOUGH`.
- Fix: when a reachable active `CLAIM_TASK` is still open, L6 preserves one horse-class resource as task fuel instead of auto-consuming it as a movement buff.
- D16/D20 targeted result:
  - `L6 vs D16`: `669-425`
  - `D16 vs L6`: `425-668`
  - `L6 vs D20`: `579-426`
  - `D20 vs L6`: `430-564`
- D01-D20 regression:
  - 40/40 OK, L6 won 40/40.
  - Aggregate L6 score: average `687.27`, average diff `+278.12`, 0 action error counts.
  - Weakest remaining margins: `L6 vs D07` `650-567` (+83), `D07 vs L6` `568-652` (+84), `D14 vs L6` `553-652` (+99).

### S14 Verified-Gate IceBox Sweep

- Targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d14-gate-icebox-95-20260618-170206`
- Full sweep run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-gate-icebox95-20260618-171111`
- Trigger: D14 remained in the weakest tier. Replay showed one orientation reaching S14 after verification at `80.64` freshness with one unused `ICE_BOX`, then moving to S15 and delivering at `79.88`; the unused terminal `ICE_BOX` had no score value.
- Fix: after `VERIFY_GATE_COMPLETE` at S14, L6 now spends a spare `ICE_BOX` while freshness is below `95.0` instead of only below the global danger threshold. S15 resource use remains forbidden because the backend ignores terminal `ICE_BOX` actions.
- D14 targeted result:
  - `L6 vs D14`: `764-422`, with S14 `RESOURCE_USE:ICE_BOX` at round 466 and final freshness `88.40`.
  - `D14 vs L6`: `553-670`, with S14 `RESOURCE_USE:ICE_BOX` at round 455 and final freshness `89.04`.
- D01-D20 regression:
  - 40/40 OK, L6 won 40/40.
  - Aggregate L6 score: average `693.38`, average diff `+296.45`, 0 action error counts.
  - Weakest remaining margins: `D07 vs L6` `565-649` (+84), `L6 vs D07` `652-566` (+86), `L6 vs D14` `670-553` (+117), `D14 vs L6` `554-671` (+117).

### Route-Cost-Aware Pathing Sweep

- Targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-route-cost-d07-20260618-181247`
- Full sweep run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-route-cost-20260618-182150`
- Trigger: D07 remained the weakest opponent after the S14 IceBox fix. Replay showed L6 choosing logical shortest `S09 -> S11` BRANCH, which looked like distance `72` but cost about `115` real ticks on the server. The ROAD detour `S09 -> S10 -> S11` costs slightly more logical distance, but less real tick time after route multipliers.
- Fix: `MapGraph` now estimates Dijkstra edge weight with the server route-cost multipliers (`ROAD`, `WATER`, `MOUNTAIN`, `BRANCH`, etc.) instead of raw logical distance. This makes route selection follow actual movement tempo, especially around short-looking branch shortcuts.
- TDD check: added `MapGraphTest.prefersRoadDetourWhenBranchLogicalDistanceIsShorterButRealTickCostIsHigher`; it failed on the old direct branch path and passed after the route-cost fix.
- D07 targeted result:
  - `L6 vs D07`: improved from `652-566` (+86) to `713-441` (+272).
  - `D07 vs L6`: improved from `565-649` (+84) to `440-713` (+273).
  - Key behavior: L6 now routes `S09 -> S10 -> S11`, reaches S11 before D07, completes `T_006`, raises task score to `140`, and suppresses D07 task score to `0` in the targeted run.
- D01-D20 regression:
  - 40/40 OK, L6 won 40/40.
  - Aggregate L6 score: average `700.80`, average diff `+368.77`, 0 action error counts.
  - Weakest remaining margins: `L6 vs D15` `566-473` (+93), `D20 vs L6` `489-585` (+96), `D13 vs L6` `425-576` (+151), `L6 vs D10` `580-427` (+153).
  - Next likely targets: D15 draw-denial guard/pass rhythm and D20 hybrid late-game pressure.

### Gate-Busy BreakOrder Retry Sweep

- Targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-gate-break-order-target-20260618-184945`
- Combined valid summary: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-gate-break-order-combined-summary-20260618.json`
- Trigger: in D15 pressure replays, L6 submitted `VERIFY_GATE + BREAK_ORDER` while S14 was still busy. The server rejected the action with `OBJECT_BUSY`, which does not consume `BREAK_ORDER`; L6 incorrectly marked the tactic as locally used and later retried plain `VERIFY_GATE`, losing about three rounds.
- Fix: rejected gate `OBJECT_BUSY` now releases the local break-order marker for the match, so the next `VERIFY_GATE` can bind `BREAK_ORDER` again.
- TDD check: added `L6ChampionPlannerAgentTest.retriesBreakOrderGateVerifyAfterGateBusyRejectDoesNotConsumeTactic`; it failed on the old plain retry and passed after the fix.
- Targeted result:
  - `L6 vs D15`: `569-471`; replay shows repeated busy rejects at S14, then accepted `VERIFY_GATE + BREAK_ORDER` and earlier gate completion.
  - `D15 vs L6`: `0-753`
  - `L6 vs D20`: `585-489`
  - `D20 vs L6`: `491-588`
- D01-D20 regression:
  - 40/40 valid matches were assembled from stable batches after discarding one high-concurrency run where legacy demo clients hit startup connection refusals before replay generation.
  - L6 won 40/40, average L6 score `694.30`, average diff `+335.10`, weakest margin `D20 vs L6` `502-540` (+38).
  - D series sources were not edited in this iteration; they were used only as black-box opponent jars.

### S13 Low-Value Task Denial Sweep

- Initial targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-s13-lowvalue-skip-target-20260619-0457`
- Narrow targeted run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-s13-lowvalue-skip-narrow-target-20260619-0511`
- Full sweep run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-s13-narrow-20260619-0522`
- Trigger: in D16 pressure replays, L6 could arrive at S13 while `T_008` was a 15-point, near-expiry task. Blindly contesting it can create repeated three-beat draws and burn the final delivery window.
- Fix: L6 now skips only the narrow low-value case where S13 is unprocessed, the task is near expiry, the opponent is ready to contest, and the opponent still has `taskScore=0`. If the opponent already has task points, L6 contests instead, denying a free extra 15 points.
- TDD checks:
  - `L6ChampionPlannerAgentTest.skipsLateLowValuePalaceTaskWhenOpponentCanForceWindowDraw`
  - `L6ChampionPlannerAgentTest.contestsLatePalaceTaskWhenOpponentAlreadyHasTaskScoreToDenyExtraPoints`
- Refinement note: the first broad skip improved `L6 vs D16` but made `D16 vs L6` too narrow (`502-542`) by letting D16 complete `T_008`. The accepted narrow version fixes that by switching back to `CLAIM_TASK` when denial is worth more than tempo.
- Narrow targeted result:
  - `L6 vs D16`: `630-425`
  - `D16 vs L6`: `426-702`
  - `L6 vs D20`: `596-467`
  - `D20 vs L6`: `502-540`
  - `L6 vs D07`: `588-60`
  - `D07 vs L6`: `60-588`
- D01-D20 regression:
  - 40/40 OK, L6 won 40/40.
  - Aggregate L6 score: average `655.20`, average diff `+423.77`, weakest margin `D20 vs L6` `505-543` (+38).
  - Next likely target remains D20's hybrid late-game pressure; the current D16 weakness improved to `D16 vs L6` `463-540` (+77).

### Task-Busy Process Backoff Fix Sweep

- Root cause:
  - In `D20 vs L6`, L6 reached S11 one round after D20 completed `T_007`.
  - L6's `CLAIM_TASK T_007` was rejected as `OBJECT_BUSY`, but the payload still contained `targetNodeId=S11`; the local backoff logic treated it like a station `PROCESS` conflict and waited six useless rounds before starting `PROCESS S11`.
- Fix:
  - PROCESS backoff now only applies to real station process payloads: `PROCESS:*` object keys, direct `PROCESS` actions, or station `ownerProcessType`.
  - `TASK:*`, resource, and gate busy payloads no longer poison the station-process backoff window.
- Target run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-task-busy-no-process-backoff-target-20260619-0546`
- Target result:
  - `L6 vs D16`: `744-415`
  - `D16 vs L6`: `701-427`
  - `L6 vs D20`: `725-444`
  - `D20 vs L6`: `686-465`
  - `L6 vs D07`: `588-60`
  - `D07 vs L6`: `690-30`
- D01-D20 regression dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-task-busy-no-process-backoff-20260619-0605`
- D01-D20 regression result:
  - 39/40 OK and L6 won all 39 OK matches.
  - One `D05 vs L6` high-concurrency run ended `0-0` with `ENDED_WITHOUT_REPLAY_OVER`; single-match rerun confirmed it was runner noise, not a strategy loss.
  - `D05 vs L6` rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerun-d05-vs-l6-20260619-0625`
  - `D05 vs L6` rerun score: `0-588`.
  - Weakest OK margins: `D20 vs L6` `514-586` (+72), `D16 vs L6` `462-591` (+129), `L6 vs D11` `588-407` (+181).

### Process Remaining-Window Backoff Sweep

- Root cause:
  - In the new weakest `D20 vs L6`, L6 and D20 reached S02 together.
  - D20's lower playerId won the station `PROCESS`; L6 yielded with a conservative full-window backoff and restarted at round 49, although D20 finished at round 46.
- Fix:
  - When a station `OBJECT_BUSY` payload is accompanied by owner `PROCESS_PROGRESS.remainingRound`, L6 now backs off only until the observed remaining process window ends.
  - ROUND_CONFLICT still keeps the longer non-mirror fallback so same-strategy lockstep does not return.
- Target run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-process-remaining-backoff-target-20260619-0630`
- Target result:
  - 6/6 OK, L6 won 6/6.
  - `L6 vs D20`: `677-513`
  - `D20 vs L6`: `685-427`
  - `L6 vs D16`: `632-429`
  - `D16 vs L6`: `701-426`
  - `L6 vs D11`: `585-407`
  - `D11 vs L6`: `634-431`
  - Weakest margin in this target set: `L6 vs D20` +164.
- Additional regression evidence:
  - Full c10 regression dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-winrate-d01-d20-process-remaining-backoff-c10-20260619-0650`
  - The first 20 matches, D01-D10 in both orientations, were 20/20 OK and L6 won 20/20; weakest OK margin was +203.
  - The long c10 batch later produced repeated `ENDED_WITHOUT_REPLAY_OVER` results, so those later frames are marked runner/server-lifecycle noise rather than strategy evidence.
  - D12-D15 supplement dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-tail-d12-d15-process-remaining-backoff-20260619-0715`
  - D12-D14 supplement was 6/6 OK and L6 won 6/6; weakest margin was `D14 vs L6` +216.
  - D15 single rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerun-d15-process-remaining-backoff-20260619-0730`
  - D15 initially produced incomplete matches, so the matrix runner was extended to record `breakReason` and pre-cleanup process exit codes.
  - D15 diagnostics dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerun-d15-exit-diagnostics-20260619-0737`
  - `D15 vs L6` completed normally: L6 won as BLUE, `632-419`, over at round 466.
  - `L6 vs D15` remained incomplete because the server process had already exited with `serverExitCodeBeforeCleanup=143` at round 348 while both clients were still alive before cleanup.
  - Red-only confirmation dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerun-d15-red-only-exit-diagnostics-20260619-0753`
  - The red-only rerun reproduced the same class of failure: `SERVER_EXITED_WITHOUT_REPLAY_OVER`, `serverExitCodeBeforeCleanup=143`, round 259, both clients alive before cleanup.
  - Treat incomplete `L6 vs D15` red-side runs as a server/process-lifecycle validation issue, not as an L6 strategy loss. At the last replay frames, L6 was ahead on task score (`120-0` in the first diagnostic, `60-0` in the red-only rerun).
  - Server rebuild verification:
    - The server jar was rebuilt from the clean backend worktree on 2026-06-19 09:30.
    - Red-side rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerun-d15-red-after-server-rebuild-20260619-0930`
    - `L6 vs D15` completed normally after the server rebuild: L6 won as RED, `700-0`, over at round 600.
    - Blue-side rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-rerun-d15-blue-after-server-rebuild-20260619-0941`
    - `D15 vs L6` completed normally after the server rebuild: L6 won as BLUE, `744-412`, over at round 510.
    - Current conclusion: D15 is now verifiable in both orientations with the rebuilt server jar; the earlier red-side `143` runs are retained as stale-runtime/process-lifecycle evidence, not counted as L6 losses.

### Official Tier L1 Check

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-vs-official-tier-l1-20260618-135941`
- Matches: official-tier `L1-starter-blocker` in both orientations.
- Result: 2/2 OK, L6 won 2/2.
- Scores:
  - `OL1 vs L6`: `409-705`
  - `L6 vs OL1`: `705-409`

### Extra Demo Compatibility and Strength Sweep

- Initial run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-vs-extra-demos-preserve-horse-20260618-153512`
- READY compatibility rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-vs-extra-readyfix-20260618-154729`
- Latest broad rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-vs-extra-gate-icebox95-20260618-173146`
- Legacy adapted rerun dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-vs-legacy-adapted-gate-icebox95-20260618-174340`
- Scope:
  - `l1-finish` through `l5-grandmaster-planner`
  - legacy `Lychee-Arena-L3/L4/L5-Client`
  - official-tier `L1-starter-blocker`
- Compatibility finding:
  - `l1-finish` through `l5-grandmaster-planner` originally sent READY without `matchId`/`round`; strict backend rejected them with `MATCH_ID_MISMATCH`.
  - The L1-L5 READY path now mirrors L6/official-tier behavior and sends `playerId`, `matchId`, and `round`.
  - legacy `Lychee-Arena-L3-Client` still does not complete connection/registration in the current runner; both CL3 orientations remain 0-0 `SCORE_TIE` and are not counted as comparable strength evidence.
- Comparable extra-demo result after READY fix:
  - 10/10 comparable extra matches won by L6 against official L1-L5.
  - L6 scores ranged from `648` to `665`; official L1-L5 all ended with 0 score under current server/rules.
- Comparable extra-demo result after S14 IceBox fix:
  - official L1-L5: 10/10 won by L6; scores ranged from `665` to `668`, opponents scored 0.
  - official-tier L1: 2/2 won by L6, `721-407` and `722-409`.
  - legacy CL4: 2/2 won by L6, `697-472` in both orientations.
  - legacy CL5: 2/2 won by L6, `665-548` and `663-545`.
  - legacy CL3 remains incomparable: both adapted runs produced only a start-frame `0-0` draw.
- Previously comparable extra matches retained:
  - official-tier L1: L6 won `704-408` and `720-406`.
  - legacy CL4: L6 won `725-476` and `709-478`.
  - legacy CL5: L6 won `645-547` and `647-547`.

### Rejected D07 Terminal-Rush Experiment

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d07-terminal-rush-20260618-161150`
- Hypothesis: when L6 reaches S14 alone in Rush phase, preserve the rush tactic for S14->S15 `RUSH_SPEED` instead of binding `BREAK_ORDER` to solo `VERIFY_GATE`.
- Result: rejected. D07 targeted scores regressed:
  - `L6 vs D07`: from `650-567` to `647-567`
  - `D07 vs L6`: from `568-652` to `566-647`
- Decision: revert the code change. Current champion strategy keeps solo Rush `VERIFY_GATE + BREAK_ORDER` because the shorter verify window is worth more than terminal sprint in the observed server timings.

### Rejected D07 S13 Early-Process Experiment

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d07-skip-busy-task-parallel-20260618-162805`
- Hypothesis: when D07 is already processing `T_007` at S13, skip L6's doomed `CLAIM_TASK` and immediately start `PROCESS S13` to save the waiting window.
- Positive observation: L6 changed from `CLAIM_TASK T_007` at round 420 to `PROCESS S13`, completed S13 at round 424, and delivered at round 469 instead of round 474.
- Result: rejected. The earlier arrival reached S14 during D07's gate timing, causing `BREAK_ORDER` to consume good fruit instead of bad fruit. Net score margin regressed:
  - `L6 vs D07`: from `650-567` (+83) to `649-568` (+81)
  - `D07 vs L6`: from `568-652` (+84) to `567-648` (+81)
- Decision: revert the code change. Against D07, preserving the later S14 timing and good-fruit score is better than saving five terminal rounds.

### Rejected D07 T06 Fuel-Prefetch Experiment

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d07-prefetch-t06-fuel-20260618-175735`
- Hypothesis: avoid one `RESOURCE_NOT_ENOUGH` at S07 by claiming `FAST_HORSE` before submitting known T06 `CLAIM_TASK`.
- Positive observation: L6 changed from rejected `CLAIM_TASK` at round 168 to `CLAIM_RESOURCE FAST_HORSE`, then completed `T_004` at round 172 instead of 173.
- Result: rejected. The earlier S07/S09 timing pulled L6 into an extra `FAST_HORSE` resource rhythm, caused one `FAST_HORSE` use, lost 2 good fruit, delayed delivery to round 480, and reduced score:
  - `L6 vs D07`: from `652-566` (+86) to `646-565` (+81)
  - `D07 vs L6`: from `565-649` (+84) to `565-647` (+82)
- Decision: revert the T06 prefetch behavior. In this matchup, the one rejected action is cheaper than disturbing the later S09/S14 timing.

### Rejected D14 Terminal-IceBox Experiment

- Run dir: `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/l6-opt-d14-terminal-icebox-20260618-163840`
- Hypothesis: when L6 reaches S15 with `ICE_BOX` and freshness below 80, use the ice box before `DELIVER` to gain freshness score.
- Result: rejected hard. At terminal state the server did not emit `RESOURCE_USE`; L6 repeated `USE_RESOURCE ICE_BOX` until round 600 and never delivered.
  - `L6 vs D14`: regressed to `80-553`
  - `D14 vs L6`: regressed to `553-80`
- Decision: revert the code change. At S15, delivery must stay the first priority; terminal resource use is unsafe under the current backend contract.

## Retained Fixes

- READY now carries `matchId` and `round` for strict server validation.
- Official L1-L5 demo clients were updated to the same strict READY shape so they can be used as comparable opponents again.
- L6 handles missing `targetNodeId` in busy/action-rejected events without crashing.
- PROCESS contention now uses stable player-id priority:
  - lower playerId retries immediately;
  - higher playerId yields for the process window, then retries one tick before common seven-beat mirrors;
  - when the server exposes owner `PROCESS_PROGRESS.remainingRound`, L6 uses that remaining window instead of a fixed full-window wait;
  - repeated ROUND_CONFLICT still falls back to a longer non-mirror offset;
  - this breaks same-strategy and D20/D07-style lockstep without adding side-specific score hacks.
- Resource-gated `CLAIM_TASK` handling keeps recoverable tasks alive:
  - if the server reports anonymous `RESOURCE_NOT_ENOUGH` and the current node can provide task fuel, L6 claims the fuel and retries the task;
  - task fuel is claimed for the task before horse resources are consumed as movement buffs.
  - horse resources are also preserved for reachable future `CLAIM_TASK` windows, especially S07-to-S09 task fuel routing.
- Terminal approach guard handling now distinguishes cheap chip-and-clear from long forced passage:
  - at S13 late-game high-defense blocks, L6 can intentionally accept one failed `BREAK_GUARD` to reduce defense, then clear it after the short rest;
  - this specifically counters D15-style PASS window draw loops without changing early-route forced passage behavior.
- Verified-gate freshness handling spends spare `ICE_BOX` at S14 before the final leg when freshness is below `95.0`; terminal delivery still has priority over resource use.
- Explicit `requiredResourceTypes` on `CLAIM_TASK` are treated as alternatives, matching the backend's "consume the first available resource" task-start rule.
- Route planning estimates server tick cost with route-type multipliers instead of raw map distance, so ROAD detours can beat deceptively short BRANCH paths when they are faster in real rounds.
- Gate `OBJECT_BUSY` no longer consumes the local `BREAK_ORDER` marker; L6 retries `VERIFY_GATE + BREAK_ORDER` until the server actually accepts the gate action.
- Task/resource/gate `OBJECT_BUSY` no longer triggers station PROCESS backoff just because the target node is a process station.
- S13 near-expiry low-value task handling distinguishes tempo from denial:
  - skip only when a three-beat draw would cost more than the task and the opponent has no task score yet;
  - contest when the opponent already has task points, preventing a free late `T_008` score.
- S05 now recognizes the deterministic S07+S09 task package after S04:
  - when L6 has only the S04 task score and both S07/S09 tasks are reachable before expiry, it routes `S05 -> S07` instead of going straight to S09;
  - this preserves D08 normal-side score without changing global movement, resource claiming, or anti-guard behavior.

## Commands Used

```bash
python3 -m unittest /Users/wangminghai/projects/teamCompetition/tests/test_feature_demo_matrix.py
mvn -q -Dtest=L6ChampionPlannerAgentTest#routesFromS05ToS07WhenS04ShortcutWouldMissDeterministicTaskPackage test
mvn -q test
mvn -q -DskipTests package
python3 /Users/wangminghai/projects/teamCompetition/tools/feature_demo_matrix.py --include-l6 --run-id l6-candidate-d-normal-smoke-20260620-2040 --only L6:D08 --only L6:D15 --only D15:L6 --only L6:D20 --only D20:L6 --concurrency 5 --timeout-sec 900 --base-port 47200
python3 /Users/wangminghai/projects/teamCompetition/tools/feature_demo_matrix.py --include-l6 --run-id l6-candidate-d-d08-inverted-smoke-20260620-2040 --only L6:D08 --id-order inverted --concurrency 1 --timeout-sec 900 --base-port 47300
```

Validation result records are generated under `/Users/wangminghai/projects/teamCompetition/feature-validation-runs/`.
