package app.songline.ui.game

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Emits true while the phone lies face down. Emits nothing if there is no accelerometer. */
fun faceDownFlow(context: Context): Flow<Boolean> = callbackFlow {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    if (sensor == null) {
        close()
        return@callbackFlow
    }
    val l = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            trySend(e.values[2] < -7.0f)
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
    }
    sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    awaitClose { sm.unregisterListener(l) }
}.distinctUntilChanged()
