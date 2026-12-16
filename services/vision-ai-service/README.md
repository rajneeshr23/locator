# Locator Vision AI Service

Python 3.12 / FastAPI service providing entrance, landmark, and handover-point visual analysis, OpenCV feature/quality extraction, signboard OCR, visual similarity comparison, `MediaQueryService` gRPC integration, and Kafka event-driven analysis (`ReferenceImageUploaded` -> `ImageAnalysisRequested` -> `ImageAnalysisCompleted`).

## Privacy & Architecture Guardrails

- **No raw image storage:** Images fetched via `MediaQueryService` presigned URLs are decoded in memory (`numpy` buffer) and discarded immediately after OpenCV/OCR/provider analysis.
- **No facial recognition:** Vision prompts and CV extractors intentionally inspect gates, signboards, access paths, and architectural landmarks only.
- **Non-authoritative AI output:** Vision AI never updates `geospatial-service` verified entities directly; it publishes `ImageAnalysisCompleted` events for downstream advisory/verification workflows.

## Local Development (`VISION_AI_PROVIDER=mock`)

```powershell
cd services\vision-ai-service
uv sync --python 3.12
```

Required environment defaults (already listed in root `.env.example`):

- `VISION_AI_PROVIDER=mock` (deterministic offline OpenCV + OCR + structured mock provider)
- `VISION_DB_NAME=locator_vision`, `VISION_DB_USER=vision_user`, `VISION_DB_PASSWORD=vision_local_pw`
- `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`
- `MEDIA_GRPC_TARGET=localhost:9085`
- `JWT_PUBLIC_KEY_PEM` or `JWT_JWKS_URI=http://localhost:8081/.well-known/jwks.json`

Start the API + Kafka pipeline worker:

```powershell
uv run uvicorn vision_ai.main:create_app --factory --host 0.0.0.0 --port 8086
```

## Real Vision AI Provider Configuration

Set the following environment variables (never commit secrets):

```env
VISION_AI_PROVIDER=openai
VISION_AI_API_KEY=<your-provider-api-key>
VISION_AI_MODEL=gpt-4o-mini
VISION_AI_ENDPOINT=https://api.openai.com/v1/chat/completions
```

Any OpenAI-compatible vision chat completions endpoint supporting JSON mode can be configured via `VISION_AI_ENDPOINT` and `VISION_AI_MODEL`. Model responses are strictly validated against Pydantic (`VisionProviderOutput`) before persistence or Kafka publication.

## Endpoints (`/api/v1/vision`, Kong JWT-protected)

- `POST /api/v1/vision/analyze` — analyze a confirmed media item by `mediaId` (resolves signed URL via `MediaQueryService` gRPC)
- `POST /api/v1/vision/compare` — compare two confirmed photographs (`sourceMediaId`, `targetMediaId`) for visual similarity
- `GET /api/v1/vision/analyses/{mediaId}` — retrieve stored analysis metadata
- `GET /api/v1/vision/analyses/by-destination/{destinationId}` — list analyses associated with a destination
- `GET /health`, `GET /docs`, `GET /openapi.json`

## Tests

```powershell
cd services\vision-ai-service
uv run pytest
```
