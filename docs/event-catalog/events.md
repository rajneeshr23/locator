# Locator Kafka Event Catalog

## 1. Envelope Contract
All Kafka domain and integration events use JSON Schema Draft 2020-12 ([event-envelope.v1.schema.json](../../shared/event-schemas/common/event-envelope.v1.schema.json)):

| Field | Type | Description |
| --- | --- | --- |
| `eventId` | UUID string | Unique event ID for consumer idempotency (`processed_events`) |
| `eventType` | string | Domain event name (`DestinationCreated`, etc.) |
| `eventVersion` | integer (`>= 1`) | Schema version for additive/breaking evolution |
| `occurredAt` | ISO-8601 date-time | UTC timestamp when event occurred |
| `aggregateId` | UUID string | Aggregate root ID used as Kafka message partition key |
| `correlationId` | UUID string | Originating request/workflow correlation ID |
| `payload` | object | Event-specific versioned payload |

## 2. Reliability Rules
- **Transactional Outbox:** Services mutating PostgreSQL state and publishing domain events must persist to an `outbox_events` table in the same DB transaction.
- **Idempotent Consumers:** Consumers record `eventId` in `processed_events` before or within the target transaction to ignore duplicates safely.
- **Retries & DLQ:** Transient failures retry with backoff; exhausted messages route to `<topic>.dlq`.
- **No Binaries / Minimal PII:** Image binaries never travel over Kafka (pass `storageKey` / authorized references only).

## 3. Initial Event Catalog (`v1`)

| Event Type | Topic | Producer | Primary Consumers | Schema |
| --- | --- | --- | --- | --- |
| `DestinationCreated` | `locator.destination.created.v1` | `destination-service` | `analytics-service` | [destination-created.v1.schema.json](../../shared/event-schemas/destination-created.v1.schema.json) |
| `EntranceSelected` | `locator.destination.entrance-selected.v1` | `destination-service` | `navigation-service`, `analytics-service` | [entrance-selected.v1.schema.json](../../shared/event-schemas/entrance-selected.v1.schema.json) |
| `ReferenceImageUploaded` | `locator.media.reference-uploaded.v1` | `media-service` | `vision-ai-service`, `destination-service` | [reference-image-uploaded.v1.schema.json](../../shared/event-schemas/reference-image-uploaded.v1.schema.json) |
| `ImageAnalysisRequested` | `locator.vision.analysis-requested.v1` | `media-service` | `vision-ai-service` | [image-analysis-requested.v1.schema.json](../../shared/event-schemas/image-analysis-requested.v1.schema.json) |
| `ImageAnalysisCompleted` | `locator.vision.analysis-completed.v1` | `vision-ai-service` | `media-service`, `geospatial-service` (suggestions only) | [image-analysis-completed.v1.schema.json](../../shared/event-schemas/image-analysis-completed.v1.schema.json) |
| `DeliveryAssigned` | `locator.delivery.assigned.v1` | `delivery-service` | `location-service`, `navigation-service`, `communication-service`, `analytics-service` | [delivery-assigned.v1.schema.json](../../shared/event-schemas/delivery-assigned.v1.schema.json) |
| `DeliveryPartnerLocationUpdated` | `locator.location.updated.v1` | `location-service` | `navigation-service`, `analytics-service` | [delivery-partner-location-updated.v1.schema.json](../../shared/event-schemas/delivery-partner-location-updated.v1.schema.json) |
| `RouteGenerated` | `locator.navigation.route-generated.v1` | `navigation-service` | `analytics-service` | [route-generated.v1.schema.json](../../shared/event-schemas/route-generated.v1.schema.json) |
| `HandoverPointRecommended` | `locator.handover.recommended.v1` | `handover-service` | `analytics-service` | [handover-point-recommended.v1.schema.json](../../shared/event-schemas/handover-point-recommended.v1.schema.json) |
| `HandoverPointSelected` | `locator.handover.selected.v1` | `handover-service` | `delivery-service`, `navigation-service`, `analytics-service` | [handover-point-selected.v1.schema.json](../../shared/event-schemas/handover-point-selected.v1.schema.json) |
| `IncorrectEntranceReported` | `locator.feedback.incorrect-entrance.v1` | `feedback-service` | `geospatial-service` (flagging only), `analytics-service` | [incorrect-entrance-reported.v1.schema.json](../../shared/event-schemas/incorrect-entrance-reported.v1.schema.json) |
| `HandoverCompleted` | `locator.delivery.handover-completed.v1` | `delivery-service` | `handover-service`, `analytics-service` | [handover-completed.v1.schema.json](../../shared/event-schemas/handover-completed.v1.schema.json) |
