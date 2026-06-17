# D06-task-opportunist

Independent Java demo. It uses the official length-prefixed TCP JSON protocol and does not depend on the existing clients.

Build:

``powershell
mvn -q package
``

Run:

``powershell
java -jar target/D06-task-opportunist.jar --host 127.0.0.1 --port 30000 --player-id 6606 --log logs/d06.log
``

Strategy:

- Persona: Only takes nearby low-risk tasks when the detour is small and expiry leaves slack.
- Uses start.map.gameplay.roles and processNodes for delivery-safe routing.
- Falls back to required processing, RUSH gate verification, and terminal delivery.
