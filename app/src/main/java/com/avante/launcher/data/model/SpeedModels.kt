package com.avante.launcher.data.model

/**
 * Immutable GPS speedometer and trip state.
 */
data class SpeedState(
    val speedKmh: Int = 0,
    val rawSpeedKmh: Float = 0f,
    val altitudeMeters: Int = 0,
    val headingDegrees: Float = 0f,
    val headingCardinal: String = "Utara",
    val tripKm: Float = 0f,
    val hasGpsFix: Boolean = false,
    val hasPermission: Boolean = false,
    val isDemo: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null
)
