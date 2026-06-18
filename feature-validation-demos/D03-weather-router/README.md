# D03-weather-router

Independent Java demo. It reads the official length-prefixed TCP JSON protocol and runs without depending on the existing clients.

Build:

```powershell
mvn -q package
```

Run:

```powershell
java -jar target/D03-weather-router.jar --host 127.0.0.1 --port 30000 --player-id 3303 --log logs/d03.log
```

Strategy:

- Uses `start.map.gameplay.roles` and `processNodes`.
- Adjusts route weights when active weather reports heavy rain, mountain fog, or heat.
- Keeps the common delivery fallback: process required nodes, verify at the gate during RUSH, then deliver.
