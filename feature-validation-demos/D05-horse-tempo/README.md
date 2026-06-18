# D05-horse-tempo

Independent Java demo. It uses the official length-prefixed TCP JSON protocol and does not depend on the existing clients.

Build:

``powershell
mvn -q package
``

Run:

``powershell
java -jar target/D05-horse-tempo.jar --host 127.0.0.1 --port 30000 --player-id 5505 --log logs/d05.log
``

Strategy:

- Persona: Prioritizes FAST_HORSE or SHORT_HORSE, uses the horse buff, then keeps moving to delivery.
- Uses start.map.gameplay.roles and processNodes for delivery-safe routing.
- Falls back to required processing, RUSH gate verification, and terminal delivery.
