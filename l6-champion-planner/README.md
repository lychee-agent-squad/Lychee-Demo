# Official L6 Champion Planner Java Client

L6 is an independent champion demo client for "一骑红尘：荔枝争运战". It is not part of the 20 feature-validation demos; it is a stronger contestant-style sample built from the observed D01-D20 match results.

## Architecture

```text
L6ClientApplication
-> NettyGameClient
-> L6ChampionPlannerAgent
   -> MapGraph
   -> GrandmasterStrategyTables
   -> RoleActionCommand
```

This module does not depend on shared demo source code. Protocol, client, map, strategy, and self-play helper classes are all local to the L6 project.

## Strategy Scope

- Keeps S14 verification and S15 delivery as the hard fallback.
- Prioritizes high-value current tasks before current resources, following the strongest D07/D06/D17 scoring pattern.
- Claims only high-impact resources at the current node: horse and ice-box resources are valuable enough to spend a main action on; low-value INTEL/BOAT-style resources are skipped unless later rules make them decisive.
- Uses ICE_BOX earlier than L5 to protect score ceiling before freshness becomes dangerous.
- Avoids late S13/S14 guard setup so delivery tempo is not sacrificed after the route is already close to the gate.
- Uses an earlier RUSH_SPEED threshold before S14 to reduce late-gate losses.
- Keeps window, squad, guard-break, forced-pass, weather routing, and gate-stagger logic inherited from the grandmaster planner.

## Offline Strategy Table

The default strategy table is packaged in:

```text
src/main/resources/strategy/l6-champion-v1.json
```

Runtime loads this file through `GrandmasterStrategyTables.loadDefault()`. The table contains route biases, task process bonuses, strategy intent weights, rush thresholds, and contest card policy.

## Build

```bash
mvn test
mvn package
```

The packaged jar is:

```text
target/official-l6-champion-planner-java-client.jar
```

## Run

The server launches L6 through `start.sh` with exactly three positional arguments:

```bash
target/start.sh 6 127.0.0.1 30000
```

The jar also accepts the same three positional arguments directly:

```bash
java -jar target/official-l6-champion-planner-java-client.jar 6 127.0.0.1 30000
```

Named arguments are still supported for local matrix tooling:

```bash
java -jar target/official-l6-champion-planner-java-client.jar \
  --backend-host 127.0.0.1 \
  --backend-port 30000 \
  --player-id 6
```

Environment variables are also supported:

```text
LYCHEE_BACKEND_HOST
LYCHEE_BACKEND_PORT
LYCHEE_PLAYER_ID
LYCHEE_PLAYER_NAME
LYCHEE_CLIENT_VERSION
```
