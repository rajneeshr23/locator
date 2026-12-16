# Locator Media Service

Handles presigned MinIO/S3 uploads, uploaded binary verification (JPEG/PNG/WebP magic-byte inspection, max 10 MB limit, EXIF metadata removal, thumbnail generation, SHA-256 checksums), signed read URLs, internal gRPC `MediaQueryService`, and reliable `ReferenceImageUploaded` event publication via PostgreSQL Transactional Outbox + Kafka.

## Configuration

- HTTP port: `8085` (`MEDIA_SERVICE_PORT`)
- Internal gRPC port: `9085` (`MEDIA_GRPC_PORT`)
- Database: PostgreSQL `locator_media` (`MEDIA_DB_*`)
- Object Storage: MinIO/S3 (`MINIO_ENDPOINT`, `MINIO_PUBLIC_ENDPOINT`, `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD`, `MINIO_MEDIA_BUCKET`, `MINIO_REGION`)
- Security: RS256 JWT (`JWT_ISSUER`, `JWT_PUBLIC_KEY_PEM`, `JWT_JWKS_URI`)

## Endpoints (`/api/v1/media`)

- `POST /api/v1/media/upload-url` — generate presigned PUT URL (`ENTRANCE`, `LANDMARK`, `HANDOVER_POINT`, `DELIVERY_PROOF`)
- `POST /api/v1/media/{mediaId}/confirm` (and `/complete`) — verify uploaded bytes, sanitize EXIF, generate thumbnail, publish `ReferenceImageUploaded`
- `GET /api/v1/media/{mediaId}/url` — generate fresh presigned GET URLs
- `GET /api/v1/media/{mediaId}` — retrieve metadata and signed read URLs
- `GET /api/v1/media/by-destination/{destinationId}` — list confirmed reference images for a destination
- `DELETE /api/v1/media/{mediaId}` — delete media metadata and object storage assets
- `/actuator/health`, `/v3/api-docs`, `/swagger-ui.html`

## Run & Test

```powershell
.\gradlew.bat :services:media-service:bootRun --no-daemon
.\gradlew.bat :services:media-service:test --max-workers=1 --no-daemon
```
