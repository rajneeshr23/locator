# Locator Geospatial Service

PostGIS-backed geospatial domain service managing `Building`, `Entrance`, `HandoverPoint`, `Landmark`, `AccessPath`, and `LocationVerification` records on `locator_geospatial`.

## Endpoints
- **REST (`/api/v1/geospatial/**` on port `8084`):**
  - `POST/PUT/GET /api/v1/geospatial/buildings`
  - `GET /api/v1/geospatial/buildings/{id}/details`
  - `POST/PUT /api/v1/geospatial/entrances`, `GET /api/v1/geospatial/entrances/nearby`
  - `POST/PUT /api/v1/geospatial/handover-points`, `GET /api/v1/geospatial/handover-points/nearby`
  - `POST/GET /api/v1/geospatial/landmarks`, `POST/GET /api/v1/geospatial/access-paths`
  - `POST /api/v1/geospatial/geofence/check`
  - `PATCH /api/v1/geospatial/verifications` (`ADMIN` role)
- **Internal gRPC (port `9084`):** `GeospatialQueryService` (`shared/protobuf/locator/geospatial/v1/geospatial_service.proto`)

## Seed Data (`V2__seed_sample_locations.sql`)
- `Green Residency` (Apartment Complex: 3 entrances, 3 handover points, 1 landmark, 1 access path)
- `Majestic Central Railway Station` (Railway Station: 3 entrances, 2 handover points, 2 landmarks, 2 access paths)

## Run & Test
```powershell
.\gradlew.bat :services:geospatial-service:test --no-daemon
.\gradlew.bat :services:geospatial-service:bootRun
```
