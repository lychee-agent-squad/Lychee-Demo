# D04-resource-hunter

Independent Java demo. It uses the official length-prefixed TCP JSON protocol and does not depend on the existing clients.

Build:

``powershell
mvn -q package
``

Run:

``powershell
java -jar target/D04-resource-hunter.jar --host 127.0.0.1 --port 30000 --player-id 4404 --log logs/d04.log
``

Strategy:

- Persona: Detours to visible resources, claims useful stock, and returns to delivery when resource value is gone.
- Uses start.map.gameplay.roles and processNodes for delivery-safe routing.
- Falls back to required processing, RUSH gate verification, and terminal delivery.
