package com.avante.launcher.util

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observes and updates display brightness via `Settings.System.SCREEN_BRIGHTNESS` (`0..255`),
 * respecting `WRITE_SETTINGS` permission and HCN day/night brightness presets.
 */
class BrightnessHelper(context: Context) {

    private val appContext = context.applicationContext
    private val contentResolver = appContext.contentResolver
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _brightness = MutableStateFlow(readBrightness())
    val brightness: StateFlow<Int> = _brightness.asStateFlow()

    private val brightnessUri: Uri? = runCatching {
        Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)
    }.getOrNull()

    private val observer = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            _brightness.value = readBrightness()
        }
    }

    init {
        brightnessUri?.let { uri ->
            runCatching {
                contentResolver.registerContentObserver(uri, false, observer)
            }
        }
    }

    fun readBrightness(): Int {
        return runCatching {
            Settings.System.getInt(
                contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                DEFAULT_DAY_BRIGHTNESS
            )
        }.getOrDefault(DEFAULT_DAY_BRIGHTNESS).coerceIn(0, 255)
    }

    fun canWriteSettings(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(appContext)
    }

    fun setBrightness(value: Int): Boolean {
        val clamped = value.coerceIn(0, 255)
        if (!canWriteSettings()) return false

        val wrote = runCatching {
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, clamped)
        }.getOrDefault(false)

        if (wrote) {
            _brightness.value = clamped
        }
        return wrote
    }

    /**
     * Applies HCN head unit day/night brightness values (`day_screen_brightness` / `night_screen_brightness`).
     */
    fun applyDayNightBrightness(isNight: Boolean): Boolean {
        val targetKey = if (isNight) KEY_NIGHT_BRIGHTNESS else KEY_DAY_BRIGHTNESS
        val fallback = if (isNight) DEFAULT_NIGHT_BRIGHTNESS else DEFAULT_DAY_BRIGHTNESS
        val targetValue = runCatching {
            Settings.System.getInt(contentResolver, targetKey, fallback)
        }.getOrDefault(fallback)
        return setBrightness(targetValue)
    }

    fun release() {
        runCatching { contentResolver.unregisterContentObserver(observer) }
    }

    companion object {
        private const val KEY_DAY_BRIGHTNESS = "day_screen_brightness"
        private const val KEY_NIGHT_BRIGHTNESS = "night_screen_brightness"
        private const val DEFAULT_DAY_BRIGHTNESS = 128
        private const val DEFAULT_NIGHT_BRIGHTNESS = 10
    }
}
