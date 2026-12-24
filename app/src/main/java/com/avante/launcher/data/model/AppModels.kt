package com.avante.launcher.data.model

/**
 * Installed launcher application metadata. Icons are loaded on demand via PackageManager/Coil.
 */
data class AppInfo(
    val packageName: String,
    val activityName: String = "",
    val label: String,
    val isPinned: Boolean = false,
    val sortOrder: Int = Int.MAX_VALUE
)

/**
 * Default navigation app target triggered by the Peta dock button.
 */
enum class NavAppTarget(val packageName: String, val displayName: String) {
    GMAPS("com.google.android.apps.maps", "Google Maps"),
    WAZE("com.waze", "Waze")
}
