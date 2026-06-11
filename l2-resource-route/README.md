# Official L2 Resource Route Java Client

L2 is an independent runnable demo client for "一骑红尘：荔枝争运战". It connects directly to the arena TCP server and does not expose HTTP APIs.

## Build And Test

```powershell
mvn test
mvn package
```

`mvn package` requires Maven plugin dependencies to be available from the configured Maven repository or local cache.

## Run

```powershell
java -jar target/official-l2-resource-route-java-client.jar `
  --backend-host 127.0.0.1 `
  --backend-port 30000 `
  --player-id 1 `
  --player-name demo-l2-java `
  --version 1.0
```

Environment variables are also supported:

```text
LYCHEE_BACKEND_HOST
LYCHEE_BACKEND_PORT
LYCHEE_PLAYER_ID
LYCHEE_PLAYER_NAME
LYCHEE_CLIENT_VERSION
```

Command line arguments override environment variables.

## Strategy Scope

- Keeps the basic delivery chain: move to S14, verify gate, move to S15, deliver.
- Uses `ICE_BOX` when freshness is low.
- Uses horse resources when available and no movement buff is active.
- Claims high-value resources at the current node.
- Handles low-risk active tasks at the current node.
- Takes small detours for high-value resources when the delivery route remains close to the shortest path.
- Penalizes water routes under heavy rain and mountain routes under mountain fog.

L2 does not actively set guards, break guards, play window cards, or dispatch squads. Those belong to L3.
