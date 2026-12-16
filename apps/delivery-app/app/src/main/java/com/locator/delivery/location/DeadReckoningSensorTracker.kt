package com.locator.delivery.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

interface DeadReckoningSensorSource {
    fun observeCues(): Flow<DeadReckoningCue>
}

/**
 * Streams short-term dead-reckoning motion hints from Android step detector / linear acceleration
 * and rotation vector (compass azimuth) sensors. Intended only for short GPS dropouts near entrances.
 */
class AndroidSensorDeadReckoningSource(
    context: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : DeadReckoningSensorSource {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    override fun observeCues(): Flow<DeadReckoningCue> = callbackFlow {
        val stepDetector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        var latestHeadingDegrees: Double? = null
        var lastPeakTimeMs = 0L
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientation)
                        val azimuthRad = orientation[0].toDouble()
                        val degrees = (Math.toDegrees(azimuthRad) + 360.0) % 360.0
                        latestHeadingDegrees = degrees
                    }
                    Sensor.TYPE_STEP_DETECTOR -> {
                        trySend(
                            DeadReckoningCue(
                                stepCountDelta = 1,
                                headingDegrees = latestHeadingDegrees,
                                estimatedSpeedMps = 1.25,
                                recordedAtEpochMs = clockMs()
                            )
                        )
                    }
                    Sensor.TYPE_LINEAR_ACCELERATION -> if (stepDetector == null) {
                        val mag = sqrt(
                            event.values[0] * event.values[0] +
                                event.values[1] * event.values[1] +
                                event.values[2] * event.values[2]
                        )
                        val now = clockMs()
                        if (mag > 2.4f && now - lastPeakTimeMs >= 420L) {
                            lastPeakTimeMs = now
                            trySend(
                                DeadReckoningCue(
                                    stepCountDelta = 1,
                                    headingDegrees = latestHeadingDegrees,
                                    estimatedSpeedMps = 1.15,
                                    recordedAtEpochMs = now
                                )
                            )
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        rotationSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        if (stepDetector != null) {
            sensorManager.registerListener(listener, stepDetector, SensorManager.SENSOR_DELAY_NORMAL)
        } else if (accelerometer != null) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
        }

        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }
}
