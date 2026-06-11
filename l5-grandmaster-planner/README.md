# Official L5 Grandmaster Planner Java Client

L5 is the strongest official demo client for "一骑红尘：荔枝争运战". It is an independent runnable Java program, packaged as its own jar, and connects to the arena backend through Netty.

## Architecture

```text
L5ClientApplication
-> NettyGameClient
-> L5GrandmasterPlannerAgent
   -> MapGraph
   -> GrandmasterStrategyTables
   -> RoleActionCommand
```

This module does not depend on shared demo source code. Protocol, client, map, strategy, and self-play helper classes are all local to the L5 project.

## Strategy Scope

- Completes the basic S14 verification and S15 delivery chain.
- Uses route graph search with weather and obstacle awareness.
- Claims useful resources and uses horse or freshness resources when they have immediate value.
- Reads dynamic task state and accepts known or compatible task process types, including T03/T10 style freshness tasks.
- Performs a small online search for high-value remote tasks when the detour cost is acceptable.
- Plays one window card and one squad action at most per round when public state allows it.
- Uses L5 `StrategyIntent` logging for fast delivery, task push, resource control, guard pressure, rush comeback, and lead protection.
- Applies risk gates so delivered players submit only `WAIT`.

## Offline Strategy Table

The default strategy table is packaged in:

```text
src/main/resources/strategy/l5-demo-a-v3.json
```

Runtime loads this file through `GrandmasterStrategyTables.loadDefault()`. The table contains route biases, task process bonuses, and strategy intent weights. It does not contain replay data, hidden seeds, or backend internal state.

## Build

```bash
mvn test
mvn package
```

The packaged jar is:

```text
target/official-l5-grandmaster-planner-java-client.jar
```

## Run

```bash
java -jar target/official-l5-grandmaster-planner-java-client.jar \
  --backend-host 127.0.0.1 \
  --backend-port 30000 \
  --player-id 5
```

Environment variables are also supported:

```text
LYCHEE_BACKEND_HOST
LYCHEE_BACKEND_PORT
LYCHEE_PLAYER_ID
LYCHEE_PLAYER_NAME
LYCHEE_CLIENT_VERSION
```
