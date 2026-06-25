# feiyu_demo Self-Play Summary

This file tracks `feiyu_demo`, derived from the Codex challenger demo after local validation against the official L1-L6 set.

## Baseline

- Project: `feiyu_demo`
- Jar: `target/feiyu_demo-java-client.jar`
- Package: `com.huawei.game.demo.official.codex`
- Base: copied from the official L6 communication and strategy skeleton, then renamed and modified in this directory only.
- Map compatibility: runtime now infers verification gate, finish node, palace station, dock, process stations, and key pass nodes from node semantic fields instead of binding strategy decisions directly to public-map node IDs.

## Strategy Notes

- Keeps the L6-grade general planner so L1-L5 should remain covered by the same task, resource, guard, rush, and delivery logic.
- Uses `MapRoles` to resolve renamed maps from `nodeType`/`type`, `processType`, `terminal`, and `start`; the old public-map IDs are only a fallback when a server omits node semantics entirely.
- Adds an L6-specific DOCK window card branch through `feiyu-demo-v1.json`: `XIAN_GONG -> XIAN_GONG -> XIAN_GONG`, intended to beat L6's observed low-resource fallback `XIAN_GONG -> XIAN_GONG -> BING_ZHENG` while still keeping the high-value water lane.
- Skips the low-value key-pass mirror TASK fight after securing early water task score, then races to the next reachable follow-up task and earlier delivery tempo.
- The first anti-route experiment broke the S04 draw but lost badly by giving up the water-lane task economy: Codex 507 vs L6 721 on seed `20260621`.

## Validation Log

- 2026-06-21: created the original challenger as a non-L7 candidate name; this submitted copy is named `feiyu_demo`.
- 2026-06-21: rejected the S02 to S03 anti-route branch after a real match loss, then switched to the DOCK card counter.
- 2026-06-21: first DOCK counter result, seed `20260621`, `-a 10`:
  - challenger red player 7 vs L6 blue player 6: challenger `512` vs L6 `511`.
  - L6 red player 6 vs challenger blue player 7: challenger `512` vs L6 `511`.
  - Replay evidence: Codex won `DOCK@S04` by drawing two `XIAN_GONG` rounds, then beating L6's third `BING_ZHENG`.
- 2026-06-21: S10 low-value mirror skip result, seed `20260621`, `-a 1`:
  - challenger red player 7 vs L6 blue player 6: challenger `585` vs L6 `533`.
  - L6 red player 6 vs challenger blue player 7: challenger `585` vs L6 `533`.
  - Replay evidence: Codex skipped the repeated S10 `T_009` TASK draw loop, reached S11 at round 328, completed `T_007` at round 333, and delivered at round 460.
- 2026-06-21: official L1-L5 smoke, seed `20260621`, `-a 1`, Codex red player 7:
  - L1: Codex `596` vs `461`.
  - L2: Codex `634` vs `423`.
  - L3: Codex `634` vs `423`.
  - L4: Codex `683` vs `40`.
  - L5: Codex `683` vs `40`.
- 2026-06-21: official L1-L5 reverse smoke, seed `20260621`, `-a 1`, Codex blue player 7:
  - L1: Codex `596` vs `461`.
  - L2: Codex `634` vs `423`.
  - L3: Codex `634` vs `423`.
  - L4: Codex `683` vs `40`.
  - L5: Codex `683` vs `40`.
- 2026-06-21: L6 multi-seed regression, seeds `20260621` to `20260625`, both orientations, `-a 1`:
  - Result: 10/10 Codex wins, 0 losses, 0 no-result.
  - Margins by seed/orientation: `+52`, `+95`, `+52`, `+95`, `+51` in both orientations.
  - Worst observed margin: `+51` on seed `20260625`.
- 2026-06-25: after pulling the latest `Lychee-Demo` and `Lychee-Arena-Server`, rebuilt `feiyu_demo` with Java 21 and revalidated against the latest local L6 target jar, seed `20260621`, `-a 1`:
  - `feiyu_demo` red player 7 vs L6 blue player 6: `feiyu_demo` `585` vs L6 `533`, winnerPlayerId `7`.
  - L6 red player 6 vs `feiyu_demo` blue player 7: `feiyu_demo` `585` vs L6 `533`, winnerPlayerId `7`.
  - Code change: the early dock fork now follows the semantic dock when the best task is at the inferred dock node, instead of always taking the bypass branch.

Current local validation status: `feiyu_demo` inherits the verified wins over official L1-L5 in both orientations on seed `20260621`, plus 10/10 multi-seed wins over L6 from the original challenger run and a fresh 2026-06-25 two-orientation L6 win after the semantic dock-fork update. Revalidate after every material strategy or map-rule change.
