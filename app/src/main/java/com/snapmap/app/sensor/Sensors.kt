package com.snapmap.app.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan

/** Bacaan kompas: azimuth 0–360° (0 = Utara) + apakah sensor perlu kalibrasi. */
data class CompassReading(val azimuth: Float, val needsCalibration: Boolean)

/** Event dari sensor langkah. */
sealed interface StepEvent {
    /** TYPE_STEP_COUNTER: total langkah sejak HP dinyalakan. */
    data class Counter(val value: Float) : StepEvent
    /** TYPE_STEP_DETECTOR: satu langkah terdeteksi. */
    data object Detected : StepEvent
}

/**
 * Semua akses sensor perangkat. Setiap fungsi mengembalikan Flow yang mendaftarkan listener
 * saat dikoleksi dan melepasnya saat berhenti (hemat baterai). Jika sensor tidak ada,
 * Flow kosong dikembalikan — aplikasi tidak pernah crash di emulator tanpa sensor.
 */
@Singleton
class DeviceSensors @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)

    private fun sensor(type: Int): Sensor? = sensorManager?.getDefaultSensor(type)

    val hasRotationVector: Boolean get() = sensor(Sensor.TYPE_ROTATION_VECTOR) != null
    val hasAccelerometer: Boolean get() = sensor(Sensor.TYPE_ACCELEROMETER) != null
    val hasMagnetometer: Boolean get() = sensor(Sensor.TYPE_MAGNETIC_FIELD) != null
    val hasCompass: Boolean get() = hasRotationVector || (hasAccelerometer && hasMagnetometer)
    val hasLight: Boolean get() = sensor(Sensor.TYPE_LIGHT) != null
    val hasStepCounter: Boolean get() = sensor(Sensor.TYPE_STEP_COUNTER) != null
    val hasStepDetector: Boolean get() = sensor(Sensor.TYPE_STEP_DETECTOR) != null
    val hasGyroscope: Boolean get() = sensor(Sensor.TYPE_GYROSCOPE) != null

    /**
     * Kompas untuk kamera yang dipegang TEGAK (portrait).
     * Rotation vector (fusi accelerometer+magnetometer+gyro) diutamakan; fallback ke accelerometer+magnetometer.
     * remapCoordinateSystem(AXIS_X, AXIS_Z) membuat azimuth = arah hadap kamera BELAKANG saat HP tegak,
     * bukan arah atas layar seperti saat HP diletakkan mendatar.
     */
    fun compass(): Flow<CompassReading> {
        val sm = sensorManager ?: return emptyFlow()
        val rotation = sensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (rotation == null && (accel == null || magnet == null)) return emptyFlow()

        return callbackFlow {
            val smoother = AngleSmoother(0.15f)
            val rMatrix = FloatArray(9)
            val remapped = FloatArray(9)
            val orientation = FloatArray(3)
            val gravity = FloatArray(3)
            val geomagnetic = FloatArray(3)
            var hasGravity = false
            var hasMagnet = false
            var lowAccuracy = false

            fun emitFrom(matrix: FloatArray) {
                SensorManager.remapCoordinateSystem(matrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val degrees = Math.toDegrees(orientation[0].toDouble()).toFloat()
                trySend(CompassReading(smoother.update((degrees + 360f) % 360f), lowAccuracy))
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rMatrix, event.values)
                            emitFrom(rMatrix)
                        }
                        Sensor.TYPE_ACCELEROMETER -> { event.values.copyInto(gravity, 0, 0, 3); hasGravity = true }
                        Sensor.TYPE_MAGNETIC_FIELD -> { event.values.copyInto(geomagnetic, 0, 0, 3); hasMagnet = true }
                    }
                    if (rotation == null && hasGravity && hasMagnet &&
                        event.sensor.type != Sensor.TYPE_ROTATION_VECTOR &&
                        SensorManager.getRotationMatrix(rMatrix, null, gravity, geomagnetic)
                    ) emitFrom(rMatrix)
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                    // Akurasi rendah pada magnetometer/rotation vector → tampilkan petunjuk kalibrasi (gerakan angka 8)
                    if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                        lowAccuracy = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
                    }
                }
            }
            if (rotation != null) {
                sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
                // Magnetometer didaftarkan hanya untuk membaca status akurasinya
                magnet?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_NORMAL) }
            } else {
                sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
                sm.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
            }
            awaitClose { sm.unregisterListener(listener) }
        }
    }

    /** Intensitas cahaya (lux) dari sensor cahaya di depan HP. */
    fun light(): Flow<Float> {
        val sm = sensorManager ?: return emptyFlow()
        val light = sensor(Sensor.TYPE_LIGHT) ?: return emptyFlow()
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) { trySend(event.values[0]) }
                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            }
            sm.registerListener(listener, light, SensorManager.SENSOR_DELAY_NORMAL)
            awaitClose { sm.unregisterListener(listener) }
        }
    }

    /** Langkah: TYPE_STEP_COUNTER diutamakan (hemat baterai, tetap menghitung walau layar mati), fallback STEP_DETECTOR. */
    fun steps(): Flow<StepEvent> {
        val sm = sensorManager ?: return emptyFlow()
        val counter = sensor(Sensor.TYPE_STEP_COUNTER)
        val detector = sensor(Sensor.TYPE_STEP_DETECTOR)
        val chosen = counter ?: detector ?: return emptyFlow()
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    trySend(if (event.sensor.type == Sensor.TYPE_STEP_COUNTER) StepEvent.Counter(event.values[0]) else StepEvent.Detected)
                }
                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            }
            sm.registerListener(listener, chosen, SensorManager.SENSOR_DELAY_NORMAL)
            awaitClose { sm.unregisterListener(listener) }
        }
    }

    /** Event goyangan HP (shake to snap). */
    fun shakes(): Flow<Unit> {
        val sm = sensorManager ?: return emptyFlow()
        val accel = sensor(Sensor.TYPE_ACCELEROMETER) ?: return emptyFlow()
        return callbackFlow {
            val logic = ShakeLogic()
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (logic.onAccel(event.values[0], event.values[1], event.values[2], System.currentTimeMillis())) trySend(Unit)
                }
                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            }
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
            awaitClose { sm.unregisterListener(listener) }
        }
    }

    /**
     * Field of view horizontal kamera belakang saat HP tegak (dipakai untuk lebar kerucut pandang di peta).
     * FOV = 2·atan(lebarSensor / (2·focalLength)). Sensor kamera berorientasi landscape,
     * jadi untuk foto portrait yang dipakai adalah TINGGI sensor. Fallback 66° jika data tidak ada.
     */
    val backCameraFovDegrees: Float by lazy {
        runCatching {
            val cm = context.getSystemService(CameraManager::class.java) ?: return@runCatching null
            val id = cm.cameraIdList.firstOrNull { cid ->
                cm.getCameraCharacteristics(cid).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return@runCatching null
            val ch = cm.getCameraCharacteristics(id)
            val size = ch.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return@runCatching null
            val focal = ch.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return@runCatching null
            Math.toDegrees(2 * atan(size.height / (2.0 * focal))).toFloat()
        }.getOrNull()?.takeIf { it in 20f..120f } ?: DEFAULT_FOV
    }

    companion object {
        const val DEFAULT_FOV = 66f
    }
}
