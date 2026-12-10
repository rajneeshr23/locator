# Locator Development Guide

This guide covers setting up and running the **Locator** local development environment.

## Prerequisites

- **Java:** JDK 21 LTS (Temurin or Corretto) with `JAVA_HOME` configured
- **Gradle:** Uses the included Gradle Wrapper (`./gradlew` / `.\gradlew.bat`, Gradle `8.10.2`)
- **Python:** Python 3.11+ managed via `uv` (`uv python list`)
- **Node.js:** Node 20+ LTS with `pnpm`
- **Docker:** Docker Desktop / Docker Compose v2
- **Mobile (Phase 5+):** Android Studio with Android SDK 34+ (`ANDROID_HOME` configured)

## 1. Configure Environment Variables

Copy the environment template and adjust values if needed:

```bash
cp .env.example .env
```

> **Security:** `.env` is gitignored. Never commit `.env` or real secrets.

## 2. Start Core Infrastructure

Start PostgreSQL/PostGIS, Redis, Kafka (KRaft), MinIO, and Kong Gateway:

```bash
docker compose up -d
```

Verify all infrastructure services report `healthy` (and `locator-minio-init` exited `0`):

```powershell
# Windows PowerShell
.\scripts\dev\verify-infra.ps1
```

```bash
# Linux / macOS / WSL
./scripts/dev/verify-infra.sh
```

## 3. Verify Gradle Build Tooling

```powershell
# Windows
.\gradlew.bat --version
.\gradlew.bat tasks
```

```bash
# Linux / macOS / WSL
./gradlew --version
./gradlew tasks
```

Root `gradle.properties` sets `-Xmx512m` for Gradle and test JVMs, and `.env.example` sets `JAVA_TOOL_OPTIONS=-Xms128m -Xmx512m` so local Java services stay within 8 GB host memory constraints.

## 4. Infrastructure Endpoints

- **Kong Proxy:** `http://localhost:8000`
- **Kong Admin API (localhost only):** `http://localhost:8001`
- **MinIO S3 API:** `http://localhost:9000`
- **MinIO Console:** `http://localhost:9001`
- **PostgreSQL / PostGIS:** `localhost:5432`
- **Redis:** `localhost:6379`
- **Kafka Bootstrap (host):** `localhost:9092`

## 5. Stopping the Environment

```bash
# Stop containers while preserving database, Kafka, Redis, and MinIO volumes
docker compose down

# Stop containers and remove all persistent local data
docker compose down -v
```
