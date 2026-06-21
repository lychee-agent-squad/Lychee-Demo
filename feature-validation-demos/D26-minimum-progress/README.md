# D26-minimum-progress: minimum progress fallback

## Purpose

D26 verifies that a bot can detect stalled play. If it sees several consecutive ticks without movement or score progress, it stops contesting and moves toward delivery.

## Focus Rules

- no-progress detection
- `MINIMUM_PROGRESS`
- `CLAIM_RESOURCE`
- route fallback toward `S14/S15`
- minimum progress guarantee

## Core Behavior

```text
Normal mode -> may claim useful low-conflict resource.
No movement, task-score, or total-score increase for 3 ticks -> force S14/S15 route progress.
Progress resumes -> normal evaluation can continue.
```

## Recommended Opponents

| Opponent | Validation |
|---|---|
| D15-draw-denier | Avoids zero-progress contest loops |
| D13-squad-disruptor | Keeps moving under squad interference |
| D10-guard-builder | Keeps moving under route blockers |

## Build

```bash
mvn -f D26-minimum-progress/pom.xml test
mvn -f D26-minimum-progress/pom.xml package
```
