# Locator Communication Service

Java 21 / Spring Boot microservice providing RS256 JWT-protected delivery-scoped messaging, WebSocket/STOMP real-time updates (`/ws/communications`), entity-preserving translation via `translation-ai-service` (`TranslationService` gRPC with HTTP fallback and `FALLBACK_ORIGINAL_ONLY` resilience), and PostgreSQL + Kafka Transactional Outbox persistence.

## Endpoints
- `POST /api/v1/communications/conversations`
- `GET /api/v1/communications/conversations/by-delivery/{deliveryId}`
- `GET /api/v1/communications/conversations/{conversationId}/messages`
- `POST /api/v1/communications/conversations/{conversationId}/messages`
- `POST /api/v1/communications/messages/{messageId}/status`
- `WS /ws/communications` (STOMP topics `/topic/conversations/{conversationId}` & `/topic/conversations/{conversationId}/status`)
- `GET /actuator/health`, `/swagger-ui.html`

## Run & Verify
```powershell
.\gradlew.bat :services:communication-service:test --max-workers=1 --no-daemon
```
