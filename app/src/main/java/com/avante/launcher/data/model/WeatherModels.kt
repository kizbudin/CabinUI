package com.avante.launcher.data.model

import kotlinx.serialization.Serializable

/**
 * Three-state adaptive weather classification mapped from Open-Meteo WMO codes.
 */
@Serializable
enum class WeatherCondition(val defaultLabelId: String) {
    SUNNY("Cerah Berawan"),
    CLOUDY("Berawan Teduh"),
    RAIN("Hujan Ringan");

    val isWetRoad: Boolean
        get() = this == RAIN
}

/**
 * Hourly forecast slot (+1j, +3j, +5j).
 */
@Serializable
data class ForecastSlot(
    val label: String,
    val temperatureC: Int,
    val condition: WeatherCondition,
    val precipitationProbability: Int
)

/**
 * Immutable weather state for the left column weather panel and ambient wash.
 */
data class WeatherState(
    val temperatureC: Int = 29,
    val humidityPercent: Int = 72,
    val condition: WeatherCondition = WeatherCondition.SUNNY,
    val conditionLabel: String = WeatherCondition.SUNNY.defaultLabelId,
    val locationName: String = "Jakarta",
    val precipitationProbability: Int = 10,
    val isWetRoad: Boolean = false,
    val forecast: List<ForecastSlot> = emptyList(),
    val updatedAtMs: Long = 0L,
    val isLoading: Boolean = false,
    val isFromCache: Boolean = false,
    val errorMessage: String? = null
) {
    val wetRoadBadgeLabel: String?
        get() = if (isWetRoad) "Jalan Basah" else null
}
