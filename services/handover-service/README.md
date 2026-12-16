# Locator Handover Recommendation Service

Provides transparent, rule-based ranking of candidate handover points (`MAIN_GATE`, `PEDESTRIAN_ENTRANCE`, `TOWER_ENTRANCE`, `SECURITY_CABIN`, `DESIGNATED_PICKUP_ZONE`, `CUSTOMER_SELECTED_MEETING_POINT`) backed by `geospatial-service` (gRPC/REST), `destination-service`, Vision AI cues (`ImageAnalysisCompleted`), and historical feedback (`HandoverCompleted` / `IncorrectEntranceReported`).

## Guardrails

- Restricted, closed, unsafe, inaccessible (`accessible=false`), or `REJECTED` points are disqualified and **never** included in recommended candidates.
- Missing accessibility or visual metadata is never invented; missing attributes receive neutral scoring and explicit explanation strings.
- If a customer-preferred point is unsafe or restricted, it is excluded/overridden with a clear `overrideReason`.
- AI/event feedback signals never mutate `geospatial-service` verified records directly.

## Endpoints (`/api/v1/handover`, Kong RS256 JWT-protected)

- `POST /api/v1/handover/recommendations`
- `GET /api/v1/handover/recommendations/{deliveryId}`
- `POST /api/v1/handover/select`
- `/actuator/health`, `/v3/api-docs`, `/swagger-ui.html`

## Run & Test

```powershell
.\gradlew.bat :services:handover-service:bootRun --no-daemon
.\gradlew.bat :services:handover-service:test --max-workers=1 --no-daemon
```
