# Locator Delivery Service

Manages simulated delivery assignments, delivery lifecycle status transitions, and manual handover completion on `locator_delivery`.

## Endpoints
- `POST /api/v1/deliveries`
- `POST /api/v1/deliveries/{id}/assign`
- `GET /api/v1/deliveries`
- `GET /api/v1/deliveries/{id}`
- `PATCH /api/v1/deliveries/{id}/status`
- `POST /api/v1/deliveries/{id}/complete`
- `GET /actuator/health`, `GET /v3/api-docs`, `GET /swagger-ui.html`

## Outbox Kafka Events
- `DeliveryAssigned` -> `locator.delivery.assigned.v1`
- `HandoverPointSelected` -> `locator.handover.selected.v1`
- `HandoverCompleted` -> `locator.delivery.handover-completed.v1`

## Run & Test
```powershell
.\gradlew.bat :services:delivery-service:test --no-daemon
.\gradlew.bat :services:delivery-service:bootRun
```
