# Locator Delivery Partner App (Android / Kotlin Location Collection)

Kotlin Android module (`com.locator.delivery`) implementing battery-aware location collection, runtime permission orchestration, poor-GPS filtering, short-window step/compass dead-reckoning hints, and batched uploads to `services/location-service`.

## Features

- **`LocationPermissionManager`**: Handles `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, Android 13 `POST_NOTIFICATIONS`, Android 14 `FOREGROUND_SERVICE_LOCATION`, and sequenced Android 10+ `ACCESS_BACKGROUND_LOCATION` rules.
- **`FusedLocationStream` & `AndroidSensorDeadReckoningSource`**: Uses `FusedLocationProviderClient` + `TYPE_STEP_DETECTOR` / `TYPE_LINEAR_ACCELERATION` + `TYPE_ROTATION_VECTOR` over Kotlin Coroutines `Flow`.
- **`ObservationFilter` & `AdaptiveSamplingPolicy`**: Rejects stale, future-skewed, or unusable coordinates, flags degraded GPS accuracy, and adapts sampling intervals/batching to battery state and movement velocity (`STATIONARY`, `WALKING`, `DRIVING`).
- **`LocationBatchUploader`**: Uploads batches to `POST /api/v1/locations/updates` with RS256 Bearer JWT and `X-Correlation-Id`.

## Prerequisites & Verification

Ensure `ANDROID_HOME` points to your Android SDK (e.g. `C:\Users\rajne\AppData\Local\Android\Sdk`) with Android API 34 platform installed.

```powershell
cd apps\delivery-app
.\gradlew.bat testDebugUnitTest --no-daemon
```
