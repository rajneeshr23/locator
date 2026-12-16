# Locator Translation AI Service

Python 3.12 FastAPI + internal gRPC (`TranslationService`) microservice providing entity-preserving translation across Indian languages (`en`, `hi`, `ta`, `te`, `kn`, `mr`), localized delivery templates, and in-memory speech-to-text / speech-translate / text-to-speech with structured text fallback.

## Features
- **REST Endpoints (`/api/v1/translations`, RS256 JWT protected)**:
  - `POST /api/v1/translations/detect`
  - `POST /api/v1/translations/text`
  - `POST /api/v1/translations/speech-to-text`
  - `POST /api/v1/translations/speech-translate`
  - `POST /api/v1/translations/text-to-speech`
  - `GET /api/v1/translations/templates`
  - `GET /health` & `/docs` (OpenAPI)
- **Internal gRPC**: `locator.translation.v1.TranslationService/TranslateText` on port `9091` (`TRANSLATION_GRPC_PORT`).
- **EntityPreserver**: Masks and restores gate numbers (`Gate 3`), tower names (`Tower B`), flat numbers (`Flat 402`), numeric instructions (`50m`, `OTP 4821`), and multi-word landmarks/addresses (`Green Residency`, `Majestic Central`).
- **In-Memory Voice Processing**: Never writes raw audio files to disk or stores audio in databases; emits `textFallbackRequired: true` cleanly when speech translation is unavailable or times out.

## Configuration
- `TRANSLATION_AI_PROVIDER=mock` (default offline deterministic adapter) or `openai` / `http` with `TRANSLATION_AI_API_KEY`.
- `SUPPORTED_LANGUAGES=en,hi,ta,te,kn,mr`
- `TRANSLATION_SERVICE_PORT=8091`, `TRANSLATION_GRPC_PORT=9091`

## Local Run & Tests
```powershell
cd services\translation-ai-service
uv sync --dev
uv run uvicorn translation_ai.main:create_app --factory --host 0.0.0.0 --port 8091
uv run pytest
```
