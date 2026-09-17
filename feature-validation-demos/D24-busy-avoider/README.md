# D24-busy-avoider: busy object avoidance

## Purpose

D24 verifies that a bot stops spamming the same request when an object is busy.

## Focus Rules

- `OBJECT_BUSY`
- `CLAIM_TASK`
- `VERIFY_GATE`
- object-level cooldown
- alternate task routing

## Core Behavior

```text
Task busy -> blacklist that task and move toward another open task.
Gate busy -> wait one tick, then re-evaluate.
No alternate object -> route progress toward S14/S15.
```

## Recommended Opponents

| Opponent | Validation |
|---|---|
| D17-task-contender | Avoids busy task retry loops |
| D15-draw-denier | Avoids repeatedly hitting blocked windows |

## Build

```bash
mvn -f D24-busy-avoider/pom.xml test
mvn -f D24-busy-avoider/pom.xml package
```
