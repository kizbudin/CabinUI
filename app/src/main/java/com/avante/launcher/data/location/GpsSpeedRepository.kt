package com.avante.launcher.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.model.SpeedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * GPS speedometer repository backed by Android's native [LocationManager.GPS_PROVIDER]
 * (no Google Play Services dependency for maximum AC8257 head unit stability).
 *
 * Applies a low-pass filter (`alpha = 0.45f`), stationary deadband (`< 2.5 km/h -> 0`),
 * Indonesian 8-wind cardinal headings, and `tripKm` accumulation.
 */
class GpsSpeedRepository(
    context: Context,
    private val prefs: LauncherPrefs
) {

    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _speedState = MutableStateFlow(
        SpeedState(
            tripKm = prefs.tripKm,
            hasPermission = hasLocationPermission(),
            latitude = prefs.lastKnownLat,
            longitude = prefs.lastKnownLon
        )
    )
    val speedState: StateFlow<SpeedState> = _speedState.asStateFlow()

    private var isListening = false
    private var hasFilteredSample = false
    private var filteredSpeedKmh = 0f
    private var lastValidLocation: Location? = null
    private var lastTripPersistMs = 0L
    private var demoJob: Job? = null

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (_speedState.value.isDemo) return
            processLocation(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            // No-op for API 28 compatibility
        }

        override fun onProviderEnabled(provider: String) {
            refreshStateFlags()
        }

        override fun onProviderDisabled(provider: String) {
            _speedState.value = _speedState.value.copy(
                speedKmh = 0,
                rawSpeedKmh = 0f,
                hasGpsFix = false
            )
        }
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Starts listening to [LocationManager.GPS_PROVIDER] at 500ms / 0f if permission is granted.
     */
    @SuppressLint("MissingPermission")
    fun startListening() {
        val permitted = hasLocationPermission()
        _speedState.value = _speedState.value.copy(hasPermission = permitted)
        if (!permitted || locationManager == null) {
            return
        }
        if (isListening) return

        val gpsEnabled = runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)

        if (gpsEnabled) {
            runCatching {
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { last ->
                    if (last.latitude != 0.0 || last.longitude != 0.0) {
                        prefs.lastKnownLat = last.latitude
                        prefs.lastKnownLon = last.longitude
                        _speedState.value = _speedState.value.copy(
                            latitude = last.latitude,
                            longitude = last.longitude,
                            altitudeMeters = if (last.hasAltitude()) last.altitude.roundToInt() else 0
                        )
                    }
                }
            }
        }

        runCatching {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                MIN_UPDATE_INTERVAL_MS,
                MIN_DISTANCE_METERS,
                locationListener,
                Looper.getMainLooper()
            )
            isListening = true
        }
    }

    fun stopListening() {
        if (isListening) {
            runCatching { locationManager?.removeUpdates(locationListener) }
            isListening = false
        }
    }

    fun refreshPermissionAndStart() {
        if (hasLocationPermission()) {
            startListening()
        } else {
            stopListening()
            _speedState.value = _speedState.value.copy(
                hasPermission = false,
                hasGpsFix = false
            )
        }
    }

    fun resetTrip() {
        prefs.tripKm = 0f
        _speedState.value = _speedState.value.copy(tripKm = 0f)
    }

    /**
     * Enables or disables smooth demo speed simulation (e.g. when testing indoors without GPS fix).
     */
    fun setDemoMode(enabled: Boolean) {
        if (!enabled) {
            demoJob?.cancel()
            demoJob = null
            _speedState.value = _speedState.value.copy(
                isDemo = false,
                speedKmh = 0,
                rawSpeedKmh = 0f
            )
            return
        }

        if (demoJob?.isActive == true) return
        demoJob = scope.launch {
            var tick = 0
            var demoTrip = _speedState.value.tripKm
            while (isActive) {
                val wave = (sin(tick * PI / 24.0) + 1.0) * 0.5 // 0..1
                val simSpeed = (24.0 + wave * 58.0).toFloat().coerceIn(0f, MAX_SPEED_KMH)
                demoTrip += simSpeed / 3600f * 0.5f
                val heading = ((tick * 6) % 360).toFloat()
                _speedState.value = _speedState.value.copy(
                    speedKmh = simSpeed.roundToInt().coerceIn(0, MAX_SPEED_KMH_INT),
                    rawSpeedKmh = simSpeed,
                    altitudeMeters = 32,
                    headingDegrees = heading,
                    headingCardinal = bearingToIndonesianCardinal(heading),
                    tripKm = demoTrip,
                    hasGpsFix = true,
                    isDemo = true
                )
                tick++
                delay(500L)
            }
        }
    }

    fun release() {
        demoJob?.cancel()
        stopListening()
        scope.cancel()
    }

    private fun refreshStateFlags() {
        _speedState.value = _speedState.value.copy(
            hasPermission = hasLocationPermission()
        )
    }

    private fun processLocation(location: Location) {
        val rawKmh = if (location.hasSpeed()) {
            (location.speed * 3.6f).coerceIn(0f, MAX_SPEED_KMH)
        } else {
            0f
        }

        filteredSpeedKmh = if (!hasFilteredSample) {
            hasFilteredSample = true
            rawKmh
        } else {
            (LOW_PASS_ALPHA * rawKmh + (1f - LOW_PASS_ALPHA) * filteredSpeedKmh)
                .coerceIn(0f, MAX_SPEED_KMH)
        }

        val displayKmhFloat = if (filteredSpeedKmh < DEADBAND_KMH) {
            0f
        } else {
            filteredSpeedKmh.coerceAtMost(MAX_SPEED_KMH)
        }
        val displayKmhInt = displayKmhFloat.roundToInt().coerceIn(0, MAX_SPEED_KMH_INT)

        val previous = _speedState.value
        val bearing = if (location.hasBearing() && filteredSpeedKmh >= DEADBAND_KMH) {
            location.bearing
        } else {
            previous.headingDegrees
        }
        val cardinal = if (location.hasBearing() && filteredSpeedKmh >= DEADBAND_KMH) {
            bearingToIndonesianCardinal(bearing)
        } else {
            previous.headingCardinal
        }

        val altitude = if (location.hasAltitude()) {
            location.altitude.roundToInt()
        } else {
            previous.altitudeMeters
        }

        var updatedTripKm = previous.tripKm
        val prevLoc = lastValidLocation
        val goodAccuracy = !location.hasAccuracy() || location.accuracy <= MAX_TRIP_ACCURACY_METERS
        if (prevLoc != null && goodAccuracy && rawKmh >= TRIP_MIN_SPEED_KMH) {
            val deltaMeters = prevLoc.distanceTo(location)
            if (deltaMeters in 0.5f..MAX_SINGLE_JUMP_METERS) {
                updatedTripKm += deltaMeters / 1000f
                val now = System.currentTimeMillis()
                if (now - lastTripPersistMs >= TRIP_PERSIST_INTERVAL_MS) {
                    prefs.tripKm = updatedTripKm
                    lastTripPersistMs = now
                }
            }
        }
        if (goodAccuracy) {
            lastValidLocation = location
        }

        if (location.latitude != 0.0 || location.longitude != 0.0) {
            prefs.lastKnownLat = location.latitude
            prefs.lastKnownLon = location.longitude
        }

        _speedState.value = previous.copy(
            speedKmh = displayKmhInt,
            rawSpeedKmh = displayKmhFloat,
            altitudeMeters = altitude,
            headingDegrees = bearing,
            headingCardinal = cardinal,
            tripKm = updatedTripKm,
            hasGpsFix = true,
            hasPermission = true,
            isDemo = false,
            latitude = location.latitude,
            longitude = location.longitude
        )
    }

    companion object {
        private const val MIN_UPDATE_INTERVAL_MS = 500L
        private const val MIN_DISTANCE_METERS = 0f
        private const val LOW_PASS_ALPHA = 0.45f
        private const val DEADBAND_KMH = 2.5f
        const val MAX_SPEED_KMH = 160f
        const val MAX_SPEED_KMH_INT = 160
        private const val TRIP_MIN_SPEED_KMH = 3.0f
        private const val MAX_TRIP_ACCURACY_METERS = 50f
        private const val MAX_SINGLE_JUMP_METERS = 500f
        private const val TRIP_PERSIST_INTERVAL_MS = 5_000L

        private val CARDINALS_ID = listOf(
            "Utara",
            "Timur Laut",
            "Timur",
            "Tenggara",
            "Selatan",
            "Barat Daya",
            "Barat",
            "Barat Laut"
        )

        fun bearingToIndonesianCardinal(bearingDegrees: Float): String {
            val normalized = ((bearingDegrees % 360f) + 360f) % 360f
            val index = ((normalized + 22.5f) / 45f).toInt() % 8
            return CARDINALS_ID[index]
        }
    }
}
