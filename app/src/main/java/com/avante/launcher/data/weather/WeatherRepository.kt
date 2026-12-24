package com.avante.launcher.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.avante.launcher.data.db.LauncherPrefs
import com.avante.launcher.data.db.WeatherCacheDao
import com.avante.launcher.data.db.WeatherCacheEntity
import com.avante.launcher.data.model.AppLanguage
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
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
private data class WeatherCachePayload(
    val temperatureC: Int,
    val humidityPercent: Int,
    val condition: WeatherCondition,
    val conditionLabel: String,
    val symbolCode: String = "",
    val locationName: String,
    val precipitationProbability: Int,
    val isWetRoad: Boolean = false,
    val forecast: List<ForecastSlot>,
    val updatedAtMs: Long
)

/**
 * Fetches adaptive weather from MET Norway (api.met.no) every 1 hour, reverse-geocodes the GPS
 * location with graceful fallback, and caches the last response in Room for offline boot.
 */
class WeatherRepository(
    context: Context,
    private val weatherApi: MetNoWeatherApi,
    private val weatherCacheDao: WeatherCacheDao,
    private val speedState: StateFlow<SpeedState>,
    private val prefs: LauncherPrefs,
    networkAvailable: StateFlow<Boolean>? = null
) {

    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    private val _weatherState = MutableStateFlow(WeatherState())
    val weatherState: StateFlow<WeatherState> = _weatherState.asStateFlow()

    private var periodicJob: Job? = null
    private var networkJob: Job? = null
    private var locationJob: Job? = null
    private var languageJob: Job? = null
    private var lastFetchTimeMs = 0L
    private var lastSymbolCode: String? = null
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
        languageJob?.cancel()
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
                    lastSymbolCode = payload.symbolCode.ifBlank { null }
                    val language = prefs.appLanguage.value
                    val wetRoad = payload.isWetRoad || isWetRoadCondition(payload.condition)
                    val localizedLabel = lastSymbolCode?.let { mapMetSymbolToLabel(it, language) }
                        ?: localizeCachedLabel(payload.condition, payload.conditionLabel, language)
                    val localizedForecast = payload.forecast.map { slot ->
                        slot.copy(label = localizeSlotLabel(slot.label, language))
                    }
                    _weatherState.value = WeatherState(
                        temperatureC = payload.temperatureC,
                        humidityPercent = payload.humidityPercent,
                        condition = payload.condition,
                        conditionLabel = localizedLabel,
                        locationName = payload.locationName,
                        precipitationProbability = payload.precipitationProbability,
                        isWetRoad = wetRoad,
                        forecast = localizedForecast,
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
                val lat = speed.latitude
                val lon = speed.longitude
                if (fetchedWithFallbackCoords && lat != null && lon != null && isValidCoordinate(lat, lon)) {
                    fetchedWithFallbackCoords = false
                    fetchAndCacheWeather()
                }
            }
        }

        languageJob = scope.launch {
            prefs.appLanguage.collect { language ->
                remapWeatherForLanguage(language)
            }
        }
    }

    private fun remapWeatherForLanguage(language: AppLanguage) {
        val current = _weatherState.value
        val remappedLabel = lastSymbolCode?.let { mapMetSymbolToLabel(it, language) }
            ?: localizeCachedLabel(current.condition, current.conditionLabel, language)
        val remappedForecast = current.forecast.map { slot ->
            slot.copy(label = localizeSlotLabel(slot.label, language))
        }
        if (remappedLabel != current.conditionLabel || remappedForecast != current.forecast) {
            _weatherState.value = current.copy(
                conditionLabel = remappedLabel,
                forecast = remappedForecast
            )
        }
    }

    private suspend fun fetchAndCacheWeather() {
        val (lat, lon, usedFallback) = resolveCoordinates()
        fetchedWithFallbackCoords = usedFallback

        val roundedLat = roundCoordinate(lat)
        val roundedLon = roundCoordinate(lon)

        _weatherState.value = _weatherState.value.copy(isLoading = true, errorMessage = null)

        val language = prefs.appLanguage.value
        val response = runCatching {
            weatherApi.getForecast(lat = roundedLat, lon = roundedLon)
        }.getOrElse { error ->
            val fallbackError = if (language == AppLanguage.ENGLISH) {
                "Failed to load weather"
            } else {
                "Gagal memuat cuaca"
            }
            _weatherState.value = _weatherState.value.copy(
                isLoading = false,
                errorMessage = error.localizedMessage ?: fallbackError
            )
            return
        }

        val timeseries = response.properties?.timeseries.orEmpty()
        if (timeseries.isEmpty()) {
            _weatherState.value = _weatherState.value.copy(isLoading = false)
            return
        }

        val now = System.currentTimeMillis()
        val currentIndex = findClosestTimeseriesIndex(timeseries, now)
        val currentEntry = timeseries[currentIndex]
        val instantDetails = currentEntry.data?.instant?.details

        val temperatureC = instantDetails?.airTemperature?.roundToInt()
            ?: _weatherState.value.temperatureC
        val humidityPercent = instantDetails?.relativeHumidity?.roundToInt()?.coerceIn(0, 100)
            ?: _weatherState.value.humidityPercent

        val symbolCode = currentEntry.data?.next1Hours?.summary?.symbolCode
            ?: currentEntry.data?.next6Hours?.summary?.symbolCode
            ?: DEFAULT_SYMBOL_CODE
        val precipMm = currentEntry.data?.next1Hours?.details?.precipitationAmount
            ?: currentEntry.data?.next6Hours?.details?.precipitationAmount

        val activeLanguage = prefs.appLanguage.value
        lastSymbolCode = symbolCode
        val condition = mapMetSymbolToCondition(symbolCode)
        val conditionLabel = mapMetSymbolToLabel(symbolCode, activeLanguage)
        val currentPrecip = estimatePrecipProbability(symbolCode, precipMm)
        val isWetRoad = isWetRoadCondition(condition)
        val locationName = reverseGeocodeCity(lat, lon)
            ?: _weatherState.value.locationName.takeIf { it.isNotBlank() }
            ?: DEFAULT_LOCATION_NAME
        val slots = buildForecastSlots(timeseries, currentIndex, activeLanguage)

        val payload = WeatherCachePayload(
            temperatureC = temperatureC,
            humidityPercent = humidityPercent,
            condition = condition,
            conditionLabel = conditionLabel,
            symbolCode = symbolCode,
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

    private fun resolveCoordinates(): Triple<Double, Double, Boolean> {
        val currentSpeed = speedState.value
        val speedLat = currentSpeed.latitude
        val speedLon = currentSpeed.longitude
        if (speedLat != null && speedLon != null && isValidCoordinate(speedLat, speedLon)) {
            saveCoordsIfChanged(speedLat, speedLon)
            return Triple(speedLat, speedLon, false)
        }

        val lastKnown = queryLastKnownLocation()
        if (lastKnown != null) {
            saveCoordsIfChanged(lastKnown.latitude, lastKnown.longitude)
            return Triple(lastKnown.latitude, lastKnown.longitude, false)
        }

        val savedLat = prefs.lastKnownLat
        val savedLon = prefs.lastKnownLon
        if (savedLat != null && savedLon != null && isValidCoordinate(savedLat, savedLon)) {
            return Triple(savedLat, savedLon, false)
        }

        return Triple(DEFAULT_LAT, DEFAULT_LON, true)
    }

    private fun saveCoordsIfChanged(lat: Double, lon: Double) {
        if (prefs.lastKnownLat != lat) {
            prefs.lastKnownLat = lat
        }
        if (prefs.lastKnownLon != lon) {
            prefs.lastKnownLon = lon
        }
    }

    private fun hasAnyLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    private fun queryLastKnownLocation(): Location? {
        if (!hasAnyLocationPermission()) return null
        val lm = locationManager ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return providers
            .mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }
            .filter { loc -> isValidCoordinate(loc.latitude, loc.longitude) }
            .maxByOrNull { it.time }
    }

    private fun findClosestTimeseriesIndex(
        timeseries: List<MetTimeseriesEntry>,
        nowMs: Long
    ): Int {
        var bestIndex = 0
        var bestDiff = Long.MAX_VALUE
        timeseries.forEachIndexed { index, entry ->
            val timeMs = parseIsoUtcToMillis(entry.time) ?: return@forEachIndexed
            val diff = abs(timeMs - nowMs)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIndex = index
            }
        }
        return bestIndex
    }

    private fun parseIsoUtcToMillis(isoTime: String): Long? {
        if (isoTime.isBlank()) return null
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(isoTime)?.time
        }.getOrNull()
    }

    private fun buildForecastSlots(
        timeseries: List<MetTimeseriesEntry>,
        currentIndex: Int,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): List<ForecastSlot> {
        if (timeseries.isEmpty()) return emptyList()
        val offsets = listOf(1, 3, 5)
        return offsets.mapNotNull { offset ->
            val entry = timeseries.getOrNull(currentIndex + offset) ?: return@mapNotNull null
            val data = entry.data ?: return@mapNotNull null
            val temp = data.instant?.details?.airTemperature ?: return@mapNotNull null
            val symbol = data.next1Hours?.summary?.symbolCode
                ?: data.next6Hours?.summary?.symbolCode
                ?: DEFAULT_SYMBOL_CODE
            val precipMm = data.next1Hours?.details?.precipitationAmount
                ?: data.next6Hours?.details?.precipitationAmount
            ForecastSlot(
                label = forecastSlotLabel(offset, language),
                temperatureC = temp.roundToInt(),
                condition = mapMetSymbolToCondition(symbol),
                precipitationProbability = estimatePrecipProbability(symbol, precipMm)
            )
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeCity(lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        val locale = if (prefs.appLanguage.value == AppLanguage.ENGLISH) Locale.US else Locale("id", "ID")
        val geocoder = Geocoder(appContext, locale)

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
        const val REFRESH_INTERVAL_MS = 60 * 60 * 1000L
        private const val STALE_ON_RECONNECT_MS = 30 * 60 * 1000L
        private const val DEFAULT_LAT = -6.2088
        private const val DEFAULT_LON = 106.8456
        private const val DEFAULT_LOCATION_NAME = "Jakarta"
        private const val DEFAULT_SYMBOL_CODE = "fair_day"
        const val WET_ROAD_BADGE_LABEL = "Jalan Basah"

        private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
            return lat.isFinite() && lon.isFinite() &&
                lat in -90.0..90.0 && lon in -180.0..180.0 &&
                (lat != 0.0 || lon != 0.0)
        }

        private fun roundCoordinate(value: Double): Double {
            return (value * 10000.0).roundToInt() / 10000.0
        }

        fun isWetRoadCondition(condition: WeatherCondition): Boolean {
            return condition == WeatherCondition.RAIN
        }

        fun mapMetSymbolToCondition(symbolCode: String): WeatherCondition {
            val code = symbolCode.trim().lowercase(Locale.US)
            return when {
                code.contains("rain") ||
                    code.contains("drizzle") ||
                    code.contains("sleet") ||
                    code.contains("snow") ||
                    code.contains("thunder") ||
                    code.contains("shower") -> WeatherCondition.RAIN
                code.startsWith("clearsky") ||
                    code.startsWith("fair") ||
                    code.startsWith("partlycloudy") -> WeatherCondition.SUNNY
                code.startsWith("cloudy") ||
                    code.startsWith("fog") -> WeatherCondition.CLOUDY
                else -> WeatherCondition.CLOUDY
            }
        }

        fun mapMetSymbolToLabel(
            symbolCode: String,
            language: AppLanguage = AppLanguage.INDONESIAN
        ): String {
            val code = symbolCode.trim().lowercase(Locale.US)
            return if (language == AppLanguage.ENGLISH) {
                when {
                    code.contains("thunder") -> "Thunderstorm"
                    code.contains("heavy") && (
                        code.contains("rain") ||
                            code.contains("shower") ||
                            code.contains("sleet") ||
                            code.contains("snow")
                        ) -> "Heavy Rain"
                    code.contains("drizzle") -> "Drizzle"
                    code.contains("rain") ||
                        code.contains("shower") ||
                        code.contains("sleet") ||
                        code.contains("snow") -> "Light Rain"
                    code.startsWith("clearsky") -> "Clear"
                    code.startsWith("fair") || code.startsWith("partlycloudy") -> "Partly Cloudy"
                    code.startsWith("fog") -> "Foggy"
                    code.startsWith("cloudy") -> "Cloudy"
                    else -> "Cloudy"
                }
            } else {
                when {
                    code.contains("thunder") -> "Hujan Petir"
                    code.contains("heavy") && (
                        code.contains("rain") ||
                            code.contains("shower") ||
                            code.contains("sleet") ||
                            code.contains("snow")
                        ) -> "Hujan Deras"
                    code.contains("drizzle") -> "Gerimis"
                    code.contains("rain") ||
                        code.contains("shower") ||
                        code.contains("sleet") ||
                        code.contains("snow") -> "Hujan Ringan"
                    code.startsWith("clearsky") -> "Cerah"
                    code.startsWith("fair") || code.startsWith("partlycloudy") -> "Cerah Berawan"
                    code.startsWith("fog") -> "Berkabut"
                    code.startsWith("cloudy") -> "Berawan Teduh"
                    else -> "Berawan Teduh"
                }
            }
        }

        fun forecastSlotLabel(
            offsetHours: Int,
            language: AppLanguage = AppLanguage.INDONESIAN
        ): String {
            val suffix = if (language == AppLanguage.ENGLISH) "h" else "j"
            return "+$offsetHours$suffix"
        }

        internal fun localizeSlotLabel(label: String, language: AppLanguage): String {
            val match = Regex("""^\+(\d+)[jh]$""", RegexOption.IGNORE_CASE).matchEntire(label.trim())
            val hours = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return label
            return forecastSlotLabel(hours, language)
        }

        internal fun localizeCachedLabel(
            condition: WeatherCondition,
            existingLabel: String,
            language: AppLanguage
        ): String {
            val normalized = existingLabel.trim()
            return if (language == AppLanguage.ENGLISH) {
                when (normalized) {
                    "Cerah" -> "Clear"
                    "Cerah Berawan" -> "Partly Cloudy"
                    "Berawan Teduh", "Berawan" -> "Cloudy"
                    "Berkabut" -> "Foggy"
                    "Gerimis" -> "Drizzle"
                    "Hujan Ringan" -> "Light Rain"
                    "Hujan Deras" -> "Heavy Rain"
                    "Hujan Petir" -> "Thunderstorm"
                    "" -> when (condition) {
                        WeatherCondition.SUNNY -> "Partly Cloudy"
                        WeatherCondition.CLOUDY -> "Cloudy"
                        WeatherCondition.RAIN -> "Light Rain"
                    }
                    else -> normalized
                }
            } else {
                when (normalized) {
                    "Clear" -> "Cerah"
                    "Partly Cloudy" -> "Cerah Berawan"
                    "Cloudy" -> "Berawan Teduh"
                    "Foggy" -> "Berkabut"
                    "Drizzle" -> "Gerimis"
                    "Light Rain" -> "Hujan Ringan"
                    "Heavy Rain" -> "Hujan Deras"
                    "Thunderstorm" -> "Hujan Petir"
                    "" -> when (condition) {
                        WeatherCondition.SUNNY -> "Cerah Berawan"
                        WeatherCondition.CLOUDY -> "Berawan Teduh"
                        WeatherCondition.RAIN -> "Hujan Ringan"
                    }
                    else -> normalized
                }
            }
        }

        fun estimatePrecipProbability(symbolCode: String, precipMm: Double?): Int {
            if (precipMm != null) {
                when {
                    precipMm >= 2.0 -> return 90
                    precipMm > 0.3 -> return 75
                    precipMm > 0.0 -> return 55
                }
            }
            val code = symbolCode.trim().lowercase(Locale.US)
            return when {
                code.contains("thunder") || code.contains("heavy") -> 85
                code.contains("rain") ||
                    code.contains("shower") ||
                    code.contains("sleet") ||
                    code.contains("snow") -> 65
                code.contains("drizzle") -> 50
                code.startsWith("cloudy") || code.startsWith("fog") -> 25
                code.startsWith("partlycloudy") -> 15
                else -> 10
            }
        }
    }
}
