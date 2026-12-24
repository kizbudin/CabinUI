package com.avante.launcher.data.model

/**
 * Immutable head unit amplifier volume and display brightness state.
 */
data class VolumeState(
    val percentage: Int = 90,
    val isMuted: Boolean = false,
    val lastNonZeroPercentage: Int = 90,
    val canWriteSettings: Boolean = false,
    val brightness: Int = 128
)

/**
 * Aggregated connectivity, adapter, and permission status for the top bar and settings helpers.
 */
data class SystemStatus(
    val isWifiConnected: Boolean = false,
    val wifiSsid: String = "",
    val networkType: String = "Offline",
    val isBluetoothEnabled: Boolean = false,
    val isBluetoothConnected: Boolean = false,
    val bluetoothDeviceName: String = "",
    val hasGpsPermission: Boolean = false,
    val hasGpsFix: Boolean = false,
    val hasNotificationListenerPermission: Boolean = false,
    val hasWriteSettingsPermission: Boolean = false
)

/**
 * Launcher theme mode preference.
 * Per `update prd.md`, [AUTO] uses the time-based dark window `18:00–04:59`
 * (because AC8257 firmware reports no physical light sensor).
 */
enum class ThemeMode {
    LIGHT,
    DARK,
    AUTO;

    fun isDarkAt(hourOfDay: Int): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        AUTO -> hourOfDay !in 5 until 18
    }
}

/**
 * Material 3 pastel palette presets for Light & Dark modes.
 */
enum class PastelPalette(val displayName: String) {
    SAGE_MINT("Sage Mint"),
    EARTH_TERRACOTTA("Earth Terracotta"),
    SKY_BREEZE("Sky Breeze"),
    ROSE_QUARTZ("Rose Quartz")
}

/**
 * Dynamic greeting tone style displayed below the Hero Clock & Date.
 */
enum class GreetStyle(val displayName: String) {
    WARM("Hangat & Intim"),
    SHORT("Ringkas"),
    FORMAL("Formal")
}

/**
 * User-selectable UI language for CabinUI (Indonesian default, English optional).
 */
enum class AppLanguage(val tag: String, val displayName: String) {
    INDONESIAN("id", "Indonesia"),
    ENGLISH("en", "English")
}

/**
 * Ergonomic steering / driver position controlling Volume Rail placement (RHD vs LHD).
 */
enum class HandMode(val displayName: String) {
    RHD("Setir Kanan / RHD"),
    LHD("Setir Kiri / LHD")
}

/**
 * Synced lyrics font sizing preset.
 */
enum class LyricSize(val displayName: String) {
    COMPACT("Ringkas"),
    NORMAL("Normal"),
    LARGE("Besar")
}

/**
 * Preferred lyrics resolution priority mode.
 */
enum class LyricSourceMode(val displayName: String, val shortLabel: String) {
    MEDIASESSION("MediaSession / Broadcast", "MediaSession"),
    LRCLIB("Fallback LRC Auto", "Fallback LRC Auto")
}

/**
 * Time-of-day icon type paired with [GreetingInfo].
 */
enum class GreetingIconType {
    SUN,
    SUNSET,
    MOON
}

/**
 * Computed greeting block payload rendered directly below the Hero Clock & Date.
 */
data class GreetingInfo(
    val greeting: String,
    val subtitle: String,
    val iconType: GreetingIconType
)
