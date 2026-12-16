# Locator Delivery Partner App (Android / Kotlin / Jetpack Compose)

Kotlin Android module (`com.locator.delivery`) combining Phase 9 battery-aware location collection (`DeliveryLocationCoordinator`) with Phase 10 turn-by-turn navigation (`DeliveryNavigationViewModel`, Jetpack Compose screens, and Mapbox Navigation SDK abstraction).

## Modules

- **Location Collection (`com.locator.delivery.location`)**:
  - `LocationPermissionManager`, `FusedLocationStream`, `AndroidSensorDeadReckoningSource`, `AdaptiveSamplingPolicy`, `ObservationFilter`, `LocationBatchUploader`, `DeliveryLocationCoordinator`, `DeliveryTrackingForegroundService`.
- **Turn-by-Turn Navigation (`com.locator.delivery.navigation`)**:
  - `DeliveryNavigationApiClient`: Calls `/api/v1/deliveries`, `/api/v1/destinations/{id}`, `/api/v1/geospatial/buildings/{id}/details`, and `/api/v1/navigation/routes` (+ `/recalculate`).
  - `TurnByTurnNavigationEngine` & `LocatorTurnByTurnEngine` / `MapboxNavigationSdkAdapter`: Provider-independent off-route detection, ETA/distance progress, and arrival tracking.
  - `DeliveryNavigationViewModel` & `DeliveryNavigationScreens.kt`: Jetpack Compose flow across Assignment List, Entrance & Handover Selector (with verification badges), Route Preview & Alternative Selector, and Active Navigation (with Last-50m guidance card and delivery completion).

## Mapbox & Environment Setup

1. Ensure `ANDROID_HOME` points to your Android SDK (`compileSdk = 34`).
2. Populate root `.env` (or pass environment / Gradle properties):
   - `MAPBOX_DOWNLOADS_TOKEN` (`Downloads:Read` scope) — used automatically by `settings.gradle.kts` & `app/build.gradle.kts` to authenticate against `https://api.mapbox.com/downloads/v2/releases/maven` and pull `com.mapbox.navigationcore:android:3.5.0`.
   - `MAPBOX_ACCESS_TOKEN` — injected into `BuildConfig.MAPBOX_ACCESS_TOKEN` for Mapbox runtime SDK setup.
   - `NAVIGATION_PROVIDER=mock` (or `mapbox`) in `services/navigation-service`.
   - `LOCATOR_API_BASE_URL=http://10.0.2.2:8000/api/v1` for Android emulator host mapping to Kong Gateway.

## Verification

```powershell
cd apps\delivery-app
.\gradlew.bat testDebugUnitTest --max-workers=1 --no-daemon
```
