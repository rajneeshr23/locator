package com.locator.delivery.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class RawGpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val speedMps: Double?,
    val bearingDegrees: Double?,
    val source: LocationSource,
    val recordedAtEpochMs: Long
)

interface LocationStreamSource {
    fun observeFixes(config: SamplingConfig): Flow<RawGpsFix>
}

class FusedLocationStream(
    private val client: FusedLocationProviderClient
) : LocationStreamSource {

    constructor(context: Context) : this(LocationServices.getFusedLocationProviderClient(context))

    @SuppressLint("MissingPermission")
    override fun observeFixes(config: SamplingConfig): Flow<RawGpsFix> = callbackFlow {
        val gmsPriority = when (config.priority) {
            LocationPriority.HIGH_ACCURACY -> Priority.PRIORITY_HIGH_ACCURACY
            LocationPriority.BALANCED_POWER -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            LocationPriority.LOW_POWER -> Priority.PRIORITY_LOW_POWER
        }

        val request = LocationRequest.Builder(gmsPriority, config.intervalMs)
            .setMinUpdateDistanceMeters(config.minUpdateDistanceMeters)
            .setMaxUpdateDelayMillis(config.maxBatchAgeMs)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    trySend(
                        RawGpsFix(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            accuracyMeters = if (location.hasAccuracy()) location.accuracy.toDouble() else 50.0,
                            speedMps = if (location.hasSpeed()) location.speed.toDouble() else null,
                            bearingDegrees = if (location.hasBearing()) location.bearing.toDouble() else null,
                            source = LocationSource.FUSED,
                            recordedAtEpochMs = location.time
                        )
                    )
                }
            }
        }

        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { error -> close(error) }

        awaitClose {
            client.removeLocationUpdates(callback)
        }
    }
}
