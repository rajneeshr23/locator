# Locator Feedback Service

Java 21 / Spring Boot microservice handling delivery partner and customer issue reports, anti-spam multi-reporter review eligibility (`ELIGIBLE_FOR_REVIEW`), location correction proposals, RS256 `ADMIN` verification transitions, immutable audit history (`feedback_audit_history`), geospatial sync, and Kafka Transactional Outbox events.

## Endpoints
- `POST /api/v1/feedback/reports` (+ `/location-report`, `/navigation-report`, `/image-report` compatibility routes)
- `GET /api/v1/feedback/reports/{reportId}`
- `GET /api/v1/feedback/locations/{targetId}/summary`
- `GET /api/v1/feedback/admin/queue` (`ADMIN`)
- `POST /api/v1/feedback/admin/reports/{reportId}/review` (`ADMIN`)
- `GET /api/v1/feedback/admin/audit-history` (`ADMIN`)
- `GET /actuator/health`, `/swagger-ui.html`

## Run & Test
```powershell
.\gradlew.bat :services:feedback-service:test --max-workers=1 --no-daemon
```
