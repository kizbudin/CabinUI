package com.avante.launcher.data.model

/**
 * Nissan March (K13) silver alloy wheel styles with zero-slip clockwise rotation.
 */
enum class WheelStyle(val displayName: String) {
    TE37("TE37 Silver"),
    RPF1("Enkei RPF1 Silver"),
    WORK("Work RS II Silver")
}

/**
 * Stationary brake caliper accent colors (do not rotate with wheels).
 */
enum class CaliperColor(val displayName: String, val argbHex: Int) {
    RED("Brembo Red", 0xFFD64545.toInt()),
    SILVER("Stealth Silver", 0xFFAAB3BB.toInt()),
    MINT("Pastel Mint", 0xFF7EB5A6.toInt())
}

/**
 * Headlight / DRL illumination mode on the Nissan March showcase.
 */
enum class LightsMode(val displayName: String) {
    AUTO("Auto Malam"),
    ON("Hidup"),
    OFF("Mati");

    fun isLightsOn(isDarkTheme: Boolean): Boolean = when (this) {
        AUTO -> isDarkTheme
        ON -> true
        OFF -> false
    }
}

/**
 * Evaluated Jakarta Ganjil/Genap status for the configured vehicle plate and calendar date.
 */
data class GanjilGenapStatus(
    val plate: String,
    val lastDigit: Int,
    val isPlateOdd: Boolean,
    val isDateOdd: Boolean,
    val isWeekend: Boolean,
    val isAllowedToday: Boolean,
    val summaryLabel: String,
    val detailText: String,
    val formattedDate: String = ""
)
