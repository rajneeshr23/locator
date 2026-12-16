package com.locator.delivery.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

data class PermissionState(
    val hasFineLocation: Boolean,
    val hasCoarseLocation: Boolean,
    val hasBackgroundLocation: Boolean,
    val hasForegroundServiceLocation: Boolean,
    val hasActivityRecognition: Boolean,
    val hasPostNotifications: Boolean
) {
    val canTrackForegroundDelivery: Boolean
        get() = (hasFineLocation || hasCoarseLocation) && hasForegroundServiceLocation

    val canTrackBackgroundDelivery: Boolean
        get() = canTrackForegroundDelivery && hasBackgroundLocation
}

class LocationPermissionManager(
    private val sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT },
    private val permissionChecker: (String) -> Boolean
) {
    constructor(context: Context) : this(
        sdkIntProvider = { Build.VERSION.SDK_INT },
        permissionChecker = { permission ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
    )

    fun evaluateState(): PermissionState {
        val sdk = sdkIntProvider()
        val hasFine = permissionChecker(Manifest.permission.ACCESS_FINE_LOCATION)
        val hasCoarse = permissionChecker(Manifest.permission.ACCESS_COARSE_LOCATION)
        val hasBg = if (sdk >= Build.VERSION_CODES.Q) {
            permissionChecker(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            true
        }
        val hasFgLocation = if (sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            permissionChecker(Manifest.permission.FOREGROUND_SERVICE_LOCATION)
        } else {
            true
        }
        val hasActivity = if (sdk >= Build.VERSION_CODES.Q) {
            permissionChecker(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            true
        }
        val hasNotifications = if (sdk >= Build.VERSION_CODES.TIRAMISU) {
            permissionChecker(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        return PermissionState(
            hasFineLocation = hasFine,
            hasCoarseLocation = hasCoarse,
            hasBackgroundLocation = hasBg,
            hasForegroundServiceLocation = hasFgLocation,
            hasActivityRecognition = hasActivity,
            hasPostNotifications = hasNotifications
        )
    }

    /**
     * Foreground runtime permissions must be granted before requesting ACCESS_BACKGROUND_LOCATION
     * (enforced by Android 11+ / API 30+).
     */
    fun foregroundPermissionsToRequest(): List<String> {
        val state = evaluateState()
        val sdk = sdkIntProvider()
        val needed = mutableListOf<String>()
        if (!state.hasFineLocation) {
            needed += Manifest.permission.ACCESS_FINE_LOCATION
        }
        if (!state.hasCoarseLocation) {
            needed += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (sdk >= Build.VERSION_CODES.Q && !state.hasActivityRecognition) {
            needed += Manifest.permission.ACTIVITY_RECOGNITION
        }
        if (sdk >= Build.VERSION_CODES.TIRAMISU && !state.hasPostNotifications) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        return needed
    }

    fun shouldRequestBackgroundLocation(activeDeliveryAssigned: Boolean): Boolean {
        if (!activeDeliveryAssigned) {
            return false
        }
        val sdk = sdkIntProvider()
        if (sdk < Build.VERSION_CODES.Q) {
            return false
        }
        val state = evaluateState()
        return (state.hasFineLocation || state.hasCoarseLocation) && !state.hasBackgroundLocation
    }
}
