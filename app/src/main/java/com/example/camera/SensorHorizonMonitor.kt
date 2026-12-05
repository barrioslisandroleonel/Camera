package com.example.camera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class HorizonTelemetry(
    val rollDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val stabilityScore: Float = 1f
)

class SensorHorizonMonitor(context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun observeHorizon(): Flow<HorizonTelemetry> = callbackFlow {
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accelSensor == null) {
            trySend(HorizonTelemetry())
            awaitClose { }
            return@callbackFlow
        }

        var lastMag = 9.81f
        var smoothRoll = 0f
        var smoothPitch = 0f
        var smoothStability = 1f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]

                val mag = sqrt(x * x + y * y + z * z)
                val delta = abs(mag - lastMag)
                lastMag = mag

                val instantStability = (1f - (delta / 2.2f)).coerceIn(0f, 1f)
                smoothStability = smoothStability * 0.85f + instantStability * 0.15f

                // Roll relative to portrait upright orientation
                val rollRad = atan2(x.toDouble(), sqrt((y * y + z * z).toDouble()))
                val pitchRad = atan2(z.toDouble(), sqrt((x * x + y * y).toDouble()))

                val rollDeg = Math.toDegrees(rollRad).toFloat()
                val pitchDeg = Math.toDegrees(pitchRad).toFloat()

                smoothRoll = smoothRoll * 0.8f + rollDeg * 0.2f
                smoothPitch = smoothPitch * 0.8f + pitchDeg * 0.2f

                trySend(
                    HorizonTelemetry(
                        rollDegrees = smoothRoll,
                        pitchDegrees = smoothPitch,
                        stabilityScore = smoothStability
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}
