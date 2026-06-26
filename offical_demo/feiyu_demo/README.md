# feiyu_demo Java Client

`feiyu_demo` is an independent demo client for "一骑红尘：荔枝争运战". It keeps the challenger strategy that was validated against the official L1-L6 demos, while exposing the final submitted demo name as `feiyu_demo`.

## Architecture

```text
CodexApexChallengerApplication
-> NettyGameClient
-> CodexApexChallengerAgent
   -> MapGraph
   -> MapRoles
   -> GrandmasterStrategyTables
   -> RoleActionCommand
```

This module does not depend on shared demo source code. Protocol, client, map, strategy, and self-play helper classes are all local to this project.

## Strategy Scope

- Infers map roles from server node semantics (`nodeType`/`type`, `processType`, `terminal`, `start`) so renamed node IDs still map to the verification gate, finish node, palace station, dock, process stations, and key pass nodes.
- Prioritizes high-value current tasks before current resources, following the strongest D07/D06/D17 scoring pattern.
- Claims only high-impact resources at the current node: horse and ice-box resources are valuable enough to spend a main action on; low-value INTEL/BOAT-style resources are skipped unless later rules make them decisive.
- Uses ICE_BOX earlier than L5 to protect score ceiling before freshness becomes dangerous.
- Avoids late palace-station/gate guard setup so delivery tempo is not sacrificed after the route is already close to the gate.
- Uses an earlier RUSH_SPEED threshold before the inferred gate to reduce late-gate losses.
- Keeps window, squad, guard-break, forced-pass, weather routing, and gate-stagger logic inherited from the grandmaster planner.
- Adds an official-L6 counter at the dock window: `feiyu_demo` keeps the high-value water lane, but uses a DOCK `XIAN_GONG -> XIAN_GONG -> XIAN_GONG` sequence aimed at L6's observed low-resource fallback of `XIAN_GONG -> XIAN_GONG -> BING_ZHENG`.
- At the inferred early dock fork, follows the computed high-value dock task when the best available task is the semantic dock itself; the bypass branch is only used for non-dock targets, so renamed node IDs do not lock the route to one public-map number.
- Skips low-value mirror TASK fights at inferred key-pass nodes after securing early task score, then races to the next reachable follow-up task and earlier delivery tempo.

`MapRoles` keeps a compatibility profile for the original public map only when the server omits node semantics entirely. Normal runtime should use the semantic fields above, so changing node IDs is supported as long as those fields remain correct.

## Offline Strategy Table

The default strategy table is packaged in:

```text
src/main/resources/strategy/feiyu-demo-v1.json
```

Runtime loads this file through `GrandmasterStrategyTables.loadDefault()`. The table contains route biases, task process bonuses, strategy intent weights, rush thresholds, and contest card policy.

## Build

```bash
mvn test
mvn package
```

The packaged jar is:

```text
target/feiyu_demo-java-client.jar
```

## Run

The server launches Codex through `start.sh` with exactly three positional arguments:

```bash
./start.sh 6 127.0.0.1 30000
```

The jar also accepts the same three positional arguments directly:

```bash
java -jar target/feiyu_demo-java-client.jar 6 127.0.0.1 30000
```

Named arguments are still supported for local matrix tooling:

```bash
java -jar target/feiyu_demo-java-client.jar \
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
