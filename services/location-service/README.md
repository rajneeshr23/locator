# Locator Location Service

Receives delivery partner location updates, performs 2D Kalman filtering, lightweight corridor snapping, and bounded dead reckoning, caches live state in Redis (`1800s` TTL), persists sampled history in PostgreSQL (`location_samples`), and publishes `DeliveryPartnerLocationUpdated` (`v1`) events via Transactional Outbox + Kafka.

> **Important Note on Indoor Positioning:** Dead reckoning is strictly time- and drift-bounded (`45s` / `60m`) with rapid exponential confidence decay. Sensor hints assist short GPS dropouts near entrances and **do not** guarantee exact indoor positioning.

## Endpoints (`/api/v1/locations`, Kong RS256 JWT-protected)

- `POST /api/v1/locations/updates` (`202 Accepted`) — ingest single/batched observations (`GPS_FILTERED`, `MAP_MATCHED`, `DEAD_RECKONING`)
- `GET /api/v1/locations/partners/{partnerId}/latest` — retrieve latest Redis-cached raw & estimated partner state
- `GET /api/v1/locations/deliveries/{deliveryId}/live` — retrieve live estimated location & confidence for an active delivery
- `GET /api/v1/locations/deliveries/{deliveryId}/history` — retrieve sampled PostgreSQL history
- `/actuator/health`, `/v3/api-docs`, `/swagger-ui.html`

## Run & Test

```powershell
.\gradlew.bat :services:location-service:bootRun --no-daemon
.\gradlew.bat :services:location-service:test --max-workers=1 --no-daemon
```
