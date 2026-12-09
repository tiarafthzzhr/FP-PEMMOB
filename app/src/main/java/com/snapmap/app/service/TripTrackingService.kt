package com.snapmap.app.service

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.snapmap.app.data.preferences.UserPreferences
import com.snapmap.app.data.repository.LocationRepository
import com.snapmap.app.data.repository.PhotoRepository
import com.snapmap.app.data.repository.TripRepository
import com.snapmap.app.sensor.DeviceSensors
import com.snapmap.app.sensor.NewPlaceReminderPolicy
import com.snapmap.app.sensor.StepEvent
import com.snapmap.app.sensor.StepTracker
import com.snapmap.app.util.GeoUtil
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Foreground service selama trip aktif (Bagian 6.5):
 * - menghitung langkah (step counter) dan menyimpannya tiap 30 detik / 50 langkah
 * - memantau lokasi tiap 60 detik (akurasi seimbang) untuk pengingat tempat baru
 * - menampilkan notifikasi berjalan dengan aksi "Ambil Foto" & "Akhiri Trip"
 */
@AndroidEntryPoint
class TripTrackingService : Service() {

    @Inject lateinit var tripRepository: TripRepository
    @Inject lateinit var photoRepository: PhotoRepository
    @Inject lateinit var locationRepository: LocationRepository
    @Inject lateinit var preferences: UserPreferences
    @Inject lateinit var sensors: DeviceSensors

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val stepMutex = Mutex()
    private var started = false
    private var tripId: Long = -1L

    // Langkah: nilai terkini vs yang terakhir disimpan ke database
    private var currentSteps = 0
    private var savedSteps = 0
    private var lastSaveAt = 0L
    private var lastReminderAt: Long? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END_TRIP) {
            scope.launch {
                tripRepository.getActive()?.let { tripRepository.endTrip(it.id) }
                flushSteps(force = true)
                preferences.clearStepState()
                withContext(Dispatchers.Main) { stopSelf() }
            }
            return START_NOT_STICKY
        }
        if (!started) {
            // startForeground wajib dipanggil cepat (≤ 5 detik) setelah startForegroundService
            if (!enterForeground()) {
                stopSelf()
                return START_NOT_STICKY
            }
            started = true
            scope.launch { track() }
        }
        return START_STICKY
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private val hasLocation get() = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION)
    private val hasActivity get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || granted(Manifest.permission.ACTIVITY_RECOGNITION)

    /** Tipe foreground service dipilih sesuai izin yang benar-benar diberikan (aturan Android 14). */
    private fun enterForeground(): Boolean {
        var types = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && hasLocation) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasActivity) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && types == 0) return false
        val notification = NotificationHelper.tripNotification(this, -1, "…", 0, 0)
        return runCatching {
            ServiceCompat.startForeground(this, NotificationHelper.ID_TRIP, notification, types)
        }.isSuccess
    }

    private suspend fun track() {
        val trip = tripRepository.getActive()
        if (trip == null) {
            withContext(Dispatchers.Main) { stopSelf() }
            return
        }
        tripId = trip.id
        currentSteps = trip.totalSteps
        savedSteps = trip.totalSteps
        lastSaveAt = System.currentTimeMillis()

        // 1) Notifikasi mengikuti data trip; jika trip diakhiri dari UI, service berhenti sendiri
        scope.launch {
            tripRepository.observeTrip(trip.id).collect { twp ->
                if (twp == null || twp.trip.endTime != null) {
                    flushSteps(force = true)
                    preferences.clearStepState()
                    withContext(Dispatchers.Main) { stopSelf() }
                    return@collect
                }
                updateNotification(twp.trip.title, twp.trip.totalSteps.coerceAtLeast(currentSteps), twp.photos.size)
            }
        }

        // 2) Langkah
        if (hasActivity) {
            scope.launch {
                sensors.steps().collect { event -> onStep(event) }
            }
            // Simpan berkala walau langkah sedikit (tiap 30 detik)
            scope.launch {
                while (true) {
                    delay(STEP_SAVE_INTERVAL_MS)
                    flushSteps(force = false)
                }
            }
        }

        // 3) Lokasi untuk pengingat tempat baru
        if (hasLocation) {
            scope.launch {
                locationRepository.locationUpdates(intervalMillis = 60_000, highAccuracy = false).collect { fix ->
                    checkNewPlace(fix.latitude, fix.longitude, trip.startTime)
                }
            }
        }
    }

    private suspend fun onStep(event: StepEvent) = stepMutex.withLock {
        val state = preferences.getStepState()
        val result = when (event) {
            is StepEvent.Counter -> StepTracker.onCounter(state, tripId, event.value, savedSteps)
            StepEvent.Detected -> StepTracker.onDetector(state, tripId, savedSteps)
        }
        val baselineChanged = result.state.baseline != state.baseline || result.state.tripId != state.tripId
        currentSteps = result.tripSteps
        // Baseline baru disimpan segera agar langkah tidak hilang jika service dibunuh
        if (baselineChanged || event is StepEvent.Detected) preferences.saveStepState(result.state)
        if (currentSteps - savedSteps >= STEP_SAVE_THRESHOLD) flushStepsLocked()
    }

    private suspend fun flushSteps(force: Boolean) = stepMutex.withLock {
        val due = System.currentTimeMillis() - lastSaveAt >= STEP_SAVE_INTERVAL_MS
        if (tripId > 0 && currentSteps != savedSteps && (force || due)) flushStepsLocked()
    }

    private suspend fun flushStepsLocked() {
        tripRepository.updateSteps(tripId, currentSteps)
        savedSteps = currentSteps
        lastSaveAt = System.currentTimeMillis()
    }

    private suspend fun checkNewPlace(lat: Double, lng: Double, tripStart: Long) {
        if (!preferences.settings.first().newPlaceReminder) return
        val last = photoRepository.getLastLocatedInTrip(tripId)
        val distance = last?.let { GeoUtil.distanceMeters(it.latitude!!, it.longitude!!, lat, lng) }
        val now = System.currentTimeMillis()
        if (NewPlaceReminderPolicy.shouldRemind(distance, last?.takenAt ?: tripStart, lastReminderAt, now)) {
            lastReminderAt = now
            val place = locationRepository.reverseGeocode(lat, lng)
            NotificationHelper.showNewPlaceReminder(this, place)
        }
    }

    private fun updateNotification(title: String, steps: Int, photos: Int) {
        val notification = NotificationHelper.tripNotification(this, tripId, title, steps, photos)
        // Android 13+: tanpa izin notifikasi, update diam-diam dilewati (service tetap berjalan)
        // (cek langsung dengan checkSelfPermission agar dikenali lint MissingPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching { NotificationManagerCompat.from(this).notify(NotificationHelper.ID_TRIP, notification) }
    }

    override fun onDestroy() {
        // Simpan langkah terakhir sebelum service mati
        CoroutineScope(Dispatchers.IO + NonCancellable).launch { flushSteps(force = true) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_END_TRIP = "com.snapmap.app.action.END_TRIP"
        const val STEP_SAVE_INTERVAL_MS = 30_000L
        const val STEP_SAVE_THRESHOLD = 50
    }
}
