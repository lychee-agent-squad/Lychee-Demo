# D23-obstacle-counter: obstacle counter

## Purpose

D23 verifies that a bot can handle route obstacles without repeatedly submitting the same failing clear action.

## Focus Rules

- `CLEAR`
- `SQUAD_CLEAR`
- `FORCED_PASS`
- `RESOURCE_NOT_ENOUGH`
- route/resource fallback

## Core Behavior

```text
Obstacle on route -> CLEAR.
CLEAR rejected -> SQUAD_CLEAR if a squad is available.
Resource shortage -> move to the nearest useful resource.
Repeated obstacle failure -> forced pass or route around.
```

## Recommended Opponents

| Opponent | Validation |
|---|---|
| D13-squad-disruptor | Handles squad and obstacle interference |
| D19-rush-finisher | Keeps progress under late pressure |

## Build

```bash
mvn -f D23-obstacle-counter/pom.xml test
mvn -f D23-obstacle-counter/pom.xml package
```
