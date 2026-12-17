# Locator — AI-Powered Last-Mile Navigation Platform

> **Navigate to the correct physical handover point, not merely to the address coordinate.**

Locator is a microservices-based last-mile navigation and location intelligence platform built for dense urban environments (apartment complexes, commercial campuses, malls, hospitals, and railway stations). It combines building/entrance-level geospatial mapping, customer reference photos, Vision AI signboard extraction, sensor-assisted location estimation, offline Room + Mapbox navigation, multilingual delivery messaging, and moderated community feedback.

---

## Architecture & Repository Layout

```text
locator/
├── .cursorrules                # Workspace engineering and architecture rules
├── .env.example                # Environment variable template (never commit .env secrets)
├── docker-compose.yml          # Core infra (default) + full-stack `services` profile
├── docs/
│   ├── ARCHITECTURE.md         # Full specification, domain models, and architecture notes
│   ├── development.md          # Setup, startup, testing, and E2E verification guide
│   └── infrastructure.md       # PostgreSQL, Redis, Kafka KRaft, MinIO, Kong details
├── apps/
│   ├── customer-app/           # React Native + TypeScript + Mapbox + TanStack Query (pnpm)
│   ├── delivery-app/           # Android Kotlin + Jetpack Compose + Room + WorkManager
│   └── admin-dashboard/        # React + TypeScript + Vite + TanStack Query (pnpm)
├── services/
│   ├── identity-service/       # Port 8081 — RS256 JWT auth, registration, RBAC (Java 21)
│   ├── destination-service/    # Port 8082 — Customer destinations & unit details (Java 21)
│   ├── delivery-service/       # Port 8083 — Simulated deliveries & status flow (Java 21)
│   ├── geospatial-service/     # Port 8084 / gRPC 9084 — PostGIS buildings/entrances/handover (Java 21)
│   ├── media-service/          # Port 8085 / gRPC 9085 — Presigned MinIO S3 uploads & magic-byte checks (Java 21)
│   ├── vision-ai-service/      # Port 8086 — OpenCV/OCR/VLM photo analysis (Python 3.12 + FastAPI)
│   ├── location-service/       # Port 8087 — Kalman/map-snap/dead-reckoning live telemetry (Java 21)
│   ├── navigation-service/     # Port 8088 — Provider-abstracted routing & Mapbox/mock adapters (Java 21)
│   ├── handover-service/       # Port 8089 — Transparent handover point recommendation engine (Java 21)
│   ├── communication-service/  # Port 8090 — Multilingual delivery chat & WebSocket STOMP (Java 21)
│   ├── translation-ai-service/ # Port 8091 / gRPC 9091 — Entity-preserving Indian translation & speech (Python 3.12)
│   └── feedback-service/       # Port 8092 — Anti-spam reports, admin review, immutable audit log (Java 21)
├── shared/
│   ├── api-contracts/          # Shared OpenAPI 3.1 specifications
│   ├── event-schemas/          # Versioned JSON Schema Kafka event contracts
│   ├── protobuf/               # Internal gRPC service definitions
│   ├── common-java/            # Shared DTOs, RS256 security autoconfig, CorrelationId filter
│   └── common-python/          # Shared Pydantic models, error handlers, correlation middleware
├── infrastructure/
│   ├── kong/kong.yml           # DB-less Kong 3.8 declarative routes, RS256 JWT, CORS, rate limiting
│   ├── postgres/               # Per-service isolated PostgreSQL + PostGIS database provisioning
│   └── docker/                 # Host WSL2/Docker resource templates
└── scripts/
    ├── dev/                    # RS256 JWT key generation & infra verification scripts
    └── testing/                # Cross-service Kong Gateway E2E verification script
```

---

## Locked Architectural Decisions

1. **Database-per-Service Ownership:** Every microservice owns its dedicated PostgreSQL database (`locator_*`) and Flyway migrations; cross-service integration happens only via Kong/internal APIs, gRPC, or Transactional Outbox Kafka events.
2. **RS256 Asymmetric JWTs at Gateway & Services:** `identity-service` signs tokens with RS256; Kong Gateway (`infrastructure/kong/kong.yml`) enforces JWT verification, CORS, correlation IDs (`X-Correlation-Id`), and rate limiting, while each service also verifies JWT claims independently.
3. **Replaceable AI & Map Providers:** `VISION_AI_PROVIDER=mock`, `TRANSLATION_AI_PROVIDER=mock`, and `NAVIGATION_PROVIDER=mock` run deterministically offline without paid external keys.
4. **8 GB Host Resource Limits:** Gradle/JVM memory caps (`-Xmx512m` max heap, `maxParallelForks = 1`, `--max-workers=1`) and Compose container limits keep local builds and Testcontainers stable.

---

## Quick Start

1. **Configure Environment & RS256 Keys:**
   ```powershell
   Copy-Item .env.example .env
   .\scripts\dev\generate-jwt-keys.ps1
   ```
2. **Start Core Infrastructure (lightweight default profile):**
   ```powershell
   docker compose up -d
   .\scripts\dev\verify-infra.ps1
   ```
3. **Optional — Start Full Microservice Stack & Admin Dashboard via Docker Compose:**
   ```powershell
   docker compose --profile services up -d --build
   ```
4. **Run End-to-End Cross-Service Verification (against running services + Kong):**
   ```powershell
   .\scripts\testing\verify-full-locator-flow.ps1
   ```

See [docs/development.md](docs/development.md) for per-service run commands, mobile app setup (`customer-app`, `delivery-app`, `admin-dashboard`), and test commands.
