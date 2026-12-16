package com.locator.delivery.location

import android.Manifest
import android.os.Build
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationPermissionManagerTest {

    @Test
    fun `foreground tracking requires location and foreground service permission on API 34+`() {
        val granted = mutableSetOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val manager = LocationPermissionManager(
            sdkIntProvider = { Build.VERSION_CODES.UPSIDE_DOWN_CAKE },
            permissionChecker = { it in granted }
        )

        val withoutFgs = manager.evaluateState()
        assertFalse(withoutFgs.canTrackForegroundDelivery)
        assertTrue(manager.shouldRequestBackgroundLocation(activeDeliveryAssigned = true))

        granted += Manifest.permission.FOREGROUND_SERVICE_LOCATION
        granted += Manifest.permission.POST_NOTIFICATIONS
        granted += Manifest.permission.ACTIVITY_RECOGNITION

        val withFgs = manager.evaluateState()
        assertTrue(withFgs.canTrackForegroundDelivery)
        assertFalse(withFgs.canTrackBackgroundDelivery)
        assertTrue(manager.foregroundPermissionsToRequest().isEmpty())
        assertTrue(manager.shouldRequestBackgroundLocation(activeDeliveryAssigned = true))
        assertFalse(manager.shouldRequestBackgroundLocation(activeDeliveryAssigned = false))

        granted += Manifest.permission.ACCESS_BACKGROUND_LOCATION
        assertTrue(manager.evaluateState().canTrackBackgroundDelivery)
        assertFalse(manager.shouldRequestBackgroundLocation(activeDeliveryAssigned = true))
    }

    @Test
    fun `never requests background location before foreground location is granted`() {
        val manager = LocationPermissionManager(
            sdkIntProvider = { Build.VERSION_CODES.TIRAMISU },
            permissionChecker = { false }
        )

        val foregroundRequests = manager.foregroundPermissionsToRequest()
        assertTrue(foregroundRequests.contains(Manifest.permission.ACCESS_FINE_LOCATION))
        assertFalse(foregroundRequests.contains(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        assertFalse(manager.shouldRequestBackgroundLocation(activeDeliveryAssigned = true))
    }
}
