# Locator Development & Verification Guide

This guide covers configuring, running, and testing all 12 Locator microservices, Kong Gateway, and the 3 client applications (`customer-app`, `delivery-app`, `admin-dashboard`).

## Prerequisites

- **Java:** JDK 21 LTS (`JAVA_HOME` configured)
- **Gradle:** Wrapper included (`.\gradlew.bat` / `./gradlew`)
- **Python:** Python 3.12 managed via `uv`
- **Node.js & pnpm:** Node 20+ LTS with `pnpm` installed globally
- **Docker:** Docker Desktop / Compose v2 (`docker compose`)
- **Android (Mobile):** Android Studio with Android SDK `compileSdk = 34` (`ANDROID_HOME` configured)

---

## 1. Environment & RS256 Key Setup

```powershell
Copy-Item .env.example .env
.\scripts\dev\generate-jwt-keys.ps1
```

Key environment flags in `.env.example`:
- **Database Credentials:** `IDENTITY_DB_*` through `FEEDBACK_DB_*` (provisioned by `infrastructure/postgres/01-init-databases.sh`).
- **Mock vs Live Providers:**
  - `VISION_AI_PROVIDER=mock` (set `openai` + `VISION_AI_API_KEY` for live vision API)
  - `TRANSLATION_AI_PROVIDER=mock` (set `openai` + `TRANSLATION_AI_API_KEY` + `SUPPORTED_LANGUAGES=en,hi,ta,te,kn,mr`)
  - `NAVIGATION_PROVIDER=mock` (set `mapbox` + `MAPBOX_ACCESS_TOKEN` for live Mapbox Directions)
- **Mobile & Admin URLs:**
  - Android emulator Kong URL: `LOCATOR_API_BASE_URL=http://10.0.2.2:8000/api/v1`
  - Admin Dashboard Kong URL: `VITE_LOCATOR_API_BASE_URL=http://localhost:8000/api/v1`
- **8 GB Host RAM Guardrails:** Root `gradle.properties` and `.env.example` enforce `-Xmx512m` and sequential Testcontainers execution (`maxParallelForks = 1`, `--max-workers=1`).

---

## 2. Starting Infrastructure vs. Full Stack

**Core Infrastructure only (recommended on 8 GB RAM hosts while running services from IDE/CLI):**
```powershell
docker compose up -d
.\scripts\dev\verify-infra.ps1
```

**Full Microservice Stack + Admin Dashboard (`services` profile):**
```powershell
docker compose --profile services up -d --build
```

**Validate Kong Declarative Config (`infrastructure/kong/kong.yml`):**
```powershell
docker run --rm -e KONG_DATABASE=off -v "${PWD}/infrastructure/kong:/kong/declarative:ro" kong:3.8.0 kong config parse /kong/declarative/kong.yml
```

---

## 3. Running & Testing Backend Services

### Java 21 Services (Sequential `--max-workers=1` for Testcontainers)
```powershell
.\gradlew.bat :shared:common-java:test :shared:protobuf:test --max-workers=1 --no-daemon
.\gradlew.bat :services:identity-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:destination-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:delivery-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:geospatial-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:media-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:location-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:navigation-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:handover-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:communication-service:test --max-workers=1 --no-daemon
.\gradlew.bat :services:feedback-service:test --max-workers=1 --no-daemon
```

> **Note for Docker Desktop 29+ with Testcontainers 1.20.x:** Test resource properties include `api.version=1.44` (`docker-java.properties`) when connecting to newer Docker engines.

### Python 3.12 AI Services (`uv`)
```powershell
cd shared\common-python; uv sync --dev; uv run pytest
cd ..\..\services\vision-ai-service; uv sync --dev; uv run pytest -v
cd ..\translation-ai-service; uv sync --dev; uv run pytest -v
```

---

## 4. Client Applications

- **Customer App (`apps/customer-app/`):**
  ```powershell
  cd apps\customer-app
  pnpm install
  pnpm typecheck
  pnpm test
  ```
- **Delivery Partner Android App (`apps/delivery-app/`):**
  ```powershell
  cd apps\delivery-app
  .\gradlew.bat testDebugUnitTest --max-workers=1 --no-daemon
  ```
- **Admin Dashboard (`apps/admin-dashboard/`):**
  ```powershell
  cd apps\admin-dashboard
  pnpm install
  pnpm typecheck
  pnpm test
  pnpm build
  pnpm dev   # http://localhost:5173
  ```

---

## 5. End-to-End Verification Script

With Kong + all backend services running (either via `docker compose --profile services up -d` or local processes), run the full 6-stage Kong E2E verification flow:

```powershell
.\scripts\testing\verify-full-locator-flow.ps1
```
