# Locator REST & Internal gRPC API Conventions

## 1. Versioning & Base Path
- All external REST APIs are exposed through Kong Gateway under `/api/v1/...`.
- Breaking schema/contract changes require a new major path prefix (`/api/v2/...`). Non-breaking additive fields are allowed within `v1`.
- Internal service-to-service synchronous queries use versioned gRPC packages (`locator.<domain>.v1`) defined in [shared/protobuf](../../shared/protobuf).

## 2. Correlation ID Propagation
- Header name: `X-Correlation-Id` (UUID v4 string).
- Kong Gateway generates `X-Correlation-Id` if omitted and echoes it downstream and to the caller.
- All Java (`CorrelationIdFilter`) and Python (`CorrelationIdMiddleware`) services bind the correlation ID to logging context (`correlationId`), include it in `ErrorResponse`, and forward it across outbound HTTP/gRPC/Kafka calls.

## 3. Standard Error Format
Every non-2xx JSON response conforms to `ErrorResponse` in [shared/api-contracts/common/components.yaml](../../shared/api-contracts/common/components.yaml):

```json
{
  "timestamp": "2026-12-10T12:00:00Z",
  "status": 400,
  "errorCode": "VALIDATION_ERROR",
  "message": "Request validation failed",
  "correlationId": "4f85a6f0-7c18-4d62-97af-f92aa5f9e0a1",
  "path": "/api/v1/destinations",
  "fieldErrors": [
    {
      "field": "coordinate.latitude",
      "message": "must be less than or equal to 90",
      "rejectedValue": 120.0
    }
  ]
}
```

## 4. Pagination Conventions
- Query parameters: `page` (0-based integer, default `0`) and `size` (1–100, default `20`).
- Response wrapper: `{ "items": [...], "pagination": { "page", "size", "totalElements", "totalPages", "hasNext", "hasPrevious" } }`.

## 5. Identifiers, Coordinates & Timestamps
- Primary keys and foreign references are UUID v4 strings.
- Timestamps use ISO-8601 UTC (`YYYY-MM-DDTHH:mm:ssZ`).
- Coordinates always use `{ "latitude": double, "longitude": double, "accuracyMeters": double|null }`.
