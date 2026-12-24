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
    val conditionLabelId: String = "",
    val conditionLabelEn: String = "",
    val bmkgWeatherCode: Int? = null,
    val symbolCode: String = "",
    val locationName: String,
    val precipitationProbability: Int,
    val isWetRoad: Boolean = false,
    val forecast: List<ForecastSlot>,
    val updatedAtMs: Long
)

/**
 * Fetches adaptive weather every 1 hour using BMKG (api.bmkg.go.id) as the primary provider
 * in Indonesia with automatic MET Norway (api.met.no) fallback internationally or on error,
 * reverse-geocodes the GPS location with graceful fallback, and caches the last response
 * in Room for offline boot.
 */
class WeatherRepository(
    context: Context,
    private val bmkgWeatherApi: BmkgWeatherApi,
    private val metNoWeatherApi: MetNoWeatherApi,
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
    private var lastBmkgWeatherCode: Int? = null
    private var lastConditionLabelId: String? = null
    private var lastConditionLabelEn: String? = null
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
                    lastBmkgWeatherCode = payload.bmkgWeatherCode
                    lastConditionLabelId = payload.conditionLabelId.ifBlank { null }
                    lastConditionLabelEn = payload.conditionLabelEn.ifBlank { null }
                    val language = prefs.appLanguage.value
                    val wetRoad = payload.isWetRoad || isWetRoadCondition(payload.condition)
                    val localizedLabel = resolveLocalizedLabel(
                        language = language,
                        condition = payload.condition,
                        fallbackLabel = payload.conditionLabel
                    )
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

    private fun resolveLocalizedLabel(
        language: AppLanguage,
        condition: WeatherCondition,
        fallbackLabel: String
    ): String {
        val storedLabel = if (language == AppLanguage.ENGLISH) {
            lastConditionLabelEn
        } else {
            lastConditionLabelId
        }
        if (!storedLabel.isNullOrBlank()) return storedLabel

        lastBmkgWeatherCode?.let { return mapBmkgCodeToLabel(it, language) }
        lastSymbolCode?.let { return mapMetSymbolToLabel(it, language) }
        return localizeCachedLabel(condition, fallbackLabel, language)
    }

    private fun remapWeatherForLanguage(language: AppLanguage) {
        val current = _weatherState.value
        val remappedLabel = resolveLocalizedLabel(
            language = language,
            condition = current.condition,
            fallbackLabel = current.conditionLabel
        )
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

        _weatherState.value = _weatherState.value.copy(isLoading = true, errorMessage = null)

        val bmkgRegion = BmkgRegionResolver.resolveEntry(lat, lon)
        if (bmkgRegion != null) {
            val bmkgPayload = runCatching {
                fetchFromBmkg(lat, lon, bmkgRegion)
            }.getOrNull()
            if (bmkgPayload != null) {
                persistAndPublish(bmkgPayload)
                return
            }
        }

        val roundedLat = roundCoordinate(lat)
        val roundedLon = roundCoordinate(lon)
        val language = prefs.appLanguage.value

        val metPayload = runCatching {
            fetchFromMetNo(lat, lon, roundedLat, roundedLon)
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

        if (metPayload == null) {
            _weatherState.value = _weatherState.value.copy(isLoading = false)
            return
        }

        persistAndPublish(metPayload)
    }

    private suspend fun fetchFromBmkg(
        lat: Double,
        lon: Double,
        region: BmkgRegion
    ): WeatherCachePayload? {
        val response = bmkgWeatherApi.getForecast(adm4 = region.adm4)
        val firstBlock = response.data.firstOrNull()
        val items = firstBlock?.cuaca?.flatten().orEmpty()
        if (items.isEmpty()) return null

        val now = System.currentTimeMillis()
        val currentIndex = findClosestBmkgIndex(items, now)
        val currentItem = items[currentIndex]

        val temperatureC = currentItem.t?.roundToInt() ?: 29
        val humidityPercent = (currentItem.hu ?: 70).coerceIn(0, 100)
        val weatherCode = currentItem.weather ?: 1
        val condition = mapBmkgCodeToCondition(
            code = weatherCode,
            descFallback = currentItem.weatherDesc ?: currentItem.weatherDescEn
        )

        val labelId = currentItem.weatherDesc?.trim()?.takeIf { it.isNotBlank() }
            ?: mapBmkgCodeToLabel(weatherCode, AppLanguage.INDONESIAN)
        val labelEn = currentItem.weatherDescEn?.trim()?.takeIf { it.isNotBlank() }
            ?: mapBmkgCodeToLabel(weatherCode, AppLanguage.ENGLISH)

        val activeLanguage = prefs.appLanguage.value
        val conditionLabel = if (activeLanguage == AppLanguage.ENGLISH) labelEn else labelId
        val currentPrecip = estimateBmkgPrecipProbability(weatherCode, currentItem.tcc)
        val isWetRoad = isWetRoadCondition(condition)
        val locationName = reverseGeocodeCity(lat, lon)
            ?: formatBmkgLocationName(firstBlock?.lokasi ?: response.lokasi)
            ?: region.name.takeIf { it.isNotBlank() }
            ?: _weatherState.value.locationName.takeIf { it.isNotBlank() }
            ?: DEFAULT_LOCATION_NAME
        val slots = buildBmkgForecastSlots(items, currentIndex, activeLanguage)

        return WeatherCachePayload(
            temperatureC = temperatureC,
            humidityPercent = humidityPercent,
            condition = condition,
            conditionLabel = conditionLabel,
            conditionLabelId = labelId,
            conditionLabelEn = labelEn,
            bmkgWeatherCode = weatherCode,
            symbolCode = "",
            locationName = locationName,
            precipitationProbability = currentPrecip,
            isWetRoad = isWetRoad,
            forecast = slots,
            updatedAtMs = now
        )
    }

    private suspend fun fetchFromMetNo(
        lat: Double,
        lon: Double,
        roundedLat: Double,
        roundedLon: Double
    ): WeatherCachePayload? {
        val response = metNoWeatherApi.getForecast(lat = roundedLat, lon = roundedLon)
        val timeseries = response.properties?.timeseries.orEmpty()
        if (timeseries.isEmpty()) return null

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
        val condition = mapMetSymbolToCondition(symbolCode)
        val labelId = mapMetSymbolToLabel(symbolCode, AppLanguage.INDONESIAN)
        val labelEn = mapMetSymbolToLabel(symbolCode, AppLanguage.ENGLISH)
        val conditionLabel = if (activeLanguage == AppLanguage.ENGLISH) labelEn else labelId
        val currentPrecip = estimatePrecipProbability(symbolCode, precipMm)
        val isWetRoad = isWetRoadCondition(condition)
        val locationName = reverseGeocodeCity(lat, lon)
            ?: _weatherState.value.locationName.takeIf { it.isNotBlank() }
            ?: DEFAULT_LOCATION_NAME
        val slots = buildForecastSlots(timeseries, currentIndex, activeLanguage)

        return WeatherCachePayload(
            temperatureC = temperatureC,
            humidityPercent = humidityPercent,
            condition = condition,
            conditionLabel = conditionLabel,
            conditionLabelId = labelId,
            conditionLabelEn = labelEn,
            bmkgWeatherCode = null,
            symbolCode = symbolCode,
            locationName = locationName,
            precipitationProbability = currentPrecip,
            isWetRoad = isWetRoad,
            forecast = slots,
            updatedAtMs = now
        )
    }

    private suspend fun persistAndPublish(payload: WeatherCachePayload) {
        lastSymbolCode = payload.symbolCode.ifBlank { null }
        lastBmkgWeatherCode = payload.bmkgWeatherCode
        lastConditionLabelId = payload.conditionLabelId.ifBlank { null }
        lastConditionLabelEn = payload.conditionLabelEn.ifBlank { null }

        runCatching {
            weatherCacheDao.upsert(
                WeatherCacheEntity(
                    id = WeatherCacheEntity.SINGLETON_ID,
                    weatherJson = json.encodeToString(payload),
                    updatedAt = payload.updatedAtMs
                )
            )
        }

        lastFetchTimeMs = payload.updatedAtMs
        _weatherState.value = WeatherState(
            temperatureC = payload.temperatureC,
            humidityPercent = payload.humidityPercent,
            condition = payload.condition,
            conditionLabel = payload.conditionLabel,
            locationName = payload.locationName,
            precipitationProbability = payload.precipitationProbability,
            isWetRoad = payload.isWetRoad,
            forecast = payload.forecast,
            updatedAtMs = payload.updatedAtMs,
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

    private fun findClosestBmkgIndex(
        items: List<BmkgWeatherItem>,
        nowMs: Long
    ): Int {
        var bestIndex = 0
        var bestDiff = Long.MAX_VALUE
        items.forEachIndexed { index, item ->
            val timeMs = parseBmkgTimeToMillis(item) ?: return@forEachIndexed
            val diff = abs(timeMs - nowMs)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIndex = index
            }
        }
        return bestIndex
    }

    private fun parseBmkgTimeToMillis(item: BmkgWeatherItem): Long? {
        item.utcDatetime?.trim()?.takeIf { it.isNotBlank() }?.let { utc ->
            parseUtcDateTimeToMillis(utc)?.let { return it }
        }
        item.datetime?.trim()?.takeIf { it.isNotBlank() }?.let { dt ->
            parseIsoWithOptionalOffsetToMillis(dt)?.let { return it }
        }
        item.localDatetime?.trim()?.takeIf { it.isNotBlank() }?.let { local ->
            runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getDefault()
                }.parse(local)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun parseUtcDateTimeToMillis(raw: String): Long? {
        val formats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss'Z'")
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(raw)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseIsoWithOptionalOffsetToMillis(isoTime: String): Long? {
        parseIsoUtcToMillis(isoTime)?.let { return it }
        // API 22 SimpleDateFormat does not support 'X', so normalize +07:00 -> +0700 for 'Z'.
        val normalized = Regex("""([+-]\d{2}):(\d{2})$""").replace(isoTime, "$1$2")
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(normalized)?.time
        }.getOrNull()
    }

    private fun buildBmkgForecastSlots(
        items: List<BmkgWeatherItem>,
        currentIndex: Int,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): List<ForecastSlot> {
        if (items.isEmpty()) return emptyList()
        val currentTimeMs = items.getOrNull(currentIndex)?.let { parseBmkgTimeToMillis(it) }
        return (1..3).mapNotNull { step ->
            val entry = items.getOrNull(currentIndex + step) ?: return@mapNotNull null
            val temp = entry.t ?: return@mapNotNull null
            val entryTimeMs = parseBmkgTimeToMillis(entry)
            val offsetHours = if (currentTimeMs != null && entryTimeMs != null && entryTimeMs > currentTimeMs) {
                ((entryTimeMs - currentTimeMs) / (60.0 * 60.0 * 1000.0)).roundToInt().coerceAtLeast(1)
            } else {
                step * 3
            }
            val code = entry.weather ?: 1
            ForecastSlot(
                label = forecastSlotLabel(offsetHours, language),
                temperatureC = temp.roundToInt(),
                condition = mapBmkgCodeToCondition(code, entry.weatherDesc ?: entry.weatherDescEn),
                precipitationProbability = estimateBmkgPrecipProbability(code, entry.tcc)
            )
        }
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
                val shortCity = cleanIndonesianAreaPrefix(city)
                "$shortCity / $area"
            }
            area != null -> area
            city != null -> cleanIndonesianAreaPrefix(city)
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

        internal fun cleanIndonesianAreaPrefix(raw: String): String {
            return raw.trim()
                .removePrefix("Kota Administrasi ")
                .removePrefix("Kota Adm. ")
                .removePrefix("Kabupaten ")
                .removePrefix("Kab. ")
                .removePrefix("Kota ")
                .trim()
        }

        internal fun formatBmkgLocationName(lokasi: BmkgLocationDto?): String? {
            if (lokasi == null) return null
            val kecamatan = lokasi.kecamatan?.trim()?.takeIf { it.isNotBlank() }
            val kotkab = lokasi.kotkab?.let { cleanIndonesianAreaPrefix(it) }?.takeIf { it.isNotBlank() }
            return when {
                kecamatan != null && kotkab != null && !kotkab.equals(kecamatan, ignoreCase = true) ->
                    "$kotkab / $kecamatan"
                kecamatan != null -> kecamatan
                kotkab != null -> kotkab
                else -> null
            }
        }

        fun isWetRoadCondition(condition: WeatherCondition): Boolean {
            return condition == WeatherCondition.RAIN
        }

        fun mapBmkgCodeToCondition(code: Int, descFallback: String? = null): WeatherCondition {
            return when (code) {
                in 0..2 -> WeatherCondition.SUNNY
                in 3..45 -> WeatherCondition.CLOUDY
                in 60..99 -> WeatherCondition.RAIN
                else -> {
                    val desc = descFallback?.trim()?.lowercase(Locale.US).orEmpty()
                    when {
                        desc.contains("hujan") ||
                            desc.contains("rain") ||
                            desc.contains("petir") ||
                            desc.contains("thunder") ||
                            desc.contains("shower") ||
                            desc.contains("gerimis") ||
                            desc.contains("drizzle") -> WeatherCondition.RAIN
                        desc.contains("cerah") ||
                            desc.contains("clear") ||
                            desc.contains("sunny") ||
                            desc.contains("partly") -> WeatherCondition.SUNNY
                        else -> WeatherCondition.CLOUDY
                    }
                }
            }
        }

        fun mapBmkgCodeToLabel(
            code: Int,
            language: AppLanguage = AppLanguage.INDONESIAN
        ): String {
            return if (language == AppLanguage.ENGLISH) {
                when (code) {
                    0 -> "Clear"
                    1, 2 -> "Partly Cloudy"
                    3 -> "Mostly Cloudy"
                    4 -> "Overcast"
                    5 -> "Haze"
                    10 -> "Smoke"
                    45 -> "Foggy"
                    60 -> "Light Rain"
                    61 -> "Moderate Rain"
                    63 -> "Heavy Rain"
                    80 -> "Isolated Shower"
                    95, 97 -> "Thunderstorm"
                    in 0..2 -> "Partly Cloudy"
                    in 60..99 -> "Light Rain"
                    else -> "Cloudy"
                }
            } else {
                when (code) {
                    0 -> "Cerah"
                    1, 2 -> "Cerah Berawan"
                    3 -> "Berawan"
                    4 -> "Berawan Tebal"
                    5 -> "Udara Kabur"
                    10 -> "Berasap"
                    45 -> "Berkabut"
                    60 -> "Hujan Ringan"
                    61 -> "Hujan Sedang"
                    63 -> "Hujan Lebat"
                    80 -> "Hujan Lokal"
                    95, 97 -> "Hujan Petir"
                    in 0..2 -> "Cerah Berawan"
                    in 60..99 -> "Hujan Ringan"
                    else -> "Berawan"
                }
            }
        }

        fun estimateBmkgPrecipProbability(code: Int, tcc: Int? = null): Int {
            val clampedTcc = tcc?.coerceIn(0, 100)
            return when (code) {
                95, 97 -> 90
                63 -> 85
                61 -> 75
                60, 80 -> 65
                in 60..99 -> 70
                4 -> clampedTcc?.let { (it * 0.40).roundToInt().coerceIn(25, 45) } ?: 35
                3, 5, 10, 45 -> clampedTcc?.let { (it * 0.35).roundToInt().coerceIn(15, 35) } ?: 25
                1, 2 -> clampedTcc?.let { (it * 0.25).roundToInt().coerceIn(10, 25) } ?: 15
                0 -> clampedTcc?.let { (it * 0.15).roundToInt().coerceIn(5, 15) } ?: 5
                else -> clampedTcc?.let { (it * 0.30).roundToInt().coerceIn(10, 40) } ?: 20
            }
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
                    "Berawan Tebal" -> "Overcast"
                    "Udara Kabur" -> "Haze"
                    "Berasap" -> "Smoke"
                    "Berkabut" -> "Foggy"
                    "Gerimis" -> "Drizzle"
                    "Hujan Ringan" -> "Light Rain"
                    "Hujan Sedang" -> "Moderate Rain"
                    "Hujan Deras", "Hujan Lebat" -> "Heavy Rain"
                    "Hujan Lokal" -> "Isolated Shower"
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
                    "Mostly Cloudy" -> "Berawan"
                    "Overcast" -> "Berawan Tebal"
                    "Haze" -> "Udara Kabur"
                    "Smoke" -> "Berasap"
                    "Foggy" -> "Berkabut"
                    "Drizzle" -> "Gerimis"
                    "Light Rain" -> "Hujan Ringan"
                    "Moderate Rain" -> "Hujan Sedang"
                    "Heavy Rain" -> "Hujan Deras"
                    "Isolated Shower" -> "Hujan Lokal"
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
