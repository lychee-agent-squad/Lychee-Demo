# D21-repeat-stoploss: repeated contest stop-loss

## Purpose

D21 verifies the minimum ability required by issue #10: after repeated failure on the same object, the bot must stop contesting that object and return to a nearby task, resource, or route-progress action.

## Focus Rules

- `ACTION_REJECTED`
- `WINDOW_CONTEST_REPEAT_SUPPRESSED`
- `WINDOW_CONTEST_DRAW`
- `CLAIM_TASK`
- `WINDOW_CARD`
- route fallback toward `S14/S15`

## Core Behavior

```text
Rejected task/resource -> blacklist that task/resource.
Repeated draw suppression -> skip the contest window.
No safe local object -> move toward verification gate or terminal.
```

## Recommended Opponents

| Opponent | Validation |
|---|---|
| D15-draw-denier | Does not keep playing into repeated draw suppression |
| D17-task-contender | Does not keep retrying a busy or rejected task |

## Build

```bash
mvn -f D21-repeat-stoploss/pom.xml test
mvn -f D21-repeat-stoploss/pom.xml package
```
