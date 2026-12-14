# Locator Destination Service

Manages customer-owned delivery destinations, building/tower/floor/flat context, and preferred entrance & handover point references on `locator_destination`.

## Endpoints
- `POST /api/v1/destinations`
- `GET /api/v1/destinations`
- `GET /api/v1/destinations/{id}`
- `PUT /api/v1/destinations/{id}`
- `POST /api/v1/destinations/{id}/entrances`
- `GET /api/v1/destinations/{id}/handover-points`
- `GET /actuator/health`, `GET /v3/api-docs`, `GET /swagger-ui.html`

## Outbox Kafka Events
- `DestinationCreated` -> `locator.destination.created.v1`
- `EntranceSelected` -> `locator.destination.entrance-selected.v1`

## Run & Test
```powershell
.\gradlew.bat :services:destination-service:test --no-daemon
.\gradlew.bat :services:destination-service:bootRun
```
