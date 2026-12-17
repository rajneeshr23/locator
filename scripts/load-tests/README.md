# Locator k6 Load Tests

Lightweight `k6` load tests targeting Locator's four hottest backend write/compute paths through Kong Gateway (`http://localhost:8000/api/v1`):

1. `location-ingestion.js` — `POST /api/v1/locations/updates`
2. `handover-recommendations.js` — `POST /api/v1/handover/recommendations`
3. `navigation-routes.js` — `POST /api/v1/navigation/routes`
4. `media-upload-url.js` — `POST /api/v1/media/upload-url`

## Running Safely on an 8 GB RAM Host

Keep defaults conservative (`VUS=4..5`, `DURATION=30s`) and run one script at a time so local PostgreSQL, Redis, Kafka, and MinIO stay well within WSL2 memory limits.

```powershell
# 1. Obtain a partner/customer JWT from identity-service (via Kong)
$auth = Invoke-RestMethod -Method Post -Uri "http://localhost:8000/api/v1/auth/login" `
  -ContentType "application/json" `
  -Body '{"email":"partner@locator.dev","password":"LocatorPass!2026"}'

$env:PARTNER_JWT = $auth.accessToken
$env:CUSTOMER_JWT = $auth.accessToken
$env:ACCESS_JWT = $auth.accessToken

# 2. Run load tests individually
k6 run scripts/load-tests/location-ingestion.js
k6 run scripts/load-tests/handover-recommendations.js
k6 run scripts/load-tests/navigation-routes.js
k6 run scripts/load-tests/media-upload-url.js
```

Note: `kong.yml` enforces a local development rate limit of `600` requests/minute by default; adjust or keep `VUS` + `sleep(0.5)` below `600 rpm` unless benchmarking with higher gateway limits.
