# Locator Infrastructure Guide

This document describes the local Docker Compose infrastructure stack (`docker-compose.yml`) and resource tuning for Phase 0–1.

## Services & Ports

| Service | Image (Pinned) | Container Name | Host Ports | Memory Limit | Purpose |
| --- | --- | --- | --- | --- | --- |
| PostgreSQL + PostGIS | `postgis/postgis:16-3.4-alpine` | `locator-postgres` | `5432` | `512m` | Isolated per-service databases + PostGIS spatial extensions |
| Redis | `redis:7.4.2-alpine` | `locator-redis` | `6379` | `128m` | Live rider location cache (`96mb` `maxmemory`, `allkeys-lru`) |
| Apache Kafka (KRaft) | `apache/kafka:3.8.1` | `locator-kafka` | `9092` (host) / `29092` (internal) | `768m` (`-Xmx512M -Xms256M`) | Event streaming without ZooKeeper |
| MinIO | `cgr.dev/chainguard/minio@sha256:f0c756e...` | `locator-minio` | `9000` (S3 API), `9001` (Console) | `256m` | Local S3-compatible private object storage (distroless) |
| MinIO Init | `cgr.dev/chainguard/minio-client@sha256:0d6058d...` | `locator-minio-init` | — | `64m` | One-shot job creating private `locator-media` bucket |
| Kong Gateway | `kong:3.8.0` | `locator-kong` | `8000` (Proxy), `127.0.0.1:8001` (Admin) | `512m` | DB-less declarative API gateway |

## Networking & Persistence

- **Bridge Network:** `locator-net` connects all containers by service name (`postgres`, `redis`, `kafka`, `minio`, `kong`).
- **Kong Host Access:** `kong` maps `host.docker.internal:host-gateway` so host-run Spring Boot/FastAPI services can be routed through the gateway during local development.
- **Persistent Volumes:**
  - `locator_postgres_data` -> `/var/lib/postgresql/data`
  - `locator_redis_data` -> `/data`
  - `locator_kafka_data` -> `/var/lib/kafka/data`
  - `locator_minio_data` -> `/data`

## Database Isolation

On first container initialization, `infrastructure/postgres/01-init-databases.sh` creates one database and dedicated role per relational service:

- `locator_identity` (`identity_user`)
- `locator_destination` (`destination_user`)
- `locator_delivery` (`delivery_user`)
- `locator_geospatial` (`geospatial_user`, **PostGIS enabled**)
- `locator_location` (`location_user`)
- `locator_media` (`media_user`)
- `locator_handover` (`handover_user`, **PostGIS enabled**)
- `locator_communication` (`communication_user`)
- `locator_feedback` (`feedback_user`)

Passwords are read exclusively from `.env` at container startup.

## 8 GB Host RAM Tuning (Windows / WSL2)

To prevent OOM errors on 8 GB RAM Windows hosts running Docker Desktop with WSL2, copy [infrastructure/docker/wslconfig.example](../infrastructure/docker/wslconfig.example) to `%USERPROFILE%\.wslconfig` and restart WSL (`wsl --shutdown`) before starting Docker Desktop:

```ini
[wsl2]
memory=3500MB
swap=6GB
processors=2
localhostForwarding=true
```

## Operations

- **Validate Compose config:** `docker compose config`
- **Start stack:** `docker compose up -d`
- **Check status & health:** `docker compose ps`
- **Tail logs:** `docker compose logs -f <service>`
- **Stop stack (keep data):** `docker compose down`
- **Stop stack & wipe volumes:** `docker compose down -v`
