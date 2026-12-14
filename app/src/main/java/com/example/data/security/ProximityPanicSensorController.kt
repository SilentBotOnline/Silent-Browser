package com.example.data.security

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import kotlin.math.abs

/**
 * Pure state machine for detecting proximity-covered and face-down panic gestures
 * without false triggers on sensor startup or brief device movement.
 */
class PanicSensorDetector(
    private val maxProximityRangeCm: Float = 5.0f,
    private val faceDownHoldMs: Long = 250L,
    private val cooldownMs: Long = 2_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var hasObservedUncovered = false
    private var hasObservedNotFaceDown = false
    private var faceDownSinceMs: Long? = null
    private var lastTriggerTimeMs: Long = -cooldownMs

    fun reset() {
        hasObservedUncovered = false
        hasObservedNotFaceDown = false
        faceDownSinceMs = null
    }

    fun onProximityReading(distanceCm: Float): Boolean {
        val nearThreshold = minOf(maxProximityRangeCm, 2.5f).coerceAtLeast(0.5f)
        val isCovered = if (maxProximityRangeCm > 0f) {
            distanceCm < maxProximityRangeCm && distanceCm <= nearThreshold
        } else {
            distanceCm <= 1.5f
        }

        if (!isCovered) {
            hasObservedUncovered = true
            return false
        }

        if (!hasObservedUncovered) {
            return false
        }

        return tryTrigger()
    }

    fun onAccelerometerReading(x: Float, y: Float, z: Float): Boolean {
        val isFaceDown = z <= -7.8f && abs(x) < 5.5f && abs(y) < 5.5f
        val now = clockMs()

        if (!isFaceDown) {
            hasObservedNotFaceDown = true
            faceDownSinceMs = null
            return false
        }

        if (!hasObservedNotFaceDown) {
            return false
        }

        val startedAt = faceDownSinceMs
        if (startedAt == null) {
            faceDownSinceMs = now
            return false
        }

        if (now - startedAt < faceDownHoldMs) {
            return false
        }

        val triggered = tryTrigger()
        if (triggered) {
            faceDownSinceMs = null
            hasObservedNotFaceDown = false
        }
        return triggered
    }

    private fun tryTrigger(): Boolean {
        val now = clockMs()
        if (now - lastTriggerTimeMs < cooldownMs) {
            return false
        }
        lastTriggerTimeMs = now
        hasObservedUncovered = false
        return true
    }
}

/**
 * Registers Android SensorManager listeners for proximity and accelerometer sensors
 * and dispatches panic wipe callbacks on the main thread when the device is covered or held face-down.
 */
class ProximityPanicSensorController(
    context: Context,
    private val onPanicTriggered: () -> Unit,
    clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val appContext = context.applicationContext
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val accelerometerSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val detector = PanicSensorDetector(
        maxProximityRangeCm = proximitySensor?.maximumRange ?: 5.0f,
        clockMs = clockMs
    )

    @Volatile
    private var isRegistered = false

    val hasAnyPanicSensor: Boolean
        get() = sensorManager != null && (proximitySensor != null || accelerometerSensor != null)

    val sensorListener: SensorEventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val shouldTrigger = when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> {
                    val distance = event.values.firstOrNull() ?: return
                    detector.onProximityReading(distance)
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    if (event.values.size < 3) return
                    detector.onAccelerometerReading(
                        x = event.values[0],
                        y = event.values[1],
                        z = event.values[2]
                    )
                }
                else -> false
            }
            if (shouldTrigger) {
                dispatchPanicCallback()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start(): Boolean {
        if (isRegistered) return true
        val manager = sensorManager ?: return false
        if (proximitySensor == null && accelerometerSensor == null) return false

        detector.reset()
        var registeredAny = false
        proximitySensor?.let { sensor ->
            if (manager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_UI)) {
                registeredAny = true
            }
        }
        accelerometerSensor?.let { sensor ->
            if (manager.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_UI)) {
                registeredAny = true
            }
        }
        isRegistered = registeredAny
        return registeredAny
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(sensorListener)
        detector.reset()
        isRegistered = false
    }

    private fun dispatchPanicCallback() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onPanicTriggered()
        } else {
            mainHandler.post { onPanicTriggered() }
        }
    }
}
