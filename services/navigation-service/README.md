# Locator Navigation Service

Provider-independent turn-by-turn routing service integrating `destination-service` and `geospatial-service` (via gRPC or REST fallback) to resolve entrance/handover coordinates, building/tower/floor cues, last-50m access paths, and route alternatives, with PostgreSQL persistence (`locator_navigation`), Redis short-lived caching, and Kafka `RouteGenerated` (`v1`) events via Transactional Outbox.

## Configuration

- HTTP port: `8088` (`NAVIGATION_SERVICE_PORT`)
- Provider adapter (`NAVIGATION_PROVIDER`):
  - `mock` (default for local dev & automated tests — deterministic steps, encoded polyline, and route alternatives with no paid API key)
  - `mapbox` (requires `MAPBOX_ACCESS_TOKEN` and optionally `MAPBOX_DIRECTIONS_BASE_URL=https://api.mapbox.com/directions/v5`)
- Upstream targets: `DESTINATION_SERVICE_BASE_URL` (`8082`), `GEOSPATIAL_SERVICE_BASE_URL` (`8084`), `GEOSPATIAL_GRPC_TARGET` (`localhost:9084`).

## Endpoints (`/api/v1/navigation`, Kong RS256 JWT-protected)

- `POST /api/v1/navigation/routes` (`201 Created`)
- `GET /api/v1/navigation/routes/{routeId}`
- `POST /api/v1/navigation/routes/{routeId}/recalculate`
- `GET /api/v1/navigation/deliveries/{deliveryId}/active-route`
- `/actuator/health`, `/v3/api-docs`, `/swagger-ui.html`

## Run & Test

```powershell
.\gradlew.bat :services:navigation-service:bootRun --no-daemon
.\gradlew.bat :services:navigation-service:test --max-workers=1 --no-daemon
```
