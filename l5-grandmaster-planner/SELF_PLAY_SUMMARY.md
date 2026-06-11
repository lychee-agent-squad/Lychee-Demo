# L5 Real-Judge Self-Play Summary

This summary records the L5DemoA/L5DemoB validation pass executed against the real
`Lychee-Arena-Server` backend. Each round started a fresh backend process with two
real Java Netty clients and parsed the backend replay `over` frame.

Final retained strategy: `l5-demo-a-v3`.

Temporary variants were built under `/tmp/l5-real-judge/variants-v2`; only the final
DemoA strategy is kept in this repository.

| Round | DemoA Strategy | DemoA Score | DemoB Strategy | DemoB Score | Winner | Key Decision |
|---|---:|---:|---:|---:|---:|---|
| 1 | `A1-bing-no-break` | 681 | `B1-abstain` | 680 | DemoA | DemoA spent `BING_ZHENG` in the GATE window while DemoB abstained. |
| 2 | `A1-bing-no-break` | 680 | `B2-window-break` | 683 | DemoB | DemoB matched `BING_ZHENG` and bound `BREAK_ORDER` to gain one window point. |
| 3 | `A3-stagger-break-verify` | 685 | `B2-window-break` | 682 | DemoA | DemoA staggered the gate timing and bound `BREAK_ORDER` directly to `VERIFY_GATE`. |

Round notes:

- Round 1 ended at backend round 433. Both clients delivered; DemoA delivered at round 432, DemoB at round 433.
- Round 2 ended at backend round 435. DemoB won the GATE contest at round 415 via the `BREAK_ORDER` window-point bonus.
- Round 3 ended at backend round 430. DemoA avoided the synchronized GATE contest, then used `BREAK_ORDER` on `VERIFY_GATE` at round 413 and won by higher total score.

Replay outputs are available locally under `/tmp/l5-real-judge/real-three-rounds-final`.
