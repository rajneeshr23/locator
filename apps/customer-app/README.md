# Locator Customer App (`@locator/customer-app`)

React Native + TypeScript mobile application for customers to register/sign in, search mapped buildings, pin exact coordinates, select building entrances and handover points, stage reference photographs, and save destinations via Kong Gateway.

## Architecture & Real Backend Integration

- **Gateway Base URL:** Defaults to `http://10.0.2.2:8000/api/v1` on Android emulator and `http://localhost:8000/api/v1` on iOS/local (`LOCATOR_API_BASE_URL` override in `.env`).
- **Identity Service:** `/auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/users/me`.
- **Geospatial Service:** `/geospatial/buildings`, `/geospatial/buildings/{id}/entrances`, `/geospatial/buildings/{id}/handover-points`, `/geospatial/entrances/nearby`, `/geospatial/handover-points/nearby`, `/geospatial/geofence/check`.
- **Destination Service:** `/destinations`, `/destinations/{id}`, `/destinations/{id}/entrances`.
- **Media Service (Phase 7 ready):** `PhotoUploadScreen` captures/selects and validates local images (`JPEG/PNG/WebP <= 10 MB`), displays a preview, and stages metadata via `mediaContract.ts` without faking upload responses or running client-side Vision AI.

## Prerequisites & Setup

1. Ensure backend infrastructure and services are running (`docker compose up -d` + `identity-service`, `destination-service`, `geospatial-service`).
2. Copy environment template:
   ```powershell
   Copy-Item .env.example .env
   ```
3. Install dependencies with `pnpm`:
   ```powershell
   pnpm install
   ```
4. For native Android builds with `@rnmapbox/maps`, configure `MAPBOX_ACCESS_TOKEN` in `.env` and `MAPBOX_DOWNLOADS_TOKEN` in `~/.gradle/gradle.properties` (per Mapbox Android SDK docs).

## Commands

```powershell
# TypeScript type check
pnpm typecheck

# Run Jest unit & component tests
pnpm test

# Start Metro bundler
pnpm start

# Build and run on Android emulator (requires native android/ project & Mapbox downloads token)
pnpm android
```
