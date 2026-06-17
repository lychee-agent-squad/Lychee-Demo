# D07-task-farmer

Independent Java demo. It uses the official length-prefixed TCP JSON protocol and does not depend on the existing clients.

Build:

``powershell
mvn -q package
``

Run:

``powershell
java -jar target/D07-task-farmer.jar --host 127.0.0.1 --port 30000 --player-id 7707 --log logs/d07.log
``

Strategy:

- Persona: More aggressively farms tasks and small resource value before returning to final delivery.
- Uses start.map.gameplay.roles and processNodes for delivery-safe routing.
- Falls back to required processing, RUSH gate verification, and terminal delivery.
