# Locator Identity Service

Authentication, RS256 JWT issuance, refresh token rotation, and role-based user profile service (`CUSTOMER`, `DELIVERY_PARTNER`, `ADMIN`).

## Endpoints
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/logout` (Bearer JWT)
- `GET /api/v1/users/me` (Bearer JWT)
- `PATCH /api/v1/users/me` (Bearer JWT)
- `GET /api/v1/admin/users` (`ADMIN` role)
- `PATCH /api/v1/admin/users/{id}/role` (`ADMIN` role)
- `GET /.well-known/jwks.json`
- `GET /actuator/health`
- `GET /swagger-ui.html`, `GET /v3/api-docs`

## Local Setup & Commands

1. Ensure PostgreSQL infrastructure is running (`docker compose up -d`).
2. Generate local dev RS256 keys (populates `.env` and `infrastructure/kong/kong.yml`):
   ```powershell
   .\scripts\dev\generate-jwt-keys.ps1
   ```
3. Run unit & Testcontainers integration tests:
   ```powershell
   .\gradlew.bat :services:identity-service:test --no-daemon
   ```
4. Run service locally (loads `.env` environment variables):
   ```powershell
   .\gradlew.bat :services:identity-service:bootRun
   ```
