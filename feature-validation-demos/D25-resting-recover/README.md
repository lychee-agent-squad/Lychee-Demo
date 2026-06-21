# D25-resting-recover: resting recovery

## Purpose

D25 verifies that a bot recognizes `RESTING` and other cooldown states, waits legally, then returns to route progress instead of immediately re-entering high-conflict objects.

## Focus Rules

- `RESTING`
- `WAIT`
- cooldown recovery
- low-conflict route progress

## Core Behavior

```text
RESTING / PROCESSING / CONTESTING -> WAIT.
After resting ends -> prioritize S14/S15 route progress.
Avoid immediate repeat contest after a draw-style stall.
```

## Recommended Opponents

| Opponent | Validation |
|---|---|
| D15-draw-denier | Recovers from draw-induced resting |
| D19-rush-finisher | Keeps late-game movement after cooldown |

## Build

```bash
mvn -f D25-resting-recover/pom.xml test
mvn -f D25-resting-recover/pom.xml package
```
