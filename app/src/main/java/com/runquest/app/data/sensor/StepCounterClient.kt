package com.runquest.app.data.sensor

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * 걸음 센서(TYPE_STEP_COUNTER). 부팅 이후 누적 걸음 수를 내보낸다.
 * Android 10 이상은 신체 활동(ACTIVITY_RECOGNITION) 권한이 필요하다. 센서나 권한이 없으면 아무것도 내보내지 않는다.
 */
class StepCounterClient(private val context: Context) {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    val isAvailable: Boolean get() = sensor != null

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun steps(): Flow<Long> = callbackFlow {
        val s = sensor
        if (s == null || !hasPermission()) {
            close()
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                trySend(event.values[0].toLong())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        // 지연 보고(배치) 없이 바로 받는다
        sensorManager?.registerListener(listener, s, SensorManager.SENSOR_DELAY_NORMAL, 0)
        awaitClose { sensorManager?.unregisterListener(listener) }
    }
}
