# Locator — AI-Powered Last-Mile Navigation Platform

> **Navigate to the correct physical handover point, not merely to the address coordinate.**

Locator is a microservices-based navigation and location intelligence platform built for dense urban environments (apartment societies, commercial complexes, malls, hospitals, and railway stations). It bridges the gap between reaching an address on a map and reaching the exact physical entrance or handover point using building/entrance-level geospatial mapping, customer reference photos, Vision AI signboard extraction, sensor-assisted location estimation, offline navigation, and multilingual communication.

---

## Locked Architectural Decisions

1. **Build System:** **Gradle (Kotlin DSL — `build.gradle.kts`)** with centralized dependency version catalogs (`gradle/libs.versions.toml`) across all Java 21 Spring Boot services and the Kotlin Android Delivery Partner app.
2. **API Gateway Mode:** **Kong Gateway in DB-less declarative mode** (`infrastructure/kong/kong.yml`), version-controlled in Git for reproducible local and CI environments.
3. **Event Streaming:** **Apache Kafka in KRaft mode** (no ZooKeeper dependency) for lower local resource overhead.
4. **Database Ownership:** Strict database-per-service isolation. Services communicate asynchronously via versioned Kafka events or synchronously via authenticated REST/gRPC APIs—never via cross-service SQL queries.
5. **AI & Provider Replaceability:** All Vision AI, Translation AI, and Map/Navigation SDK integrations sit behind clean provider interfaces with mock adapters available for local development without paid API keys.

---

## Repository Structure

```text
locator/
├── .cursorrules                # Automated AI agent architectural & coding guardrails
├── .env.example                # Environment variable template (never commit real secrets)
├── docker-compose.yml          # Local infrastructure (PostGIS, Redis, Kafka KRaft, MinIO, Kong)
├── docs/
│   └── ARCHITECTURE.md         # Full system specification, data models, and sequential prompts
├── apps/
│   ├── customer-app/           # React Native + TypeScript + Mapbox + TanStack Query
│   ├── delivery-app/           # Kotlin + Jetpack Compose + Room + Mapbox Navigation SDK
│   └── admin-dashboard/        # Next.js + TypeScript + Tailwind CSS + Mapbox GL JS
├── services/
│   ├── api-gateway/            # Kong Gateway configuration & plugins
│   ├── identity-service/       # Java 21 + Spring Boot + Spring Security + JWT
│   ├── destination-service/    # Java 21 + Spring Boot + PostgreSQL
│   ├── delivery-service/       # Java 21 + Spring Boot + PostgreSQL + Kafka
│   ├── location-service/       # Java 21 + Spring Boot + Redis + Kafka
│   ├── geospatial-service/     # Java 21 + Spring Boot + PostgreSQL/PostGIS
│   ├── navigation-service/     # Java 21 + Spring Boot (Provider abstraction)
│   ├── media-service/          # Java 21 + Spring Boot + S3/MinIO signed URLs
│   ├── vision-ai-service/      # Python + FastAPI + OpenCV + OCR + VLM adapter
│   ├── handover-service/       # Java 21 + Spring Boot + PostGIS rule-based scoring
│   ├── communication-service/  # Java 21 + Spring Boot + WebSocket + PostgreSQL
│   ├── translation-ai-service/ # Python + FastAPI + Provider-independent translation
│   ├── feedback-service/       # Java 21 + Spring Boot + PostgreSQL + Kafka
│   └── analytics-service/      # Python + ClickHouse + Kafka consumers
├── shared/
│   ├── event-schemas/          # Versioned JSON/Avro Kafka event contracts
│   ├── api-contracts/          # Shared OpenAPI 3.1 specifications
│   ├── protobuf/               # Internal gRPC service definitions
│   ├── common-java/            # Reusable DTOs, error handlers, correlation ID filters
│   └── common-python/          # Reusable Pydantic schemas, Kafka consumer wrappers
├── infrastructure/             # Docker, Kong, Kafka, Postgres, MinIO, Monitoring, Terraform, K8s
└── scripts/                    # Local dev, DB seeding, and E2E testing utilities
```

---

## Prerequisites

- **Java:** JDK 21 LTS (Temurin or Corretto)
- **Build Tool:** Gradle 8.10+ (via `./gradlew` wrapper)
- **Python:** Python 3.11+ with `uv` or `poetry`
- **Node.js:** Node 20 LTS + `pnpm`
- **Containers:** Docker & Docker Compose v2
- **Mobile:** Android Studio (Ladybug or newer) with Android SDK 34+

---

## Quick Start (Local Development)

1. **Configure Environment:**
   ```bash
   cp .env.example .env
   ```
2. **Start Core Infrastructure (PostGIS, Redis, Kafka KRaft, MinIO, Kong):**
   ```bash
   docker compose up -d
   ```
3. **Verify Service Health:**
   ```bash
   docker compose ps
   ```

---

## Development Workflow

This project is built incrementally following the 18-step sequential prompt guide in `docs/ARCHITECTURE.md`:

- **Phase 0–1:** Monorepo foundation, Docker Compose infrastructure, shared OpenAPI/Protobuf/Kafka contracts.
- **Phase 2–4:** Identity, Destination, Delivery, Customer App, and PostGIS Geospatial Service.
- **Phase 5–7:** Media Service (MinIO), Vision AI Service (with mock provider), Location Service, and Sensor Fusion.
- **Phase 8–10:** Delivery Android App Navigation, Dynamic Handover Recommendations, and Offline Room/Mapbox caching.
- **Phase 11–14:** Multilingual Communication & Translation AI, Feedback moderation, Admin Dashboard, ClickHouse Analytics, and E2E verification.