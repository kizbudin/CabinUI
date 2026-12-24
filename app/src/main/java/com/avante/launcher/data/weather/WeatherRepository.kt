package com.avante.launcher.data.weather

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.db.WeatherCacheDao
import com.avante.launcher.data.db.WeatherCacheEntity
import com.avante.launcher.data.model.ForecastSlot
import com.avante.launcher.data.model.SpeedState
import com.avante.launcher.data.model.WeatherCondition
import com.avante.launcher.data.model.WeatherState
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

@Serializable
private data class WeatherCachePayload(
    val temperatureC: Int,
    val humidityPercent: Int,
    val condition: WeatherCondition,
    val conditionLabel: String,
    val locationName: String,
    val precipitationProbability: Int,
    val isWetRoad: Boolean = false,
    val forecast: List<ForecastSlot>,
    val updatedAtMs: Long
)

/**
 * Fetches adaptive weather from Open-Meteo every 15 minutes, reverse-geocodes the GPS
 * location with graceful fallback, and caches the last response in Room for offline boot.
 */
class WeatherRepository(
    context: Context,
    private val openMeteoApi: OpenMeteoApi,
    private val weatherCacheDao: WeatherCacheDao,
    private val speedState: StateFlow<SpeedState>,
    private val prefs: LauncherPrefs,
    networkAvailable: StateFlow<Boolean>? = null
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _weatherState = MutableStateFlow(WeatherState())
    val weatherState: StateFlow<WeatherState> = _weatherState.asStateFlow()

    private var periodicJob: Job? = null
    private var networkJob: Job? = null
    private var locationJob: Job? = null
    private var lastFetchTimeMs = 0L
    private var fetchedWithFallbackCoords = false

    init {
        loadCacheAndStartSync(networkAvailable)
    }

    fun refreshWeather(force: Boolean = true) {
        scope.launch {
            val now = System.currentTimeMillis()
            if (!force && now - lastFetchTimeMs < REFRESH_INTERVAL_MS) {
                return@launch
            }
            fetchAndCacheWeather()
        }
    }

    fun release() {
        periodicJob?.cancel()
        networkJob?.cancel()
        locationJob?.cancel()
        scope.cancel()
    }

    private fun loadCacheAndStartSync(networkAvailable: StateFlow<Boolean>?) {
        scope.launch {
            val cached = runCatching { weatherCacheDao.getLatest() }.getOrNull()
            if (cached != null) {
                runCatching {
                    json.decodeFromString<WeatherCachePayload>(cached.weatherJson)
                }.getOrNull()?.let { payload ->
                    lastFetchTimeMs = payload.updatedAtMs
                    val wetRoad = payload.isWetRoad || isWetRoadCondition(payload.condition)
                    _weatherState.value = WeatherState(
                        temperatureC = payload.temperatureC,
                        humidityPercent = payload.humidityPercent,
                        condition = payload.condition,
                        conditionLabel = payload.conditionLabel,
                        locationName = payload.locationName,
                        precipitationProbability = payload.precipitationProbability,
                        isWetRoad = wetRoad,
                        forecast = payload.forecast,
                        updatedAtMs = payload.updatedAtMs,
                        isLoading = false,
                        isFromCache = true
                    )
                }
            }

            fetchAndCacheWeather()
        }

        periodicJob = scope.launch {
            while (isActive) {
                delay(REFRESH_INTERVAL_MS)
                fetchAndCacheWeather()
            }
        }

        if (networkAvailable != null) {
            networkJob = scope.launch {
                var wasOnline = networkAvailable.value
                networkAvailable.collect { online ->
                    if (!wasOnline && online) {
                        val stale = System.currentTimeMillis() - lastFetchTimeMs > STALE_ON_RECONNECT_MS
                        if (stale || _weatherState.value.updatedAtMs == 0L) {
                            fetchAndCacheWeather()
                        }
                    }
                    wasOnline = online
                }
            }
        }

        locationJob = scope.launch {
            speedState.collect { speed ->
                if (fetchedWithFallbackCoords && speed.latitude != null && speed.longitude != null) {
                    fetchedWithFallbackCoords = false
                    fetchAndCacheWeather()
                }
            }
        }
    }

    private suspend fun fetchAndCacheWeather() {
        val currentSpeed = speedState.value
        val hasGpsOrSavedCoords = (currentSpeed.latitude ?: prefs.lastKnownLat) != null &&
            (currentSpeed.longitude ?: prefs.lastKnownLon) != null
        fetchedWithFallbackCoords = !hasGpsOrSavedCoords
        val lat = currentSpeed.latitude ?: prefs.lastKnownLat ?: DEFAULT_LAT
        val lon = currentSpeed.longitude ?: prefs.lastKnownLon ?: DEFAULT_LON

        _weatherState.value = _weatherState.value.copy(isLoading = true, errorMessage = null)

        val response = runCatching {
            openMeteoApi.getForecast(latitude = lat, longitude = lon)
        }.getOrElse { error ->
            _weatherState.value = _weatherState.value.copy(
                isLoading = false,
                errorMessage = error.localizedMessage ?: "Gagal memuat cuaca"
            )
            return
        }

        val current = response.current ?: run {
            _weatherState.value = _weatherState.value.copy(isLoading = false)
            return
        }

        val condition = mapWmoToCondition(current.weatherCode)
        val conditionLabel = mapWmoToLabel(current.weatherCode)
        val locationName = reverseGeocodeCity(lat, lon)
            ?: _weatherState.value.locationName.takeIf { it.isNotBlank() }
            ?: DEFAULT_LOCATION_NAME

        val hourly = response.hourly
        val currentPrecip = hourly?.precipitationProbability?.firstOrNull() ?: 0
        val isWetRoad = isWetRoadCondition(condition)
        val slots = buildForecastSlots(hourly)
        val now = System.currentTimeMillis()

        val payload = WeatherCachePayload(
            temperatureC = current.temperature2m.roundToInt(),
            humidityPercent = current.relativeHumidity2m,
            condition = condition,
            conditionLabel = conditionLabel,
            locationName = locationName,
            precipitationProbability = currentPrecip,
            isWetRoad = isWetRoad,
            forecast = slots,
            updatedAtMs = now
        )

        runCatching {
            weatherCacheDao.upsert(
                WeatherCacheEntity(
                    id = WeatherCacheEntity.SINGLETON_ID,
                    weatherJson = json.encodeToString(payload),
                    updatedAt = now
                )
            )
        }

        lastFetchTimeMs = now
        _weatherState.value = WeatherState(
            temperatureC = payload.temperatureC,
            humidityPercent = payload.humidityPercent,
            condition = payload.condition,
            conditionLabel = payload.conditionLabel,
            locationName = payload.locationName,
            precipitationProbability = payload.precipitationProbability,
            isWetRoad = isWetRoad,
            forecast = payload.forecast,
            updatedAtMs = now,
            isLoading = false,
            isFromCache = false,
            errorMessage = null
        )
    }

    private fun buildForecastSlots(hourly: HourlyWeatherDto?): List<ForecastSlot> {
        if (hourly == null) return emptyList()
        val indicesAndLabels = listOf(
            1 to "+1j",
            3 to "+3j",
            5 to "+5j"
        )
        return indicesAndLabels.mapNotNull { (index, label) ->
            val temp = hourly.temperature2m.getOrNull(index) ?: return@mapNotNull null
            val code = hourly.weatherCode.getOrNull(index) ?: 1
            val precip = hourly.precipitationProbability.getOrNull(index) ?: 0
            ForecastSlot(
                label = label,
                temperatureC = temp.roundToInt(),
                condition = mapWmoToCondition(code),
                precipitationProbability = precip
            )
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeCity(lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale("id", "ID"))

        val addresses: List<Address>? = withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocation(lat, lon, 1) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                runCatching { geocoder.getFromLocation(lat, lon, 1) }.getOrNull()
            }
        }

        val addr = addresses?.firstOrNull() ?: return null
        val area = addr.subLocality?.takeIf { it.isNotBlank() }
            ?: addr.locality?.takeIf { it.isNotBlank() }
            ?: addr.subAdminArea?.takeIf { it.isNotBlank() }
        val city = addr.adminArea?.takeIf { it.isNotBlank() }
            ?: addr.subAdminArea?.takeIf { it.isNotBlank() }

        return when {
            area != null && city != null && !city.equals(area, ignoreCase = true) -> {
                val shortCity = city.removePrefix("Kota ").removePrefix("Kabupaten ").trim()
                "$shortCity / $area"
            }
            area != null -> area
            city != null -> city
            else -> null
        }
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 15 * 60 * 1000L
        private const val STALE_ON_RECONNECT_MS = 3 * 60 * 1000L
        private const val DEFAULT_LAT = -6.2088
        private const val DEFAULT_LON = 106.8456
        private const val DEFAULT_LOCATION_NAME = "Jakarta"
        const val WET_ROAD_BADGE_LABEL = "Jalan Basah"

        fun isWetRoadCondition(condition: WeatherCondition): Boolean {
            return condition == WeatherCondition.RAIN
        }

        fun mapWmoToCondition(wmoCode: Int): WeatherCondition {
            return when (wmoCode) {
                in 0..2 -> WeatherCondition.SUNNY
                in 3..48 -> WeatherCondition.CLOUDY
                else -> WeatherCondition.RAIN
            }
        }

        fun mapWmoToLabel(wmoCode: Int): String {
            return when (wmoCode) {
                0 -> "Cerah"
                in 1..2 -> "Cerah Berawan"
                3 -> "Berawan Teduh"
                in 4..48 -> "Berkabut"
                in 51..57 -> "Gerimis"
                in 61..67, in 80..82 -> "Hujan Ringan"
                in 95..99 -> "Hujan Petir"
                else -> "Hujan"
            }
        }
    }
}
