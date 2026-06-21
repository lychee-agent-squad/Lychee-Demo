# D22-guard-counter: guard counter

## Purpose

D22 verifies that a bot can react to an enemy guard without repeatedly colliding with the same blocked node.

## Focus Rules

- `BREAK_GUARD`
- `FORCED_PASS`
- route fallback around a guarded node
- rejected action memory

## Core Behavior

```text
Enemy guard on next hop -> BREAK_GUARD.
BREAK_GUARD rejected -> FORCED_PASS.
FORCED_PASS rejected -> route around the guarded node.
```

## Recommended Opponents

| Opponent | Validation |
|---|---|
| D10-guard-builder | Basic guard counter loop |
| D19-rush-finisher | Late-route guard pressure during rush |

## Build

```bash
mvn -f D22-guard-counter/pom.xml test
mvn -f D22-guard-counter/pom.xml package
```
